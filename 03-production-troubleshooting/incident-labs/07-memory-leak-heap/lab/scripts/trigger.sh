#!/usr/bin/env bash
set -euo pipefail
mvn -o -q compile
DUMP_DIR="${TMPDIR:-/tmp}/inc07-dumps"
mkdir -p "$DUMP_DIR"
echo "Reproducing INC-07 with -Xmx64m (mode=buggy)..."
java -Xmx64m -Xlog:gc*:stdout -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath="$DUMP_DIR" \
  -cp target/classes lab.incident.heapleak.OrderDispatchServiceApp --mode=buggy --requests=1500 --delayMs=2

