param(
    [string] $Sdk = $env:ANDROID_HOME,
    [string] $Previous,
    [switch] $Offline
)

$ErrorActionPreference = 'Stop'
if (-not $Sdk) { throw 'Pass -Sdk or set ANDROID_HOME to an installed Android SDK.' }
$tools = Join-Path (Resolve-Path -LiteralPath $Sdk).Path 'build-tools\36.0.0'
$root = Split-Path -Parent $PSScriptRoot
$output = Join-Path $root 'artifacts'
$stage = Join-Path $output ([guid]::NewGuid().ToString('N'))
$apk = Join-Path $stage 'curiosity-P1.apk'
$oldHome = $env:ANDROID_HOME
try {
    $env:ANDROID_HOME = (Resolve-Path -LiteralPath $Sdk).Path
    $options = @('-p', $PSScriptRoot, ':app:assembleRelease', '-PdeviceTrial=true')
    if ($Offline) { $options += '--offline' }
    & (Join-Path $PSScriptRoot 'gradlew.bat') @options
    if ($LASTEXITCODE) { throw 'Assembly failed' }
    New-Item -ItemType Directory -Path $stage -Force | Out-Null
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'app\build\outputs\apk\release\app-release.apk') -Destination $apk
    $verify = @($tools, $apk)
    if ($Previous) { $verify += @('--previous', $Previous) }
    python (Join-Path $PSScriptRoot 'verify_issue.py') @verify
    if ($LASTEXITCODE) { throw 'Trial verification failed' }
    foreach ($name in 'curiosity-P1.apk', 'curiosity-P1.json') {
        Copy-Item -LiteralPath (Join-Path $stage $name) -Destination $output -Force
    }
    Write-Output "Verified issue in $output. Archived in $stage."
} finally {
    $env:ANDROID_HOME = $oldHome
}
