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
$variants = @(if ($Release) { 'Release' } else { 'Debug' })
$tests = @(if ($Test) { ':android:testDebugUnitTest' })
$apks = @{
    Debug   = @('debug\android-debug.apk', 'PlaneShooter-normal.apk')
    Release = @('release\android-release-unsigned.apk', 'PlaneShooter-release-unsigned.apk')
}
# Extra builds that exist only on this computer.
$localBuild = Join-Path $projectRoot 'local\build.ps1'
if (-not $Release -and (Test-Path -LiteralPath $localBuild)) { . $localBuild }
$tasks = @($variants | ForEach-Object { ':android:assemble' + $_ }) + $tests
Invoke-GameGradle -ProjectRoot $projectRoot -Tasks $tasks
$outputDir = Join-Path $projectRoot 'out'
New-Item -ItemType Directory -Force $outputDir | Out-Null
foreach ($variant in $variants) {
    $source, $name = $apks[$variant]
    $outputApk = Join-Path $outputDir $name
    Copy-Item -LiteralPath (Join-Path $projectRoot "android\build\outputs\apk\$source") -Destination $outputApk -Force
    Write-Host "BUILD OK -> $outputApk"
}
