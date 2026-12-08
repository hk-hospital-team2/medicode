param([string]$Src, [string]$Range, [string]$Png, [string]$Sheet = "")
# xlsx 범위 → png (Excel COM, 읽기 전용으로 열고 다른 통합 문서가 열려 있으면 Excel을 끄지 않음)
$xl = New-Object -ComObject Excel.Application
$xl.Visible = $false
$xl.DisplayAlerts = $false
$wb = $xl.Workbooks.Open($Src, 0, $true)
if ($Sheet) { $ws = $wb.Worksheets.Item($Sheet) } else { $ws = $wb.Worksheets.Item(1) }   # 첫 시트는 개요
$ws.Activate()   # 보이는 시트만 그림으로 복사됨
$rng = $ws.Range($Range)
# 클립보드가 늦으면 빈 그림이 나옴 → 화면 방식, 안 되면 인쇄 방식으로 다시 (빈 그림은 파일이 아주 작음)
foreach ($mode in @(@(1, 2), @(1, 2), @(2, -4147))) {
    $rng.CopyPicture($mode[0], $mode[1]) | Out-Null
    Start-Sleep -Milliseconds 800
    $co = $ws.ChartObjects().Add(0, 0, $rng.Width, $rng.Height)
    $co.Activate()
    $co.Chart.Paste() | Out-Null
    $co.Chart.Export($Png) | Out-Null
    $co.Delete()
    if ((Get-Item $Png).Length -gt 30000) { break }
}
$wb.Close($false)
if ($xl.Workbooks.Count -eq 0) { $xl.Quit() }
"ok $Png ($((Get-Item $Png).Length) bytes)"
