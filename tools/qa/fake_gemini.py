"""Máy chủ Gemini giả để kiểm thử trợ lý AI mà không cần khóa thật / Internet.

Chạy:  python fake_gemini.py          (cổng 2526)
Rồi chạy Tomcat với biến môi trường:
  VLIB_GEMINI_API_KEY=test-key
  VLIB_GEMINI_BASE=http://127.0.0.1:2526/v1beta
Mỗi yêu cầu nhận được ghi vào gemini_requests.jsonl để kiểm tra.
Trả lời theo đúng định dạng generateContent: lượt đầu yêu cầu gọi hàm (functionCall),
sau khi nhận functionResponse thì trả lời bằng chữ dựa trên kết quả hàm.
"""
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

KEY = "test-key"

def text_reply(t):
    return {"candidates": [{"content": {"role": "model", "parts": [{"text": t}]}, "finishReason": "STOP"}]}

def call(name, args=None):
    return {"candidates": [{"content": {"role": "model", "parts": [{"functionCall": {"name": name, "args": args or {}}}]}, "finishReason": "STOP"}]}

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass

    def send(self, code, obj):
        b = json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(code); self.send_header("Content-Type", "application/json"); self.send_header("Content-Length", str(len(b)))
        self.end_headers(); self.wfile.write(b)

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))) or b"{}")
        with open("gemini_requests.jsonl", "a", encoding="utf-8") as f:
            f.write(json.dumps({"path": self.path, "key": self.headers.get("x-goog-api-key"), "body": body}, ensure_ascii=False) + "\n")
        if self.headers.get("x-goog-api-key") != KEY:
            return self.send(400, {"error": {"code": 400, "message": "API key not valid. Please pass a valid API key."}})
        if ":generateContent" not in self.path:
            return self.send(404, {"error": {"message": "not found"}})
        if body.get("generationConfig", {}).get("responseMimeType") == "application/json":
            prompt = body["contents"][-1]["parts"][0]["text"]
            title = prompt.split('"')[1]
            if "Không có sách này" in title:
                return self.send(200, text_reply(json.dumps({"description": "", "category": ""})))
            return self.send(200, text_reply(json.dumps({"description": f"Tóm tắt do AI giả viết cho {title}.", "category": "cntt"}, ensure_ascii=False)))
        last = body["contents"][-1]["parts"][0]
        if "functionResponse" in last:
            fr = last["functionResponse"]; res = fr["response"]["result"]
            if isinstance(res, dict) and "error" in res:
                return self.send(200, text_reply(res["error"]))
            if fr["name"] in ("search_books", "recommend_books"):
                if not res: return self.send(200, text_reply("Thư viện chưa có sách phù hợp."))
                return self.send(200, text_reply(f"Mình tìm được {len(res)} cuốn, ví dụ {res[0]['title']} (kệ {res[0]['shelf']})."))
            if fr["name"] == "my_loans":
                return self.send(200, text_reply(f"Bạn đang mượn {len(res)} cuốn."))
            if fr["name"] == "library_rules":
                return self.send(200, text_reply(f"Mỗi lần mượn tối đa {res['maxBooks']} cuốn trong {res['loanDays']} ngày, phí trễ {res['finePerDay']} mỗi ngày."))
        q = last.get("text", "").lower()
        if "thời tiết" in q:
            return self.send(200, text_reply("Mình chỉ hỗ trợ các câu hỏi về thư viện thôi nhé."))
        if "đang mượn" in q: return self.send(200, call("my_loans"))
        if "quy định" in q or "phí" in q: return self.send(200, call("library_rules"))
        if "gợi ý" in q: return self.send(200, call("recommend_books"))
        stop = {"còn", "sách", "không", "có", "nào", "về", "tôi", "cho", "mình", "cuốn", "quyển", "tìm", "thư", "viện"}
        words = [w for w in q.replace("?", " ").split() if w not in stop]
        return self.send(200, call("search_books", {"query": words[-1] if words else ""}))

if __name__ == "__main__":
    print("Gemini giả chạy ở http://127.0.0.1:2526/v1beta")
    ThreadingHTTPServer(("127.0.0.1", 2526), H).serve_forever()
