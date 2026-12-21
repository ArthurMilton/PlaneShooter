[CmdletBinding()]
param(
    [string]$SdkPath,
    [switch]$Release,
    [switch]$Test
)
$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$localSdkFile = Join-Path $projectRoot 'local.properties'
if ($SdkPath) {
    if (-not (Test-Path -LiteralPath (Join-Path $SdkPath 'platforms'))) { throw 'SdkPath must point to an Android SDK.' }
    $sdkValue = [System.IO.Path]::GetFullPath($SdkPath).Replace('\', '/').Replace(':', '\:')
    Set-Content -LiteralPath $localSdkFile -Value "sdk.dir=$sdkValue" -Encoding utf8
} elseif (-not (Test-Path -LiteralPath $localSdkFile) -and -not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) {
    throw 'Set ANDROID_HOME or run .\build.ps1 -SdkPath "your Android SDK path" first.'
}

. (Join-Path $projectRoot 'tools\gradle-env.ps1')
$variant = if ($Release) { 'Release' } else { 'Debug' }
$tasks = @(':android:assemble' + $variant)
if ($Test) { $tasks += ':android:testDebugUnitTest' }
Invoke-GameGradle -ProjectRoot $projectRoot -Tasks $tasks
$apkSource = if ($Release) { 'android\build\outputs\apk\release\android-release-unsigned.apk' } else { 'android\build\outputs\apk\debug\android-debug.apk' }
$apkName = if ($Release) { 'PlaneShooter-libgdx-release-unsigned.apk' } else { 'PlaneShooter-libgdx-debug.apk' }
$outputDir = Join-Path $projectRoot 'out'
New-Item -ItemType Directory -Force $outputDir | Out-Null
$outputApk = Join-Path $outputDir $apkName
Copy-Item -LiteralPath (Join-Path $projectRoot $apkSource) -Destination $outputApk -Force
Write-Host "BUILD OK -> $outputApk"
