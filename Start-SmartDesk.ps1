#Requires -Version 5.1
[CmdletBinding()]
param([switch]$NoBrowser)

$ErrorActionPreference = 'Stop'

function Assert-SmartDeskExit([string]$Step) {
    if ($LASTEXITCODE -ne 0) { throw "$Step failed (exit $LASTEXITCODE)." }
}

function New-SmartDeskPassword {
    $bytes = New-Object byte[] 24
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [BitConverter]::ToString($bytes).Replace('-', '')
}

Push-Location -LiteralPath $PSScriptRoot
try {
    Write-Host '[1/5] Checking Java and Docker'
    if (!$env:JAVA_HOME) { throw 'Set JAVA_HOME to your JDK 21 directory.' }
    $java = Join-Path $env:JAVA_HOME 'bin\java.exe'
    $version = & (Join-Path $env:JAVA_HOME 'bin\javac.exe') -version
    Assert-SmartDeskExit 'JDK check'
    if ($version -notmatch '^javac 21(\.|$)') { throw 'JAVA_HOME must point to JDK 21.' }
    $dockerOS = docker info --format '{{.OSType}}'
    if ($LASTEXITCODE -ne 0 -or $dockerOS.Trim() -ne 'linux') {
        throw 'Start Docker Desktop with Linux containers and try again.'
    }
    docker compose version
    Assert-SmartDeskExit 'Docker Compose check'

    Write-Host '[2/5] Preparing local settings'
    $project = 'smartdesk'
    if ($env:COMPOSE_PROJECT_NAME) { $project = $env:COMPOSE_PROJECT_NAME }
    $compose = @('compose', '-p', $project, '-f', 'docker-compose.yml', '--env-file', '.env')
    if (!(Test-Path -LiteralPath '.env')) {
        $volumes = docker volume ls --format '{{.Name}}'
        Assert-SmartDeskExit 'Database volume check'
        if ($volumes -contains "$($project)_user-data" -or $volumes -contains "$($project)_ticket-data") {
            throw 'Database volumes exist. Restore the original .env before starting SmartDesk.'
        }
        $settings = foreach ($line in Get-Content -LiteralPath '.env.example') {
            if ($line -match '^[A-Z_]+_PASSWORD=$') { $line + (New-SmartDeskPassword) }
            else { $line }
        }
        $settings | Out-File -LiteralPath '.env' -Encoding ascii -NoClobber
        Write-Host 'Created local .env. Keep it private and retain it with your installation.'
    }
    docker @compose config --quiet
    Assert-SmartDeskExit 'Compose configuration (check all eight passwords in .env)'

    Write-Host '[3/5] Checking JWT keys'
    $keyDir = Join-Path $env:USERPROFILE '.smartdesk\keys'
    $generator = @("-Duser.home=$env:USERPROFILE", 'backend/scripts/GenerateJwtKeys.java')
    if (Test-Path -LiteralPath $keyDir) {
        $generator += '--verify'
    }
    & $java @generator
    Assert-SmartDeskExit 'JWT key generation or verification (check the existing key pair)'

    Write-Host '[4/5] Building and testing the two services'
    foreach ($service in 'user-service', 'ticket-service') {
        Push-Location -LiteralPath "backend/$service"
        try {
            .\mvnw.cmd -B -ntp verify
            Assert-SmartDeskExit "Maven verify for $service"
        } finally { Pop-Location }
    }

    Write-Host '[5/5] Starting five containers and waiting for health checks'
    docker @compose up -d --build --wait --wait-timeout 240
    Assert-SmartDeskExit 'Startup (check ports and docker compose ps -a)'
    $address = docker @compose port frontend 8080
    Assert-SmartDeskExit 'Frontend address lookup'
    $url = "http://$address/"
    Write-Host "SmartDesk is ready at $url"
    Write-Host 'Sign in as ana@smartdesk.test or carlos@smartdesk.test.'
    Write-Host 'Find DEMO_ANA_PASSWORD or DEMO_CARLOS_PASSWORD in your local .env.'
    if (!$NoBrowser) { Start-Process -FilePath $url }
} finally { Pop-Location }
