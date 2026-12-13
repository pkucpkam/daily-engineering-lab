#!/usr/bin/env bash
# In metric phía server mỗi giây trong lúc k6 chạy — ghép với số phía client để tìm điểm gãy.
# Dùng: bash scripts/watch-metrics.sh [http://127.0.0.1:8080]
URL="${1:-http://127.0.0.1:8080}/metrics"
while true; do
  printf '%s  %s\n' "$(date +%H:%M:%S)" "$(curl -s "$URL" | tr '\n' ' ')"
  sleep 1
done
