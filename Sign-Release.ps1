#requires -Version 7
param([switch]$Initialize)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$dir = Join-Path $env:LOCALAPPDATA 'ShiYue/signing'
$key = Join-Path $dir 'release.p12'
$secret = Join-Path $dir 'password.xml'
$tools = Join-Path ((Get-Content "$PSScriptRoot/local.properties" | Where-Object { $_ -match '^sdk.dir=' }) -replace '^sdk.dir=', '' ).Replace('\:', ':').Replace('\\','\') 'build-tools/36.0.0'
$apk = "$PSScriptRoot/app/build/outputs/apk/release/app-release-unsigned.apk"
$signer = Join-Path $tools 'apksigner.bat'
if (!(Test-Path $apk) -or !(Test-Path $signer)) { throw '请先构建 Release 并安装 Build Tools 36.0.0' }
$metadata = Get-Content (Join-Path (Split-Path $apk) 'output-metadata.json') -Raw | ConvertFrom-Json
if ($metadata.applicationId -ne 'app.shiyue.gallery' -or $metadata.elements[0].versionName -match 'preview') { throw '非拾月正式包' }
$out = "$PSScriptRoot/app/build/outputs/ShiYue-release.apk"
try {
    if ($Initialize) {
        if ((Test-Path $key) -or (Test-Path $secret)) { throw '已有签名材料，禁止覆盖' }
        New-Item -ItemType Directory -Force $dir | Out-Null
        $env:SHIYUE_LOCAL_PASS = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
        ConvertTo-SecureString $env:SHIYUE_LOCAL_PASS -AsPlainText -Force | Export-Clixml $secret -NoClobber
        & "$env:JAVA_HOME/bin/keytool.exe" -genkeypair -alias shiyue -keystore $key -storetype PKCS12 -storepass:env SHIYUE_LOCAL_PASS -keyalg RSA -keysize 3072 -validity 15000 -dname 'CN=ShiYue'
    }
    $env:SHIYUE_LOCAL_PASS = [Net.NetworkCredential]::new('',(Import-Clixml $secret)).Password
    & $signer sign --v4-signing-enabled false --ks $key --ks-key-alias shiyue --ks-pass env:SHIYUE_LOCAL_PASS --out $out $apk
    & $signer verify --verbose --print-certs $out
    Get-FileHash $out
} finally {
    Remove-Item Env:SHIYUE_LOCAL_PASS -ErrorAction SilentlyContinue
}
