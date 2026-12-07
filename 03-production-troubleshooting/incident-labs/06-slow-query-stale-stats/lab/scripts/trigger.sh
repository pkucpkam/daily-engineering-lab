#!/usr/bin/env bash
# INC-06 · Tái hiện: thống kê cũ (40% PENDING) vs thực tế (500 dòng PENDING)
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -o -B -q compile
mvn -o -B -q exec:java -Dexec.args="--mode=stale --evidence=target/pg-diagnostics.txt" | grep -v "^\["
echo "chẩn đoán DB -> lab/target/pg-diagnostics.txt"
