param(
    [string] $Sdk = $env:ANDROID_HOME
)

$ErrorActionPreference = 'Stop'
if (-not $Sdk) { throw 'Pass -Sdk or set ANDROID_HOME to an installed Android SDK.' }
$Sdk = (Resolve-Path -LiteralPath $Sdk).Path
$tools = Join-Path $Sdk 'build-tools\36.0.0'
if (-not (Test-Path -LiteralPath (Join-Path $tools 'apksigner.bat'))) {
    throw "Missing Android Build Tools in $tools"
}

$previousSdk = $env:ANDROID_HOME
$env:ANDROID_HOME = $Sdk
Push-Location -LiteralPath $PSScriptRoot
try {
    $output = Join-Path $PSScriptRoot '..\artifacts'
    $stage = Join-Path $output ([guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $stage -Force | Out-Null
    foreach ($trial in 'A', 'B') {
        $options = @(':app:assembleDebug', "-Ptrial=$trial")
        if ($trial -eq 'B') { $options += '--offline' }
        & .\gradlew.bat @options
        if ($LASTEXITCODE) { throw "Assembly failed for $trial" }
        Copy-Item -LiteralPath '.\app\build\outputs\apk\debug\app-debug.apk' -Destination (Join-Path $stage "curiosity-$trial.apk")
    }
    python .\verify_pair.py $tools $stage
    if ($LASTEXITCODE) { throw 'Trial verification failed' }
    foreach ($file in 'curiosity-A.apk', 'curiosity-B.apk', 'verification.json') {
        Copy-Item -LiteralPath (Join-Path $stage $file) -Destination $output -Force
    }
    Write-Output "Verified trial pair in $output. Archived in $stage."
} finally {
    Pop-Location
    $env:ANDROID_HOME = $previousSdk
}
