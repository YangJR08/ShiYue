#requires -Version 7
param([switch]$SelfTest)
$ErrorActionPreference = 'Stop'
$required = [ordered]@{
    原生对照='U03'
    小米15发起删除='U06-A'
    小米18发起删除='U06-B'
    断网重连='U07'
    系统取消='U08-C'
    主动恢复='U08-R'
}
function Get-EvidenceIssues($rows, $report) {
    if ($rows.Count -ne $required.Count) { '场景数不符' }
    foreach ($item in $required.GetEnumerator()) {
        $matchesForCase = @($rows | Where-Object 场景 -eq $item.Key)
        if ($matchesForCase.Count -ne 1) { "$($item.Key) 缺失或重复"; continue }
        $row = $matchesForCase[0]
        $path = if ($item.Key -eq '原生对照') {'小米相册'} else {'MediaStore.createTrashRequest'}
        if ($row.路径 -cne $path -or $row.状态 -ne '机主确认' -or $row.证据编号 -cne $item.Value -or
            !$report.Contains("| $($item.Value) |")) { "$($item.Key) 请复核路径、结果和证据" }
    }
    if (!$report.Contains('P0-09 通过。')) { '缺少人工评审结论' }
}
$rows = @(Import-Csv "$PSScriptRoot/docs/P0_MATRIX.csv")
$report = (Get-Content "$PSScriptRoot/docs/P0_EVIDENCE.md" -Raw).Split('## 机主多设备验收反馈')[-1]
$issues = @(Get-EvidenceIssues $rows $report)
if ($issues.Count) { throw ($issues -join '、') }
if ($SelfTest) {
    foreach ($field in '路径','状态','证据编号','场景') {
        $copy = $rows | ConvertTo-Csv | ConvertFrom-Csv
        $copy[1].$field = '异常'
        if (!(Get-EvidenceIssues $copy $report)) { throw "漏检 $field" }
    }
    if (!(Get-EvidenceIssues $rows[1..5] $report)) { throw '漏检缺行' }
    if (!(Get-EvidenceIssues $rows ($report.Replace('U07','')))) { throw '漏检缺证' }
    if (!(Get-EvidenceIssues $rows ($report.Replace('P0-09 通过。','')))) { throw '漏检未评审' }
    '7 项异常自测通过'
}
'P0-09 场景及评审记录完整，脚本仅检查记录，不验证云端状态。'
