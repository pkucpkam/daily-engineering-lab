# INC-01 · Tái hiện: so sánh staging (RTT 0) với prod (RTT 1ms)
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
mvn -o -B -q compile
Write-Host "== staging (app & DB cùng máy, RTT ~0) =="
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --rttMs=0" | Select-String "GET"
Write-Host "== prod (app & DB khác AZ, RTT ~1ms) =="
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --rttMs=1" | Select-String "GET"
Write-Host "== log SQL của 1 request (prod) =="
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --rttMs=1" "-Dlab.showSql=true" | Select-String "SQL> select" | Select-Object -Last 51
