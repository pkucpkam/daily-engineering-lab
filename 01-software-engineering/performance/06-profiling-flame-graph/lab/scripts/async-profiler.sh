#!/usr/bin/env bash
# async-profiler (Linux/macOS — KHÔNG hỗ trợ Windows). Trên Windows: chạy trong WSL2 hoặc container Linux.
# Cài: tải bản phát hành từ https://github.com/async-profiler/async-profiler/releases, giải nén, đặt ASPROF=<thư mục>/bin/asprof
# Trên Linux cần cho phép perf events:  sudo sysctl kernel.perf_event_paranoid=1 ; sudo sysctl kernel.kptr_restrict=0
set -euo pipefail
cd "$(dirname "$0")/.."
ASPROF="${ASPROF:-asprof}"
mvn -q compile
CP="target/classes:$(mvn -q dependency:build-classpath -Dmdep.outputFile=/dev/stdout)"
java -cp "$CP" lab.performance.profiling.ProfilingLabRunner slow &
PID=$!
sleep 6                                     # chờ warmup xong
"$ASPROF" -d 10 -e cpu   -f target/flame-cpu.html   "$PID"    # CPU: chỉ thời gian trên CPU, không safepoint bias
"$ASPROF" -d 10 -e wall  -t -f target/flame-wall.html "$PID"   # wall-clock: mọi thread, mọi trạng thái; -t tách theo thread
"$ASPROF" -d 10 -e alloc -f target/flame-alloc.html "$PID"     # allocation: ai cấp phát nhiều nhất
wait "$PID"
echo "Mở target/flame-*.html trong trình duyệt."
