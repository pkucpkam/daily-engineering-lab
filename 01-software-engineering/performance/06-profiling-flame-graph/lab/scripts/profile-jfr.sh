#!/usr/bin/env bash
# Ghi JFR cho cấu hình SLOW rồi in 3 góc nhìn: CPU (hot-methods), allocation, lock contention.
# JFR có sẵn trong JDK 11+, an toàn cho production (overhead ~1–2% với settings=profile), chạy được trên Windows.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p target
# Hạ ngưỡng ghi sự kiện chờ monitor từ 10–20ms xuống 1ms để thấy lock audit (mỗi lần chờ chỉ vài ms)
jfr configure --input profile "jdk.JavaMonitorEnter#threshold=1 ms" --output target/lab.jfc
MAVEN_OPTS="-XX:StartFlightRecording=settings=target/lab.jfc,filename=target/slow.jfr,dumponexit=true" \
  mvn -q compile exec:java -Dexec.args=slow
echo; echo "===== CPU: jfr view hot-methods ====="
jfr view --width 160 hot-methods target/slow.jfr
echo; echo "===== Allocation: jfr view allocation-by-site ====="
jfr view --width 160 allocation-by-site target/slow.jfr
echo; echo "===== Lock: jfr view contention-by-site ====="
jfr view --width 160 contention-by-site target/slow.jfr
echo; echo "Mở target/slow.jfr bằng JDK Mission Control (jmc) để xem flame graph / stack trace đầy đủ."
