$ErrorActionPreference = "Stop"
mvn -o -q compile
Write-Host "Reproducing INC-08 with -XX:MaxMetaspaceSize=20m (mode=buggy)..."
java "-XX:MaxMetaspaceSize=20m" "-Xlog:gc+metaspace*,class+unload=info:stdout" -cp target\classes lab.incident.metaspace.AppServerSimulatorApp --mode=buggy --redeploys=1500 --delayMs=0
