#requires -Version 7
param([ValidatePattern('^emulator-[0-9]+$')][string]$Emulator)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    & .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest --offline --console=plain
    if ($LASTEXITCODE) { throw 'Gradle 检查失败' }
    $reports = Get-ChildItem app/build/test-results/testDebugUnitTest -Filter '*.xml'
    if (!$reports) { throw '缺少单测报告' }
    $total = 0
    foreach ($report in $reports) {
        $suite = ([xml](Get-Content $report.FullName -Raw)).testsuite
        if ([int]$suite.errors + [int]$suite.failures + [int]$suite.skipped) { throw '单测异常或有跳过项' }
        $total += [int]$suite.tests
    }
    Write-Output "单测通过 $total 项"
    Get-Content app/build/reports/lint-results-debug.txt -Tail 1
    if (!$Emulator) { Write-Output '未指定临时模拟器，仅执行本地检查'; return }
    $sdk = (Get-Content local.properties | Where-Object { $_ -match '^sdk.dir=' }) -replace '^sdk.dir=', ''
    $adb = Join-Path ($sdk.Replace('\:', ':').Replace('\\','\')) 'platform-tools/adb.exe'
    function Invoke-ShiYueCheck {
        & $adb -s $Emulator @args
        if ($LASTEXITCODE) { throw '模拟器命令失败' }
    }
    if ((Invoke-ShiYueCheck shell getprop ro.kernel.qemu) -ne '1') { throw '仅支持模拟器' }
    if ([int](Invoke-ShiYueCheck shell getprop ro.build.version.sdk) -lt 35) { throw '需要 API 35 或更高版本' }
    Invoke-ShiYueCheck install -r -t app/build/outputs/apk/debug/app-debug.apk
    Invoke-ShiYueCheck install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
    $output = (Invoke-ShiYueCheck shell am instrument -w com.example.shiyue.test/androidx.test.runner.AndroidJUnitRunner) -join "`n"
    Write-Output $output
    if ($output -notmatch 'OK \((\d+) tests\)' -or [int]$Matches[1] -lt 4) { throw '设备测试未全部通过' }
} finally {
    Pop-Location
}
