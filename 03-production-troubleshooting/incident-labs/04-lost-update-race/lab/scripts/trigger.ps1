# INC-04 · Tái hiện: 100 người mua cùng lúc, tồn kho 50
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
mvn -o -B -q compile
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy" | Select-String -NotMatch "^\["
