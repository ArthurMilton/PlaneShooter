# ============================================================
# 星河战机 PlaneShooter — APK 构建脚本(不依赖 Gradle)
# 流程: aapt2 资源编译/链接 -> javac 编译 -> d8 转 dex
#       -> 打包 -> zipalign 对齐 -> apksigner debug 签名
# ============================================================
$ErrorActionPreference = "Stop"

$Proj      = $PSScriptRoot
$Sdk       = "D:\Claude Code\android-sdk"
$BuildTools = "$Sdk\build-tools-x\android-15"
$AndroidJar = "$Sdk\platform-x\android-35\android.jar"

$Aapt2     = "$BuildTools\aapt2.exe"
$Zipalign  = "$BuildTools\zipalign.exe"
$D8Jar     = "$BuildTools\lib\d8.jar"
$SignerJar = "$BuildTools\lib\apksigner.jar"

# 从 java.home 推导 JDK 路径(keytool 可能不在 PATH 中)
$JavaHome  = (cmd /c "java -XshowSettings:properties -version 2>&1" | Select-String "java.home").ToString().Split('=')[1].Trim()
$Keytool   = "$JavaHome\bin\keytool.exe"

$Build     = "$Proj\build"
$Out       = "$Proj\out"

Write-Host "==== [1/7] 清理 ===="
Remove-Item -Recurse -Force "$Build" -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force "$Build\compiled", "$Build\gen", "$Build\classes", "$Build\dex", $Out | Out-Null

Write-Host "==== [2/7] aapt2 编译资源 ===="
& $Aapt2 compile --dir "$Proj\res" -o "$Build\compiled\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "==== [3/7] aapt2 链接 (生成 R.java + 基础 APK) ===="
& $Aapt2 link -o "$Build\base.apk" `
    -I $AndroidJar `
    --manifest "$Proj\AndroidManifest.xml" `
    --java "$Build\gen" `
    --min-sdk-version 21 --target-sdk-version 34 `
    --version-code 26 --version-name "4.1.4" `
    "$Build\compiled\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "==== [4/7] javac 编译 ===="
$sources = Get-ChildItem "$Proj\src" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$sources += Get-ChildItem "$Build\gen" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& javac --release 11 -encoding UTF-8 -classpath $AndroidJar -d "$Build\classes" @sources
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "==== [5/7] d8 转 dex ===="
$classes = Get-ChildItem "$Build\classes" -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& java -cp $D8Jar com.android.tools.r8.D8 --release --lib $AndroidJar --min-api 21 --output "$Build\dex" @classes
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "==== [6/7] 打包 + 对齐 ===="
Copy-Item "$Build\base.apk" "$Build\unsigned.apk" -Force
# 用 .NET ZipArchive 把 classes.dex 加进 APK 根目录
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$Build\unsigned.apk", [System.IO.Compression.ZipArchiveMode]::Update)
try {
    $entry = $zip.CreateEntry("classes.dex", [System.IO.Compression.CompressionLevel]::Optimal)
    $es = $entry.Open()
    $fs = [System.IO.File]::OpenRead("$Build\dex\classes.dex")
    $fs.CopyTo($es)
    $fs.Close()
    $es.Close()
} finally {
    $zip.Dispose()
}
& $Zipalign -f 4 "$Build\unsigned.apk" "$Build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

Write-Host "==== [7/7] debug 签名 ===="
$Keystore = "$Proj\debug.keystore"
if (-not (Test-Path $Keystore)) {
    Write-Host "生成 debug.keystore (标准 Android debug 参数)"
    & $Keytool -genkeypair -keystore $Keystore -alias androiddebugkey `
        -storepass android -keypass android -keyalg RSA -keysize 2048 `
        -validity 10950 -dname "CN=Android Debug,O=Android,C=US"
    if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
}
& java -jar $SignerJar sign `
    --ks $Keystore --ks-pass pass:android --key-pass pass:android `
    --ks-key-alias androiddebugkey `
    --out "$Out\PlaneShooter-debug.apk" "$Build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

& java -jar $SignerJar verify --print-certs "$Out\PlaneShooter-debug.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }

# ==== [8/8] release 签名(自有签名,存在 release.keystore 时启用) ====
$RelKeystore = "$Proj\release.keystore"
$RelKeyInfo  = "$Proj\release-key.txt"
if ((Test-Path $RelKeystore) -and (Test-Path $RelKeyInfo)) {
    Write-Host "==== [8/8] release 签名 ===="
    $RelAlias = (Get-Content $RelKeyInfo | Select-String "^alias=").ToString().Split('=')[1]
    $RelPass  = (Get-Content $RelKeyInfo | Select-String "^password=").ToString().Split('=')[1]
    & java -jar $SignerJar sign `
        --ks $RelKeystore --ks-pass "pass:$RelPass" --key-pass "pass:$RelPass" `
        --ks-key-alias $RelAlias `
        --out "$Out\PlaneShooter-release.apk" "$Build\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "release apksigner failed" }
    & java -jar $SignerJar verify --print-certs "$Out\PlaneShooter-release.apk"
    if ($LASTEXITCODE -ne 0) { throw "release verify failed" }
}

$apk = Get-Item "$Out\PlaneShooter-debug.apk"
Write-Host ""
Write-Host ("BUILD OK -> {0}  ({1:N2} MB)" -f $apk.FullName, ($apk.Length / 1MB))
if (Test-Path "$Out\PlaneShooter-release.apk") {
    $rapk = Get-Item "$Out\PlaneShooter-release.apk"
    Write-Host ("BUILD OK -> {0}  ({1:N2} MB)" -f $rapk.FullName, ($rapk.Length / 1MB))
}
