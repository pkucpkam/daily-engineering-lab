#!/usr/bin/env bash
# INC-04 · Tái hiện: 100 người mua cùng lúc, tồn kho 50
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -o -B -q compile
mvn -o -B -q exec:java -Dexec.args="--mode=buggy" | grep -v "^\["
