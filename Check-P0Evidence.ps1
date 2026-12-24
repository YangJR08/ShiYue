#requires -Version 7
param([switch]$SelfTest)
$ErrorActionPreference = 'Stop'
$required = foreach ($case in '在线','重连','取消','恢复') {
    foreach ($device in 'A','B') { "$device-$case" }
}
function Get-EvidenceIssues($rows) {
    foreach ($key in $required) {
        $matchRows = @($rows | Where-Object 编号 -eq $key)
        if ($matchRows.Count -ne 1) { "$key 缺行或重复"; continue }
        $r = $matchRows[0]
        if ($r.状态 -ne '已测') { "$key $($r.状态)"; continue }
        $cancel = $key.EndsWith('取消')
        $after = if ($cancel) { 'FVC' } else { 'C' }
        $again = if ($key.EndsWith('恢复')) { 'FVC' } else { $after }
        $receipt = if ($cancel) { 'CANCEL' } else { 'OK' }
        if ($r.回执 -cne $receipt) { "$key 回执未确认" }
        foreach ($side in 'A','B','网页') {
            if ($r."基线$side" -cne 'FVC') { "$key $side 基线缺失" }
            if ($r."同步后$side" -cne $after) { "$key $side 同步后不符，检查目标及对照 C" }
            if ($r."复查$side" -cne $again) { "$key $side 复查不符，检查回流或恢复" }
        }
        if ($r.回收站核查 -ne '已核查') { "$key 缺回收站记录" }
        if ($key.EndsWith('重连') -and $r.退出后重连未重启 -ne '是') { "$key 缺离线证据" }
        if ($key.EndsWith('恢复') -and $r.主动恢复 -ne '是') { "$key 缺主动恢复证据" }
        foreach ($field in '路径','版本组','证据编号','样本组','复查时间') {
            if ([string]::IsNullOrWhiteSpace($r.$field)) { "$key 缺$field" }
        }
    }
    foreach ($field in '路径','版本组') {
        if (@($rows | Where-Object 状态 -eq 已测 | ForEach-Object { $_.$field } | Sort-Object -Unique).Count -gt 1) { "不可混用$field" }
    }
    foreach ($field in '样本组','证据编号') {
        if ($rows | Where-Object 状态 -eq 已测 | Group-Object $field | Where-Object Count -gt 1) { "$field 重复" }
    }
}
if ($SelfTest) {
    $fake = foreach ($key in $required) {
        $cancel = $key.EndsWith('取消')
        $after = if ($cancel) {'FVC'} else {'C'}
        $again = if ($cancel -or $key.EndsWith('恢复')) {'FVC'} else {'C'}
        [pscustomobject]@{编号=$key;状态='已测';路径='模拟';版本组='模拟';证据编号=$key;样本组=$key;复查时间='模拟'
            回执=if ($cancel) {'CANCEL'} else {'OK'}
            基线A='FVC';基线B='FVC';基线网页='FVC';同步后A=$after;同步后B=$after;同步后网页=$after
            复查A=$again;复查B=$again;复查网页=$again;回收站核查='已核查';退出后重连未重启='是';主动恢复='是'}
    }
    if (Get-EvidenceIssues $fake) { throw '模拟对照失败' }
    foreach ($change in @('0,复查网页,FVC','1,同步后A,空','2,退出后重连未重启,否','4,回执,UNKNOWN','6,主动恢复,否','3,路径,不同','0,样本组,B-在线','5,状态,未测','0,编号,B-在线')) {
        $index,$field,$value = $change.Split(',')
        $r = $fake[[int]$index]
        $old = $r.$field
        $r.$field = $value
        if (!(Get-EvidenceIssues $fake)) { throw "漏检 $change" }
        $r.$field = $old
    }
    '证据规则自测 10/10（仅模拟）'
}
$issues = @(Get-EvidenceIssues (Import-Csv "$PSScriptRoot/docs/P0_MATRIX.csv"))
$issues
if ($issues.Count) { '证据不足，P0 不放行' } else { '结构检查通过，仍需 P0-09 人工审核原始证据和对照' }
