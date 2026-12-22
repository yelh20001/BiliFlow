param([switch]$SkipBuild, [switch]$Offline, [string]$Serial)
$ErrorActionPreference = 'Stop'
$project = Split-Path $PSScriptRoot -Parent
$adb = "$project\.tools\android-sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { $adb = $cmd.Source } else { throw 'adb not found in .tools\android-sdk or PATH.' }
}

if (-not $SkipBuild) {
    $buildParams = @{ SkipChecks = $true }
    if ($Offline) { $buildParams['Offline'] = $true }
    & "$PSScriptRoot\build.ps1" @buildParams
}

$apk = "$project\dist\BiliFlow-debug.apk"
if (-not (Test-Path $apk)) { throw "Debug APK not found at $apk" }

$adbBase = if ($Serial) { @('-s', $Serial) } else { @() }
$devicesOutput = & $adb devices
$online = @($devicesOutput | Select-String '\bdevice$' | ForEach-Object { $_.Line.Split("`t")[0] })
if ($online.Count -eq 0) {
    throw 'No online Android emulator/device found. Start one with scripts\start-emulator.ps1 -Visible or connect a device first.'
}

Write-Host 'Installing BiliFlow-debug.apk...'
& $adb @adbBase install -r $apk | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'APK install failed.' }

Write-Host 'Launching UiStudioActivity...'
& $adb @adbBase shell am start -n app.biliflow/.UiStudioActivity | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Failed to start UiStudioActivity.' }
