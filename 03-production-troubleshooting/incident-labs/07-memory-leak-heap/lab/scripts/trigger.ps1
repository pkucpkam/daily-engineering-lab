$ErrorActionPreference = "Stop"
mvn -o -q compile
Write-Host "Reproducing INC-07 with -Xmx64m (mode=buggy)..."
$dumpDir = Join-Path $env:TEMP "inc07-dumps"
New-Item -ItemType Directory -Force -Path $dumpDir | Out-Null
java "-Xmx64m" "-Xlog:gc*:stdout" "-XX:+HeapDumpOnOutOfMemoryError" "-XX:HeapDumpPath=$dumpDir" -cp target\classes lab.incident.heapleak.OrderDispatchServiceApp --mode=buggy --requests=1500 --delayMs=2

