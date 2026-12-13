# PowerShell: .\scripts\profile-jfr.ps1   (chạy từ thư mục lab/)
$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force target | Out-Null
jfr configure --input profile "jdk.JavaMonitorEnter#threshold=1 ms" --output target/lab.jfc
$env:MAVEN_OPTS = "-XX:StartFlightRecording=settings=target/lab.jfc,filename=target/slow.jfr,dumponexit=true"
mvn -q compile exec:java "-Dexec.args=slow"
Remove-Item Env:\MAVEN_OPTS
Write-Output "===== CPU: jfr view hot-methods ====="
jfr view --width 160 hot-methods target/slow.jfr
Write-Output "===== Allocation: jfr view allocation-by-site ====="
jfr view --width 160 allocation-by-site target/slow.jfr
Write-Output "===== Lock: jfr view contention-by-site ====="
jfr view --width 160 contention-by-site target/slow.jfr
