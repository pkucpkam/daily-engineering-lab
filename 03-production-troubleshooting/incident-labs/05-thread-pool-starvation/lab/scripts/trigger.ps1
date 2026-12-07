# INC-05 · Tái hiện: tăng dần số request đồng thời; chụp thread dump ở mức 8
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
mvn -o -B -q compile
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --threadDump=target/thread-dump.txt"
Write-Host "thread dump -> lab/target/thread-dump.txt"
