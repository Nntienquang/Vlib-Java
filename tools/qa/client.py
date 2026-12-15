"""HTTP test client for VLib: keeps cookies, extracts CSRF token, follows redirects, captures toast."""
import re, html, requests
import os
BASE = os.environ.get("VLIB_BASE", "http://localhost:8080/vlib")

class Client:
    def __init__(self):
        self.s = requests.Session()
        self.token = None
        self.last = None
    def _grab(self, r):
        m = re.search(r"csrf: '([0-9a-f]+)'", r.text)
        if m: self.token = m.group(1)
        self.last = r
        return r
    def get(self, path, **kw):
        return self._grab(self.s.get(BASE + path, **kw))
    def post(self, path, data=None, files=None, token=True, **kw):
        data = dict(data or {})
        if token:
            if not self.token: self.get("/login")
            data["_csrf"] = self.token
        return self._grab(self.s.post(BASE + path, data=data, files=files, **kw))
    def api(self, path, payload, token=True):
        h = {"X-CSRF-Token": self.token} if token else {}
        r = self.s.post(BASE + path, json=payload, headers=h)
        self.last = r
        return r
    def login(self, u, p):
        self.get("/login")
        return self.post("/login", {"username": u, "password": p})
    @staticmethod
    def toast(r):
        m = re.search(r"VLib\.toast\('(.*?)', '(\w+)'\)", r.text)
        return (html.unescape(m.group(1)), m.group(2)) if m else (None, None)
    @staticmethod
    def text(r):
        t = re.sub(r"<script.*?</script>|<style.*?</style>", " ", r.text, flags=re.S)
        return html.unescape(re.sub(r"\s+", " ", re.sub(r"<[^>]+>", " ", t)))
