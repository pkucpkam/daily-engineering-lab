# INC-03 · Tái hiện: API hủy đơn + job nhập kho chạy đồng thời
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
mvn -o -B -q compile
Write-Host "== v4.1, không retry =="
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy" | Select-String -NotMatch "^\["
Write-Host "== v4.1 + retry 3 lần (thử nghiệm của đội dev) =="
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --retries=3" | Select-String "^mode"
