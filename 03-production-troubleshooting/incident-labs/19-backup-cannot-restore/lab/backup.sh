#!/usr/bin/env bash
# Chạy bởi cron lúc 01:00. $1 = ngày, ví dụ 2026-12-01
BACKUP_DIR="${BACKUP_DIR:-./backups}"
KEEP=7
mkdir -p "$BACKUP_DIR"

pg_dump shop 2>>"$BACKUP_DIR/backup.err" | gzip > "$BACKUP_DIR/shop-$1.sql.gz"

if [ $? -eq 0 ]; then
  echo "$1 01:00 backup OK shop-$1.sql.gz" | tee -a "$BACKUP_DIR/backup.log"
else
  echo "$1 01:00 backup FAILED" | tee -a "$BACKUP_DIR/backup.log"
  exit 1
fi

# Chỉ giữ KEEP bản mới nhất
ls -1 "$BACKUP_DIR"/shop-*.sql.gz | sort -r | tail -n +$((KEEP + 1)) | xargs -r rm --
