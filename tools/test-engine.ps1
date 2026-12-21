[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$SdkPath,
    [int]$Port = 5584,
    [ValidateRange(1536, 8192)][int]$MemoryMb = 4096,
    [switch]$SkipBuild,
    [switch]$KeepEmulator
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$testRoot = Join-Path $projectRoot '.engine-test'
$avdRoot = Join-Path $testRoot 'avd'
$avdDir = Join-Path $avdRoot 'PlaneShooterEngine.avd'
$adb = Join-Path $SdkPath 'platform-tools\adb.exe'
$emulator = Join-Path $SdkPath 'emulator\emulator.exe'
$serial = "emulator-$Port"
$imageFile = Get-ChildItem -LiteralPath (Join-Path $SdkPath 'system-images') -Filter 'system.img' -Recurse |
    Where-Object { $_.Directory.Name -eq 'x86_64' } | Select-Object -First 1
if (-not $imageFile) { throw 'Install an x86_64 Android emulator system image with SDK Manager first.' }
if ((& $adb devices) -match "^$serial\s") { throw "$serial is already in use. Choose another Port." }
if (-not $SkipBuild) {
    & (Join-Path $projectRoot 'build.ps1') -SdkPath $SdkPath -Test
    if ($LASTEXITCODE -ne 0) { throw 'Game build failed.' }
}

New-Item -ItemType Directory -Force $avdDir, (Join-Path $testRoot 'android'), (Join-Path $projectRoot 'build\tmp') | Out-Null
Set-Content -LiteralPath (Join-Path $avdRoot 'PlaneShooterEngine.ini') -Value @(
    'avd.ini.encoding=UTF-8', "path=$avdDir", 'target=android-35'
)
Set-Content -LiteralPath (Join-Path $avdDir 'config.ini') -Value @(
    'AvdId=PlaneShooterEngine', 'avd.ini.encoding=UTF-8', 'abi.type=x86_64',
    'hw.cpu.arch=x86_64', 'hw.cpu.ncore=2', "hw.ramSize=$MemoryMb",
    'hw.lcd.width=720', 'hw.lcd.height=1280', 'hw.lcd.density=240',
    'hw.keyboard=yes', 'hw.gpu.enabled=yes', 'hw.gpu.mode=swiftshader',
    'hw.audioInput=no', 'hw.audioOutput=no', 'disk.dataPartition.size=2G',
    ('image.sysdir.1=' + $imageFile.Directory.FullName.Replace('\', '/') + '/'),
    'showDeviceFrame=no', 'fastboot.forceColdBoot=yes'
)
$previousAvdHome = $env:ANDROID_AVD_HOME
$previousAndroidHome = $env:ANDROID_USER_HOME
. (Join-Path $PSScriptRoot 'gradle-env.ps1')
$emulatorProcess = $null
try {
    $env:ANDROID_AVD_HOME = $avdRoot
    $env:ANDROID_USER_HOME = Join-Path $testRoot 'android'
    Invoke-GameGradle -ProjectRoot $projectRoot -Tasks ':android:assembleDebug', ':android:assembleDebugAndroidTest'
    $emulatorProcess = Start-Process -FilePath $emulator -ArgumentList @(
        '-avd', 'PlaneShooterEngine', '-port', $Port, '-no-window', '-no-audio',
        '-no-snapshot', '-no-boot-anim', '-gpu', 'swiftshader', '-camera-back', 'none', '-camera-front', 'none'
    ) -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $testRoot 'emulator.stdout.log') -RedirectStandardError (Join-Path $testRoot 'emulator.stderr.log')
    $deadline = (Get-Date).AddMinutes(4)
    do {
        if ($emulatorProcess.HasExited) { throw 'Emulator exited; inspect .engine-test/emulator.stderr.log.' }
        $booted = (& $adb -s $serial shell getprop sys.boot_completed 2>$null) -join ''
        if ($booted.Trim() -eq '1') { break }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    if ($booted.Trim() -ne '1') { throw 'Emulator boot timed out.' }
    & $adb -s $serial shell wm dismiss-keyguard
    foreach ($apk in @('android\build\outputs\apk\debug\android-debug.apk', 'android\build\outputs\apk\androidTest\debug\android-debug-androidTest.apk')) {
        & $adb -s $serial install -r (Join-Path $projectRoot $apk)
        if ($LASTEXITCODE -ne 0) { throw "Install failed: $apk" }
    }
    & $adb -s $serial logcat -c
    $result = & $adb -s $serial shell am instrument -w -e isolated true 'com.planeshooter.game.test/com.planeshooter.game.EngineSmokeInstrumentation'
    $result | Tee-Object -FilePath (Join-Path $testRoot 'instrumentation.txt')
    & $adb -s $serial logcat -b all -d -v threadtime | Set-Content (Join-Path $testRoot 'runtime-log.txt')
    foreach ($imageName in @('engine-play.png', 'engine-skill.png')) {
        & $adb -s $serial pull "/sdcard/Android/data/com.planeshooter.game/files/$imageName" (Join-Path $testRoot $imageName)
    }
    & $adb -s $serial logcat -d -s AndroidRuntime:E libEGL:E | Set-Content (Join-Path $testRoot 'runtime-errors.txt')
    if (($result -join "`n") -notmatch 'PASS:') { throw 'Engine smoke checks failed; inspect .engine-test/instrumentation.txt.' }
} finally {
    if ($emulatorProcess -and -not $emulatorProcess.HasExited -and -not $KeepEmulator) {
        & $adb -s $serial emu kill 2>$null | Out-Null
        if (-not $emulatorProcess.WaitForExit(10000)) { Stop-Process -Id $emulatorProcess.Id -Force }
    }
    $env:ANDROID_AVD_HOME = $previousAvdHome
    $env:ANDROID_USER_HOME = $previousAndroidHome

}
