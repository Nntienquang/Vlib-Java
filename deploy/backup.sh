#!/usr/bin/env bash
# Sao lưu CSDL vlib và ảnh bìa mỗi ngày (cron 2:30 sáng, cài bởi setup-vps.sh). Giữ 14 bản gần nhất.
# Chạy tay: sudo /opt/vlib/backup.sh
set -euo pipefail
DIR=/var/backups/vlib
STAMP=$(date +%Y%m%d-%H%M)
mkdir -p "$DIR"
mysqldump --single-transaction --routines --default-character-set=utf8mb4 vlib | gzip > "$DIR/vlib-$STAMP.sql.gz"
if [ -d /var/lib/vlib/uploads ]; then
  tar -czf "$DIR/uploads-$STAMP.tar.gz" -C /var/lib/vlib uploads
fi
find "$DIR" -name 'vlib-*.sql.gz' -mtime +14 -delete
find "$DIR" -name 'uploads-*.tar.gz' -mtime +14 -delete
echo "Đã sao lưu vào $DIR/vlib-$STAMP.sql.gz"
