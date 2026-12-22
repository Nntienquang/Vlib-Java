#!/usr/bin/env bash
# Cập nhật phiên bản mới: sudo /opt/vlib/update.sh ~/vlib.war
# Sao lưu CSDL trước, thay file WAR, khởi động lại và chờ trang chủ trả về 200.
set -euo pipefail
WAR="${1:-}"
if [ -z "$WAR" ] || [ ! -f "$WAR" ]; then
  echo "Cách dùng: sudo $0 /đường/dẫn/vlib.war" >&2
  exit 1
fi
if [ "$(id -u)" -ne 0 ]; then echo "Hãy chạy bằng sudo." >&2; exit 1; fi
if ! unzip -l "$WAR" WEB-INF/web.xml >/dev/null 2>&1; then
  echo "$WAR không phải file WAR của VLib (thiếu WEB-INF/web.xml)." >&2
  exit 1
fi

/opt/vlib/backup.sh
systemctl stop vlib
rm -rf /opt/tomcat/webapps/ROOT /opt/tomcat/webapps/ROOT.war /opt/tomcat/work/Catalina/localhost/ROOT
install -o tomcat -g tomcat -m 640 "$WAR" /opt/tomcat/webapps/ROOT.war
systemctl start vlib

echo -n "Đang khởi động"
for _ in $(seq 1 60); do
  code=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/ || true)
  if [ "$code" = "200" ]; then echo; echo "Xong: VLib đã chạy phiên bản mới."; exit 0; fi
  echo -n "."; sleep 2
done
echo
echo "VLib chưa lên sau 2 phút. Xem log: sudo journalctl -u vlib -n 100" >&2
exit 1
