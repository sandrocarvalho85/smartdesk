#Requires -Version 7.4
# Run in a separate pwsh process. All test credentials are disposable.
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
$apps = @{}
$containers = @()
$work = [IO.Directory]::CreateTempSubdirectory('smartdesk-').FullName
$rsa = [Security.Cryptography.RSA]::Create(2048)
$userUrl = 'http://127.0.0.1:18081'
$ticketUrl = 'http://127.0.0.1:18082'
$headers = @{}

function Start-TestService($name, $port) {
    $jar = Get-Item "$name-service/target/$name-service-*.jar"
    if ($jar.Count -ne 1) { throw "Expected one $name service jar" }
    $options = "-Xmx300m -jar ""$($jar.FullName)"" --server.address=127.0.0.1 --server.port=$port --spring.config.import=optional:classpath:/e2e.properties"
    $process = Start-Process "$env:JAVA_HOME\bin\java.exe" -ArgumentList $options -WorkingDirectory $work -WindowStyle Hidden -PassThru
    $apps[$name] = $process
    for ($i = 0; $i -lt 90; $i++) {
        if ($process.HasExited) { throw "$name exited during startup" }
        if (Get-NetTCPConnection -LocalPort $port -State Listen -OwningProcess $process.Id -ErrorAction SilentlyContinue) {
            $health = Invoke-RestMethod "http://127.0.0.1:$port/actuator/health" -NoProxy -TimeoutSec 10 -SkipHttpErrorCheck
            if ($health.status -eq 'UP') { Write-Host "$name UP"; return }
        }
        Start-Sleep 1
    }
    throw "$name startup timeout"
}

function Stop-TestService($process) {
    if (!$process.HasExited) { $process.Kill(); $process.WaitForExit() }
}

function Test-Route($method, $path, $account, $expected, $body = $null) {
    $url = if ($path -eq '/api/users/me') { "$userUrl$path" } else { "$ticketUrl/api/tickets$path" }
    $request = @{
        Uri = $url
        Method = $method
        Headers = $headers[$account]
        NoProxy = $true
        MaximumRedirection = 0
        SkipHttpErrorCheck = $true
        TimeoutSec = 10
    }
    if ($body) { $request.Body = $body; $request.ContentType = 'application/json' }
    $response = Invoke-WebRequest @request
    Write-Host "$method $path $account $($response.StatusCode)"
    if ($response.StatusCode -ne $expected) { throw "Expected $expected" }
    $data = $response.Content | ConvertFrom-Json
    if ($expected -lt 300) { return $data }
    if ($data.status -ne $expected -or $data.path -ne ([uri]$url).AbsolutePath) { throw 'Invalid error response' }
}

function ConvertTo-Base64Url([byte[]]$bytes) {
    [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
}

try {
    $env:USER_JWT_PRIVATE_KEY_PATH = Join-Path $work 'private.pem'
    $env:TICKET_JWT_PUBLIC_KEY_PATH = Join-Path $work 'public.pem'
    [IO.File]::WriteAllText($env:USER_JWT_PRIVATE_KEY_PATH, $rsa.ExportPkcs8PrivateKeyPem())
    [IO.File]::WriteAllText($env:TICKET_JWT_PUBLIC_KEY_PATH, $rsa.ExportSubjectPublicKeyInfoPem())
    $env:USER_SERVICE_URL = $userUrl
    $env:SPRING_PROFILES_ACTIVE = 'demo'
    $people = 'ana','bruno','carlos','diana'
    foreach ($person in $people) {
        Set-Item "env:DEMO_$($person.ToUpperInvariant())_PASSWORD" ([guid]::NewGuid().ToString('N'))
    }
    foreach ($name in 'user','ticket') {
        $env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
        $container = docker run --rm --pull=never -d -e POSTGRES_PASSWORD -p 127.0.0.1::5432 postgres:17
        if ($LASTEXITCODE -ne 0 -or $container -notmatch '^[a-f0-9]{64}$') { throw 'Postgres startup failed' }
        $containers += $container
        $endpoint = docker port $container 5432/tcp
        if ($endpoint -notmatch '^127\.0\.0\.1:\d+$') { throw 'Invalid database port' }
        $env:SPRING_DATASOURCE_URL = "jdbc:postgresql://$endpoint/postgres"
        $env:SPRING_DATASOURCE_USERNAME = 'postgres'
        $env:SPRING_DATASOURCE_PASSWORD = $env:POSTGRES_PASSWORD
        for ($i = 0; $i -lt 45; $i++) {
            docker exec $container pg_isready -h 127.0.0.1 -U postgres *> $null
            if ($LASTEXITCODE -eq 0) { break }
            Start-Sleep 1
        }
        if ($i -eq 45) { throw 'Database startup timeout' }
        if ($name -eq 'user') { Start-TestService user 18081 } else { Start-TestService ticket 18082 }
    }
    foreach ($person in $people) {
        $password = (Get-Item "env:DEMO_$($person.ToUpperInvariant())_PASSWORD").Value
        $body = @{email="$person@smartdesk.test";password=$password} | ConvertTo-Json
        $login = Invoke-RestMethod "$userUrl/api/auth/login" -NoProxy -Method Post -ContentType application/json -Body $body -MaximumRedirection 0
        if ($login.expiresIn -ne 900) { throw 'Unexpected token lifetime' }
        $headers[$person] = @{Authorization="Bearer $($login.accessToken)"}
    }

    $ticket = Test-Route POST '' ana 201 '{"title":"Printer offline","description":"Cannot print monthly reports"}'
    if (!$ticket.id -or $ticket.status -ne 'OPEN') { throw 'Invalid ticket' }
    $path = '/' + $ticket.id
    if ((Test-Route GET '' ana 200).id -ne $ticket.id) { throw 'Missing ticket' }
    if ((Test-Route GET '' bruno 200)) { throw 'Ticket visible to another requester' }
    Test-Route GET $path bruno 404
    Test-Route GET "$path/history" bruno 404
    Test-Route POST "$path/assign" ana 403
    $assigned = Test-Route POST "$path/assign" carlos 200
    if ($assigned.status -ne 'IN_PROGRESS') { throw 'Assignment failed' }
    $resolution = '{"status":"RESOLVED","resolution":"Printer reconnected"}'
    Test-Route PATCH "$path/status" diana 403 $resolution
    $null = Test-Route PATCH "$path/status" carlos 200 $resolution
    Test-Route POST "$path/assign" carlos 409

    # Restart against the same temporary ticket database.
    Stop-TestService $apps.ticket
    Start-TestService ticket 18082
    $stored = Test-Route GET $path ana 200
    $history = Test-Route GET "$path/history" ana 200
    if ($stored.status -ne 'RESOLVED' -or $stored.resolution -ne 'Printer reconnected' -or
        ($history.newStatus -join ',') -ne 'OPEN,IN_PROGRESS,RESOLVED' -or
        ($history.actorId -join ',') -ne (@($ticket.requesterId,$assigned.assigneeId,$assigned.assigneeId) -join ',')) {
        throw 'Persistence or history mismatch'
    }

    # Sign a short-lived test token and exercise the same token before and after expiry.
    $now = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
    $claims = @{
        iss='smartdesk-user-service'; sub=[string]$ticket.requesterId; role='USER'
        aud=@('smartdesk-user-service','smartdesk-ticket-service'); iat=$now; exp=$now+6
    } | ConvertTo-Json -Compress
    $encoded = ConvertTo-Base64Url ([Text.Encoding]::UTF8.GetBytes('{"alg":"RS256"}'))
    $encoded += '.' + (ConvertTo-Base64Url ([Text.Encoding]::UTF8.GetBytes($claims)))
    $signature = $rsa.SignData([Text.Encoding]::ASCII.GetBytes($encoded),'SHA256',[Security.Cryptography.RSASignaturePadding]::Pkcs1)
    $headers.short = @{Authorization="Bearer $encoded.$(ConvertTo-Base64Url $signature)"}
    foreach ($route in '/api/users/me',$path) { $null = Test-Route GET $route short 200 }
    Start-Sleep 7
    foreach ($route in '/api/users/me',$path) { Test-Route GET $route short 401 }
    Write-Host 'End-to-end checks passed'
} finally {
    foreach ($process in $apps.Values) { Stop-TestService $process }
    foreach ($container in $containers) { docker stop $container | Out-Null }
    $rsa.Dispose()
    foreach ($file in 'private.pem','public.pem') { [IO.File]::Delete((Join-Path $work $file)) }
    [IO.Directory]::Delete($work)
}
