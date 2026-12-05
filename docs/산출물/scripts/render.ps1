param([string]$Src, [string]$Out, [string]$Prefix)
New-Item -ItemType Directory -Force $Out | Out-Null
$app = New-Object -ComObject PowerPoint.Application
$pres = $app.Presentations.Open($Src, $true, $false, $false)
$i = 1
foreach ($s in $pres.Slides) { $s.Export("$Out\${Prefix}_$i.png", 'PNG', 1600, 900); $i++ }
$pres.Close()
if ($app.Presentations.Count -eq 0) { $app.Quit() }
"rendered $($i-1)"
