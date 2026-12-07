#!/usr/bin/env bash
# INC-05 · Tái hiện: tăng dần số request đồng thời; chụp thread dump ở mức 8
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -o -B -q compile
mvn -o -B -q exec:java -Dexec.args="--mode=buggy --threadDump=target/thread-dump.txt"
echo "thread dump -> lab/target/thread-dump.txt"
