# Run in the foreground on the development PC. No Android installation or settings changes.
param([ValidateRange(0,100)][int]$Daily = 20)
$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $PSScriptRoot
$HomeDir = Join-Path $Root '.tools/p2'
$AdbTool = Join-Path $Root '.tools/sdk/platform-tools/adb.exe'
if (!(Test-Path -LiteralPath $AdbTool)) { $AdbTool = (Get-Command adb -ErrorAction Stop).Source }
if (!(Test-Path -LiteralPath (Join-Path $HomeDir 'tls.crt'))) { throw 'Build the pilot on this PC first.' }
$originalHome = $env:ANDROID_USER_HOME
$originalKey = $env:DEEPSEEK_API_KEY
$forwarded = $false
Push-Location $Root
try {
    if (Test-Path -LiteralPath '.tools/android-user') { $env:ANDROID_USER_HOME = "$Root\.tools\android-user" }
    $devices = @(& $AdbTool devices | Where-Object { $_ -match '^\S+\s+device\s*$' })
    if ($devices.Count -ne 1) { throw 'Connect exactly one authorized Android device via USB.' }
    $serial = ($devices[0] -split '\s+')[0]
    $mapped = & $AdbTool -s $serial reverse --list
    if ($LASTEXITCODE -or ($mapped -match 'tcp:18763')) { throw 'Cannot reserve USB port 18763.' }
    if ($Daily -gt 0) {
        $configured = [Environment]::GetEnvironmentVariable('DEEPSEEK_API_KEY', 'User')
        if ($configured) { $env:DEEPSEEK_API_KEY = $configured.Trim() }
        if (!$env:DEEPSEEK_API_KEY) { throw 'Set DEEPSEEK_API_KEY or use -Daily 0 for updates only.' }
    } else { $env:DEEPSEEK_API_KEY = $null }
    & $AdbTool -s $serial reverse --no-rebind tcp:18763 tcp:18763
    if ($LASTEXITCODE) { throw 'USB forwarding failed.' }
    $forwarded = $true
    Write-Host 'Keep this window open. Pairing code file: .tools/p2/pairing. Stop with Ctrl+C.'
    python -m server.api --daily $Daily
    if ($LASTEXITCODE) { throw 'The service stopped. Check local port 18763, dependencies and certificate.' }
} finally {
    if ($forwarded) { & $AdbTool -s $serial reverse --remove tcp:18763 }
    $env:ANDROID_USER_HOME = $originalHome
    $env:DEEPSEEK_API_KEY = $originalKey
    Pop-Location
}
