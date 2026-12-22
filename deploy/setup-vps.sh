#!/usr/bin/env bash
# =====================================================================
# Cài VLib lên VPS Ubuntu 22.04 / 24.04 mới, chạy MỘT lần:
#     cd vlib/deploy
#     sudo DOMAIN=thuvien.example.com EMAIL=ban@gmail.com bash setup-vps.sh ../vlib.war
# Không có tên miền: bỏ DOMAIN và EMAIL, web chạy ở http://<IP của VPS>.
# Chạy lại lần nữa vẫn an toàn: không xóa dữ liệu, không đổi mật khẩu đã tạo.
#
# Script làm: múi giờ VN, swap (nếu RAM < 3,5 GB), tường lửa, Java 17, MySQL 8, Tomcat 10.1,
# Nginx, tạo CSDL + user riêng, file cấu hình /etc/vlib/vlib.env, dịch vụ vlib, sao lưu hằng ngày,
# HTTPS miễn phí (Let's Encrypt) nếu có tên miền, và deploy file WAR nếu có.
# =====================================================================
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
SQL="$HERE/../database/vlib.sql"
WAR="${1:-}"
DOMAIN="${DOMAIN:-}"
EMAIL="${EMAIL:-}"

say()  { printf '\n\033[1;34m==> %s\033[0m\n' "$*"; }
warn() { printf '\033[1;33m[!] %s\033[0m\n' "$*"; }
die()  { printf '\033[1;31m[x] %s\033[0m\n' "$*" >&2; exit 1; }

[ "$(id -u)" -eq 0 ] || die "Hãy chạy bằng sudo."
. /etc/os-release
[ "${ID:-}" = "ubuntu" ] || warn "Script được viết cho Ubuntu 22.04/24.04 (máy này: ${PRETTY_NAME:-không rõ})."
[ -f "$SQL" ] || die "Không thấy $SQL. Hãy chạy script từ thư mục vlib/deploy của mã nguồn."
if [ -n "$WAR" ] && [ ! -f "$WAR" ]; then die "Không thấy file WAR: $WAR"; fi
if [ -n "$DOMAIN" ] && [ -z "$EMAIL" ]; then die "Có DOMAIN thì cần EMAIL để đăng ký chứng chỉ HTTPS."; fi

say "1/9 Múi giờ Asia/Ho_Chi_Minh (CSDL dùng CURDATE() nên giờ máy chủ phải đúng)"
timedatectl set-timezone Asia/Ho_Chi_Minh || true

say "2/9 Bộ nhớ swap (VPS 1–2 GB RAM dễ thiếu bộ nhớ khi chạy cả MySQL và Tomcat)"
mem_mb=$(awk '/MemTotal/ {print int($2/1024)}' /proc/meminfo)
if [ "$mem_mb" -lt 3500 ] && ! swapon --show | grep -q .; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile >/dev/null && swapon /swapfile
  grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
  echo "Đã tạo swap 2 GB (RAM: ${mem_mb} MB)."
else
  echo "Bỏ qua (RAM: ${mem_mb} MB hoặc đã có swap)."
fi

say "3/9 Cài Java 17, MySQL, Nginx, Certbot"
export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get install -y -q openjdk-17-jre-headless mysql-server nginx curl unzip ufw certbot python3-certbot-nginx >/dev/null
JAVA_HOME=$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")
echo "Java: $(java -version 2>&1 | head -1) ($JAVA_HOME)"

say "4/9 Tường lửa: chỉ mở SSH, HTTP, HTTPS"
ufw allow OpenSSH >/dev/null
ufw allow 'Nginx Full' >/dev/null
ufw --force enable >/dev/null
ufw status | sed -n '1,8p'

say "5/9 Tomcat 10.1 tại /opt/tomcat"
id tomcat >/dev/null 2>&1 || useradd -r -m -d /opt/tomcat -s /usr/sbin/nologin tomcat
if [ ! -x /opt/tomcat/bin/catalina.sh ]; then
  V=$(curl -fsSL https://dlcdn.apache.org/tomcat/tomcat-10/ | grep -oE 'v10\.1\.[0-9]+' | sort -V | tail -1 | tr -d v)
  [ -n "$V" ] || die "Không lấy được phiên bản Tomcat 10.1 mới nhất từ dlcdn.apache.org."
  URL="https://dlcdn.apache.org/tomcat/tomcat-10/v$V/bin/apache-tomcat-$V.tar.gz"
  TMP=$(mktemp -d)
  curl -fsSL "$URL" -o "$TMP/tomcat.tar.gz"
  curl -fsSL "$URL.sha512" -o "$TMP/tomcat.sha512"
  (cd "$TMP" && [ "$(sha512sum tomcat.tar.gz | cut -d' ' -f1)" = "$(cut -d' ' -f1 tomcat.sha512)" ]) || die "Sai mã kiểm tra SHA-512 của Tomcat, dừng lại."
  tar -xzf "$TMP/tomcat.tar.gz" -C /opt/tomcat --strip-components=1
  rm -rf "$TMP" /opt/tomcat/webapps/*      # bỏ ROOT, docs, examples, manager mặc định
  echo "Đã cài Tomcat $V."
else
  echo "Đã có Tomcat: $(/opt/tomcat/bin/version.sh 2>/dev/null | grep 'Server version' || echo /opt/tomcat)."
fi
install -m 640 "$HERE/tomcat-server.xml" /opt/tomcat/conf/server.xml
chown -R tomcat:tomcat /opt/tomcat
chmod -R g+r /opt/tomcat/conf

say "6/9 CSDL vlib và tài khoản MySQL riêng cho ứng dụng"
systemctl enable --now mysql >/dev/null
mkdir -p /etc/vlib
if [ -f /etc/vlib/vlib.env ]; then
  DB_PASS=$(grep '^VLIB_DB_PASSWORD=' /etc/vlib/vlib.env | cut -d= -f2-)
  echo "Giữ nguyên /etc/vlib/vlib.env và mật khẩu CSDL đã có."
else
  DB_PASS=$(openssl rand -base64 24 | tr -dc 'A-Za-z0-9' | head -c 24)
fi
if mysql -N -e "SHOW DATABASES LIKE 'vlib'" | grep -q vlib; then
  echo "CSDL vlib đã có, KHÔNG nạp lại dữ liệu mẫu (muốn làm lại: sudo mysql < $SQL)."
else
  mysql < "$SQL"
  echo "Đã tạo CSDL vlib và nạp dữ liệu mẫu (100 sách, 30 độc giả)."
fi
mysql -e "CREATE USER IF NOT EXISTS 'vlib'@'localhost' IDENTIFIED BY '$DB_PASS';
          ALTER USER 'vlib'@'localhost' IDENTIFIED BY '$DB_PASS';
          GRANT ALL PRIVILEGES ON vlib.* TO 'vlib'@'localhost';
          FLUSH PRIVILEGES;"

say "7/9 File cấu hình /etc/vlib/vlib.env"
if [ -n "$DOMAIN" ]; then BASE="https://$DOMAIN"; else BASE="http://$(curl -fsS -4 https://ifconfig.me 2>/dev/null || hostname -I | awk '{print $1}')"; fi
if [ ! -f /etc/vlib/vlib.env ]; then
  sed -e "s|^VLIB_DB_PASSWORD=.*|VLIB_DB_PASSWORD=$DB_PASS|" \
      -e "s|^VLIB_BASE_URL=.*|VLIB_BASE_URL=$BASE|" \
      "$HERE/vlib.env.example" > /etc/vlib/vlib.env
elif [ -n "$DOMAIN" ]; then
  # Chạy lại sau khi có tên miền: đổi địa chỉ website (link trong email) sang https://tên-miền
  sed -i "s|^VLIB_BASE_URL=.*|VLIB_BASE_URL=$BASE|" /etc/vlib/vlib.env
  echo "Đã đổi VLIB_BASE_URL thành $BASE."
fi
chown root:tomcat /etc/vlib/vlib.env
chmod 640 /etc/vlib/vlib.env
mkdir -p /var/lib/vlib/uploads
chown -R tomcat:tomcat /var/lib/vlib
echo "Sửa email / khóa Gemini sau: sudo nano /etc/vlib/vlib.env ; sudo systemctl restart vlib"

say "8/9 Dịch vụ vlib, Nginx, sao lưu hằng ngày"
sed "s|^Environment=JAVA_HOME=.*|Environment=JAVA_HOME=$JAVA_HOME|" "$HERE/vlib.service" > /etc/systemd/system/vlib.service
mkdir -p /opt/vlib
install -m 750 "$HERE/backup.sh" /opt/vlib/backup.sh
install -m 750 "$HERE/update.sh" /opt/vlib/update.sh
echo '30 2 * * * root /opt/vlib/backup.sh >> /var/log/vlib-backup.log 2>&1' > /etc/cron.d/vlib-backup
sed "s|__SERVER_NAME__|${DOMAIN:-_}|" "$HERE/nginx-vlib.conf" > /etc/nginx/sites-available/vlib
ln -sf /etc/nginx/sites-available/vlib /etc/nginx/sites-enabled/vlib
rm -f /etc/nginx/sites-enabled/default
nginx -t
systemctl reload nginx
systemctl daemon-reload
systemctl enable vlib >/dev/null
if [ -n "$WAR" ]; then
  rm -rf /opt/tomcat/webapps/ROOT /opt/tomcat/webapps/ROOT.war
  install -o tomcat -g tomcat -m 640 "$WAR" /opt/tomcat/webapps/ROOT.war
fi
systemctl restart vlib
if [ -f /opt/tomcat/webapps/ROOT.war ]; then
  echo -n "Chờ VLib khởi động"
  for _ in $(seq 1 60); do
    [ "$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/ || true)" = "200" ] && break
    echo -n "."; sleep 2
  done
  echo
else
  warn "Chưa có file WAR. Đưa lên rồi chạy: sudo /opt/vlib/update.sh ~/vlib.war"
fi

say "9/9 HTTPS"
if [ -n "$DOMAIN" ]; then
  if certbot --nginx -d "$DOMAIN" --non-interactive --agree-tos -m "$EMAIL" --redirect; then
    echo "Đã bật HTTPS cho https://$DOMAIN (tự gia hạn)."
    # Ai mở bằng IP (hoặc link cũ trỏ về IP) thì chuyển sang tên miền thay vì Nginx báo 404
    printf 'server {\n    listen 80 default_server;\n    listen [::]:80 default_server;\n    server_name _;\n    return 301 https://%s$request_uri;\n}\n' "$DOMAIN" > /etc/nginx/sites-available/vlib-ip
    ln -sf /etc/nginx/sites-available/vlib-ip /etc/nginx/sites-enabled/vlib-ip
    nginx -t && systemctl reload nginx
    echo "Truy cập bằng IP sẽ tự chuyển sang https://$DOMAIN."
  else
    warn "Chưa cấp được chứng chỉ. Kiểm tra bản ghi DNS A của $DOMAIN đã trỏ về IP VPS, rồi chạy lại:"
    warn "  sudo certbot --nginx -d $DOMAIN -m $EMAIL --agree-tos --redirect"
  fi
else
  echo "Bỏ qua (không có DOMAIN). Camera quét QR trên điện thoại cần HTTPS: xem mục tên miền trong hướng dẫn."
fi

say "XONG"
echo "Website:   $BASE"
echo "Đăng nhập: admin / admin123  (ĐỔI MẬT KHẨU NGAY sau lần đăng nhập đầu)"
echo "Trạng thái: sudo systemctl status vlib   |   Log: sudo journalctl -u vlib -f"
echo "Cập nhật:  sudo /opt/vlib/update.sh ~/vlib.war   |   Sao lưu: /var/backups/vlib"
