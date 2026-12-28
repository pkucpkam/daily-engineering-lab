#!/usr/bin/env bash
# Chạy 14 đêm liên tiếp. Từ đêm thứ 5, kết nối DB bị cắt giữa chừng.
# Dùng: bash simulate.sh [đường dẫn script backup]
cd "$(dirname "$0")"
script="${1:-./backup.sh}"
export PATH="$PWD/bin:$PATH" BACKUP_DIR="./backups"
chmod +x bin/pg_dump
rm -rf ./backups
for day in $(seq -w 1 14); do
  fail=0; [[ $((10#$day)) -ge 5 ]] && fail=1
  DUMP_FAIL=$fail bash "$script" "2026-12-$day" || true
done
echo "--- còn lại trong kho:"
for file in backups/shop-*.sql.gz; do
  rows=$(gzip -dc "$file" | grep -c '^INSERT' || true)
  echo "$(basename "$file") $(wc -c < "$file") bytes, $rows dòng dữ liệu"
done
