#!/usr/bin/env bash
# INC-02 · Tái hiện: cổng thanh toán bình thường (40ms) rồi chậm (600ms)
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -o -B -q compile
echo "== 19:30 — gateway 40ms =="
mvn -o -B -q exec:java -Dexec.args="--mode=buggy --gatewayMs=40" | grep "^mode"
echo "== 20:45 — gateway 600ms (+ thread dump) =="
mvn -o -B -q exec:java -Dexec.args="--mode=buggy --gatewayMs=600 --threadDump=target/thread-dump.txt" | grep -E "^mode|first pool|thread dump"
