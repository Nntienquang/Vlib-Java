"""Máy chủ SMTP giả để kiểm thử SmtpClient: nhận AUTH LOGIN, lưu thư vào inbox/."""
import socketserver, base64, os, sys, time
os.makedirs("inbox", exist_ok=True)
class H(socketserver.StreamRequestHandler):
    def w(self, s): self.wfile.write((s + "\r\n").encode()); self.wfile.flush()
    def handle(self):
        self.w("220 fake.smtp ESMTP")
        auth = []; data = None
        while True:
            line = self.rfile.readline()
            if not line: return
            cmd = line.decode().rstrip("\r\n")
            u = cmd.upper()
            if u.startswith("EHLO"): self.wfile.write(b"250-fake.smtp\r\n250-AUTH LOGIN\r\n250 OK\r\n"); self.wfile.flush()
            elif u == "AUTH LOGIN":
                self.w("334 VXNlcm5hbWU6"); auth.append(base64.b64decode(self.rfile.readline().strip()).decode())
                self.w("334 UGFzc3dvcmQ6"); auth.append(base64.b64decode(self.rfile.readline().strip()).decode())
                self.w("235 OK" if auth == ["qa@vlib.test", "matkhau-ung-dung"] else "535 Bad credentials")
            elif u.startswith("MAIL FROM") or u.startswith("RCPT TO"): self.w("250 OK")
            elif u == "DATA":
                self.w("354 End with .")
                buf = []
                while True:
                    l = self.rfile.readline()
                    if l in (b".\r\n", b".\n"): break
                    buf.append(l)
                open(f"inbox/{time.time():.6f}.eml", "wb").write(b"".join(buf)); self.w("250 Queued")
            elif u == "QUIT": self.w("221 Bye"); return
            else: self.w("250 OK")
class S(socketserver.ThreadingTCPServer): allow_reuse_address = True
S(("127.0.0.1", 2525), H).serve_forever()
