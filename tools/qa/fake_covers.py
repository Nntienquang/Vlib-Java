"""Máy chủ giả cho Open Library + Google Books (chỉ dùng khi kiểm thử, máy kiểm thử không ra được Internet).

Chạy: python fake_covers.py  (cổng 2527), rồi khởi động Tomcat với
  VLIB_COVER_OL_BASE=http://127.0.0.1:2527/ol  VLIB_COVER_OL_COVERS=http://127.0.0.1:2527/olc
  VLIB_COVER_GB_BASE=http://127.0.0.1:2527
Quy tắc giả: tên sách có chữ "QA Không Bìa" -> không có ảnh ở đâu; tên toàn chữ không dấu -> Open Library có ảnh;
tên có dấu tiếng Việt -> chỉ Google Books có ảnh. Ghi mọi request vào cover_requests.log.
"""
import io, json, re, unicodedata
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs
from PIL import Image, ImageDraw

PORT = 2527

def jpeg(seed):
    img = Image.new("RGB", (300, 450), ((seed * 53) % 256, (seed * 97) % 256, (seed * 31) % 256))
    d = ImageDraw.Draw(img)
    for i in range(0, 450, 15):
        d.line([(0, i), (300, (i * 7) % 450)], fill=((seed * 7 + i) % 256, 80, 160), width=3)
    b = io.BytesIO(); img.save(b, "JPEG", quality=85); return b.getvalue()

def has_accent(s):
    return any(unicodedata.combining(c) for c in unicodedata.normalize("NFD", s)) or "đ" in s.lower()

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def send(self, code, body, ctype):
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(body)))
        self.end_headers(); self.wfile.write(body)
    def do_GET(self):
        u = urlparse(self.path); q = parse_qs(u.query)
        with open("cover_requests.log", "a", encoding="utf-8") as f:
            f.write(json.dumps({"path": u.path, "q": q, "ua": self.headers.get("User-Agent")}, ensure_ascii=False) + "\n")
        title = (q.get("title") or q.get("q") or [""])[0]
        if u.path == "/ol/search.json":
            docs = [] if "QA Không Bìa" in title or has_accent(title) else [{"title": title, "cover_i": 1000 + len(title)}]
            return self.send(200, json.dumps({"numFound": len(docs), "docs": docs}).encode(), "application/json")
        m = re.match(r"/olc/b/id/(\d+)-L\.jpg", u.path)
        if m: return self.send(200, jpeg(int(m.group(1))), "image/jpeg")
        if u.path == "/books/v1/volumes":
            if "QA Không Bìa" in title or not has_accent(title):
                return self.send(200, b'{"totalItems":0}', "application/json")
            link = f"http://127.0.0.1:{PORT}/thumb/{len(title)}?id=x&zoom=1&edge=curl"
            return self.send(200, json.dumps({"items": [{"volumeInfo": {"title": title, "imageLinks": {"thumbnail": link}}}]}).encode(), "application/json")
        m = re.match(r"/thumb/(\d+)", u.path)
        if m: return self.send(200, jpeg(int(m.group(1)) + 7), "image/jpeg")
        self.send(404, b"not found", "text/plain")

if __name__ == "__main__":
    print(f"Fake covers on :{PORT}")
    ThreadingHTTPServer(("127.0.0.1", PORT), H).serve_forever()
