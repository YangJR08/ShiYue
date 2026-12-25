#requires -Version 7
param([Parameter(Mandatory)][ValidatePattern('^emulator-[0-9]+$')][string]$Emulator)
$ErrorActionPreference = 'Stop'
$sdk = (Get-Content "$PSScriptRoot/local.properties" | Where-Object { $_ -match '^sdk.dir=' }) -replace '^sdk.dir=', ''
$adb = Join-Path ($sdk.Replace('\:', ':').Replace('\\','\')) 'platform-tools/adb.exe'
function Invoke-TestDevice {
    & $adb -s $Emulator @args
    if ($LASTEXITCODE) { throw '模拟器命令失败' }
}
if ((Invoke-TestDevice shell getprop ro.kernel.qemu) -ne '1') { throw '仅用于专用临时模拟器' }
$id = 'app.shiyue.gallery'
Invoke-TestDevice install -r -t "$PSScriptRoot/app/build/outputs/apk/debug/app-debug.apk"
Invoke-TestDevice install -r "$PSScriptRoot/app/build/outputs/ShiYue-release.apk"
foreach ($package in 'com.example.shiyue',$id) {
    Invoke-TestDevice shell pm path $package
    Invoke-TestDevice shell dumpsys package $package | Select-String 'versionName='
}
foreach ($round in 1,2) {
    Invoke-TestDevice shell am force-stop $id
    $result = Invoke-TestDevice shell am start -W -n "$id/com.example.shiyue.HomeActivity"
    $result
    Start-Sleep 3
    if (!($result -match '^Status: ok') -or ((Invoke-TestDevice logcat -b crash -d) -match 'Process: app\.shiyue\.gallery,')) {
        throw "第 $round 轮启动异常，请在干净模拟器检查崩溃日志"
    }
    Invoke-TestDevice shell pidof $id
    if (!((Invoke-TestDevice shell dumpsys activity activities) -match 'topResumedActivity=.*app\.shiyue\.gallery/')) { throw '首页未在前台' }
}
'正式包两次冷启动通过'
