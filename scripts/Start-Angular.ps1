param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$runtimePath = Join-Path $projectRoot '.runtime'
$frontendPath = Join-Path $projectRoot 'frontend'
$statePath = Join-Path $runtimePath 'angular-processes.json'
New-Item -ItemType Directory -Force -Path $runtimePath | Out-Null
if (Test-Path -LiteralPath $statePath) {
    foreach ($entry in @(Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json)) {
        $process = Get-Process -Id $entry.ProcessId -ErrorAction SilentlyContinue
        if ($process -and $process.StartTime.ToUniversalTime() -eq ([DateTimeOffset]$entry.StartedAt).UtcDateTime) {
            throw 'Run scripts/Stop-Angular.ps1 before starting again.'
        }
    }
}
foreach ($port in @(4200,8083)) {
    $socket = [Net.Sockets.TcpClient]::new()
    try {
        if ($socket.ConnectAsync('127.0.0.1',$port).Wait(300) -and $socket.Connected) { throw "Port $port is already in use. Stop its service before running this exercise." }
    } catch [AggregateException] { } finally { $socket.Dispose() }
}
if (-not $SkipBuild) {
    Push-Location $projectRoot
    try {
        & (Join-Path $projectRoot 'mvnw.cmd') -B -ntp -pl inventory-service -am verify
        if ($LASTEXITCODE -ne 0) { throw 'Product backend verification failed.' }
    } finally { Pop-Location }
    Push-Location $frontendPath
    try {
        & npm.cmd ci --no-fund --no-audit
        if ($LASTEXITCODE -ne 0) { throw 'Angular dependency installation failed.' }
        & npm.cmd run build:angular
        if ($LASTEXITCODE -ne 0) { throw 'Angular build failed.' }
    } finally { Pop-Location }
}
$jarPath = Join-Path $projectRoot 'inventory-service/target/inventory-service-0.0.1-SNAPSHOT.jar'
$cliPath = Join-Path $frontendPath 'node_modules/@angular/cli/bin/ng.js'
foreach ($path in @($jarPath,$cliPath)) { if (-not (Test-Path -LiteralPath $path)) { throw "Missing $path. Run without -SkipBuild first." } }
$started = @()
try {
    $backend = Start-Process -FilePath (Get-Command java).Source -ArgumentList @('-jar',('"' + $jarPath + '"'),'--spring.profiles.active=angular','--server.port=8083') -WindowStyle Hidden -PassThru -WorkingDirectory $projectRoot -RedirectStandardOutput (Join-Path $runtimePath 'angular-backend.out.log') -RedirectStandardError (Join-Path $runtimePath 'angular-backend.err.log')
    $started += @{ ProcessId=$backend.Id; StartedAt=$backend.StartTime.ToUniversalTime().ToString('o'); CommandMarker=$jarPath }
    ConvertTo-Json -InputObject $started | Set-Content -LiteralPath $statePath -Encoding UTF8
    $frontend = Start-Process -FilePath (Get-Command node).Source -ArgumentList @(('"' + $cliPath + '"'),'serve','--host','127.0.0.1','--port','4200','--configuration','angular') -WindowStyle Hidden -PassThru -WorkingDirectory $frontendPath -RedirectStandardOutput (Join-Path $runtimePath 'angular-frontend.out.log') -RedirectStandardError (Join-Path $runtimePath 'angular-frontend.err.log')
    $started += @{ ProcessId=$frontend.Id; StartedAt=$frontend.StartTime.ToUniversalTime().ToString('o'); CommandMarker=$cliPath }
    ConvertTo-Json -InputObject $started | Set-Content -LiteralPath $statePath -Encoding UTF8
    foreach ($url in @('http://127.0.0.1:8083/products','http://127.0.0.1:4200')) {
        $ready = $false
        for ($attempt=0;$attempt -lt 60;$attempt++) {
            $backend.Refresh(); $frontend.Refresh()
            if ($backend.HasExited -or $frontend.HasExited) { throw 'A service exited. Inspect .runtime/angular-*.log.' }
            try { if ((Invoke-WebRequest $url -UseBasicParsing -TimeoutSec 2).StatusCode -eq 200) { $ready=$true; break } } catch { }
            Start-Sleep -Seconds 1
        }
        if (-not $ready) { throw "Service unavailable: $url. Inspect .runtime/angular-*.log." }
    }
    Write-Host 'Angular practical exercise: http://localhost:4200/products (backend: http://localhost:8083/products)'
} catch {
    $failure = $_
    & (Join-Path $PSScriptRoot 'Stop-Angular.ps1')
    throw $failure
}
