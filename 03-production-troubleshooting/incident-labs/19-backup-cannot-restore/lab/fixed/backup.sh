#!/usr/bin/env bash
# Khác bản gốc ở bốn chỗ: pipefail, ghi tên tạm, kiểm tra nội dung, chỉ dọn sau khi bản mới đã đạt.
set -euo pipefail
BACKUP_DIR="${BACKUP_DIR:-./backups}"
KEEP=7
mkdir -p "$BACKUP_DIR"
final="$BACKUP_DIR/shop-$1.sql.gz"
partial="$final.partial"

fail() {
  echo "$1 01:00 backup FAILED: $2" | tee -a "$BACKUP_DIR/backup.log"
  rm -f -- "$partial"
  exit 1
}

# pipefail: mã lỗi của pg_dump không còn bị gzip che mất
pg_dump shop 2>>"$BACKUP_DIR/backup.err" | gzip > "$partial" || fail "$1" "pg_dump lỗi"

# pg_dump chỉ in dòng này khi đã xong thật
[[ "$(gzip -dc "$partial" | tail -n 10)" == *"PostgreSQL database dump complete"* ]] || fail "$1" "bản dump không trọn vẹn"

# Nhỏ hơn một nửa bản liền trước là đáng ngờ, kể cả khi mọi lệnh đều thành công
previous=$(find "$BACKUP_DIR" -name 'shop-*.sql.gz' | sort | tail -n 1)
if [[ -n "$previous" ]] && (( $(wc -c < "$partial") * 2 < $(wc -c < "$previous") )); then
  fail "$1" "nhỏ bất thường so với $previous"
fi

# Đổi tên là bước cuối: file mang tên chính thức nghĩa là đã qua kiểm tra
mv -- "$partial" "$final"
echo "$1 01:00 backup OK shop-$1.sql.gz $(wc -c < "$final") bytes" | tee -a "$BACKUP_DIR/backup.log"

find "$BACKUP_DIR" -name 'shop-*.sql.gz' | sort -r | tail -n +$((KEEP + 1)) | xargs -r rm --
