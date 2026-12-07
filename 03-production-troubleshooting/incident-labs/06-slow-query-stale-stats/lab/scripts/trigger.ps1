# INC-06 · Tái hiện: thống kê cũ (40% PENDING) vs thực tế (500 dòng PENDING)
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
mvn -o -B -q compile
mvn -o -B -q exec:java "-Dexec.args=--mode=stale --evidence=target/pg-diagnostics.txt" | Select-String -NotMatch "^\["
Write-Host "chẩn đoán DB -> lab/target/pg-diagnostics.txt"
