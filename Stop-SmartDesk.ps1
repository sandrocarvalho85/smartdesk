#Requires -Version 5.1
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$project = 'smartdesk'
if ($env:COMPOSE_PROJECT_NAME) { $project = $env:COMPOSE_PROJECT_NAME }

Push-Location -LiteralPath $PSScriptRoot
try {
    if (!(Test-Path -LiteralPath '.env' -PathType Leaf)) {
        throw 'Missing .env. Restore the original settings or stop the project in Docker Desktop.'
    }
    $compose = @('compose', '-p', $project, '-f', 'docker-compose.yml', '--env-file', '.env')
    $services = @('frontend', 'ticket-service', 'user-service', 'ticket-db', 'user-db')
    $running = docker @compose ps --services --status running @services
    if ($LASTEXITCODE -ne 0) { throw 'Check Docker Desktop and the Compose configuration.' }
    if (!$running) {
        Write-Host "No SmartDesk services are running in project $project."
        return
    }

    Write-Host "Stopping SmartDesk containers in project $project..."
    docker @compose stop --timeout 30 @services
    if ($LASTEXITCODE -ne 0) { throw 'Shutdown failed. Check Docker Desktop for remaining containers.' }
    $remaining = docker @compose ps --services --status running @services
    if ($LASTEXITCODE -ne 0 -or $remaining) { throw 'Could not confirm shutdown. Check Docker Desktop.' }
    Write-Host 'SmartDesk stopped. Containers, database volumes and local settings are preserved.'
} finally { Pop-Location }
