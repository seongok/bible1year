# Builds dist\Bible1Year.apk without Gradle (aapt2 + javac + d8 + zipalign + apksigner).
# Usage:  powershell -NoProfile -ExecutionPolicy Bypass -File E:\Bible1Year\build.ps1 [-VersionCode 2 -VersionName 1.1]
# Raise -VersionCode for every release you hand out, so phones accept it as an update.
param([int]$VersionCode = 10, [string]$VersionName = '1.0.9')
$ErrorActionPreference = 'Stop'

$here = $PSScriptRoot
$sdk  = 'E:\AndroidSDK'
$bt   = "$sdk\build-tools\34.0.0"
$jar  = "$sdk\platforms\android-34\android.jar"
$jdk  = 'C:\Program Files\Java\jdk-15.0.1'
$env:JAVA_HOME = $jdk
$env:PATH = "$jdk\bin;$env:PATH"

$app  = "$here\app"
$out  = "$here\build"
$dist = "$here\dist"
$final = "$dist\Bible1Year.apk"

function Invoke-Tool([string]$exe, [string[]]$toolArgs) {
  & $exe @toolArgs
  if ($LASTEXITCODE -ne 0) { throw "$([IO.Path]::GetFileName($exe)) failed with exit code $LASTEXITCODE" }
}

if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force "$out\gen", "$out\classes", "$out\dex", $dist | Out-Null

Write-Output '[1/6] resources (aapt2)'
Invoke-Tool "$bt\aapt2.exe" @('compile', '--dir', "$app\res", '-o', "$out\res.zip")
Invoke-Tool "$bt\aapt2.exe" @('link', '-o', "$out\base.apk", '-I', $jar,
  '--manifest', "$app\AndroidManifest.xml", '-A', "$app\assets", '--java', "$out\gen",
  '--min-sdk-version', '24', '--target-sdk-version', '34',
  '--version-code', "$VersionCode", '--version-name', $VersionName, "$out\res.zip")

Write-Output '[2/6] java (javac)'
$src = @(Get-ChildItem "$app\src", "$out\gen" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
Invoke-Tool "$jdk\bin\javac.exe" (@('-encoding', 'UTF-8', '-source', '8', '-target', '8',
  '-bootclasspath', $jar, '-classpath', $jar, '-Xlint:-options', '-d', "$out\classes") + $src)

Write-Output '[3/6] dex (d8)'
$classes = @(Get-ChildItem "$out\classes" -Recurse -Filter *.class | ForEach-Object { $_.FullName })
Invoke-Tool "$bt\d8.bat" (@('--release', '--min-api', '24', '--lib', $jar, '--output', "$out\dex") + $classes)

Write-Output '[4/6] package'
Push-Location "$out\dex"
try { Invoke-Tool "$bt\aapt.exe" @('add', "$out\base.apk", 'classes.dex') } finally { Pop-Location }
Invoke-Tool "$bt\zipalign.exe" @('-p', '-f', '4', "$out\base.apk", "$out\aligned.apk")

Write-Output '[5/6] sign'
# The signing key must stay the same for every future update. Back up the signing folder.
$signDir = "$here\signing"
$ks = "$signDir\bible1year.jks"
$pwFile = "$signDir\keystore-password.txt"
if (-not (Test-Path $ks)) {
  New-Item -ItemType Directory -Force $signDir | Out-Null
  $bytes = New-Object byte[] 18
  [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
  $pw = ([Convert]::ToBase64String($bytes)) -replace '[+/=]', 'k'
  [IO.File]::WriteAllText($pwFile, $pw)
  Invoke-Tool "$jdk\bin\keytool.exe" @('-genkeypair', '-keystore', $ks, '-storetype', 'PKCS12',
    '-alias', 'bible1year', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '36500',
    '-storepass', $pw, '-keypass', $pw, '-dname', 'CN=Bible1Year, O=Onyang Samil Church, C=KR')
}
if (Test-Path $final) { Remove-Item -Force $final }
Invoke-Tool "$bt\apksigner.bat" @('sign', '--ks', $ks, '--ks-key-alias', 'bible1year',
  '--ks-pass', "file:$pwFile", '--out', $final, "$out\aligned.apk")

Write-Output '[6/6] verify'
Invoke-Tool "$bt\apksigner.bat" @('verify', '--verbose', $final)
Invoke-Tool "$bt\aapt2.exe" @('dump', 'badging', $final)
Write-Output ("OK -> {0} ({1:N1} KB)" -f $final, ((Get-Item $final).Length / 1KB))
