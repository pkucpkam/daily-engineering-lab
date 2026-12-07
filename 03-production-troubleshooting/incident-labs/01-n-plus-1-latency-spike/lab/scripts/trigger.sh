#!/usr/bin/env bash
# INC-01 · Tái hiện: so sánh staging (RTT 0) với prod (RTT 1ms)
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -o -B -q compile
echo "== staging (app & DB cùng máy, RTT ~0) =="
mvn -o -B -q exec:java -Dexec.args="--mode=buggy --rttMs=0" | grep GET
echo "== prod (app & DB khác AZ, RTT ~1ms) =="
mvn -o -B -q exec:java -Dexec.args="--mode=buggy --rttMs=1" | grep GET
echo "== log SQL của 1 request (prod) =="
mvn -o -B -q exec:java -Dexec.args="--mode=buggy --rttMs=1" -Dlab.showSql=true | grep "SQL> select" | tail -51
