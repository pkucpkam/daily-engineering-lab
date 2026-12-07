#!/usr/bin/env bash
# INC-03 · Tái hiện: API hủy đơn + job nhập kho chạy đồng thời
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -o -B -q compile
echo "== v4.1, không retry =="
mvn -o -B -q exec:java -Dexec.args="--mode=buggy" | grep -v "^\["
echo "== v4.1 + retry 3 lần (thử nghiệm của đội dev) =="
mvn -o -B -q exec:java -Dexec.args="--mode=buggy --retries=3" | grep "^mode"
