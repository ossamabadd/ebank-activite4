$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$statePath = Join-Path $projectRoot '.runtime/angular-processes.json'
if (-not (Test-Path -LiteralPath $statePath)) { Write-Host 'No Angular exercise processes are recorded.'; return }
$remaining = @()
foreach ($entry in @(Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json)) {
    $process = Get-Process -Id $entry.ProcessId -ErrorAction SilentlyContinue
    if (-not $process) { continue }
    if ($process.StartTime.ToUniversalTime() -ne ([DateTimeOffset]$entry.StartedAt).UtcDateTime) { continue }
    $command = (Get-CimInstance Win32_Process -Filter "ProcessId=$($entry.ProcessId)").CommandLine
    if ($command -and $command.Contains($entry.CommandMarker)) {
        Stop-Process -Id $entry.ProcessId
    } else {
        Write-Warning "Process $($entry.ProcessId) no longer matches the recorded service; it was left running."
        $remaining += $entry
    }
}
if ($remaining.Count) { ConvertTo-Json -InputObject $remaining | Set-Content -LiteralPath $statePath -Encoding UTF8 }
else { Remove-Item -LiteralPath $statePath; Write-Host 'Angular exercise stopped.' }
