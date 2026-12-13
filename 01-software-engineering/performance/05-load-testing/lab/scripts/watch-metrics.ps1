# PowerShell: .\scripts\watch-metrics.ps1 [-Url http://127.0.0.1:8080]
param([string]$Url = "http://127.0.0.1:8080")
while ($true) {
  $m = (Invoke-WebRequest -UseBasicParsing "$Url/metrics").Content -replace "`n", "  "
  Write-Output ("{0}  {1}" -f (Get-Date -Format HH:mm:ss), $m)
  Start-Sleep -Seconds 1
}
