# INC-02 · Tái hiện: cổng thanh toán bình thường (40ms) rồi chậm (600ms)
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
mvn -o -B -q compile
Write-Host "== 19:30 — gateway 40ms =="
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --gatewayMs=40" | Select-String "^mode"
Write-Host "== 20:45 — gateway 600ms (+ thread dump) =="
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --gatewayMs=600 --threadDump=target/thread-dump.txt" | Select-String "^mode|first pool|thread dump"
