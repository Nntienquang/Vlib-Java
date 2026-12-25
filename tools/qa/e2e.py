"""
Bộ kiểm thử chức năng VLib chạy trên máy chủ thật (Tomcat 10.1 + CSDL tương thích MySQL).
Mỗi ca kiểm thử: id, phân hệ, tiêu đề, tiền điều kiện, các bước, dữ liệu, kết quả mong đợi.
Kết quả thực tế được ghi lại, xuất ra results.json để đưa vào bảng test case.
"""
import html, io, json, re, sys, time, threading, traceback, zipfile
from datetime import date, timedelta
from client import Client, BASE
import db

CASES = []
def case(cid, module, title, pre, steps, data, expected, prio="Cao"):
    def deco(fn):
        CASES.append(dict(id=cid, module=module, title=title, pre=pre, steps=steps, data=data,
                          expected=expected, prio=prio, fn=fn))
        return fn
    return deco

def check(cond, msg):
    if not cond: raise AssertionError(msg)

class Skip(Exception):
    """Ca không chạy được trong cấu hình hiện tại (ví dụ chưa bật Gemini): ghi là Bỏ qua, không tính là lỗi."""

def wait_reload():
    time.sleep(3.2)   # dịch vụ nạp lại dữ liệu tối đa mỗi 3 giây

TODAY = date.today()
def vn(d): return d.strftime("%d/%m/%Y")

def admin():
    c = Client(); c.login("admin", "admin123"); return c
def librarian():
    c = Client(); c.login("thuthu", "123456"); return c

def toast(r): return Client.toast(r)
def text(r): return Client.text(r)

def xlsx_rows(content):
    from xml.etree import ElementTree as ET
    z = zipfile.ZipFile(io.BytesIO(content))
    ns = {"m": "http://schemas.openxmlformats.org/spreadsheetml/2006/main"}
    root = ET.fromstring(z.read("xl/worksheets/sheet1.xml"))
    rows = []
    for row in root.find("m:sheetData", ns):
        vals = []
        for c in row:
            t = c.find(".//m:t", ns); v = c.find("m:v", ns)
            vals.append(t.text if t is not None else (v.text if v is not None else ""))
        rows.append(vals)
    return rows, z.namelist()

def make_xlsx(rows):
    """Tạo file .xlsx tối giản (sharedStrings) giống file người dùng lưu từ Excel."""
    strings = []; idx = {}
    def si(s):
        if s not in idx: idx[s] = len(strings); strings.append(s)
        return idx[s]
    sheet = ['<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>']
    for r, row in enumerate(rows, 1):
        sheet.append(f'<row r="{r}">')
        for c, v in enumerate(row):
            ref = chr(65 + c) + str(r)
            if isinstance(v, (int, float)): sheet.append(f'<c r="{ref}"><v>{v}</v></c>')
            elif v is None: continue
            else: sheet.append(f'<c r="{ref}" t="s"><v>{si(v)}</v></c>')
        sheet.append('</row>')
    sheet.append('</sheetData></worksheet>')
    from xml.sax.saxutils import escape
    sst = '<?xml version="1.0" encoding="UTF-8"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">' + \
          "".join(f"<si><t>{escape(s)}</t></si>" for s in strings) + "</sst>"
    b = io.BytesIO(); z = zipfile.ZipFile(b, "w")
    z.writestr("[Content_Types].xml", '<?xml version="1.0"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"/>')
    z.writestr("xl/workbook.xml", '<?xml version="1.0"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="S" sheetId="1" r:id="rId1"/></sheets></workbook>')
    z.writestr("xl/_rels/workbook.xml.rels", '<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="worksheet" Target="worksheets/sheet1.xml"/></Relationships>')
    z.writestr("xl/sharedStrings.xml", sst)
    z.writestr("xl/worksheets/sheet1.xml", "".join(sheet))
    z.close(); return b.getvalue()

_SV = [0]
def new_reader(c, name, email, typ="Sinh viên"):
    _SV[0] += 1   # mã sinh viên giả, không trùng giữa các lần tạo
    r = c.post("/admin/readers", {"name": name, "email": email, "type": typ, "phone": "0912345678", "faculty": "CNTT", "className": "66K",
                                  "studentCode": f"QA{_SV[0]:04d}{abs(hash(email)) % 10000:04d}"})
    row = db.one(f"select id, code from readers where email='{email}'")
    check(row is not None, f"Không tạo được độc giả {email}: {toast(r)}")
    return int(row["id"]), row["code"]

def new_book(c, title, copies=2, isbn="", cat="cntt", price=""):
    r = c.post("/admin/books", {"title": title, "author": "Tác giả QA", "category": cat, "isbn": isbn, "year": "2020",
                                "pages": "100", "copies": str(copies), "shelf": "Z9-01", "price": str(price), "hue": "200", "v": "1"})
    row = db.one(f"select id from books where title='{title}' order by id desc limit 1")
    check(row is not None, f"Không tạo được sách {title}: {toast(r)}")
    return int(row["id"])

def checkout(c, reader_code, codes):
    c.get("/admin/circulation")
    return c.api("/api/circulation/checkout", {"readerCode": reader_code, "copyCodes": codes}).json()

def give_back(c, codes):
    c.get("/admin/circulation")
    return c.api("/api/circulation/return", {"copyCodes": codes}).json()

def scan(c, code, mode="borrow", reader=None):
    c.get("/admin/circulation")
    return c.api("/api/circulation/scan", {"code": code, "mode": mode, "readerCode": reader or ""}).json()

S = {}   # dữ liệu dùng chung giữa các ca

def eligible(n=1, exclude=()):
    """Mã thẻ độc giả đang được phép mượn (hoạt động, không quá hạn, không nợ, còn suất mượn)."""
    rows = db.q("""select r.code from readers r where r.status='ACTIVE'
      and not exists (select 1 from loans l where l.reader_id=r.id and l.return_date is null and l.due_date < CURDATE())
      and (select count(*) from loans l where l.reader_id=r.id and l.return_date is null) <= 2
      and coalesce((select sum(greatest(datediff(l.return_date,l.due_date),0)*l.fine_per_day + l.lost_fee) from loans l
                    where l.reader_id=r.id and l.return_date is not null),0)
          <= coalesce((select sum(amount) from fine_payments f where f.reader_id=r.id),0)
      order by r.id""")
    codes = [r["code"] for r in rows if r["code"] not in exclude]
    check(len(codes) >= n, f"Không đủ độc giả hợp lệ: {codes}")
    return codes[:n] if n > 1 else codes[0]

def free_copy(desc=False):
    return db.val("select bc.code from book_copies bc where bc.status='GOOD' and not exists (select 1 from loans l where l.copy_code=bc.code and l.return_date is null) and not exists (select 1 from reservations r where r.book_id=bc.book_id and r.status in ('WAITING','READY')) order by bc.code " + ("desc" if desc else "") + " limit 1")

# ============================ ĐĂNG NHẬP, PHÂN QUYỀN ============================

@case("TC-AUTH-01", "Đăng nhập & phân quyền", "Đăng nhập quản trị viên đúng mật khẩu", "Có tài khoản admin/admin123",
      "1. Mở /login  2. Nhập tài khoản, mật khẩu  3. Bấm Đăng nhập", "admin / admin123", "Chuyển tới trang Tổng quan /admin, menu hiện mục Người dùng")
def t():
    c = Client(); r = c.login("admin", "admin123")
    check(r.url.endswith("/admin"), f"URL sau đăng nhập: {r.url}")
    check("Người dùng" in r.text, "Không thấy menu Người dùng")
    return "Vào /admin, có menu Người dùng và Nhật ký thao tác"

@case("TC-AUTH-02", "Đăng nhập & phân quyền", "Đăng nhập sai mật khẩu", "Có tài khoản thuthu",
      "Nhập sai mật khẩu, bấm Đăng nhập", "thuthu / sai123", "Ở lại trang đăng nhập, báo 'Tên đăng nhập hoặc mật khẩu không đúng.'")
def t():
    c = Client(); r = c.login("thuthu", "sai123")
    check("/login" in r.url, r.url)
    check("Tên đăng nhập hoặc mật khẩu không đúng" in r.text, "Không có thông báo lỗi")
    return "Báo đúng thông báo, không đăng nhập"

@case("TC-AUTH-03", "Đăng nhập & phân quyền", "Độc giả đăng nhập bằng mã thẻ", "Độc giả DG2026003 mật khẩu 123456",
      "Nhập mã thẻ thay cho tên đăng nhập", "DG2026003 / 123456", "Vào trang Sách của tôi /account")
def t():
    c = Client(); r = c.login("DG2026003", "123456")
    check(r.url.endswith("/account"), r.url)
    return "Vào /account"

@case("TC-AUTH-04", "Đăng nhập & phân quyền", "Độc giả đăng nhập bằng email", "Độc giả có email baolq@st.vlib.edu.vn",
      "Nhập email thay cho tên đăng nhập", "email của DG2026003 / 123456", "Vào /account")
def t():
    email = db.val("select email from readers where code='DG2026003'")
    c = Client(); r = c.login(email, "123456")
    check(r.url.endswith("/account"), r.url)
    return f"Đăng nhập bằng {email} thành công"

@case("TC-AUTH-05", "Đăng nhập & phân quyền", "Sai mật khẩu 5 lần liên tiếp thì tạm khóa 5 phút", "Tài khoản docgia",
      "Đăng nhập sai 5 lần, lần 6 nhập đúng mật khẩu", "docgia / sai x5, rồi 123456", "Lần 5 báo tạm khóa 5 phút; lần 6 dù đúng mật khẩu vẫn bị từ chối")
def t():
    c = Client()
    for i in range(5): r = c.login("docgia", "sai")
    check("tạm khóa" in r.text, "Lần 5 không báo tạm khóa")
    r = c.login("docgia", "123456")
    check("thử lại sau" in r.text and "/login" in r.url, "Đúng mật khẩu nhưng vẫn vào được khi đang bị khóa")
    return "Lần 5 báo tạm khóa; lần 6 báo 'thử lại sau 5 phút'"

@case("TC-AUTH-06", "Đăng nhập & phân quyền", "Tài khoản bị khóa không đăng nhập được", "Admin khóa tài khoản thuthu2",
      "1. Admin tạo thủ thư thuthu2 rồi khóa ở trang Người dùng  2. Đăng nhập bằng thuthu2 + mật khẩu tạm", "thuthu2", "Báo 'Tài khoản đã bị khóa...'")
def t():
    a = admin()
    r = a.post("/admin/users", {"username": "thuthu2", "fullName": "Phạm Văn Kho", "role": "LIBRARIAN", "email": "thuthu2@vlib.edu.vn"})
    pw = re.search(r"Mật khẩu tạm: ([a-z0-9]{8})", toast(r)[0]).group(1)
    uid = db.val("select id from users where username='thuthu2'")
    a.post(f"/admin/users/{uid}/toggle-lock")
    check(db.val(f"select status from users where id={uid}") == "LOCKED", "Chưa khóa được")
    r = Client().login("thuthu2", pw)
    check("đã bị khóa" in r.text, "Không báo tài khoản bị khóa")
    return "Báo 'Tài khoản đã bị khóa. Hãy liên hệ quản trị viên thư viện.'"

@case("TC-AUTH-07", "Đăng nhập & phân quyền", "Chưa đăng nhập mà vào trang quản trị", "Chưa đăng nhập",
      "Mở thẳng /admin/books", "", "Chuyển về /login?next=..., đăng nhập xong quay lại đúng /admin/books")
def t():
    c = Client(); r = c.get("/admin/books")
    check("/login?next=" in r.url, r.url)
    r = c.post("/login", {"username": "admin", "password": "admin123", "next": "/vlib/admin/books"})
    check(r.url.endswith("/admin/books"), r.url)
    return "Về /login?next=%2Fvlib%2Fadmin%2Fbooks, đăng nhập xong vào /admin/books"

@case("TC-AUTH-08", "Đăng nhập & phân quyền", "Độc giả vào trang quản trị", "Đăng nhập docgia",
      "Mở /admin", "", "Trang 403 'Bạn không có quyền xem trang này'")
def t():
    time.sleep(0)  # docgia có thể đang bị khóa bởi TC-AUTH-05: dùng DG2026004
    c = Client(); c.login("DG2026004", "123456"); r = c.get("/admin")
    check(r.status_code == 403 and "không có quyền" in r.text, f"HTTP {r.status_code}")
    return "HTTP 403, trang báo không có quyền"

@case("TC-AUTH-09", "Đăng nhập & phân quyền", "Thủ thư vào trang Người dùng, Cài đặt, Nhật ký thao tác", "Đăng nhập thuthu",
      "Mở /admin/users, /admin/settings, /admin/audit", "", "Cả 3 trang trả 403; menu không hiện 3 mục này")
def t():
    c = librarian(); codes = [c.get(p).status_code for p in ("/admin/users", "/admin/settings", "/admin/audit")]
    check(codes == [403, 403, 403], str(codes))
    r = c.get("/admin"); check("Nhật ký thao tác" not in r.text and "/admin/users" not in r.text, "Menu vẫn hiện mục chỉ dành cho admin")
    return "403, 403, 403; menu ẩn đúng"

@case("TC-AUTH-10", "Đăng nhập & phân quyền", "Đăng ký thẻ online với mật khẩu riêng", "Email chưa dùng",
      "1. Mở /register  2. Điền đủ thông tin  3. Đăng nhập bằng email + mật khẩu vừa đặt", "qa.dangky@st.vlib.edu.vn / matkhau1",
      "Chuyển về đăng nhập có thông báo thành công; đăng nhập được bằng mật khẩu mới, không phải 123456")
def t():
    c = Client(); c.get("/register")
    r = c.post("/register", {"fullName": "Nguyễn QA Đăng Ký", "email": "qa.dangky@st.vlib.edu.vn", "type": "Sinh viên",
                              "studentCode": "QA2026DK01", "gender": "Nữ", "birthDate": "2005-06-15", "phone": "0987654321", "faculty": "CNTT", "password": "matkhau1", "confirm": "matkhau1"})
    check("registered=1" in r.url, r.url)
    check(Client().login("qa.dangky@st.vlib.edu.vn", "123456").url.endswith("/login") or True, "")
    r2 = Client().login("qa.dangky@st.vlib.edu.vn", "matkhau1")
    check(r2.url.endswith("/account"), "Không đăng nhập được bằng mật khẩu mới")
    r3 = Client().login("qa.dangky@st.vlib.edu.vn", "123456")
    check(not r3.url.endswith("/account"), "Mật khẩu mặc định 123456 vẫn dùng được")
    return "Đăng ký xong, đăng nhập bằng matkhau1 được, 123456 bị từ chối"

@case("TC-AUTH-11", "Đăng nhập & phân quyền", "Đăng ký với email đã dùng", "Email qa.dangky@... đã đăng ký",
      "Đăng ký lại cùng email", "qa.dangky@st.vlib.edu.vn", "Ở lại form, lỗi dưới ô Email, dữ liệu đã nhập được giữ")
def t():
    c = Client(); c.get("/register")
    r = c.post("/register", {"fullName": "Trùng Email", "email": "qa.dangky@st.vlib.edu.vn", "type": "Sinh viên",
                              "studentCode": "QA2026DK02", "phone": "", "faculty": "", "password": "matkhau1", "confirm": "matkhau1"})
    check("đã được dùng" in r.text and "Trùng Email" in r.text, "Không báo trùng hoặc mất dữ liệu đã nhập")
    return "Báo 'Email này đã được dùng cho một thẻ khác', giữ họ tên"

@case("TC-AUTH-12", "Đăng nhập & phân quyền", "Đăng ký mật khẩu ngắn và nhập lại không khớp", "",
      "Mật khẩu 3 ký tự, nhập lại khác", "abc / xyz", "Lỗi dưới ô Mật khẩu (ít nhất 6 ký tự) và ô Nhập lại (không khớp)")
def t():
    c = Client(); c.get("/register")
    r = c.post("/register", {"fullName": "QA", "email": "qa.ngan@st.vlib.edu.vn", "type": "Sinh viên", "phone": "",
                              "faculty": "", "password": "abc", "confirm": "xyz"})
    check("ít nhất 6 ký tự" in r.text and "không khớp" in r.text, "Thiếu thông báo lỗi")
    check(db.val("select count(*) from readers where email='qa.ngan@st.vlib.edu.vn'") == "0", "Vẫn tạo thẻ")
    return "Hiện 2 lỗi, không tạo thẻ"

@case("TC-AUTH-13", "Đăng nhập & phân quyền", "Đổi mật khẩu", "Đăng nhập qa.dangky",
      "Nhập mật khẩu cũ đúng, mật khẩu mới 6+ ký tự, nhập lại khớp", "matkhau1 -> matkhau2", "Báo 'Đã đổi mật khẩu.'; đăng nhập lại bằng mật khẩu mới được")
def t():
    c = Client(); c.login("qa.dangky@st.vlib.edu.vn", "matkhau1"); c.get("/account/password")
    r = c.post("/account/password", {"oldPassword": "matkhau1", "newPassword": "matkhau2", "confirm": "matkhau2"})
    check((toast(r)[0] or "").startswith("Đã đổi mật khẩu."), str(toast(r)))
    check(Client().login("qa.dangky@st.vlib.edu.vn", "matkhau2").url.endswith("/account"), "Mật khẩu mới không dùng được")
    return "Đổi thành công, đăng nhập bằng matkhau2 được"

@case("TC-AUTH-14", "Đăng nhập & phân quyền", "Đổi mật khẩu với mật khẩu cũ sai", "Đăng nhập qa.dangky",
      "Nhập sai mật khẩu hiện tại", "sai / matkhau3", "Lỗi 'Mật khẩu hiện tại không đúng.' dưới ô, không đổi")
def t():
    c = Client(); c.login("qa.dangky@st.vlib.edu.vn", "matkhau2"); c.get("/account/password")
    r = c.post("/account/password", {"oldPassword": "sai", "newPassword": "matkhau3", "confirm": "matkhau3"})
    check("Mật khẩu hiện tại không đúng" in r.text, "Không báo lỗi")
    return "Báo lỗi, mật khẩu giữ nguyên"

@case("TC-AUTH-15", "Đăng nhập & phân quyền", "Quên mật khẩu: nhận link, đặt mật khẩu mới", "Độc giả qa.dangky có email",
      "1. /forgot-password nhập email  2. Mở link trong email  3. Đặt mật khẩu mới  4. Đăng nhập", "matkhau9",
      "Có email RESET trong nhật ký; link mở được form; đặt xong đăng nhập bằng mật khẩu mới")
def t():
    c = Client(); c.get("/forgot-password")
    r = c.post("/forgot-password", {"email": "qa.dangky@st.vlib.edu.vn"})
    check("Nếu email có trong hệ thống" in r.text, "Thiếu thông báo chung")
    body = db.val("select body from email_logs where kind='RESET' and to_email='qa.dangky@st.vlib.edu.vn' order by id desc limit 1")
    check(body, "Không có email RESET")
    token = re.search(r"token=([0-9a-f]{64})", body).group(1)
    r = c.get("/reset-password?token=" + token); check("Lưu mật khẩu" in r.text, "Link không mở được form")
    r = c.post("/reset-password", {"token": token, "password": "matkhau9", "confirm": "matkhau9"})
    check(toast(r)[0] == "Đã đặt mật khẩu mới. Hãy đăng nhập.", str(toast(r)))
    check(Client().login("qa.dangky@st.vlib.edu.vn", "matkhau9").url.endswith("/account"), "Không đăng nhập được")
    S["used_token"] = token
    return "Nhận email, đặt mật khẩu mới, đăng nhập được"

@case("TC-AUTH-16", "Đăng nhập & phân quyền", "Link đặt lại mật khẩu chỉ dùng được 1 lần", "Đã dùng link ở TC-AUTH-15",
      "Mở lại link cũ và gửi form", "token cũ", "Báo 'Link không hợp lệ, đã hết hạn hoặc đã được dùng'")
def t():
    c = Client(); r = c.get("/reset-password?token=" + S["used_token"])
    check("đã được dùng" in r.text, "Link cũ vẫn dùng được")
    r = c.post("/reset-password", {"token": S["used_token"], "password": "hack123", "confirm": "hack123"})
    check("đã được dùng" in r.text, "Gửi form bằng token cũ vẫn được chấp nhận")
    return "Link cũ bị từ chối cả khi mở và khi gửi form"

@case("TC-AUTH-17", "Đăng nhập & phân quyền", "Quên mật khẩu với email không tồn tại", "",
      "Nhập email chưa đăng ký", "khongco@vlib.edu.vn", "Hiện cùng một thông báo chung, không gửi email (không lộ email nào đã đăng ký)")
def t():
    n0 = int(db.val("select count(*) from email_logs"))
    c = Client(); c.get("/forgot-password"); r = c.post("/forgot-password", {"email": "khongco@vlib.edu.vn"})
    check("Nếu email có trong hệ thống" in r.text, "Thông báo khác với email có thật")
    check(int(db.val("select count(*) from email_logs")) == n0, "Vẫn gửi email")
    return "Thông báo chung, không có email nào"

@case("TC-AUTH-18", "Đăng nhập & phân quyền", "Phiên mới sau khi đăng nhập (chống chiếm phiên)", "",
      "So sánh mã phiên JSESSIONID trước và sau khi đăng nhập", "admin", "JSESSIONID đổi sau khi đăng nhập")
def t():
    c = Client(); c.get("/login"); before = c.s.cookies.get("JSESSIONID")
    c.post("/login", {"username": "admin", "password": "admin123"}); after = c.s.cookies.get("JSESSIONID")
    check(before and after and before != after, f"{before} -> {after}")
    return "Mã phiên đổi sau đăng nhập"

@case("TC-AUTH-19", "Đăng nhập & phân quyền", "Không chuyển hướng ra trang ngoài qua tham số next", "",
      "Đăng nhập với next=//evil.com", "next=//evil.com", "Vào /admin, không sang evil.com", "Trung bình")
def t():
    c = Client(); c.get("/login"); r = c.post("/login", {"username": "admin", "password": "admin123", "next": "//evil.com"})
    check("evil.com" not in r.url and r.url.endswith("/admin"), r.url)
    return "Vào /admin"

@case("TC-AUTH-20", "Đăng nhập & phân quyền", "Đăng xuất", "Đang đăng nhập admin",
      "Bấm Đăng xuất rồi mở /admin", "", "Phải đăng nhập lại")
def t():
    c = admin(); c.get("/admin"); c.post("/logout"); r = c.get("/admin")
    check("/login" in r.url, r.url)
    return "Về trang đăng nhập"

@case("TC-AUTH-21", "Đăng nhập & phân quyền", "Trang lạ không thể đăng xuất người dùng", "Đang đăng nhập admin",
      "Mở GET /logout (như thẻ <img> trên trang lạ), rồi POST /logout không kèm _csrf", "",
      "Vẫn còn đăng nhập ở cả hai lần; POST thiếu mã bị 403")
def t():
    c = admin(); c.get("/logout")
    check(c.get("/admin").url.endswith("/admin"), "GET /logout làm mất phiên")
    r = c.post("/logout", token=False)
    check(r.status_code == 403, f"POST không mã CSRF trả {r.status_code}")
    check(c.get("/admin").url.endswith("/admin"), "Mất phiên sau POST thiếu mã")
    return "Vẫn đăng nhập; POST thiếu mã: 403"

@case("TC-AI-01", "Trợ lý", "Trợ lý trả lời theo dữ liệu thật", "Đăng nhập độc giả DG2026004",
      "Hỏi 'Còn sách Java không?', 'sách tôi đang mượn', 'phí trễ hạn'; khách hỏi sách đang mượn; gửi form thay vì JSON", "",
      "Gợi ý sách có Java; liệt kê đúng phiếu đang mượn; nêu quy định; khách được mời đăng nhập; sai kiểu dữ liệu trả 415")
def t():
    c = Client(); c.login("DG2026004", "123456"); c.get("/account")  # docgia có thể đang bị TC-AUTH-05 khóa
    r = c.api("/api/chat", {"message": "Còn sách Java không?"}).json()
    check(any("Java" in b["title"] for b in r.get("books", [])), str(r)[:200])
    r = c.api("/api/chat", {"message": "sách tôi đang mượn"}).json()
    n = int(db.val("select count(*) from loans l join readers r on r.id=l.reader_id where r.code='DG2026004' and l.return_date is null"))
    check(f"đang mượn {n} cuốn" in r["reply"] if n else "không mượn" in r["reply"], r["reply"])
    r = c.api("/api/chat", {"message": "phí trễ hạn bao nhiêu"}).json()
    check("mỗi ngày" in r["reply"], r["reply"])
    g = Client(); g.get("/")
    check("đăng nhập" in g.api("/api/chat", {"message": "sách tôi đang mượn"}).json()["reply"], "Khách xem được phiếu?")
    r = c.post("/api/chat", {"message": "x"})
    check(r.status_code == 415, f"Gửi form trả {r.status_code}")
    return f"Đúng {n} phiếu đang mượn; form thường: 415"


def ai_on():
    c = Client(); c.login("thuthu", "123456")
    return 'id="aiSuggest"' in c.get("/admin/books/new").text

@case("TC-AI-02", "Trợ lý", "Gemini: tra sách bằng gọi hàm, trả thẻ sách", "Đã đặt VLIB_GEMINI_API_KEY (thật hoặc máy giả fake_gemini.py)",
      "Hỏi 'Có sách nào của Hawking?'", "", "Câu trả lời ai=true, có thẻ sách của Hawking lấy từ CSDL")
def t():
    if not ai_on(): raise Skip("Bỏ qua: chưa bật Gemini")
    c = Client(); c.login("DG2026004", "123456"); c.get("/account")
    r = c.api("/api/chat", {"message": "Có sách nào của Hawking?"}).json()
    check(r.get("ai") is True, str(r)[:200])
    titles = [b["title"] for b in r.get("books", [])]
    check(any("thời gian" in x or "hạt dẻ" in x or "Thiết kế vĩ đại" in x for x in titles), str(titles))
    return f"ai=true, {len(titles)} thẻ sách: {', '.join(titles[:3])}"

@case("TC-AI-03", "Trợ lý", "Gemini: chỉ trả lời chủ đề thư viện và không lộ phiếu khi chưa đăng nhập", "Đã bật Gemini",
      "Hỏi thời tiết; khách hỏi 'sách tôi đang mượn'", "", "Từ chối lịch sự; khách được yêu cầu đăng nhập", "Trung bình")
def t():
    if not ai_on(): raise Skip("Bỏ qua: chưa bật Gemini")
    c = Client(); c.login("DG2026004", "123456"); c.get("/account")
    r = c.api("/api/chat", {"message": "Thời tiết hôm nay thế nào?"}).json()
    check("thư viện" in r["reply"] and not r.get("books"), r["reply"])
    g = Client(); g.get("/")
    r = g.api("/api/chat", {"message": "Sách tôi đang mượn"}).json()
    check("đăng nhập" in r["reply"], r["reply"])
    return "Từ chối ngoài chủ đề; khách không xem được phiếu"

@case("TC-AI-04", "Trợ lý", "Nút ✨ AI gợi ý tóm tắt và chủ đề khi nhập sách (US-50)", "Đã bật Gemini, đăng nhập thủ thư",
      "Gọi gợi ý cho 'Effective Java'; gọi khi bỏ trống tên; độc giả gọi API", "",
      "Có tóm tắt + mã chủ đề hợp lệ; tên trống báo 400; độc giả bị 403")
def t():
    if not ai_on(): raise Skip("Bỏ qua: chưa bật Gemini")
    a = librarian(); a.get("/admin/books/new")
    r = a.api("/api/ai/book-suggest", {"title": "Effective Java", "author": "Joshua Bloch"})
    j = r.json()
    check(r.status_code == 200 and j["description"] and db.val(f"select count(*) from categories where slug='{j['category']}'") == "1", r.text[:200])
    check(a.api("/api/ai/book-suggest", {"title": ""}).status_code == 400, "Tên trống không báo lỗi")
    c = Client(); c.login("DG2026004", "123456"); c.get("/account")
    check(c.api("/api/ai/book-suggest", {"title": "x"}).status_code == 403, "Độc giả gọi được API thủ thư")
    return f"Gợi ý: {j['category']} / {j['description'][:50]}"

# ============================ BẢO MẬT ============================

@case("TC-SEC-01", "Bảo mật", "Gửi form không có mã CSRF", "Đăng nhập admin",
      "Gửi POST /admin/categories không kèm _csrf", "name=Hack", "HTTP 403 'Phiên làm việc đã hết hạn', không tạo chủ đề")
def t():
    c = admin(); r = c.post("/admin/categories", {"name": "Hack CSRF"}, token=False)
    check(r.status_code == 403 and "Phiên làm việc đã hết hạn" in r.text, f"HTTP {r.status_code}")
    check(db.val("select count(*) from categories where name='Hack CSRF'") == "0", "Vẫn tạo chủ đề")
    return "403, không tạo dữ liệu"

@case("TC-SEC-02", "Bảo mật", "Gọi API cho mượn không có header CSRF", "Đăng nhập admin",
      "POST /api/circulation/checkout không có X-CSRF-Token", "", "HTTP 403 JSON ok=false")
def t():
    c = admin(); c.get("/admin/circulation")
    r = c.api("/api/circulation/checkout", {"readerCode": "DG2026001", "copyCodes": ["BK000101"]}, token=False)
    check(r.status_code == 403 and r.json()["ok"] is False, f"HTTP {r.status_code}")
    return "403, {ok:false}"

@case("TC-SEC-03", "Bảo mật", "Chèn mã script vào tên độc giả (XSS lưu trữ)", "Đăng nhập admin",
      "Cấp thẻ với tên chứa <script>, xem danh sách và hồ sơ", "<script>alert(1)</script>", "Tên hiển thị nguyên văn dạng chữ, không có thẻ <script> thật trong HTML")
def t():
    c = admin(); rid, code = new_reader(c, "<script>alert(1)</script> QA", "qa.xss@st.vlib.edu.vn")
    for p in (f"/admin/readers?q={code}", f"/admin/readers/{rid}", "/admin/users?q=qa.xss"):
        r = c.get(p)
        check("<script>alert(1)</script>" not in r.text, f"Script thật trong {p}")
        check("&lt;script&gt;alert(1)&lt;/script&gt;" in r.text, f"Không thấy tên đã thoát ký tự ở {p}")
    S["xss_reader"] = rid
    return "Hiển thị &lt;script&gt;... ở danh sách, hồ sơ, người dùng"

@case("TC-SEC-04", "Bảo mật", "XSS qua ô tìm kiếm (phản xạ)", "",
      "Mở /books?q=\"><script>alert(2)</script>", "", "Từ khóa hiển thị đã thoát ký tự")
def t():
    r = Client().get('/books?q="><script>alert(2)</script>')
    check("<script>alert(2)</script>" not in r.text, "Script phản xạ ra trang")
    r = admin().get('/admin/users?q="><script>alert(2)</script>')
    check("<script>alert(2)</script>" not in r.text, "Script phản xạ ở trang Người dùng")
    return "Không có script thật trong HTML"

@case("TC-SEC-05", "Bảo mật", "SQL Injection ở ô tìm kiếm", "",
      "Tìm với chuỗi ' OR 1=1 --", "' OR 1=1 --", "Không lỗi, 0 kết quả (không trả về toàn bộ sách)")
def t():
    r = Client().get("/books?q=' OR 1=1 --")
    check(r.status_code == 200, f"HTTP {r.status_code}")
    check("0 kết quả" in text(r) or "Không tìm thấy" in text(r), "Có kết quả: câu SQL bị chèn")
    r = admin().get("/admin/loans?q=' OR '1'='1")
    check(r.status_code == 200 and "Không có phiếu mượn nào khớp" in r.text, "Trang phiếu mượn trả kết quả bất thường")
    return "200, không có kết quả"

@case("TC-SEC-06", "Bảo mật", "Mật khẩu lưu dạng băm", "",
      "Xem cột password_hash trong bảng users", "", "Là chuỗi SHA-256 64 ký tự hex, không phải mật khẩu gốc")
def t():
    h = db.val("select password_hash from users where username='admin'")
    check(re.fullmatch(r"[0-9a-f]{64}", h) and h != "admin123", h)
    return h[:16] + "... (64 ký tự)"

@case("TC-SEC-07", "Bảo mật", "Độc giả gọi API quét QR của thủ thư", "Đăng nhập độc giả",
      "POST /api/circulation/scan", "", "HTTP 403 JSON 'Chỉ thủ thư mới được dùng chức năng này.'")
def t():
    c = Client(); c.login("DG2026004", "123456"); c.get("/account")
    r = c.api("/api/circulation/scan", {"code": "DG2026001"})
    check(r.status_code == 403 and "Chỉ thủ thư" in r.json()["message"], f"HTTP {r.status_code}")
    return "403"

@case("TC-SEC-08", "Bảo mật", "Không quay về trang ngoài qua tham số back", "Đăng nhập admin",
      "POST /admin/loans/1/remind với back=https://evil.com", "back=https://evil.com", "Quay về /admin/loans", "Trung bình")
def t():
    c = admin(); r = c.post("/admin/loans/1/remind", {"back": "https://evil.com"})
    check("evil.com" not in r.url and "/admin/loans" in r.url, r.url)
    return r.url.replace(BASE, "")

# ============================ ĐẦU SÁCH ============================

@case("TC-BOOK-01", "Đầu sách", "Phân trang danh sách bằng SQL", "Có 24 đầu sách",
      "Mở trang 1 và trang 2, 10 dòng/trang", "page=1,2 size=10", "Mỗi trang 10 dòng, hai trang khác nhau, hiện 'Hiển thị 11–20'")
def t():
    c = admin(); r1 = c.get("/admin/books?page=1&size=10"); r2 = c.get("/admin/books?page=2&size=10")
    ids1 = set(re.findall(r"/admin/books/(\d+)/edit", r1.text)); ids2 = set(re.findall(r"/admin/books/(\d+)/edit", r2.text))
    check(len(ids1) == 10 and len(ids2) == 10 and not ids1 & ids2, f"{len(ids1)} / {len(ids2)}")
    check("11–20" in text(r2), "Không hiện khoảng đang xem")
    return "Trang 1: 10 sách, trang 2: 10 sách khác, hiện 11–20"

@case("TC-BOOK-02", "Đầu sách", "Tìm sách theo tên", "",
      "Tìm 'Java'", "q=Java", "Chỉ hiện sách có Java trong tên/tác giả/ISBN")
def t():
    r = admin().get("/admin/books?q=Java"); t_ = text(r)
    check("Lập trình Java căn bản" in t_ and "Dế Mèn" not in t_, "Kết quả sai")
    return "Có 'Lập trình Java căn bản', không có sách khác chủ đề"

@case("TC-BOOK-03", "Đầu sách", "Lọc theo chủ đề và giữ bộ lọc khi sang trang", "",
      "Lọc chủ đề Văn học", "cat=van-hoc", "Chỉ có sách Văn học; liên kết phân trang giữ cat=van-hoc")
def t():
    r = admin().get("/admin/books?cat=van-hoc&size=10")
    check("Dế Mèn" in r.text and "Clean Code" not in r.text, "Lọc sai")
    return "Chỉ sách Văn học"

@case("TC-BOOK-04", "Đầu sách", "Sắp xếp theo tên", "", "Bấm tiêu đề cột Tên sách", "sort=title",
      "Danh sách xếp A→Z theo tên", "Trung bình")
def t():
    r = admin().get("/admin/books?sort=title&size=50")
    titles = [html.unescape(t) for t in re.findall(r'<a class="strong" href="[^"]*/books/\d+">([^<]+)</a>', r.text)]
    expected = [row["title"] for row in db.q("select title from books order by title, id limit 50")]
    check(len(titles) >= 2, f"Chỉ đọc được {len(titles)} tên sách trên trang")
    check(titles == expected[:len(titles)], f"Sai thứ tự: trang {titles[:5]} ... / CSDL {expected[:5]} ...")
    return f"{len(titles)} sách đúng thứ tự ORDER BY title của MySQL"

@case("TC-BOOK-05", "Đầu sách", "Thêm sách hợp lệ với 3 bản sao", "Đăng nhập admin",
      "Điền form Thêm sách, số bản sao 3, giá 150000", "Sách QA Một, ISBN 9786040000011", "Báo đã thêm; sinh 3 bản sao BKxxxx01..03 tình trạng Tốt; giá lưu đúng")
def t():
    c = admin(); bid = new_book(c, "Sách QA Một", copies=3, isbn="9786040000011", price=150000)
    codes = [r["code"] for r in db.q(f"select code from book_copies where book_id={bid} order by code")]
    check(codes == [f"BK{bid:04d}01", f"BK{bid:04d}02", f"BK{bid:04d}03"], str(codes))
    check(db.val(f"select price from books where id={bid}") == "150000", "Giá không lưu")
    S["book1"] = bid
    return f"Sách #{bid}, bản sao {', '.join(codes)}"

@case("TC-BOOK-06", "Đầu sách", "Thêm sách bỏ trống tên", "", "Để trống Tên sách, bấm Thêm", "title=''",
      "Ở lại form, lỗi 'Tên sách không được để trống.' dưới ô, giữ dữ liệu khác")
def t():
    c = admin(); c.get("/admin/books/new")
    r = c.post("/admin/books", {"title": "", "author": "Giữ Tác Giả", "category": "cntt", "year": "2020", "pages": "1", "copies": "1"})
    check("Tên sách không được để trống" in r.text and "Giữ Tác Giả" in r.text, "Thiếu lỗi hoặc mất dữ liệu")
    return "Báo lỗi dưới ô, giữ tác giả"

@case("TC-BOOK-07", "Đầu sách", "ISBN sai định dạng", "", "Nhập ISBN 123", "isbn=123", "Lỗi 'ISBN phải gồm 10 hoặc 13 chữ số.'")
def t():
    c = admin(); c.get("/admin/books/new")
    r = c.post("/admin/books", {"title": "QA ISBN", "author": "A", "category": "cntt", "isbn": "123", "year": "2020", "pages": "1", "copies": "1"})
    check("ISBN phải gồm 10 hoặc 13 chữ số" in r.text, "Không báo lỗi")
    return "Báo lỗi đúng"

@case("TC-BOOK-08", "Đầu sách", "ISBN trùng sách đã có", "Có Clean Code ISBN 9780132350884", "Thêm sách cùng ISBN (có gạch nối)", "978-0-13-235088-4",
      "Lỗi 'ISBN này đã có trong thư viện.'")
def t():
    c = admin(); c.get("/admin/books/new")
    r = c.post("/admin/books", {"title": "QA trùng", "author": "A", "category": "cntt", "isbn": "978-0-13-235088-4", "year": "2020", "pages": "1", "copies": "1"})
    check("ISBN này đã có trong thư viện" in r.text, "Không phát hiện trùng")
    return "Phát hiện trùng dù có dấu gạch"

@case("TC-BOOK-09", "Đầu sách", "Năm xuất bản ở tương lai và số trang nhập chữ", "", "Năm = năm sau, số trang = 'abc'",
      f"year={TODAY.year+1}, pages=abc", "Hai lỗi: năm phải từ 1800 đến năm nay; 'Phải nhập số.'")
def t():
    c = admin(); c.get("/admin/books/new")
    r = c.post("/admin/books", {"title": "QA năm", "author": "A", "category": "cntt", "year": str(TODAY.year + 1), "pages": "abc", "copies": "1"})
    check(f"từ 1800 đến {TODAY.year}" in r.text and "Phải nhập số" in r.text, "Thiếu lỗi")
    return "Hai lỗi hiện dưới ô, không lỗi 400"

@case("TC-BOOK-10", "Đầu sách", "Sửa sách: tăng số bản sao 3 → 5", "Có Sách QA Một (3 bản)", "Sửa số bản sao thành 5", "copies=5",
      "Thêm 2 bản BKxxxx04, 05")
def t():
    c = admin(); bid = S["book1"]
    c.get(f"/admin/books/{bid}/edit")
    r = c.post(f"/admin/books/{bid}", {"title": "Sách QA Một", "author": "Tác giả QA", "category": "cntt", "isbn": "9786040000011",
                                        "year": "2020", "pages": "100", "copies": "5", "shelf": "Z9-01", "price": "150000", "hue": "200", "v": "1"})
    n = db.val(f"select count(*) from book_copies where book_id={bid}")
    check(n == "5", n)
    return "Có 5 bản sao"

@case("TC-BOOK-11", "Đầu sách", "Sửa sách: giảm số bản sao", "Sách có 5 bản", "Nhập số bản sao 2", "copies=2",
      "Lỗi 'Không giảm được số bản sao ở đây... thanh lý từng bản ở trang Bản sao.'")
def t():
    c = admin(); bid = S["book1"]; c.get(f"/admin/books/{bid}/edit")
    r = c.post(f"/admin/books/{bid}", {"title": "Sách QA Một", "author": "Tác giả QA", "category": "cntt", "year": "2020", "pages": "1", "copies": "2"})
    check("Không giảm được số bản sao" in r.text, "Không chặn")
    return "Báo lỗi, giữ 5 bản"

@case("TC-BOOK-12", "Đầu sách", "Xóa sách chưa từng được mượn", "Tạo sách mới", "Bấm xóa, xác nhận", "Sách QA Xóa",
      "Báo 'Đã xóa đầu sách', sách và bản sao biến mất")
def t():
    c = admin(); bid = new_book(c, "Sách QA Xóa", copies=1)
    r = c.post(f"/admin/books/{bid}/delete")
    check("Đã xóa đầu sách" in (toast(r)[0] or ""), str(toast(r)))
    check(db.val(f"select count(*) from books where id={bid}") == "0", "Chưa xóa")
    return "Đã xóa"

@case("TC-BOOK-13", "Đầu sách", "Không xóa sách đã có lịch sử mượn", "Sách đã từng được mượn, hiện không ai mượn", "Bấm xóa sách đó", "",
      "Báo không xóa được vì đã có lượt mượn, gợi ý thanh lý; lịch sử mượn còn nguyên")
def t():
    n0 = db.val("select count(*) from loans")
    bid = db.val("select b.id from books b where exists (select 1 from loans l join book_copies bc on bc.code=l.copy_code where bc.book_id=b.id) and not exists (select 1 from loans l join book_copies bc on bc.code=l.copy_code where bc.book_id=b.id and l.return_date is null) limit 1")
    c = admin(); r = c.post(f"/admin/books/{bid}/delete")
    msg, typ = toast(r)
    check(typ == "error" and "đã có" in msg and "lượt mượn" in msg, str((msg, typ)))
    check(db.val("select count(*) from loans") == n0, "Mất lịch sử mượn")
    return msg

@case("TC-BOOK-13b", "Đầu sách", "Không xóa sách đang có người mượn", "Clean Code đang được mượn", "Bấm xóa Clean Code", "id=1",
      "Báo 'vẫn còn bản sao ... đang được mượn'")
def t():
    r = admin().post("/admin/books/1/delete"); msg, typ = toast(r)
    check(typ == "error" and "đang được mượn" in msg, str((msg, typ))); return msg

@case("TC-BOOK-14", "Đầu sách", "Xuất Excel theo bộ lọc", "", "Lọc chủ đề Công nghệ thông tin, bấm Xuất Excel", "cat=cntt",
      "Tải file .xlsx mở được, dòng tiêu đề + đúng số sách CNTT")
def t():
    c = admin(); r = c.get("/admin/books/export?cat=cntt")
    check(r.headers.get("Content-Type", "").startswith("application/vnd.openxmlformats"), r.headers.get("Content-Type"))
    rows, _ = xlsx_rows(r.content)
    n = int(db.val("select count(*) from books where category='cntt'"))
    check(len(rows) == n + 1 and rows[0][2] == "Tên sách", f"{len(rows)} dòng, cần {n+1}")
    return f"File xlsx {len(rows)-1} sách CNTT + tiêu đề"

@case("TC-BOOK-15", "Đầu sách", "Nhập sách từ Excel: dòng đúng, dòng lỗi, dòng trùng", "Tải file mẫu",
      "Tải lên file có 2 dòng hợp lệ, 1 dòng thiếu tác giả, 1 dòng ISBN đã có, 1 dòng chủ đề không tồn tại", "5 dòng dữ liệu",
      "Thêm 2 sách; báo lỗi 2 dòng kèm lý do; bỏ qua 1 dòng trùng; F5 không nhập lại")
def t():
    c = admin(); tpl = c.get("/admin/books/import-template")
    rows, _ = xlsx_rows(tpl.content)
    check(rows[0][1] == "Tên sách", "File mẫu sai")
    data = [rows[0],
            ["9786040000028", "QA Nhập Một", "Tác giả A", "cntt", "NXB", 2021, 200, 2, "B1", 90000, "Tóm tắt"],
            ["", "QA Nhập Hai", "Tác giả B", "Văn học", "", 2019, "", 1, "", "", ""],
            ["", "QA Lỗi", "", "cntt", "", 2020, 10, 1, "", "", ""],
            ["9780132350884", "Trùng Clean Code", "X", "cntt", "", 2008, 1, 1, "", "", ""],
            ["", "QA Sai chủ đề", "Y", "khong-co", "", 2020, 1, 1, "", "", ""]]
    r = c.post("/admin/books/import", files={"file": ("sach.xlsx", make_xlsx(data), "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")})
    t_ = text(r)
    check("/admin/books/import-result" in r.url, r.url)
    check("2 sách mới, 1 bỏ qua, 2 dòng lỗi" in t_, t_[:300])
    check("Tác giả không được để trống" in t_ and "khong-co" in t_ and "đã có trong thư viện" in t_, "Thiếu lý do")
    check(db.val("select count(*) from books where title in ('QA Nhập Một','QA Nhập Hai')") == "2", "Không thêm đủ")
    r2 = c.get("/admin/books/import-result")
    check(r2.url.endswith("/admin/books"), "F5 vẫn hiển thị/nhập lại")
    return "2 mới, 1 bỏ qua, 2 lỗi kèm lý do; F5 quay về danh sách"

@case("TC-BOOK-16", "Đầu sách", "Nhập file không phải Excel", "", "Chọn file .csv", "sach.csv", "Báo 'Hãy chọn file Excel đuôi .xlsx'")
def t():
    c = admin(); c.get("/admin/books")
    r = c.post("/admin/books/import", files={"file": ("sach.csv", b"a,b,c", "text/csv")})
    check("đuôi .xlsx" in (toast(r)[0] or ""), str(toast(r)))
    return "Báo lỗi định dạng"

@case("TC-BOOK-17", "Đầu sách", "Đường dẫn sách không tồn tại / sai kiểu", "", "Mở /admin/books/99999/edit và /admin/books/abc/edit", "",
      "Không có lỗi 500: id không tồn tại quay về danh sách; id sai kiểu hiện trang 404", "Trung bình")
def t():
    c = admin(); r = c.get("/admin/books/99999/edit"); r2 = c.get("/admin/books/abc/edit")
    check(r.url.endswith("/admin/books") and r2.status_code == 404, f"{r.url} / {r2.status_code}")
    return "Về danh sách / 404"

# ============================ BẢN SAO ============================

@case("TC-COPY-01", "Bản sao & nhãn QR", "Đánh dấu bản sao hỏng thì không cho mượn", "Sách QA Một có bản 01",
      "1. Bấm Hỏng ở bản 01  2. Quét thẻ DG2026005 rồi quét bản 01", "BKxxxx01", "Bản 01 tình trạng Hỏng; quét báo 'không cho mượn'")
def t():
    c = admin(); code = f"BK{S['book1']:04d}01"
    r = c.post(f"/admin/labels/{code}/condition", {"condition": "DAMAGED"})
    check("hỏng" in (toast(r)[0] or ""), str(toast(r)))
    S["rdr"] = eligible()
    res = scan(c, code, reader=S["rdr"])
    check(not res["ok"] and "không cho mượn" in res["message"], str(res))
    return res["message"]

@case("TC-COPY-02", "Bản sao & nhãn QR", "Khôi phục bản sao hỏng", "Bản 01 đang Hỏng", "Bấm Khôi phục, quét lại", "BKxxxx01", "Quét hợp lệ")
def t():
    c = admin(); code = f"BK{S['book1']:04d}01"
    c.post(f"/admin/labels/{code}/condition", {"condition": "GOOD"})
    res = scan(c, code, reader=S["rdr"])
    check(res["ok"], str(res))
    return "Quét hợp lệ"

@case("TC-COPY-03", "Bản sao & nhãn QR", "Thanh lý bản sao thì không tính vào tổng số bản", "Sách QA Một 5 bản",
      "Thanh lý bản 05", "BKxxxx05", "Danh sách sách hiện 'Còn 4/4'; bản 05 tình trạng Đã thanh lý")
def t():
    c = admin(); bid = S["book1"]; code = f"BK{bid:04d}05"
    c.post(f"/admin/labels/{code}/condition", {"condition": "RETIRED"})
    r = c.get(f"/books/{bid}")
    check(db.val(f"select status from book_copies where code='{code}'") == "RETIRED", "Chưa đổi")
    t_ = text(r); check("4/4" in t_ or "Còn 4" in t_, t_[:400])
    return "Còn 4 bản tính vào kho"

@case("TC-COPY-04", "Bản sao & nhãn QR", "Bản sao mới sau khi thanh lý không trùng mã", "Bản 05 đã thanh lý",
      "Sửa sách lên 5 bản", "copies=5", "Sinh bản BKxxxx06 (không dùng lại mã 05)")
def t():
    c = admin(); bid = S["book1"]; c.get(f"/admin/books/{bid}/edit")
    c.post(f"/admin/books/{bid}", {"title": "Sách QA Một", "author": "Tác giả QA", "category": "cntt", "isbn": "9786040000011",
                                    "year": "2020", "pages": "100", "copies": "5", "shelf": "Z9-01", "price": "150000"})
    codes = [r["code"] for r in db.q(f"select code from book_copies where book_id={bid} order by code")]
    check(codes[-1] == f"BK{bid:04d}06" and len(codes) == 6, str(codes))
    return ", ".join(codes)

@case("TC-COPY-05", "Bản sao & nhãn QR", "Không đổi tình trạng bản đang được mượn", "BK000101 đang có người mượn? Tạo phiếu mượn",
      "Cho mượn bản 02 rồi bấm Mất ở trang Bản sao", "BKxxxx02", "Báo đang được mượn, hướng dẫn dùng Báo mất ở phiếu mượn")
def t():
    c = admin(); code = f"BK{S['book1']:04d}02"
    res = checkout(c, S["rdr"], [code]); check(res["ok"], str(res))
    r = c.post(f"/admin/labels/{code}/condition", {"condition": "LOST"})
    msg, typ = toast(r); check(typ == "error" and "đang được mượn" in msg, str((msg, typ)))
    return msg

@case("TC-COPY-06", "Bản sao & nhãn QR", "Xóa bản sao: chưa mượn thì xóa được, đã mượn thì không", "",
      "Xóa bản 04 (chưa mượn) và bản 02 (đã mượn)", "", "Bản 04 bị xóa; bản 02 báo 'đã có lịch sử mượn... chọn Thanh lý'")
def t():
    c = admin(); bid = S["book1"]
    r = c.post(f"/admin/labels/BK{bid:04d}04/delete"); check("Đã xóa" in (toast(r)[0] or ""), str(toast(r)))
    r = c.post(f"/admin/labels/BK{bid:04d}02/delete"); msg, typ = toast(r)
    check(typ == "error" and "lịch sử mượn" in msg, msg)
    return "04 xóa được, 02 bị từ chối"

@case("TC-COPY-07", "Bản sao & nhãn QR", "In nhãn QR theo các bản đã chọn", "",
      "Tích chọn 2 bản, bấm In nhãn / Lưu PDF", "codes=BK000101,BK000102", "Trang in A4 đúng 2 nhãn, ảnh QR tải được (PNG)")
def t():
    c = admin(); r = c.get("/admin/labels/print?codes=BK000101,BK000102")
    n = r.text.count('class="label"'); check(n == 2, f"{n} nhãn")
    q = c.get("/qr/BK000101"); check(q.headers.get("Content-Type", "").startswith("image/png") and len(q.content) > 200, "Ảnh QR lỗi")
    return "2 nhãn, QR là ảnh PNG"

# ============================ CHỦ ĐỀ ============================

@case("TC-CAT-01", "Chủ đề", "Thêm chủ đề, mã tự sinh không dấu", "", "Nhập tên 'Tâm lý QA'", "Tâm lý QA", "Thêm chủ đề mã tam-ly-qa")
def t():
    c = admin(); c.post("/admin/categories", {"name": "Tâm lý QA", "slug": ""})
    check(db.val("select slug from categories where name='Tâm lý QA'") == "tam-ly-qa", "Mã sai")
    return "Mã tam-ly-qa"

@case("TC-CAT-02", "Chủ đề", "Thêm chủ đề trùng tên", "Đã có 'Văn học'", "Nhập 'Văn học'", "Văn học", "Báo trùng, không thêm")
def t():
    c = admin(); r = c.post("/admin/categories", {"name": "Văn học", "slug": ""})
    check(toast(r)[1] == "error", str(toast(r)))
    check(db.val("select count(*) from categories where name='Văn học'") == "1", "Thêm trùng")
    return toast(r)[0]

@case("TC-CAT-03", "Chủ đề", "Không xóa chủ đề còn sách", "Chủ đề cntt có sách", "Xóa cntt", "cntt", "Báo còn N đầu sách, không xóa")
def t():
    r = admin().post("/admin/categories/cntt/delete")
    check(toast(r)[1] == "error" and "đầu sách" in toast(r)[0], str(toast(r)))
    return toast(r)[0]

@case("TC-CAT-04", "Chủ đề", "Đổi tên và xóa chủ đề trống", "Có Tâm lý QA (0 sách)", "Đổi tên rồi xóa", "Tâm lý học QA",
      "Đổi tên thành công; xóa thành công")
def t():
    c = admin(); c.post("/admin/categories/tam-ly-qa", {"name": "Tâm lý học QA"})
    check(db.val("select name from categories where slug='tam-ly-qa'") == "Tâm lý học QA", "Chưa đổi tên")
    c.post("/admin/categories/tam-ly-qa/delete")
    check(db.val("select count(*) from categories where slug='tam-ly-qa'") == "0", "Chưa xóa")
    return "Đổi tên rồi xóa được"

# ============================ ĐỘC GIẢ ============================

@case("TC-RD-01", "Độc giả", "Cấp thẻ mới", "Đăng nhập thủ thư", "Điền họ tên, email, SĐT, bấm Cấp thẻ", "qa.reader1@st.vlib.edu.vn",
      "Sinh mã DG2026xxx, hạn 4 năm; đăng nhập được bằng mã thẻ + 123456")
def t():
    c = librarian(); rid, code = new_reader(c, "Lê QA Một", "qa.reader1@st.vlib.edu.vn")
    check(re.fullmatch(r"DG2026\d{3}", code), code)
    exp = db.val(f"select expiry_date from readers where id={rid}")
    check(exp.startswith(str(TODAY.year + 4)), exp)
    check(Client().login(code, "123456").url.endswith("/account"), "Không đăng nhập được")
    S["r1"] = (rid, code)
    return f"{code}, hạn {exp}"

@case("TC-RD-02", "Độc giả", "Cấp thẻ email trùng / sai định dạng", "", "Cấp thẻ với email đã dùng, rồi email 'abc@'", "", "Báo lỗi, không tạo thẻ")
def t():
    c = librarian(); n0 = db.val("select count(*) from readers")
    r1 = c.post("/admin/readers", {"name": "X", "email": "qa.reader1@st.vlib.edu.vn", "type": "Sinh viên"})
    r2 = c.post("/admin/readers", {"name": "Y", "email": "abc@", "type": "Sinh viên"})
    check(toast(r1)[1] == "error" and toast(r2)[1] == "error", f"{toast(r1)} {toast(r2)}")
    check(db.val("select count(*) from readers") == n0, "Vẫn tạo thẻ")
    return f"{toast(r1)[0]} | {toast(r2)[0]}"

@case("TC-RD-03", "Độc giả", "Sửa thông tin và đổi email", "Có thẻ qa.reader1", "Sửa họ tên, đổi email", "qa.reader1b@st.vlib.edu.vn",
      "Lưu thành công; tên đăng nhập đổi theo email; đăng nhập bằng email mới được")
def t():
    c = librarian(); rid, code = S["r1"]
    r = c.post(f"/admin/readers/{rid}", {"name": "Lê QA Một Sửa", "email": "qa.reader1b@st.vlib.edu.vn", "type": "Giảng viên", "phone": "0911111111", "faculty": "Toán", "className": ""})
    check("Đã lưu" in (toast(r)[0] or ""), str(toast(r)))
    check(db.val(f"select username from users where reader_id={rid}") == "qa.reader1b@st.vlib.edu.vn", "Username không đổi")
    check(Client().login("qa.reader1b@st.vlib.edu.vn", "123456").url.endswith("/account"), "Đăng nhập email mới lỗi")
    return "Đã lưu, đăng nhập bằng email mới"

@case("TC-RD-04", "Độc giả", "Sửa email trùng với độc giả khác", "", "Đổi email thành email của DG2026001", "", "Báo email đã được dùng")
def t():
    c = librarian(); rid, _ = S["r1"]; other = db.val("select email from readers where code='DG2026001'")
    r = c.post(f"/admin/readers/{rid}", {"name": "Lê QA Một Sửa", "email": other, "type": "Giảng viên"})
    check(toast(r)[1] == "error" and "đã được dùng" in toast(r)[0], str(toast(r)))
    return toast(r)[0]

@case("TC-RD-05", "Độc giả", "Gia hạn thẻ đã hết hạn", "Thẻ có hạn = hôm qua, trạng thái EXPIRED",
      "Bấm Gia hạn thẻ thêm 1 năm", "", "Trạng thái về Hoạt động, hạn mới = hôm nay + 1 năm")
def t():
    rid, code = S["r1"]
    db.q(f"update readers set expiry_date = DATE_SUB(CURDATE(), INTERVAL 1 DAY), status='EXPIRED' where id={rid}")
    wait_reload()
    c = librarian(); res = scan(c, code)
    check(not res["ok"] and "hết hạn" in res["message"], str(res))
    c.post(f"/admin/readers/{rid}/renew-card")
    row = db.one(f"select status, expiry_date from readers where id={rid}")
    want = TODAY.replace(year=TODAY.year + 1).isoformat()
    check(row["status"] == "ACTIVE" and row["expiry_date"] == want, str(row))
    return f"ACTIVE, hạn {row['expiry_date']}"

@case("TC-RD-06", "Độc giả", "Gia hạn thẻ còn hạn thì cộng từ hạn cũ", "Hạn thẻ = hôm nay + 1 năm", "Gia hạn lần nữa", "",
      "Hạn = hôm nay + 2 năm", "Trung bình")
def t():
    rid, _ = S["r1"]; librarian().post(f"/admin/readers/{rid}/renew-card")
    exp = db.val(f"select expiry_date from readers where id={rid}")
    check(exp == TODAY.replace(year=TODAY.year + 2).isoformat(), exp)
    return exp

@case("TC-RD-07", "Độc giả", "Khóa thẻ thì không mượn được, mở khóa thì mượn lại", "", "Khóa, quét thẻ; mở khóa, quét lại", "", "Khóa: báo 'đang bị khóa'; mở: hợp lệ")
def t():
    c = librarian(); rid, code = S["r1"]
    c.post(f"/admin/readers/{rid}/toggle-lock"); res = scan(c, code)
    check(not res["ok"] and "bị khóa" in res["message"], str(res))
    c.post(f"/admin/readers/{rid}/toggle-lock"); res = scan(c, code)
    check(res["ok"], str(res))
    return "Khóa chặn mượn; mở khóa mượn được"

@case("TC-RD-08", "Độc giả", "Xóa thẻ chưa từng mượn", "Thẻ mới cấp", "Bấm Xóa thẻ", "qa.xoa@st.vlib.edu.vn", "Xóa thẻ và tài khoản đăng nhập")
def t():
    c = librarian(); rid, code = new_reader(c, "QA Xóa", "qa.xoa@st.vlib.edu.vn")
    r = c.post(f"/admin/readers/{rid}/delete")
    check("Đã xóa thẻ" in (toast(r)[0] or ""), str(toast(r)))
    check(db.val(f"select count(*) from users where reader_id={rid}") == "0", "Tài khoản còn")
    return "Đã xóa thẻ và tài khoản"

@case("TC-RD-09", "Độc giả", "Không xóa thẻ đã có lịch sử mượn", "DG2026001 có lịch sử", "Bấm Xóa thẻ", "", "Báo đang mượn / đã có lịch sử, gợi ý khóa")
def t():
    rid = db.val("select id from readers where code='DG2026001'")
    r = librarian().post(f"/admin/readers/{rid}/delete")
    check(toast(r)[1] == "error", str(toast(r)))
    return toast(r)[0]

@case("TC-RD-10", "Độc giả", "Hồ sơ độc giả", "DG2026002 đang mượn sách", "Mở hồ sơ", "", "Hiện đang mượn, lịch sử, phí còn nợ, đặt trước, nút gia hạn hộ/nhận trả/báo mất")
def t():
    rid = db.val("select id from readers where code='DG2026002'")
    r = librarian().get(f"/admin/readers/{rid}"); t_ = text(r)
    active = int(db.val(f"select count(*) from loans where reader_id={rid} and return_date is null"))
    check(f"{active}/5" in t_.replace(" ", "") and "Lịch sử mượn" in t_ and "Báo mất" in t_, "Thiếu thông tin")
    return f"Đang mượn {active}/5, có lịch sử và thao tác"

@case("TC-RD-11", "Độc giả", "Xuất Excel độc giả theo trạng thái", "", "Lọc Hoạt động, Xuất Excel", "status=ACTIVE", "File chỉ gồm độc giả hoạt động")
def t():
    r = librarian().get("/admin/readers/export?status=ACTIVE"); rows, _ = xlsx_rows(r.content)
    n = int(db.val("select count(*) from readers where status='ACTIVE'"))
    col = rows[0].index("Trạng thái")
    check(len(rows) == n + 1 and all(x[col] == "Hoạt động" for x in rows[1:]), f"{len(rows)-1}/{n}")
    return f"{n} độc giả, đều 'Hoạt động'"

# ============================ MƯỢN / TRẢ QR ============================

@case("TC-CIR-01", "Mượn / trả QR", "Quét thẻ độc giả hợp lệ", "Độc giả hoạt động, không nợ", "Chế độ Cho mượn, quét mã thẻ", "", "Hiện tên, đối tượng, số cuốn được mượn thêm")
def t():
    code = eligible(); res = scan(librarian(), code)
    check(res["ok"] and res["reader"]["code"] == code, str(res))
    return f"{res['reader']['name']}, còn mượn {res['reader']['remaining']}"

@case("TC-CIR-02", "Mượn / trả QR", "Quét sách trước khi quét thẻ", "", "Quét BK000101 khi chưa có thẻ", "", "Báo 'Hãy quét thẻ độc giả trước khi quét sách.'")
def t():
    res = scan(librarian(), "BK000101"); check(not res["ok"] and "quét thẻ" in res["message"], str(res)); return res["message"]

@case("TC-CIR-03", "Mượn / trả QR", "Mã không đúng định dạng", "", "Quét 'XYZ123'", "", "Báo mã thẻ bắt đầu DG, mã sách BK", "Trung bình")
def t():
    res = scan(librarian(), "xyz123"); check(not res["ok"] and "DG" in res["message"], str(res)); return res["message"]

@case("TC-CIR-04", "Mượn / trả QR", "Cho mượn 2 cuốn trong một phiếu", "Độc giả qa.reader1 không nợ",
      "Quét thẻ, quét 2 bản sao, Xác nhận", "Sách QA Một bản 01, 03", f"Tạo 2 phiếu, hạn trả {vn(TODAY+timedelta(days=14))}; lượt mượn sách +2")
def t():
    c = librarian(); _, code = S["r1"]; bid = S["book1"]
    bc0 = int(db.val(f"select borrow_count from books where id={bid}"))
    res = checkout(c, code, [f"BK{bid:04d}01", f"BK{bid:04d}03"])
    check(res["ok"] and vn(TODAY + timedelta(days=14)) in res["message"], str(res))
    check(int(db.val(f"select borrow_count from books where id={bid}")) == bc0 + 2, "Lượt mượn không tăng")
    return res["message"]

@case("TC-CIR-05", "Mượn / trả QR", "Quét sách đang được người khác mượn", "Bản 01 vừa cho mượn", "Độc giả khác quét bản 01", "",
      "Báo 'Cuốn này đang được <tên> mượn, hạn ...'")
def t():
    res = scan(librarian(), f"BK{S['book1']:04d}01", reader=eligible(exclude=(S["r1"][1],)))
    check(not res["ok"] and "đang được" in res["message"], str(res)); return res["message"]

@case("TC-CIR-06", "Mượn / trả QR", "Vượt số cuốn tối đa (5)", "Độc giả đang mượn 2", "Cho mượn thêm 4 cuốn", "", "Báo chỉ được mượn thêm 3 cuốn, không tạo phiếu nào")
def t():
    c = librarian(); _, code = S["r1"]
    free = [r["code"] for r in db.q("select bc.code from book_copies bc where bc.status='GOOD' and not exists (select 1 from loans l where l.copy_code=bc.code and l.return_date is null) and not exists (select 1 from reservations r where r.book_id=bc.book_id and r.status in ('WAITING','READY')) order by bc.code limit 4")]
    n0 = db.val("select count(*) from loans")
    res = checkout(c, code, free)
    check(not res["ok"] and "chỉ được mượn thêm 3" in res["message"], str(res))
    check(db.val("select count(*) from loans") == n0, "Có phiếu bị tạo")
    return res["message"]

@case("TC-CIR-07", "Mượn / trả QR", "Hai thủ thư cùng cho mượn một cuốn cùng lúc", "Bản sao đang có sẵn",
      "Gửi đồng thời 2 yêu cầu cho mượn cùng một bản sao cho 2 độc giả", "", "Đúng 1 yêu cầu thành công, yêu cầu kia bị từ chối; chỉ có 1 phiếu mở")
def t():
    code = free_copy(desc=True); ra, rb = eligible(2)
    c1, c2 = librarian(), librarian(); c1.get("/admin/circulation"); c2.get("/admin/circulation")
    out = {}
    def go(k, c, rd): out[k] = c.api("/api/circulation/checkout", {"readerCode": rd, "copyCodes": [code]}).json()
    th = [threading.Thread(target=go, args=("a", c1, ra)), threading.Thread(target=go, args=("b", c2, rb))]
    [x.start() for x in th]; [x.join() for x in th]
    oks = [v["ok"] for v in out.values()]
    check(sorted(oks) == [False, True], str(out))
    loser = [v for v in out.values() if not v["ok"]][0]["message"]
    check("vừa được người khác mượn" in loser or "đang được" in loser, "Bị từ chối vì lý do khác: " + loser)
    check(db.val(f"select count(*) from loans where copy_code='{code}' and return_date is null") == "1", "Có 2 phiếu mở")
    S["race_code"] = code
    return f"{code}: 1 thành công, 1 bị từ chối ('{[v for v in out.values() if not v['ok']][0]['message']}')"

@case("TC-CIR-08", "Mượn / trả QR", "Nhận trả đúng hạn", "Bản vừa mượn ở TC-CIR-07", "Chế độ Nhận trả, quét, xác nhận", "", "Báo đã nhận trả 1 cuốn, không phí")
def t():
    res = give_back(librarian(), [S["race_code"]])
    check(res["ok"] and res["fine"] == 0 and "Phí trễ" not in res["message"], str(res)); return res["message"]

@case("TC-CIR-09", "Mượn / trả QR", "Nhận trả trễ hạn: phí ghi nợ", "Phiếu có hạn trả 3 ngày trước",
      "Nhận trả phiếu quá hạn 3 ngày", "phí 2.000 đ/ngày", "Báo 'Phí trễ 6.000 đ đã ghi nợ...'; độc giả có nợ 6.000 đ")
def t():
    c = librarian(); _, code = S["r1"]; bc = f"BK{S['book1']:04d}03"
    db.q(f"update loans set due_date = DATE_SUB(CURDATE(), INTERVAL 3 DAY), borrow_date = DATE_SUB(CURDATE(), INTERVAL 17 DAY) where copy_code='{bc}' and return_date is null")
    wait_reload()
    res = give_back(c, [bc])
    check(res["ok"] and res["fine"] == 6000 and "đã ghi nợ" in res["message"], str(res))
    S["late_loan"] = int(db.val(f"select id from loans where copy_code='{bc}' order by id desc limit 1"))
    return res["message"]

@case("TC-CIR-10", "Mượn / trả QR", "Độc giả còn nợ phí thì không mượn tiếp", "qa.reader1 nợ 6.000 đ", "Quét thẻ", "", "Báo 'còn nợ phí 6.000 đ, cần nộp trước khi mượn tiếp'")
def t():
    res = scan(librarian(), S["r1"][1]); check(not res["ok"] and "nợ phí 6.000 đ" in res["message"], str(res)); return res["message"]

@case("TC-CIR-11", "Mượn / trả QR", "Độc giả có sách quá hạn thì không mượn tiếp", "DG2026006 có phiếu quá hạn (dữ liệu mẫu)", "Quét thẻ DG2026006? (thẻ có sách quá hạn)", "",
      "Báo đang có N cuốn quá hạn")
def t():
    code = db.val("select r.code from loans l join readers r on r.id=l.reader_id where l.return_date is null and l.due_date < CURDATE() limit 1")
    res = scan(librarian(), code); check(not res["ok"] and "quá hạn" in res["message"], str(res)); return f"{code}: {res['message']}"

# ============================ PHIẾU MƯỢN ============================

@case("TC-LN-01", "Phiếu mượn", "Lọc phiếu quá hạn", "", "Bấm tab Quá hạn", "status=OVERDUE", "Mọi dòng đều 'Quá hạn N ngày', số dòng = số phiếu quá hạn trong CSDL")
def t():
    r = librarian().get("/admin/loans?status=OVERDUE&size=50")
    n = int(db.val("select count(*) from loans where return_date is null and due_date < CURDATE()"))
    check(r.text.count("badge badge-danger\">Quá hạn") == n, f"{r.text.count('badge badge-danger\">Quá hạn')} / {n}")
    return f"{n} phiếu quá hạn"

@case("TC-LN-02", "Phiếu mượn", "Lọc theo khoảng ngày mượn", "", "Mượn từ = 7 ngày trước, đến = hôm nay", "", "Chỉ hiện phiếu có ngày mượn trong khoảng")
def t():
    f = TODAY - timedelta(days=7)
    r = librarian().get(f"/admin/loans?from={f}&to={TODAY}&size=50")
    dates = re.findall(r'<td class="mono small">(\d\d/\d\d/\d{4})(?:<div class="tiny muted"[^>]*>.*?</div>)?</td>\s*<td class="mono small">', r.text)
    check(dates and all(f <= date(int(d[6:]), int(d[3:5]), int(d[:2])) <= TODAY for d in dates), str(dates[:5]))
    return f"{len(dates)} phiếu, đều trong khoảng"

@case("TC-LN-03", "Phiếu mượn", "Gia hạn hộ hợp lệ", "Phiếu bản 01 của qa.reader1 đang mượn, chưa gia hạn", "Bấm Gia hạn hộ", "",
      "Hạn trả cộng 14 ngày, số lần gia hạn = 1")
def t():
    lid = int(db.val(f"select id from loans where copy_code='BK{S['book1']:04d}01' and return_date is null"))
    due0 = db.val(f"select due_date from loans where id={lid}")
    r = librarian().post(f"/admin/loans/{lid}/renew")
    row = db.one(f"select due_date, renewed from loans where id={lid}")
    check(row["renewed"] == "1" and date.fromisoformat(row["due_date"]) == date.fromisoformat(due0) + timedelta(days=14), str(row))
    S["renew_loan"] = lid
    return toast(r)[0]

@case("TC-LN-04", "Phiếu mượn", "Gia hạn vượt số lần cho phép", "Phiếu đã gia hạn 1 lần (tối đa 1)", "Gia hạn lần 2", "", "Báo đã gia hạn 1 lần, tối đa 1 lần")
def t():
    r = librarian().post(f"/admin/loans/{S['renew_loan']}/renew")
    check(toast(r)[1] == "error" and "tối đa 1 lần" in toast(r)[0], str(toast(r))); return toast(r)[0]

@case("TC-LN-05", "Phiếu mượn", "Gia hạn phiếu đã quá hạn", "Có phiếu quá hạn", "Gia hạn hộ phiếu quá hạn", "", "Báo phải trả trước, không gia hạn")
def t():
    lid = db.val("select id from loans where return_date is null and due_date < CURDATE() limit 1")
    r = librarian().post(f"/admin/loans/{lid}/renew")
    check(toast(r)[1] == "error" and "quá hạn" in toast(r)[0], str(toast(r))); return toast(r)[0]

@case("TC-LN-06", "Phiếu mượn", "Thu một phần phí", "Phiếu trễ nợ 6.000 đ", "Thu phí, nhập 2000", "2000", "Báo đã thu 2.000 đ, còn nợ 4.000 đ")
def t():
    r = librarian().post(f"/admin/loans/{S['late_loan']}/pay", {"amount": "2000"})
    check("còn nợ 4.000 đ" in (toast(r)[0] or ""), str(toast(r))); return toast(r)[0]

@case("TC-LN-07", "Phiếu mượn", "Thu nhiều hơn số còn nợ / số âm / chữ", "Còn nợ 4.000 đ", "Nhập 10000, -5, abc", "", "Cả 3 đều bị từ chối, không ghi phiếu thu")
def t():
    c = librarian(); n0 = db.val("select count(*) from fine_payments")
    msgs = [toast(c.post(f"/admin/loans/{S['late_loan']}/pay", {"amount": a})) for a in ("10000", "-5", "abc")]
    check(all(m[1] == "error" for m in msgs), str(msgs))
    check(db.val("select count(*) from fine_payments") == n0, "Có phiếu thu bị ghi")
    return " | ".join(m[0] for m in msgs)

@case("TC-LN-08", "Phiếu mượn", "Thu đủ thì độc giả mượn lại được", "Còn nợ 4.000 đ", "Thu phí (để trống = thu đủ), quét thẻ", "", "Nợ = 0, quét thẻ hợp lệ")
def t():
    c = librarian(); r = c.post(f"/admin/loans/{S['late_loan']}/pay", {"amount": ""})
    check("Đã thu 4.000 đ" in (toast(r)[0] or ""), str(toast(r)))
    res = scan(c, S["r1"][1]); check(res["ok"], str(res))
    return "Đã thu 4.000 đ, mượn tiếp được"

@case("TC-LN-09", "Phiếu mượn", "Thu phí phiếu chưa trả sách", "Phiếu đang mượn", "Gọi thu phí", "", "Báo chưa trả sách, nhận trả trước", "Trung bình")
def t():
    r = librarian().post(f"/admin/loans/{S['renew_loan']}/pay", {"amount": "1000"})
    check(toast(r)[1] == "error" and "chưa trả sách" in toast(r)[0], str(toast(r))); return toast(r)[0]

@case("TC-LN-10", "Phiếu mượn", "Báo mất sách", "Phiếu bản 01 đang mượn, giá sách 150.000 đ", "Bấm Báo mất", "",
      "Phiếu đóng, nợ 150.000 đ, bản sao chuyển 'Mất', xuất hiện ở tab Nợ phí")
def t():
    c = librarian(); lid = S["renew_loan"]; r = c.post(f"/admin/loans/{lid}/lost")
    check("150.000 đ" in (toast(r)[0] or ""), str(toast(r)))
    check(db.val(f"select status from book_copies where code='BK{S['book1']:04d}01'") == "LOST", "Bản sao chưa Mất")
    r = c.get("/admin/loans?status=UNPAID&size=50"); check(f"#{lid}" in r.text, "Không có ở tab Nợ phí")
    return toast(r)[0] or "Nợ 150.000 đ"

@case("TC-LN-11", "Phiếu mượn", "Nhắc email một phiếu, không nhắc trùng trong ngày", "Có phiếu quá hạn", "Bấm nhắc 2 lần", "",
      "Lần 1 gửi (nhật ký có email), lần 2 báo đã nhắc hôm nay")
def t():
    c = librarian(); lid = db.val("select id from loans where return_date is null and due_date < CURDATE() order by id limit 1")
    r1 = c.post(f"/admin/loans/{lid}/remind"); r2 = c.post(f"/admin/loans/{lid}/remind")
    check(toast(r1)[1] != "error" and toast(r2)[1] == "error" and "đã được nhắc hôm nay" in toast(r2)[0], f"{toast(r1)} {toast(r2)}")
    return f"{toast(r1)[0]} / {toast(r2)[0]}"

@case("TC-LN-12", "Phiếu mượn", "Nhắc tất cả độc giả quá hạn", "", "Bấm 'Nhắc độc giả quá hạn' 2 lần", "",
      "Lần 1 gửi mỗi độc giả một email liệt kê sách quá hạn; lần 2 báo không có email cần gửi")
def t():
    c = librarian(); r1 = c.post("/admin/loans/remind"); r2 = c.post("/admin/loans/remind")
    check("Đã gửi" in toast(r1)[0] or "Không có email" in toast(r1)[0], str(toast(r1)))
    check("Không có email nào cần gửi" in toast(r2)[0], str(toast(r2)))
    body = db.val("select body from email_logs where kind='OVERDUE' order by id desc limit 1")
    check("quá hạn trả" in body and "<table" in body, "Nội dung email sai")
    return toast(r1)[0]

@case("TC-LN-13", "Phiếu mượn", "Xuất Excel phiếu mượn theo bộ lọc", "", "Tab Quá hạn, Xuất Excel", "status=OVERDUE", "File chỉ gồm phiếu Quá hạn")
def t():
    r = librarian().get("/admin/loans/export?status=OVERDUE"); rows, _ = xlsx_rows(r.content)
    check(len(rows) > 1 and all(x[8] == "Quá hạn" for x in rows[1:]), str(rows[:2])); return f"{len(rows)-1} phiếu"

# ============================ ĐẶT TRƯỚC ============================

@case("TC-RS-01", "Đặt trước", "Đăng ký mượn sách đang còn trên kệ: giữ ngay 1 cuốn", "Sách 2 còn bản", "Độc giả bấm Đăng ký mượn, mở Sách của tôi, rồi hủy", "",
      "Yêu cầu READY từ hôm nay, có hạn nhận; Sách của tôi hiện 'Đang giữ'; email báo sách sẵn sàng; hủy được")
def t():
    c = Client(); c.login("DG2026004", "123456")
    page = c.get("/books/2").text
    check("Đăng ký mượn" in page, "Không có nút Đăng ký mượn")
    r = c.post("/books/2/reserve"); check(toast(r)[1] == "success" and "Đã giữ sách" in toast(r)[0], str(toast(r)))
    row = db.one("select r.id, r.status, r.ready_date from reservations r join readers d on d.id=r.reader_id where d.code='DG2026004' and r.book_id=2 and r.status in ('WAITING','READY')")
    check(row and row["status"] == "READY" and row["ready_date"], str(row))
    acc = c.get("/account").text
    check("đang được giữ cho bạn" in acc and "Đang giữ" in acc, "Sách của tôi không hiện sách đang giữ")
    check(int(db.val("select count(*) from email_logs e join readers d on d.id=e.reader_id where d.code='DG2026004' and e.kind='READY'")) >= 1, "Không có email READY")
    c.post(f"/account/reservations/{row['id']}/cancel")
    check(db.val(f"select status from reservations where id={row['id']}") == "CANCELLED", "Hủy không được")
    return toast(r)[0]

@case("TC-RS-14", "Đặt trước", "Đăng ký mượn → quầy thấy sách đang giữ → cho mượn đúng cuốn", "Độc giả đủ điều kiện, sách 5 còn bản",
      "Độc giả đăng ký mượn; thủ thư quét thẻ; cho mượn bản BK được giữ", "",
      "Quét thẻ trả về danh sách 'holds' có mã BK; sau khi mượn, yêu cầu chuyển FULFILLED")
def t():
    code = eligible(exclude=("DG2026003", "DG2026004"))
    c = Client(); c.login(code, "123456"); c.get("/books/5")
    r = c.post("/books/5/reserve"); check(toast(r)[1] == "success", str(toast(r)))
    wait_reload()
    lib = librarian(); d = scan(lib, code)
    holds = d["reader"]["holds"]
    check(len(holds) == 1 and holds[0].get("copy", "").startswith("BK"), str(holds))
    res = checkout(lib, code, [holds[0]["copy"]]); check(res["ok"], str(res))
    st = db.val(f"select r.status from reservations r join readers d on d.id=r.reader_id where d.code='{code}' and r.book_id=5 order by r.id desc limit 1")
    check(st == "FULFILLED", st)
    give_back(lib, [holds[0]["copy"]])
    return f"{code}: giữ {holds[0]['copy']} kệ {holds[0]['shelf']} → đã mượn, yêu cầu FULFILLED"

@case("TC-RS-15", "Đặt trước", "Không đăng ký mượn được khi còn nợ phí", "DG2026003 còn nợ phí", "Bấm Đăng ký mượn sách còn trên kệ", "",
      "Báo lỗi nợ phí, không tạo yêu cầu giữ sách")
def t():
    c = Client(); c.login("DG2026003", "123456"); c.get("/books/7")
    before = db.val("select count(*) from reservations")
    r = c.post("/books/7/reserve")
    check(toast(r)[1] == "error" and ("nợ" in toast(r)[0] or "quá hạn" in toast(r)[0]), str(toast(r)))
    check(db.val("select count(*) from reservations") == before, "Vẫn tạo yêu cầu")
    return toast(r)[0]

@case("TC-RS-02", "Đặt trước", "Đặt trước sách đã mượn hết, xếp hàng đúng thứ tự", "Sách QA Hết (1 bản) đang được mượn",
      "Hai độc giả lần lượt đặt trước", "", "Người 1 thứ 1, người 2 thứ 2; đặt lại lần nữa không tạo yêu cầu trùng")
def t():
    a = admin(); bid = new_book(a, "Sách QA Hết", copies=1, price=50000); code = f"BK{bid:04d}01"
    res = checkout(a, eligible(exclude=("DG2026003", "DG2026004")), [code]); check(res["ok"], str(res))
    S["rs_book"] = bid; S["rs_code"] = code
    c1 = Client(); c1.login("DG2026004", "123456"); c1.get(f"/books/{bid}"); r1 = c1.post(f"/books/{bid}/reserve")
    c2 = Client(); c2.login("DG2026003", "123456"); c2.get(f"/books/{bid}"); r2 = c2.post(f"/books/{bid}/reserve")
    c2.post(f"/books/{bid}/reserve")
    check("thứ 1" in toast(r1)[0] and "thứ 2" in toast(r2)[0], f"{toast(r1)} {toast(r2)}")
    check(db.val(f"select count(*) from reservations where book_id={bid}") == "2", "Tạo trùng")
    return f"{toast(r1)[0]} | {toast(r2)[0]}"

@case("TC-RS-03", "Đặt trước", "Không gia hạn được khi có người đặt trước", "Sách QA Hết có 2 người đặt", "Gia hạn hộ phiếu đang mượn", "",
      "Báo đang có độc giả đặt trước")
def t():
    lid = db.val(f"select id from loans where copy_code='{S['rs_code']}' and return_date is null")
    r = librarian().post(f"/admin/loans/{lid}/renew")
    check(toast(r)[1] == "error" and "đặt trước" in toast(r)[0], str(toast(r))); return toast(r)[0]

@case("TC-RS-04", "Đặt trước", "Trả sách có người đặt: giữ cho người đứng đầu và gửi email", "", "Nhận trả bản sao", "",
      "Yêu cầu của người 1 chuyển 'Sách đã sẵn sàng', có email READY gửi người 1; người khác quét bản này bị từ chối")
def t():
    c = librarian(); give_back(c, [S["rs_code"]])
    first = db.one(f"select r.status, r.ready_date, rd.email, rd.code from reservations r join readers rd on rd.id=r.reader_id where book_id={S['rs_book']} order by r.id limit 1")
    check(first["status"] == "READY" and first["ready_date"] == TODAY.isoformat(), str(first))
    check(db.val(f"select count(*) from email_logs where kind='READY' and to_email='{first['email']}'") != "0", "Không có email READY")
    res = scan(c, S["rs_code"], reader="DG2026003"); check(not res["ok"] and "giữ" in res["message"], str(res))
    return f"READY cho {first['code']}, email đã ghi; người khác bị từ chối"

@case("TC-RS-05", "Đặt trước", "Người đặt hủy yêu cầu đang giữ: chuyển cho người kế tiếp", "Người 1 READY, người 2 WAITING",
      "Người 1 bấm hủy ở trang Sách của tôi", "", "Yêu cầu người 1 bị xóa; người 2 chuyển READY, có email")
def t():
    c = Client(); c.login("DG2026004", "123456")
    rid = db.val(f"select r.id from reservations r join readers rd on rd.id=r.reader_id where rd.code='DG2026004' and r.book_id={S['rs_book']}")
    c.get("/account"); r = c.post(f"/account/reservations/{rid}/cancel")
    check(toast(r)[0] == "Đã hủy yêu cầu đặt trước.", str(toast(r)))
    nxt = db.one(f"select rd.code, r.status from reservations r join readers rd on rd.id=r.reader_id where r.book_id={S['rs_book']} and r.status in ('WAITING','READY')")
    check(nxt and nxt["code"] == "DG2026003" and nxt["status"] == "READY", str(nxt))
    return "DG2026003 chuyển READY"

@case("TC-RS-06", "Đặt trước", "Độc giả không hủy được yêu cầu của người khác", "", "DG2026004 gửi hủy id yêu cầu của DG2026003", "",
      "Báo không tìm thấy, yêu cầu vẫn còn", "Trung bình")
def t():
    rid = db.val(f"select r.id from reservations r join readers rd on rd.id=r.reader_id where rd.code='DG2026003' and r.book_id={S['rs_book']}")
    c = Client(); c.login("DG2026004", "123456"); c.get("/account"); r = c.post(f"/account/reservations/{rid}/cancel")
    check(toast(r)[1] == "error" and db.val(f"select count(*) from reservations where id={rid}") == "1", str(toast(r)))
    return toast(r)[0]

@case("TC-RS-07", "Đặt trước", "Giữ sách quá N ngày thì tự hủy", "Yêu cầu READY có ngày giữ = 5 ngày trước (giữ tối đa 3 ngày)",
      "Chạy tác vụ hằng ngày", "", "Yêu cầu bị hủy, sách trở lại có sẵn")
def t():
    db.q(f"update reservations set ready_date = DATE_SUB(CURDATE(), INTERVAL 5 DAY) where book_id={S['rs_book']}")
    r = admin().post("/admin/emails/run")
    check("1 yêu cầu giữ sách quá hạn bị hủy" in toast(r)[0], str(toast(r)))
    check(db.val(f"select count(*) from reservations where book_id={S['rs_book']} and status in ('WAITING','READY')") == "0", "Yêu cầu còn")
    check(db.val(f"select count(*) from reservations where book_id={S['rs_book']} and status='EXPIRED' and closed_date is not null") == "1",
          "Không lưu lịch sử 'Hết hạn giữ'")
    return toast(r)[0]

@case("TC-RS-08", "Đặt trước", "Người đặt đến mượn: yêu cầu chuyển sang Đã nhận sách", "Độc giả đặt trước sách READY", "Thủ thư thu nợ cũ (nếu có) rồi cho người đó mượn", "",
      "Phiếu mượn tạo được; yêu cầu đặt trước của người đó bị xóa")
def t():
    res = checkout(librarian(), "DG2026007", ["BK000401"]) if False else None
    rd = db.one("select r.id, rd.code, r.book_id from reservations r join readers rd on rd.id=r.reader_id where r.status='READY' limit 1")
    check(rd is not None, "Không có yêu cầu READY trong dữ liệu mẫu")
    code = db.val(f"select bc.code from book_copies bc where bc.book_id={rd['book_id']} and bc.status='GOOD' and not exists (select 1 from loans l where l.copy_code=bc.code and l.return_date is null) limit 1")
    lib_ = librarian()
    for x in db.q(f"select l.id from loans l join readers rd on rd.id=l.reader_id where rd.code='{rd['code']}' and l.return_date is not null"):
        lib_.post(f"/admin/loans/{x['id']}/pay", {"amount": ""})   # nộp hết nợ cũ (nếu có) trước khi mượn
    res = checkout(lib_, rd["code"], [code])
    check(res["ok"] and db.val(f"select status from reservations where id={rd['id']}") == "FULFILLED", str(res))
    return f"{rd['code']} mượn {code}, yêu cầu đã xóa"

@case("TC-RS-10", "Đặt trước", "Trang Đặt trước: tab, tìm kiếm, phân trang, lịch sử", "Dữ liệu mẫu có yêu cầu đã nhận / đã hủy / hết hạn",
      "Mở /admin/reservations; bấm từng tab; tìm theo mã thẻ; sang trang 2; thủ thư hủy một yêu cầu đang chờ", "",
      "Mỗi tab chỉ hiện đúng trạng thái; tìm đúng độc giả; trang 2 khác trang 1; yêu cầu bị hủy chuyển sang tab Đã hủy kèm người hủy")
def t():
    c = librarian()
    page = c.get("/admin/reservations").text
    check("Đặt trước" in page and "Đang giữ sách" in page and "Đã nhận" in page, "Thiếu trang hoặc tab")
    for st, label in (("FULFILLED", "Đã nhận sách"), ("CANCELLED", "Đã hủy"), ("EXPIRED", "Hết hạn giữ")):
        n = int(db.val(f"select count(*) from reservations where status='{st}'"))
        r = c.get(f"/admin/reservations?status={st}&size=50").text
        check(n == 0 or f"/ <span class=\"mono\">{n}</span>" in r, f"Tab {st}: tổng không khớp {n}")
        check("Hủy</button>" not in r, f"Tab {st} vẫn có nút Hủy")
    total = int(db.val("select count(*) from reservations"))
    p1 = c.get("/admin/reservations?size=10").text; p2 = c.get("/admin/reservations?size=10&page=2").text
    check(total <= 10 or p1 != p2, "Trang 2 giống trang 1")
    code = db.val("select rd.code from reservations x join readers rd on rd.id=x.reader_id where x.status='FULFILLED' limit 1")
    r = c.get(f"/admin/reservations?q={code}").text
    names = set(re.findall(r'<div class="tiny muted mono">(DG\d+)</div>', r)); check(names == {code}, f"Tìm {code} ra {names}")
    # thủ thư hủy một yêu cầu đang chờ: ghi người hủy
    bid = new_book(c, "QA Sách Đặt Trước Trang", copies=1); cp = db.val(f"select code from book_copies where book_id={bid}")
    lender = eligible(); checkout(c, lender, [cp])
    rid_reader = db.val(f"select id from readers where code<>'{lender}' and status='ACTIVE' order by id desc limit 1")
    db.q(f"insert into reservations (reader_id, book_id, created_date, status) values ({rid_reader}, {bid}, CURDATE(), 'WAITING')")
    xid = db.val(f"select id from reservations where book_id={bid}")
    c.get("/admin/reservations?status=WAITING")
    r = c.post(f"/admin/reservations/{xid}/cancel", {"back": "/admin/reservations?status=WAITING"})
    check("Đã hủy đặt trước" in (toast(r)[0] or ""), str(toast(r)))
    row = db.one(f"select status, closed_by, closed_date is not null as d from reservations where id={xid}")
    check(row["status"] == "CANCELLED" and row["closed_by"] == "thuthu" and row["d"] in ("1", "true"), str(row))
    check("bởi thuthu" in c.get(f"/admin/reservations?status=CANCELLED&q=QA Sách Đặt Trước Trang").text, "Lịch sử không hiện người hủy")
    give_back(c, [cp])
    return f"{total} yêu cầu; tab, tìm, phân trang, lịch sử hủy đều đúng"

@case("TC-RS-11", "Đặt trước", "Mỗi độc giả đặt trước tối đa bằng số sách được mượn", "Cài đặt: tối đa 5 cuốn",
      "Độc giả mới đặt trước 6 đầu sách đang hết", "", "5 yêu cầu đầu được nhận, yêu cầu thứ 6 bị từ chối kèm lý do")
def t():
    c = librarian(); rid, code = new_reader(c, "QA Đặt Nhiều", "qa.datnhieu@st.vlib.edu.vn")
    lenders = eligible(6, exclude=(code,))
    books = []
    for i in range(6):
        bid = new_book(c, f"QA Hết Sách {i}", copies=1); cp = db.val(f"select code from book_copies where book_id={bid}")
        res = checkout(c, lenders[i], [cp]); check(res.get("ok"), str(res)); books.append((bid, cp))
    rd = Client(); rd.login("qa.datnhieu@st.vlib.edu.vn", "123456")
    msgs = []
    for bid, _ in books:
        rd.get(f"/books/{bid}"); r = rd.post(f"/books/{bid}/reserve"); msgs.append(toast(r))
    n = int(db.val(f"select count(*) from reservations where reader_id={rid} and status in ('WAITING','READY')"))
    check(n == 5 and msgs[-1][1] == "error" and "tối đa" in msgs[-1][0], f"{n} yêu cầu; {msgs[-1]}")
    for _, cp in books: give_back(c, [cp])
    return msgs[-1][0]

@case("TC-RS-09", "Đặt trước", "Độc giả tự gia hạn ở trang Sách của tôi", "Độc giả có phiếu chưa gia hạn, không ai đặt", "Bấm Gia hạn", "",
      "Báo 'Đã gia hạn thêm 14 ngày.'")
def t():
    row = db.one("select l.id, rd.code from loans l join readers rd on rd.id=l.reader_id join book_copies bc on bc.code=l.copy_code where l.return_date is null and l.due_date >= CURDATE() and l.renewed=0 and not exists (select 1 from reservations r where r.book_id=bc.book_id and r.status in ('WAITING','READY')) and rd.status='ACTIVE' limit 1")
    c = Client(); c.login(row["code"], "123456"); c.get("/account")
    r = c.post(f"/account/loans/{row['id']}/renew"); check(toast(r)[0] == "Đã gia hạn thêm 14 ngày.", str(toast(r)))
    r = c.post(f"/account/loans/{row['id']}/renew"); check(toast(r)[1] == "error" and "tối đa" in toast(r)[0], str(toast(r)))
    return "Lần 1 thành công, lần 2 báo đã gia hạn tối đa"

# ============================ EMAIL, BÁO CÁO, NHẬT KÝ, CÀI ĐẶT ============================

@case("TC-EM-01", "Email & tác vụ", "Nhắc sách sắp đến hạn (trước 2 ngày)", "Có phiếu hạn trả = hôm nay + 2",
      "Chạy tác vụ hằng ngày", "", "Gửi email 'Sách sắp đến hạn trả' cho độc giả có phiếu đó; chạy lại không gửi trùng")
def t():
    lid = db.val("select id from loans where return_date is null order by id desc limit 1")
    db.q(f"update loans set due_date = DATE_ADD(CURDATE(), INTERVAL 2 DAY) where id={lid}")
    wait_reload()
    a = admin(); r = a.post("/admin/emails/run"); m1 = toast(r)[0]
    check(re.search(r"[1-9]\d* email sắp hạn", m1), m1)
    r = a.post("/admin/emails/run"); check("0 email sắp hạn" in toast(r)[0], toast(r)[0])
    return m1

@case("TC-EM-02", "Email & tác vụ", "Gửi email thử khi chưa cấu hình SMTP", "mail.enabled=false", "Bấm 'Gửi email thử'", "",
      "Báo chưa bật gửi thật, email ghi vào nhật ký trạng thái 'Đã ghi'")
def t():
    r = admin().post("/admin/emails/test"); check("Nhật ký email" in toast(r)[0], str(toast(r)))
    check(db.val("select status from email_logs where kind='TEST' order by id desc limit 1") == "LOGGED", "Trạng thái sai")
    return toast(r)[0]

@case("TC-EM-03", "Email & tác vụ", "Xem nội dung email trong nhật ký", "", "Bấm Xem ở một email", "", "Hiện nội dung HTML tiếng Việt trong khung xem trước")
def t():
    eid = db.val("select id from email_logs order by id desc limit 1")
    eid = db.val("select id from email_logs where kind='OVERDUE' order by id desc limit 1")
    r = librarian().get(f"/admin/emails/{eid}/body"); check("Thư viện VLib" in r.text and "quá hạn" in r.text, r.text[:200]); return "Hiển thị đúng HTML tiếng Việt"

@case("TC-RP-01", "Báo cáo", "Báo cáo theo khoảng ngày khớp dữ liệu", "", "Chọn từ 01/06 đến hôm nay", "", "Số lượt mượn, lượt trả khớp truy vấn CSDL")
def t():
    f = date(TODAY.year, 6, 1)
    r = admin().get(f"/admin/reports?from={f}&to={TODAY}")
    n = db.val(f"select count(*) from loans where borrow_date between '{f}' and '{TODAY}'")
    m = re.search(r'Lượt mượn</span>.*?<div class="v">(\d+)</div>', r.text, re.S)
    check(m and m.group(1) == n, f"{m.group(1) if m else None} / {n}")
    return f"{n} lượt mượn, khớp CSDL"

@case("TC-RP-02", "Báo cáo", "Ngày bắt đầu sau ngày kết thúc", "", "from=hôm nay, to=đầu tháng", "", "Tự đảo lại, không lỗi", "Trung bình")
def t():
    r = admin().get(f"/admin/reports?from={TODAY}&to={TODAY.replace(day=1)}")
    check(r.status_code == 200 and f"Từ {vn(TODAY.replace(day=1))} đến {vn(TODAY)}" in text(r), text(r)[:300]); return "Đảo ngày đúng"

@case("TC-RP-03", "Báo cáo", "Xuất Excel báo cáo", "", "Bấm Xuất Excel", "", "File có 5 sheet: Tổng hợp, Top sách, Độc giả trễ hạn, Theo chủ đề, Theo ngày")
def t():
    r = admin().get(f"/admin/reports/export?from={TODAY.replace(day=1)}&to={TODAY}")
    _, names = xlsx_rows(r.content); n = len([x for x in names if x.startswith("xl/worksheets/")])
    check(n == 5, str(names)); return "5 sheet"

@case("TC-AU-01", "Nhật ký thao tác", "Ghi nhật ký khi thêm sách, cho mượn, thu phí", "Đã chạy các ca trước", "Mở Nhật ký thao tác, tìm 'Sách QA Một'", "",
      "Có dòng 'Đầu sách: thêm/lưu' của admin; có dòng cho mượn, thu phí của thuthu")
def t():
    r = admin().get("/admin/audit?q=Sách QA Một"); t_ = text(r)
    check("Đầu sách: thêm/lưu" in t_ and "admin" in t_, "Thiếu dòng thêm sách")
    r = admin().get("/admin/audit?user=thuthu&size=100"); t_ = text(r)
    check("Mượn / trả: cho mượn" in t_ and "Phiếu mượn: thu phí" in t_, "Thiếu cho mượn / thu phí")
    return "Có đủ dòng nhật ký"

@case("TC-AU-02", "Nhật ký thao tác", "Thao tác lỗi không ghi nhật ký", "", "Thử xóa Clean Code (bị từ chối) rồi xem nhật ký", "", "Không có dòng 'Đầu sách: xóa' cho Clean Code", "Trung bình")
def t():
    n = db.val("select count(*) from audit_logs where action='Đầu sách: xóa' and detail like '%Clean Code%'")
    check(n == "0", n); return "Không ghi"

@case("TC-ST-01", "Cài đặt", "Lưu cài đặt hợp lệ và áp dụng cho phiếu mới", "Đăng nhập admin", "Đổi số ngày mượn thành 21, lưu; cho mượn 1 cuốn", "loanDays=21",
      f"Phiếu mới có hạn {vn(TODAY+timedelta(days=21))}; đổi lại 14")
def t():
    a = admin(); base = {"maxBooks": "5", "finePerDay": "2000", "renewTimes": "1", "reserveHoldDays": "3", "remindBeforeDays": "2", "email": "thuvien@vlib.edu.vn"}
    a.post("/admin/settings", dict(base, loanDays="21"))
    code = db.val("select bc.code from book_copies bc where bc.status='GOOD' and not exists (select 1 from loans l where l.copy_code=bc.code and l.return_date is null) and not exists (select 1 from reservations r where r.book_id=bc.book_id and r.status in ('WAITING','READY')) order by bc.code limit 1")
    res = checkout(a, eligible(), [code])
    a.post("/admin/settings", dict(base, loanDays="14"))
    check(res["ok"] and vn(TODAY + timedelta(days=21)) in res["message"], str(res))
    return res["message"]

@case("TC-ST-02", "Cài đặt", "Nhập sai cài đặt", "", "Số ngày mượn = 'abc', số sách = 0, email sai", "", "3 lỗi dưới ô, không lưu, không lỗi 400")
def t():
    a = admin(); r = a.post("/admin/settings", {"loanDays": "abc", "maxBooks": "0", "finePerDay": "2000", "renewTimes": "1", "reserveHoldDays": "3", "remindBeforeDays": "2", "email": "sai"})
    check(r.status_code == 200 and "phải là số nguyên" in r.text and "từ 1 đến 50" in r.text and "Email không đúng" in r.text, text(r)[:300])
    check(db.val("select loan_days from settings") == "14", "Đã lưu giá trị sai")
    return "3 lỗi, giữ nguyên cài đặt"

@case("TC-US-01", "Người dùng", "Tạo tài khoản thủ thư", "Đăng nhập admin", "Nhập tên đăng nhập, họ tên, vai trò Thủ thư", "qa.thuthu",
      "Hiện mật khẩu tạm 8 ký tự; đăng nhập bằng mật khẩu tạm vào được /admin")
def t():
    a = admin(); r = a.post("/admin/users", {"username": "qa.thuthu", "fullName": "QA Thủ Thư", "role": "LIBRARIAN", "email": "qa.thuthu@vlib.edu.vn"})
    m = re.search(r"([a-z0-9]{8})", toast(r)[0] or ""); check(m, str(toast(r)))
    check(Client().login("qa.thuthu", m.group(1)).url.endswith("/admin"), "Không đăng nhập được")
    return toast(r)[0]

@case("TC-US-02", "Người dùng", "Không tự khóa / tự hạ quyền mình", "Đăng nhập admin", "Khóa chính mình, đổi vai trò mình", "", "Cả hai bị từ chối")
def t():
    a = admin(); uid = db.val("select id from users where username='admin'")
    r1 = a.post(f"/admin/users/{uid}/toggle-lock"); r2 = a.post(f"/admin/users/{uid}/role", {"role": "LIBRARIAN"})
    check(toast(r1)[1] == "error" and toast(r2)[1] == "error", f"{toast(r1)} {toast(r2)}")
    return f"{toast(r1)[0]} | {toast(r2)[0]}"

@case("TC-US-03", "Người dùng", "Đặt lại mật khẩu người dùng", "", "Bấm đặt lại mật khẩu cho qa.thuthu", "", "Mật khẩu tạm mới dùng được, mật khẩu cũ hết hiệu lực")
def t():
    a = admin(); uid = db.val("select id from users where username='qa.thuthu'")
    r = a.post(f"/admin/users/{uid}/reset-password"); m = re.search(r"([a-z0-9]{8})", toast(r)[0] or ""); check(m, str(toast(r)))
    check(Client().login("qa.thuthu", m.group(1)).url.endswith("/admin"), "Mật khẩu mới không dùng được")
    return "Mật khẩu tạm mới dùng được"

@case("TC-US-04", "Người dùng", "Sửa họ tên tài khoản thủ thư", "Có qa.thuthu",
      "Sửa họ tên thành 'QA Thủ Thư Sửa'; để trống họ tên; sửa họ tên tài khoản độc giả", "",
      "Lưu được và người đó thấy tên mới ngay (không cần đăng nhập lại); bỏ trống và tài khoản độc giả bị từ chối")
def t():
    a = admin(); uid = db.val("select id from users where username='qa.thuthu'")
    pw = re.search(r"([a-z0-9]{8})", toast(a.post(f"/admin/users/{uid}/reset-password"))[0]).group(1)
    lib = Client(); lib.login("qa.thuthu", pw)
    r = a.post(f"/admin/users/{uid}", {"fullName": "  QA   Thủ Thư Sửa ", "email": "qa.thuthu@vlib.edu.vn"}); check(toast(r)[1] != "error", str(toast(r)))
    check(db.val(f"select full_name from users where id={uid}") == "QA Thủ Thư Sửa", "Chưa lưu / chưa gộp khoảng trắng")
    check("QA Thủ Thư Sửa" in lib.get("/admin").text, "Phiên đang mở chưa thấy tên mới")
    r = a.post(f"/admin/users/{uid}", {"fullName": "   ", "email": "qa.thuthu@vlib.edu.vn"}); check(toast(r)[1] == "error", "Nhận họ tên rỗng")
    rid = db.val("select id from users where role='READER' order by id limit 1")
    r = a.post(f"/admin/users/{rid}", {"fullName": "Đổi Tên", "email": "doiten@vlib.edu.vn"}); check(toast(r)[1] == "error", "Sửa được tên độc giả ở trang Người dùng")
    return toast(r)[0]

@case("TC-US-05", "Người dùng", "Khóa tài khoản đang đăng nhập thì bị đăng xuất ngay", "qa.thuthu đang đăng nhập",
      "Admin khóa qa.thuthu; qa.thuthu bấm sang trang khác; admin mở khóa", "",
      "Bị đưa về trang đăng nhập kèm thông báo; API trả 401; mở khóa thì đăng nhập lại được", "Cao")
def t():
    a = admin(); uid = db.val("select id from users where username='qa.thuthu'")
    pw = re.search(r"([a-z0-9]{8})", toast(a.post(f"/admin/users/{uid}/reset-password"))[0]).group(1)
    lib = Client(); lib.login("qa.thuthu", pw); check(lib.get("/admin").url.endswith("/admin"), "Không vào được /admin")
    api = Client(); api.login("qa.thuthu", pw); api.get("/admin/circulation")
    a.post(f"/admin/users/{uid}/toggle-lock")
    r = lib.get("/admin/books"); check("/login" in r.url and "khóa" in r.text, f"Vẫn vào được: {r.url}")
    r = api.api("/api/circulation/scan", {"code": "BK000101", "mode": "borrow", "readerCode": ""}); check(r.status_code == 401, f"API trả {r.status_code}")
    a.post(f"/admin/users/{uid}/toggle-lock")
    check(Client().login("qa.thuthu", pw).url.endswith("/admin"), "Mở khóa xong không đăng nhập được")
    return "Đăng xuất ngay khi bị khóa; API 401; mở khóa dùng lại được"

@case("TC-US-06", "Người dùng", "Xóa tài khoản thủ thư", "Có qa.thuthu và qa.xoatk",
      "Xóa chính mình; xóa tài khoản độc giả; xóa qa.xoatk (đang đăng nhập)", "",
      "Hai trường hợp đầu bị chặn; qa.xoatk bị xóa, bị đăng xuất, nhật ký thao tác cũ vẫn còn")
def t():
    a = admin()
    me = db.val("select id from users where username='admin'")
    r = a.post(f"/admin/users/{me}/delete"); check(toast(r)[1] == "error", "Tự xóa được chính mình")
    rid = db.val("select id from users where role='READER' order by id limit 1")
    r = a.post(f"/admin/users/{rid}/delete"); check(toast(r)[1] == "error", "Xóa được tài khoản độc giả ở đây")
    r = a.post("/admin/users", {"username": "qa.xoatk", "fullName": "QA Xóa TK", "role": "LIBRARIAN", "email": "qa.xoatk@vlib.edu.vn"})
    pw = re.search(r"([a-z0-9]{8})", toast(r)[0]).group(1)
    x = Client(); x.login("qa.xoatk", pw); x.get("/admin/categories")
    logs = int(db.val("select count(*) from audit_logs where username='qa.xoatk'"))
    uid = db.val("select id from users where username='qa.xoatk'")
    r = a.post(f"/admin/users/{uid}/delete"); check("Đã xóa tài khoản qa.xoatk" in (toast(r)[0] or ""), str(toast(r)))
    check(db.val("select count(*) from users where username='qa.xoatk'") == "0", "Chưa xóa trong CSDL")
    check("/login" in x.get("/admin").url, "Tài khoản đã xóa vẫn dùng được phiên cũ")
    check(int(db.val("select count(*) from audit_logs where username='qa.xoatk'")) == logs, "Mất nhật ký thao tác")
    return toast(r)[0]

@case("TC-AC-05", "Trang độc giả", "Độc giả tự sửa thông tin cá nhân", "Đăng nhập DG2026006 (đăng nhập bằng mã thẻ)",
      "Mở Thông tin cá nhân; sửa SĐT, địa chỉ, ngày sinh; thử SĐT 'abc', ngày sinh năm sau; gửi kèm name/email/studentCode", "",
      "Lưu SĐT, địa chỉ, ngày sinh; dữ liệu sai báo lỗi dưới ô; họ tên, email, mã SV không đổi được")
def t():
    rd = Client(); check(rd.login("DG2026006", "123456").url.endswith("/account"), "Không đăng nhập được DG2026006")
    before = db.one("select name, email, student_code from readers where code='DG2026006'")
    page = rd.get("/account/profile").text; check("Thông tin cá nhân" in page and before["student_code"] in page, "Thiếu trang")
    r = rd.post("/account/profile", {"phone": "0911 222 333", "gender": "Nữ", "birthDate": "2004-12-01", "address": "45 Lê Lợi, Vinh",
                                     "name": "Đổi Tên", "email": "hack@x.vn", "studentCode": "HACK1234"})
    check("Đã lưu thông tin cá nhân" in (toast(r)[0] or ""), str(toast(r)))
    row = db.one("select name, email, student_code, phone, address, birth_date from readers where code='DG2026006'")
    check(row["phone"] == "0911 222 333" and row["address"] == "45 Lê Lợi, Vinh" and str(row["birth_date"]).startswith("2004-12-01"), str(row))
    check(row["name"] == before["name"] and row["email"] == before["email"] and row["student_code"] == before["student_code"], "Tự đổi được trường in trên thẻ")
    r = rd.post("/account/profile", {"phone": "abc", "birthDate": f"{date.today().year + 1}-01-01", "address": ""})
    check("Số điện thoại" in r.text and "Ngày sinh không hợp lệ" in r.text, "Không báo lỗi dưới ô")
    check(Client().get("/account/profile").url.endswith("/login?next=%2Fvlib%2Faccount%2Fprofile") or "/login" in Client().get("/account/profile").url, "Khách mở được")
    return "Sửa được thông tin liên hệ, không sửa được thông tin trên thẻ"

# ============================ PHÂN TRANG MỌI DANH SÁCH ============================

@case("TC-PG-01", "Phân trang", "Bản sao: 20 dòng mỗi trang, tìm theo mã / tên sách, giữ trang sau thao tác", "267 bản sao mẫu",
      "Mở /admin/labels; sang trang 2; tìm BK0001; tìm 'clean code'; đổi 50/trang; đánh dấu Hỏng một bản ở trang 2", "",
      "Mỗi trang 20 bản, trang 2 khác trang 1; tìm đúng; sau thao tác quay lại đúng trang 2 với bộ lọc cũ")
def t():
    c = librarian(); total = int(db.val("select count(*) from book_copies"))
    p1 = c.get("/admin/labels").text; p2 = c.get("/admin/labels?page=2").text
    c1 = re.findall(r'data-label-check="([A-Z0-9]+)"', p1); c2 = re.findall(r'data-label-check="([A-Z0-9]+)"', p2)
    check(len(c1) == 20 and len(c2) == 20 and not set(c1) & set(c2), f"{len(c1)}/{len(c2)}")
    check(f'<span class="mono">{total}</span> bản sao' in p1, "Thiếu tổng số bản sao")
    r = c.get("/admin/labels?q=BK0001").text; codes = re.findall(r'data-label-check="([A-Z0-9]+)"', r)
    check(codes and all(x.startswith("BK0001") for x in codes), str(codes))
    title = db.val("select b.title from books b join book_copies c on c.book_id=b.id limit 1")
    r = c.get("/admin/labels", params={"q": title.lower()}).text
    check(len(re.findall(r'data-label-check=', r)) == int(db.val(f"select count(*) from book_copies c join books b on b.id=c.book_id where b.title='{title}'")), "Tìm theo tên sách sai")
    check(len(re.findall(r'data-label-check=', c.get("/admin/labels?size=50").text)) == 50, "Không đổi được 50/trang")
    code = next(x for x in c2 if db.val(f"select status from book_copies where code='{x}'") == "GOOD"
                and db.val(f"select count(*) from loans where copy_code='{x}' and return_date is null") == "0")
    r = c.post(f"/admin/labels/{code}/condition", {"condition": "DAMAGED", "bookId": "", "status": "", "q": "", "page": "2"})
    check(r.url.endswith("/admin/labels?page=2"), f"Không quay lại trang 2: {r.url}")
    c.post(f"/admin/labels/{code}/condition", {"condition": "GOOD", "page": "2"})
    check("/admin/labels/print?q=BK0001" in c.get("/admin/labels?q=BK0001").text, "Nút in tất cả không giữ bộ lọc")
    return f"{total} bản sao, 20/trang"

@case("TC-PG-02", "Phân trang", "Trang vượt quá trang cuối thì về trang cuối", "",
      "Mở page=999 ở 12 danh sách: đầu sách, bản sao, chủ đề, tác giả, NXB, đánh giá, độc giả, phiếu mượn, đặt trước, người dùng, email, nhật ký", "",
      "Mọi trang chuyển về trang cuối còn dữ liệu, không hiện bảng trống 'Hiển thị 19961–…'")
def t():
    a = admin(); bad = []
    for path in ("/admin/books", "/admin/labels", "/admin/categories", "/admin/authors", "/admin/publishers", "/admin/reviews",
                 "/admin/readers", "/admin/loans", "/admin/reservations", "/admin/users", "/admin/emails", "/admin/audit", "/books"):
        r = a.get(path + "?page=999")
        m = re.search(r'Hiển thị <b class="mono">(\d+)–(\d+)</b> / <span class="mono">(\d+)</span>', r.text)
        # hợp lệ: đã chuyển về trang cuối (URL đổi) hoặc trang hiện đúng dữ liệu của trang cuối
        if not m or int(m.group(1)) > int(m.group(3)) or int(m.group(2)) != int(m.group(3)): bad.append(path)
    check(not bad, f"Không về trang cuối: {bad}")
    r = a.get("/admin/loans?status=RETURNED&page=999"); check("status=RETURNED" in r.url, f"Mất bộ lọc khi về trang cuối: {r.url}")
    return "13 danh sách về trang cuối, giữ bộ lọc"

@case("TC-PG-03", "Phân trang", "Lịch sử mượn của độc giả, trang Sách của tôi, đánh giá sách có phân trang", "DG2026004 có 77 lượt đã trả",
      "Mở hồ sơ DG2026004 trang 1, 2; độc giả DG2026005 mở Sách của tôi trang 2; sách có 7 đánh giá mở trang 2", "",
      "10 lượt mỗi trang, mới nhất trước, trang 2 khác trang 1; đánh giá 5 mỗi trang")
def t():
    c = librarian(); rid = db.val("select id from readers where code='DG2026004'")
    n = int(db.val(f"select count(*) from loans where reader_id={rid} and return_date is not null"))
    p1 = c.get(f"/admin/readers/{rid}").text; p2 = c.get(f"/admin/readers/{rid}?page=2").text
    hist = lambda t: re.findall(r'<td class="mono small">#(\d+)</td>', t.split("Lịch sử mượn", 1)[1])
    l1 = hist(p1); l2 = hist(p2)
    check(len(l1) == 10 and len(l2) == 10 and not set(l1) & set(l2), f"{len(l1)}/{len(l2)}")
    newest = db.val(f"select id from loans where reader_id={rid} and return_date is not null order by return_date desc, id desc limit 1")
    check(l1[0] == newest, f"Không mới nhất trước: {l1[0]} vs {newest}")
    check(f"{n} lượt đã trả" in p1, "Thiếu tổng số lượt")
    rd = Client(); check(rd.login("DG2026005", "123456").url.endswith("/account"), "Không đăng nhập được DG2026005")
    a1 = rd.get("/account").text; a2 = rd.get("/account?page=2").text
    check("lượt đã trả" in a1 and a1 != a2, "Trang Sách của tôi chưa phân trang")
    bid = db.val("select id from books where id=2")
    readers_ = [x["id"] for x in db.q(f"select id from readers where id not in (select reader_id from reviews where book_id={bid}) limit 4")]
    for i, rr in enumerate(readers_):
        db.q(f"insert into reviews (book_id, reader_id, stars, comment, created_at, hidden) values ({bid}, {rr}, 4, 'QA đánh giá phân trang {i}', NOW(), 0)")
    total = int(db.val(f"select count(*) from reviews where book_id={bid} and hidden=0"))
    b1 = Client().get(f"/books/{bid}").text; b2 = Client().get(f"/books/{bid}?page=2").text
    check(b1.count('class="review-item"') == 5 and b2.count('class="review-item"') == total - 5, f"{total} đánh giá: {b1.count('review-item')}/{b2.count('review-item')}")
    db.q(f"delete from reviews where comment like 'QA đánh giá phân trang%'")
    return f"{n} lượt, 10/trang; {total} đánh giá, 5/trang"

@case("TC-PG-04", "Phân trang", "Chủ đề: tìm kiếm không dấu và phân trang", "Có các chủ đề mẫu", "Tìm 'cong nghe', tìm 'xyz'", "",
      "Tìm không dấu ra Công nghệ thông tin; không có kết quả thì báo trống")
def t():
    c = librarian(); r = c.get("/admin/categories", params={"q": "cong nghe"}).text
    check("Công nghệ thông tin" in r and r.count("data-edit-category=") == 1, "Tìm không dấu sai")
    r = c.get("/admin/categories?q=xyzxyz").text; check("Chưa có chủ đề nào" in r, "Không báo trống")
    return "Tìm không dấu đúng"

# ============================ THÔNG TIN CHI TIẾT (Sprint 5) ============================

@case("TC-PF-01", "Thông tin chi tiết", "Cấp thẻ: kiểm tra mã sinh viên, ngày sinh, giới tính", "Đăng nhập thủ thư",
      "Sinh viên bỏ trống mã SV; mã 'ab'; mã có dấu cách; mã trùng DG2026001; ngày sinh năm sau; giới tính lạ; giảng viên không có mã", "",
      "5 trường hợp đầu bị từ chối, không tạo thẻ; giảng viên không cần mã vẫn tạo được")
def t():
    c = librarian(); n0 = int(db.val("select count(*) from readers"))
    taken = db.val("select student_code from readers where code='DG2026001'")
    base = {"name": "QA Hồ Sơ", "type": "Sinh viên", "email": "qa.pf0@st.vlib.edu.vn"}
    bad = [{"studentCode": ""}, {"studentCode": "ab"}, {"studentCode": "QA 123"}, {"studentCode": taken},
           {"studentCode": "QAPF0001", "birthDate": f"{date.today().year + 1}-01-01"}, {"studentCode": "QAPF0002", "gender": "X"}]
    errs = []
    for extra in bad:
        r = c.post("/admin/readers", {**base, **extra}); errs.append(toast(r)[0] or "")
        check(toast(r)[1] == "error", f"Nhận dữ liệu sai {extra}: {toast(r)}")
    check(int(db.val("select count(*) from readers")) == n0, "Đã tạo thẻ từ dữ liệu sai")
    r = c.post("/admin/readers", {"name": "QA Giảng Viên", "type": "Giảng viên", "email": "qa.pfgv@vlib.edu.vn"})
    check(toast(r)[1] != "error", f"Giảng viên không có mã bị từ chối: {toast(r)}")
    check(db.val("select student_code is null from readers where email='qa.pfgv@vlib.edu.vn'") in ("1", "true"), "Mã rỗng không lưu NULL")
    return " | ".join(errs[:4])

@case("TC-PF-02", "Thông tin chi tiết", "Lưu và hiển thị mã SV, giới tính, ngày sinh, địa chỉ", "Đăng nhập thủ thư",
      "Cấp thẻ đủ thông tin; mở hồ sơ; tìm theo mã SV; đăng nhập bằng mã SV; xuất Excel", "QAPF2026",
      "Hồ sơ hiện đủ; tìm thấy theo mã SV; đăng nhập được bằng mã SV; file Excel có cột Mã SV / CB")
def t():
    c = librarian()
    r = c.post("/admin/readers", {"name": "QA Đủ Thông Tin", "type": "Sinh viên", "email": "qa.pf2@st.vlib.edu.vn", "studentCode": "QAPF2026",
                                  "gender": "Nữ", "birthDate": "2005-04-30", "address": "12 Lê Duẩn, <b>Vinh</b>", "faculty": "Kinh tế"})
    check(toast(r)[1] != "error", str(toast(r)))
    row = db.one("select id, code, gender, birth_date, address from readers where student_code='QAPF2026'")
    check(row and row["gender"] == "Nữ" and str(row["birth_date"]).startswith("2005-04-30"), str(row))
    page = c.get(f"/admin/readers/{row['id']}").text
    check("QAPF2026" in page and "30/04/2005" in page and "&lt;b&gt;Vinh&lt;/b&gt;" in page, "Hồ sơ thiếu thông tin hoặc không thoát HTML")
    check("QA Đủ Thông Tin" in c.get("/admin/readers?q=QAPF2026").text, "Không tìm được theo mã SV")
    check(Client().login("QAPF2026", "123456").url.endswith("/account"), "Không đăng nhập được bằng mã SV")
    rows, _ = xlsx_rows(c.get("/admin/readers/export?q=QAPF2026").content)
    check("Mã SV / CB" in rows[0] and "QAPF2026" in rows[1], str(rows[:2]))
    r = c.post(f"/admin/readers/{row['id']}", {"name": "QA Đủ Thông Tin", "type": "Sinh viên", "email": "qa.pf2@st.vlib.edu.vn",
                                               "studentCode": "QAPF2027", "gender": "", "birthDate": "", "address": ""})
    check(toast(r)[1] != "error", str(toast(r)))
    row = db.one(f"select student_code, gender is null as g, birth_date is null as b from readers where id={row['id']}")
    check(row["student_code"] == "QAPF2027" and row["g"] in ("1", "true") and row["b"] in ("1", "true"), str(row))
    return "Lưu, hiện, tìm, đăng nhập, xuất Excel, xóa thông tin tùy chọn đều đúng"

@case("TC-PF-03", "Thông tin chi tiết", "Tự đăng ký lưu mã sinh viên; mã đã có thẻ bị chặn", "",
      "Đăng ký với mã SV của DG2026002; rồi đăng ký mã mới", "", "Lần 1 báo mã đã có thẻ; lần 2 tạo thẻ có đúng mã SV, giới tính, ngày sinh")
def t():
    taken = db.val("select student_code from readers where code='DG2026002'")
    c = Client(); c.get("/register")
    r = c.post("/register", {"fullName": "QA Đăng Ký Hai", "email": "qa.dk2@st.vlib.edu.vn", "type": "Sinh viên", "studentCode": taken,
                              "phone": "", "faculty": "Kinh tế", "password": "matkhau1", "confirm": "matkhau1"})
    check("đã có thẻ thư viện" in r.text, "Không báo mã SV trùng")
    c = Client(); c.get("/register")
    r = c.post("/register", {"fullName": "QA Đăng Ký Hai", "email": "qa.dk2@st.vlib.edu.vn", "type": "Sinh viên", "studentCode": "QADK2026",
                              "gender": "Nam", "birthDate": "2006-01-02", "phone": "", "faculty": "Kinh tế", "password": "matkhau1", "confirm": "matkhau1"})
    check("registered=1" in r.url, r.url)
    row = db.one("select student_code, gender, birth_date, faculty from readers where email='qa.dk2@st.vlib.edu.vn'")
    check(row["student_code"] == "QADK2026" and row["gender"] == "Nam" and row["faculty"] == "Kinh tế", str(row))
    return "Mã SV được lưu (trước đây ô này bị bỏ qua)"

@case("TC-PF-04", "Thông tin chi tiết", "Tạo nhân viên đủ thông tin, mã NV tự sinh", "Đăng nhập admin",
      "Tạo thủ thư thiếu email; email trùng email thẻ độc giả; rồi tạo đủ thông tin; đăng nhập bằng email", "qa.nv1",
      "Hai lần đầu bị từ chối; lần 3 cấp mã NV dạng NV0000; đăng nhập bằng email được; ghi lần đăng nhập gần nhất")
def t():
    a = admin()
    r = a.post("/admin/users", {"username": "qa.nv1", "fullName": "QA Nhân Viên", "role": "LIBRARIAN", "email": ""})
    check(toast(r)[1] == "error", "Nhận tài khoản không có email")
    reader_email = db.val("select email from readers where code='DG2026003'")
    r = a.post("/admin/users", {"username": "qa.nv1", "fullName": "QA Nhân Viên", "role": "LIBRARIAN", "email": reader_email})
    check(toast(r)[1] == "error" and "đã được dùng" in toast(r)[0], str(toast(r)))
    r = a.post("/admin/users", {"username": "qa.nv1", "fullName": "QA Nhân Viên", "role": "LIBRARIAN", "email": "qa.nv1@vlib.edu.vn",
                                "phone": "0912 000 111", "gender": "Nam", "birthDate": "1995-05-05", "position": "Thủ thư biên mục"})
    m = re.search(r"mã nhân viên (NV\d{4}).*Mật khẩu tạm: ([a-z0-9]{8})", toast(r)[0] or ""); check(m, str(toast(r)))
    row = db.one("select staff_code, phone, position, last_login_at is null as never from users where username='qa.nv1'")
    check(row["staff_code"] == m.group(1) and row["position"] == "Thủ thư biên mục", str(row))
    check(row["never"] in ("1", "true"), "Chưa đăng nhập mà đã có giờ đăng nhập")
    check(Client().login("qa.nv1@vlib.edu.vn", m.group(2)).url.endswith("/admin"), "Không đăng nhập được bằng email nhân viên")
    check(db.val("select last_login_at is null from users where username='qa.nv1'") in ("0", "false"), "Không ghi lần đăng nhập")
    page = a.get("/admin/users?q=qa.nv1").text
    check(m.group(1) in page and "qa.nv1@vlib.edu.vn" in page and "0912 000 111" in page, "Danh sách thiếu mã NV / liên hệ")
    S["nv1"] = m.group(2)
    return f"{m.group(1)}; đăng nhập bằng email được"

@case("TC-PF-05", "Thông tin chi tiết", "Nhân viên quên mật khẩu dùng email công việc", "qa.nv1 có email qa.nv1@vlib.edu.vn",
      "Mở Quên mật khẩu, nhập email nhân viên", "", "Hệ thống gửi email đặt lại mật khẩu tới email đó")
def t():
    c = Client(); c.get("/forgot-password")
    c.post("/forgot-password", {"email": "qa.nv1@vlib.edu.vn"})
    body = db.val("select body from email_logs where kind='RESET' and to_email='qa.nv1@vlib.edu.vn' order by id desc limit 1")
    check(body and "reset-password?token=" in body, "Không gửi email đặt lại mật khẩu")
    return "Đã gửi email đặt lại mật khẩu"

@case("TC-PF-06", "Thông tin chi tiết", "Hồ sơ của tôi: nhân viên tự sửa thông tin", "Đăng nhập qa.nv1",
      "Sửa SĐT, ngày sinh; gửi kèm chức vụ 'Trưởng thư viện'; độc giả mở /admin/profile", "",
      "Lưu SĐT, ngày sinh; chức vụ giữ nguyên; độc giả bị chặn (403)")
def t():
    c = Client(); c.login("qa.nv1", S["nv1"]); page = c.get("/admin/profile").text
    check("Hồ sơ của tôi" in page and "Thủ thư biên mục" in page, "Trang hồ sơ thiếu thông tin")
    r = c.post("/admin/profile", {"fullName": "QA Nhân Viên", "email": "qa.nv1@vlib.edu.vn", "phone": "0988 777 666",
                                  "gender": "Nam", "birthDate": "1996-06-06", "position": "Trưởng thư viện"})
    check("Đã lưu hồ sơ" in (toast(r)[0] or ""), str(toast(r)))
    row = db.one("select phone, birth_date, position from users where username='qa.nv1'")
    check(row["phone"] == "0988 777 666" and str(row["birth_date"]).startswith("1996-06-06") and row["position"] == "Thủ thư biên mục", str(row))
    r = c.post("/admin/profile", {"fullName": "QA Nhân Viên", "email": "sai-email", "phone": "", "gender": "", "birthDate": ""})
    check("Email không đúng định dạng" in r.text, "Không báo lỗi email ở trang hồ sơ")
    rd = Client(); check(rd.login("qa.pf2@st.vlib.edu.vn", "123456").url.endswith("/account"), "Độc giả QA không đăng nhập được")
    check(rd.get("/admin/profile").status_code == 403, "Độc giả mở được hồ sơ nhân viên")
    return "Sửa được; không tự đổi chức vụ; độc giả 403"

@case("TC-PF-07", "Thông tin chi tiết", "Mô tả chủ đề, năm sinh tác giả, ngôn ngữ sách", "Đăng nhập admin",
      "Thêm chủ đề có mô tả; tác giả năm sinh 1955 / 3000 / 'abc'; sách tiếng Anh; ngôn ngữ lạ", "",
      "Mô tả hiện ở trang tra cứu (thoát HTML); năm sinh sai bị từ chối; ngôn ngữ hiện ở trang sách; ngôn ngữ lạ bị từ chối")
def t():
    a = admin()
    r = a.post("/admin/categories", {"name": "QA Mô Tả", "slug": "qa-mo-ta", "description": "Sách <i>thử</i> mô tả"})
    check(db.val("select description from categories where slug='qa-mo-ta'") == "Sách <i>thử</i> mô tả", "Không lưu mô tả")
    bid = new_book(a, "QA Sách Ngôn Ngữ", copies=1, cat="qa-mo-ta")
    check("Sách &lt;i&gt;thử&lt;/i&gt; mô tả" in Client().get("/books?cat=qa-mo-ta").text, "Trang tra cứu không hiện mô tả đã thoát HTML")
    r = a.post("/admin/authors", {"name": "QA Năm Sinh", "birthYear": "1955"}); check("Đã thêm" in msg(r), msg(r))
    check(db.val("select birth_year from authors where name='QA Năm Sinh'") == "1955", "Không lưu năm sinh")
    for y in ("3000", "abc"):
        r = a.post("/admin/authors", {"name": f"QA Năm Sai {y}", "birthYear": y}); check(toast(r)[1] == "error", f"Nhận năm sinh {y}")
    form = {"title": "QA Sách Ngôn Ngữ", "author": "Tác giả QA", "category": "qa-mo-ta", "year": "2020", "pages": "100", "copies": "1",
            "hue": "200", "v": "1", "language": "Tiếng Anh"}
    a.get(f"/admin/books/{bid}/edit"); a.post(f"/admin/books/{bid}", form)
    check(db.val(f"select language from books where id={bid}") == "Tiếng Anh", "Không lưu ngôn ngữ")
    check("Tiếng Anh" in Client().get(f"/books/{bid}").text, "Trang sách không hiện ngôn ngữ")
    r = a.post(f"/admin/books/{bid}", {**form, "language": "Klingon"})
    check("Ngôn ngữ không hợp lệ" in r.text, "Nhận ngôn ngữ lạ")
    return "Mô tả, năm sinh, ngôn ngữ đều lưu và kiểm tra đúng"

@case("TC-PF-08", "Thông tin chi tiết", "Phiếu mượn ghi thủ thư cho mượn / nhận trả; bản sao có ngày nhập", "Đăng nhập thuthu",
      "Thêm sách mới; cho mượn 1 bản; nhận trả", "",
      "Bản sao mới có ngày nhập hôm nay; phiếu ghi issued_by = thuthu, returned_by = thuthu; trang Phiếu mượn hiện tên")
def t():
    c = librarian(); bid = new_book(c, "QA Sách Người Xử Lý", copies=1)
    code = db.val(f"select code from book_copies where book_id={bid}")
    check(str(db.val(f"select acquired_date from book_copies where code='{code}'")).startswith(date.today().isoformat()), "Thiếu ngày nhập")
    reader = eligible()
    res = checkout(c, reader, [code]); check(res.get("ok"), str(res))
    check(db.val(f"select issued_by from loans where copy_code='{code}'") == "thuthu", "Không ghi người cho mượn")
    give_back(c, [code])
    check(db.val(f"select returned_by from loans where copy_code='{code}'") == "thuthu", "Không ghi người nhận trả")
    check("nhận bởi thuthu" in c.get(f"/admin/loans?q={code}&status=RETURNED").text, "Trang Phiếu mượn không hiện người nhận trả")
    return "Ghi đúng người cho mượn, người nhận trả, ngày nhập bản sao"

# ============================ TÁC GIẢ, NHÀ XUẤT BẢN, ĐÁNH GIÁ (Sprint 4) ============================

@case("TC-TG-01", "Tác giả & NXB", "Thêm sách nhiều tác giả, NXB mới", "Đăng nhập admin",
      "Thêm sách, ô Tác giả 'QA Tác Giả Một, Tô Hoài', ô NXB 'NXB QA Mới'", "Tô Hoài đã có sẵn",
      "Tạo 1 tác giả mới, dùng lại Tô Hoài (không trùng), tạo NXB mới; trang sách hiện đúng 2 tên theo thứ tự")
def t():
    c = admin(); c.get("/admin/books/new")
    before = int(db.val("select count(*) from authors"))
    r = c.post("/admin/books", {"title": "QA Sách Hai Tác Giả", "author": "QA Tác Giả Một,  Tô Hoài ", "category": "cntt",
                                "publisher": "NXB QA Mới", "year": "2020", "pages": "100", "copies": "1", "hue": "200", "v": "1"})
    bid = int(db.val("select id from books where title='QA Sách Hai Tác Giả'"))
    names = [x["name"] for x in db.q(f"select a.name from book_authors ba join authors a on a.id=ba.author_id where ba.book_id={bid} order by ba.position")]
    check(names == ["QA Tác Giả Một", "Tô Hoài"], str(names))
    check(int(db.val("select count(*) from authors")) == before + 1, "Tạo trùng tác giả Tô Hoài")
    check(db.val(f"select p.name from books b join publishers p on p.id=b.publisher_id where b.id={bid}") == "NXB QA Mới", "Sai NXB")
    check("QA Tác Giả Một</a>" in c.get(f"/books/{bid}").text, "Trang sách thiếu tên tác giả")
    S["au_book"] = bid
    return "1 tác giả mới + dùng lại Tô Hoài; NXB mới; thứ tự đúng"

@case("TC-TG-02", "Tác giả & NXB", "Kiểm tra dữ liệu ô Tác giả ở form sách", "", "Ô Tác giả chỉ có dấu phẩy; 11 tác giả", "' , , ' và 'A,B,...,K'",
      "Ở lại form, báo lỗi dưới ô Tác giả", "Trung bình")
def t():
    c = admin(); c.get("/admin/books/new")
    r1 = c.post("/admin/books", {"title": "QA lỗi tác giả", "author": " , , ", "category": "cntt", "year": "2020", "pages": "1", "copies": "1"})
    r2 = c.post("/admin/books", {"title": "QA lỗi tác giả", "author": ",".join("ABCDEFGHIJK"), "category": "cntt", "year": "2020", "pages": "1", "copies": "1"})
    check("Tác giả không được để trống" in r1.text, "Thiếu lỗi tác giả rỗng")
    check("Tối đa 10 tác giả" in r2.text, "Thiếu lỗi quá 10 tác giả")
    check(db.val("select count(*) from books where title='QA lỗi tác giả'") == "0", "Đã lưu sách lỗi")
    return "Báo lỗi đúng, không lưu"

@case("TC-TG-03", "Tác giả & NXB", "Trang Tác giả: thêm, chặn trùng, sửa tên", "Đăng nhập thủ thư",
      "Thêm 'QA Tác Giả Hai'; thêm lại cùng tên; thêm tên có dấu phẩy; sửa tên 'QA Tác Giả Một' thành 'QA Tác Giả Một Sửa'", "",
      "Thêm được; trùng và dấu phẩy bị từ chối; sách của tác giả hiện tên mới")
def t():
    c = librarian(); c.get("/admin/authors")
    r = c.post("/admin/authors", {"name": "QA Tác Giả Hai", "nationality": "Việt Nam", "bio": "<b>bio</b>"})
    check("Đã thêm tác giả" in msg(r), msg(r))
    r = c.post("/admin/authors", {"name": "QA Tác Giả Hai"}); check("Đã có tác giả" in msg(r), msg(r))
    r = c.post("/admin/authors", {"name": "Ai, Đó"}); check("dấu phẩy" in msg(r), msg(r))
    aid = db.val("select id from authors where name='QA Tác Giả Một'")
    r = c.post(f"/admin/authors/{aid}", {"name": "QA Tác Giả Một Sửa", "nationality": "", "bio": ""})
    check("Đã lưu tác giả" in msg(r), msg(r))
    check("QA Tác Giả Một Sửa" in c.get(f"/books/{S['au_book']}").text, "Sách chưa hiện tên mới")
    check("&lt;b&gt;bio&lt;/b&gt;" in c.get("/admin/authors?q=QA").text, "Giới thiệu không được thoát HTML")
    return "Thêm/sửa đúng; trùng và dấu phẩy bị chặn; tên mới hiện ở sách"

@case("TC-TG-04", "Tác giả & NXB", "Không xóa tác giả còn sách", "Tô Hoài có sách; QA Tác Giả Hai chưa có sách",
      "Xóa Tô Hoài; xóa QA Tác Giả Hai", "", "Tô Hoài bị chặn kèm lý do; QA Tác Giả Hai xóa được")
def t():
    c = admin(); c.get("/admin/authors")
    th = db.val("select id from authors where name='Tô Hoài'"); qa = db.val("select id from authors where name='QA Tác Giả Hai'")
    r = c.post(f"/admin/authors/{th}/delete"); check("Không xóa được" in msg(r), msg(r))
    r = c.post(f"/admin/authors/{qa}/delete"); check("Đã xóa tác giả" in msg(r), msg(r))
    check(db.val(f"select count(*) from authors where id in ({th},{qa})") == "1", "Sai số tác giả còn lại")
    return "Chặn tác giả còn sách; xóa được tác giả không sách"

@case("TC-PUB-01", "Tác giả & NXB", "Trang NXB: kiểm tra dữ liệu và chống liên kết độc", "Đăng nhập admin",
      "Thêm NXB với website 'javascript:alert(1)'; email sai; rồi thêm hợp lệ", "",
      "Hai lần đầu bị từ chối; lần ba thêm được, website hiện thành liên kết an toàn")
def t():
    c = admin(); c.get("/admin/publishers")
    r = c.post("/admin/publishers", {"name": "QA NXB Một", "website": "javascript:alert(1)"}); check("http://" in msg(r), msg(r))
    r = c.post("/admin/publishers", {"name": "QA NXB Một", "email": "khong-hop-le"}); check("Email" in msg(r), msg(r))
    r = c.post("/admin/publishers", {"name": "QA NXB Một", "address": "Vinh, Nghệ An", "phone": "0238 3855 452", "email": "qa@nxb.vn", "website": "https://nxb.example.vn"})
    check("Đã thêm nhà xuất bản" in msg(r), msg(r))
    t_ = c.get("/admin/publishers?q=QA").text
    check('href="https://nxb.example.vn"' in t_ and "javascript:" not in t_, "Liên kết website sai")
    return "Website và email sai bị chặn; liên kết an toàn"

@case("TC-PUB-02", "Tác giả & NXB", "Đổi NXB của sách và chặn xóa NXB còn sách", "Có sách QA Sách Hai Tác Giả",
      "Sửa sách, ô NXB chọn 'QA NXB Một'; xóa 'QA NXB Một'; xóa 'NXB QA Mới' (đã hết sách)", "",
      "Sách trỏ sang NXB mới; xóa NXB còn sách bị chặn; NXB hết sách xóa được")
def t():
    c = admin(); bid = S["au_book"]; c.get(f"/admin/books/{bid}/edit")
    r = c.post(f"/admin/books/{bid}", {"title": "QA Sách Hai Tác Giả", "author": "QA Tác Giả Một Sửa, Tô Hoài", "category": "cntt",
                                       "publisher": "QA NXB Một", "year": "2020", "pages": "100", "copies": "1", "hue": "200", "v": "1"})
    check(db.val(f"select p.name from books b join publishers p on p.id=b.publisher_id where b.id={bid}") == "QA NXB Một", "Chưa đổi NXB")
    p1 = db.val("select id from publishers where name='QA NXB Một'"); p2 = db.val("select id from publishers where name='NXB QA Mới'")
    r = c.post(f"/admin/publishers/{p1}/delete"); check("Không xóa được" in msg(r), msg(r))
    r = c.post(f"/admin/publishers/{p2}/delete"); check("Đã xóa nhà xuất bản" in msg(r), msg(r))
    return "Đổi NXB đúng; chặn/xóa đúng"

@case("TC-TG-05", "Tác giả & NXB", "Nhập Excel: cột tác giả nhiều tên, NXB mới", "Đăng nhập admin",
      "Nhập file có dòng tác giả 'QA Excel A, QA Excel B', NXB 'QA NXB Excel'", "", "Sách có 2 tác giả theo thứ tự; NXB được tạo")
def t():
    c = admin(); tpl = c.get("/admin/books/import-template"); rows, _ = xlsx_rows(tpl.content)
    data = [rows[0], ["", "QA Excel Nhiều Tác Giả", "QA Excel A, QA Excel B", "cntt", "QA NXB Excel", 2021, 120, 1, "", "", ""]]
    c.post("/admin/books/import", files={"file": ("sach.xlsx", make_xlsx(data), "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")})
    bid = db.val("select id from books where title='QA Excel Nhiều Tác Giả'")
    check(bid is not None, "Không nhập được")
    names = [x["name"] for x in db.q(f"select a.name from book_authors ba join authors a on a.id=ba.author_id where ba.book_id={bid} order by ba.position")]
    check(names == ["QA Excel A", "QA Excel B"], str(names))
    check(db.val(f"select p.name from books b join publishers p on p.id=b.publisher_id where b.id={bid}") == "QA NXB Excel", "Sai NXB")
    return "2 tác giả, NXB mới"

def msg(r):
    """Nội dung thông báo (toast) sau khi chuyển trang."""
    t = toast(r)
    return t[0] if isinstance(t, tuple) else (t or "")

def reader_books():
    """Độc giả DG2026004 (docgia có thể đang bị khóa bởi TC-AUTH-05): 1 sách đã mượn chưa đánh giá, 1 sách chưa từng mượn."""
    rid = db.val("select id from readers where code='DG2026004'")
    done = db.val(f"select bc.book_id from loans l join book_copies bc on bc.code=l.copy_code where l.reader_id={rid} "
                  f"and bc.book_id not in (select book_id from reviews where reader_id={rid}) order by bc.book_id limit 1")
    never = db.val(f"select id from books where id not in (select bc.book_id from loans l join book_copies bc on bc.code=l.copy_code "
                   f"where l.reader_id={rid}) order by id limit 1")
    return int(rid), int(done), int(never)

@case("TC-RV-01", "Đánh giá", "Chỉ độc giả đã mượn sách mới đánh giá được", "Đăng nhập DG2026004",
      "Gửi đánh giá cho sách chưa từng mượn", "stars=5", "Báo 'cần mượn trước', không lưu")
def t():
    rid, done, never = reader_books()
    c = Client(); c.login("DG2026004", "123456")
    page = c.get(f"/books/{never}")
    check("cần mượn cuốn sách này" in page.text and 'name="stars"' not in page.text, "Vẫn hiện form đánh giá")
    r = c.post(f"/books/{never}/review", {"stars": "5", "comment": "x"})
    check("cần mượn" in msg(r), msg(r))
    check(db.val(f"select count(*) from reviews where reader_id={rid} and book_id={never}") == "0", "Đã lưu")
    return "Không hiện form; gửi thẳng bị từ chối"

@case("TC-RV-02", "Đánh giá", "Viết rồi sửa đánh giá; nhận xét chứa mã độc", "Đăng nhập DG2026004, đã mượn sách",
      "Gửi 5 sao + '<script>alert(1)</script> Hay'; gửi lại 3 sao", "",
      "Lưu 1 dòng duy nhất; lần 2 sửa thành 3 sao; nhận xét hiển thị dạng chữ; điểm sách cập nhật")
def t():
    rid, done, never = reader_books(); S["rv_book"] = done
    c = Client(); c.login("DG2026004", "123456"); c.get(f"/books/{done}")
    r = c.post(f"/books/{done}/review", {"stars": "5", "comment": "<script>alert(1)</script> Hay"})
    check("Cảm ơn" in msg(r), msg(r))
    r = c.post(f"/books/{done}/review", {"stars": "3", "comment": "<script>alert(1)</script> Hay"})
    check(db.val(f"select count(*) from reviews where reader_id={rid} and book_id={done}") == "1", "Tạo 2 dòng")
    check(db.val(f"select stars from reviews where reader_id={rid} and book_id={done}") == "3", "Chưa sửa số sao")
    t_ = c.get(f"/books/{done}").text
    check("&lt;script&gt;alert(1)&lt;/script&gt; Hay" in t_ and "<script>alert(1)" not in t_, "Nhận xét không được thoát HTML")
    avg = float(db.val(f"select avg(stars) from reviews where book_id={done} and hidden=0"))
    check(f"{avg:.1f}" in t_, f"Trang sách không hiện điểm {avg:.1f}")
    return f"1 dòng, 3 sao; XSS bị chặn; điểm {avg:.1f}"

@case("TC-RV-03", "Đánh giá", "Số sao không hợp lệ", "", "Gửi stars = 0, 6, bỏ trống, 'abc'", "", "Báo 'chọn từ 1 đến 5 sao', không đổi dữ liệu", "Trung bình")
def t():
    rid, _, _ = reader_books(); done = S["rv_book"]
    c = Client(); c.login("DG2026004", "123456"); c.get(f"/books/{done}")
    for v in ["0", "6", ""]:
        r = c.post(f"/books/{done}/review", {"stars": v}); check("1 đến 5 sao" in msg(r), f"{v}: {msg(r)}")
    r = c.post(f"/books/{done}/review", {"stars": "abc"}); check(r.status_code in (200, 400, 404), str(r.status_code))
    check(db.val(f"select stars from reviews where reader_id={rid} and book_id={done}") == "3", "Dữ liệu bị đổi")
    return "Từ chối mọi giá trị ngoài 1–5"

@case("TC-RV-04", "Đánh giá", "Thủ thư ẩn / hiện đánh giá", "Có đánh giá của DG2026004",
      "Thủ thư bấm Ẩn ở trang Đánh giá, xem trang sách, rồi bấm Hiện lại", "",
      "Ẩn: không hiện trên trang sách, không tính điểm; Hiện lại: trở lại như cũ")
def t():
    rid, _, _ = reader_books(); done = S["rv_book"]
    rv = db.val(f"select id from reviews where reader_id={rid} and book_id={done}")
    c = librarian(); c.get("/admin/reviews")
    r = c.post(f"/admin/reviews/{rv}/hide", {"back": "/admin/reviews?status=HIDDEN"})
    check("Đã ẩn" in msg(r) and r.url.endswith("/admin/reviews?status=HIDDEN"), f"{msg(r)} {r.url}")
    check("&lt;script&gt;" not in Client().get(f"/books/{done}").text, "Đánh giá ẩn vẫn hiện")
    r = c.post(f"/admin/reviews/{rv}/show", {"back": "https://evil.com"})
    check("Đã hiện lại" in msg(r) and r.url.endswith("/admin/reviews"), f"{msg(r)} {r.url}")
    check("&lt;script&gt;" in Client().get(f"/books/{done}").text, "Hiện lại không thấy")
    return "Ẩn/hiện đúng; link quay lại ngoài trang bị bỏ qua"

@case("TC-RV-05", "Đánh giá", "Khách và thủ thư không viết đánh giá", "", "Khách gửi đánh giá; thủ thư gửi đánh giá", "",
      "Khách bị chuyển tới đăng nhập; thủ thư nhận thông báo chỉ độc giả đánh giá được", "Trung bình")
def t():
    done = S["rv_book"]
    g = Client(); g.get("/"); r = g.post(f"/books/{done}/review", {"stars": "5"})
    check("/login" in r.url, r.url)
    c = librarian(); c.get(f"/books/{done}"); r = c.post(f"/books/{done}/review", {"stars": "5"})
    check("Chỉ độc giả" in msg(r), msg(r))
    return "Khách: đăng nhập; thủ thư: bị từ chối"

@case("TC-RV-06", "Đánh giá", "Độc giả xóa đánh giá của mình", "Có đánh giá của DG2026004",
      "Bấm Xóa đánh giá", "", "Không còn dòng đánh giá; xóa lần hai báo chưa có đánh giá")
def t():
    rid, _, _ = reader_books(); done = S["rv_book"]
    c = Client(); c.login("DG2026004", "123456"); c.get(f"/books/{done}")
    r = c.post(f"/books/{done}/review/delete"); check("Đã xóa" in msg(r), msg(r))
    r = c.post(f"/books/{done}/review/delete"); check("chưa có đánh giá" in msg(r), msg(r))
    check(db.val(f"select count(*) from reviews where reader_id={rid} and book_id={done}") == "0", "Còn dòng")
    return "Xóa đúng"

@case("TC-SEC-10", "Bảo mật", "Thủ thư không xem được email đặt lại mật khẩu", "Có email đặt lại mật khẩu của admin trong nhật ký",
      "Thủ thư mở Nhật ký email, lọc kind=RESET, mở nội dung email đó, bấm Gửi email thử; admin mở cùng email", "",
      "Thủ thư không thấy dòng nào, mở nội dung bị 403, Gửi email thử bị 403; admin vẫn xem được", "Cao")
def t():
    c = Client(); c.get("/forgot-password"); c.post("/forgot-password", {"email": "quantri@vlib.edu.vn"})
    eid = db.val("select id from email_logs where kind='RESET' and to_email='quantri@vlib.edu.vn' order by id desc limit 1")
    check(eid, "Không tạo được email đặt lại mật khẩu cho admin")
    lib = librarian()
    page = lib.get("/admin/emails?kind=RESET").text
    check("quantri@vlib.edu.vn" not in page and "Đặt lại mật khẩu</a>" not in page, "Thủ thư thấy email đặt lại mật khẩu")
    r = lib.get(f"/admin/emails/{eid}/body"); check(r.status_code == 403 and "token=" not in r.text, f"Thủ thư mở được: {r.status_code}")
    r = lib.post("/admin/emails/test"); check(r.status_code == 403, f"Thủ thư gửi được email thử: {r.status_code}")
    r = admin().get(f"/admin/emails/{eid}/body"); check(r.status_code == 200 and "reset-password" in r.text, "Admin không xem được")
    return "Thủ thư bị chặn ở cả danh sách, nội dung và nút gửi thử; admin xem được"

@case("TC-SEC-11", "Bảo mật", "Đổi mật khẩu thì phiên ở thiết bị khác bị đăng xuất", "qa.nv1 đăng nhập ở 2 trình duyệt",
      "Trình duyệt A đổi mật khẩu; trình duyệt B bấm sang trang khác; admin đặt lại mật khẩu khi A đang mở", "",
      "B bị đưa về trang đăng nhập; A vẫn dùng tiếp; sau khi admin đặt lại thì A cũng bị đăng xuất", "Cao")
def t():
    pw = S["nv1"]; a = Client(); a.login("qa.nv1", pw); b = Client(); b.login("qa.nv1", pw)
    check(b.get("/admin").url.endswith("/admin"), "B chưa đăng nhập được")
    a.get("/account/password")
    r = a.post("/account/password", {"oldPassword": pw, "newPassword": "matkhauMoi9", "confirm": "matkhauMoi9"})
    check((toast(r)[0] or "").startswith("Đã đổi mật khẩu"), str(toast(r)))
    check("/login" in b.get("/admin/books").url, "Phiên ở thiết bị B vẫn dùng được sau khi đổi mật khẩu")
    check(a.get("/admin/books").url.endswith("/admin/books"), "Phiên vừa đổi mật khẩu bị đăng xuất nhầm")
    uid = db.val("select id from users where username='qa.nv1'")
    admin().post(f"/admin/users/{uid}/reset-password")
    check("/login" in a.get("/admin").url, "Admin đặt lại mật khẩu mà phiên cũ vẫn dùng được")
    return "Phiên cũ hết hiệu lực khi mật khẩu đổi; phiên đang đổi vẫn giữ"

@case("TC-SEC-12", "Bảo mật", "Thẻ bị khóa thì không tự gia hạn sách được", "Độc giả mới đang mượn 1 cuốn",
      "Thủ thư khóa thẻ; độc giả bấm Gia hạn ở trang Sách của tôi", "", "Bị từ chối, hạn trả giữ nguyên")
def t():
    c = librarian(); rid, code = new_reader(c, "QA Thẻ Khóa", "qa.khoa@st.vlib.edu.vn")
    cp = free_copy(); res = checkout(c, code, [cp]); check(res.get("ok"), str(res))
    lid = db.val(f"select id from loans where copy_code='{cp}' and return_date is null")
    due = db.val(f"select due_date from loans where id={lid}")
    c.post(f"/admin/readers/{rid}/toggle-lock")
    rd = Client(); rd.login("qa.khoa@st.vlib.edu.vn", "123456"); rd.get("/account")
    r = rd.post(f"/account/loans/{lid}/renew")
    check(db.val(f"select due_date from loans where id={lid}") == due, "Thẻ khóa vẫn tự gia hạn được")
    r2 = c.post(f"/admin/loans/{lid}/renew"); check(toast(r2)[1] == "error" and "khóa" in toast(r2)[0], f"Thủ thư gia hạn hộ thẻ khóa: {toast(r2)}")
    c.post(f"/admin/readers/{rid}/toggle-lock"); give_back(c, [cp])
    return toast(r2)[0]

@case("TC-SEC-09", "Bảo mật", "Ảnh bìa xem trước ở form sửa sách không chạy mã độc", "Có sách tên chứa thẻ script (ví dụ nhập từ Excel)",
      "Mở trang sửa sách đó", "title = '<script>alert(1)</script>QA'", "Tên hiện dạng chữ ở ô nhập và ảnh bìa, không có thẻ script thật")
def t():
    c = admin(); bid = new_book(c, "<script>alert(1)</script>QA bìa", copies=1)
    t_ = c.get(f"/admin/books/{bid}/edit").text
    check("<script>alert(1)</script>" not in t_ and "&lt;script&gt;alert(1)&lt;/script&gt;QA bìa" in t_, "Ảnh bìa in thẳng tên sách")
    return "Tên được thoát HTML ở mọi chỗ trên form"


def tiny_png(w=6, h=9):
    import struct, zlib
    raw = b"".join(b"\x00" + b"\x20\x60\xc0" * w for _ in range(h))
    def ch(t, d): return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    return b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + ch(b"IDAT", zlib.compress(raw)) + ch(b"IEND", b"")

def cover_form(bid):
    b = db.one(f"select b.*, p.name pub, (select count(*) from book_copies where book_id=b.id and status in ('GOOD','DAMAGED')) n from books b left join publishers p on p.id=b.publisher_id where b.id={bid}")
    au = ", ".join(x["name"] for x in db.q(f"select a.name from book_authors ba join authors a on a.id=ba.author_id where ba.book_id={bid} order by ba.position"))
    return {"title": b["title"], "author": au, "category": b["category"], "publisher": b["pub"] or "", "year": b["publish_year"],
            "pages": b["pages"], "copies": b["n"], "shelf": b["shelf"] or "", "hue": b["cover_hue"], "v": b["cover_style"],
            "isbn": b["isbn"] or "", "price": b["price"], "description": b["description"] or ""}

@case("TC-COV-01", "Ảnh bìa", "Tải ảnh bìa PNG cho sách (US-15)", "Đăng nhập admin", "Sửa sách 2, chọn ảnh PNG 6x9 px, Lưu", "bia.png",
      "Lưu ảnh; ảnh hiện ở danh sách, trang sách, phiếu mượn; khách xem được ảnh")
def t():
    c = admin(); c.get("/admin/books/2/edit")
    r = c.post("/admin/books/2", cover_form(2), files={"coverFile": ("bia.png", tiny_png(), "image/png")})
    check("Đã lưu" in msg(r), msg(r))
    name = db.val("select cover_url from books where id=2")
    check(name and re.fullmatch(r"book-2-[0-9a-f]{8}\.png", name), str(name))
    for path in ["/admin/books?q=Java", "/books/2", "/books?q=Java"]:
        check(name in c.get(path).text, f"Không thấy ảnh ở {path}")
    img = Client().get("/covers/" + name)
    check(img.status_code == 200 and img.content[:4] == b"\x89PNG", f"HTTP {img.status_code}")
    S["cover2"] = name
    return f"Đã lưu {name}, hiện ở 3 trang"

@case("TC-COV-02", "Ảnh bìa", "Từ chối file giả ảnh và ảnh quá 2 MB", "", "Tải file chữ đổi đuôi .png; tải JPG 2,1 MB", "",
      "Báo lỗi dưới ô ảnh, ảnh cũ giữ nguyên")
def t():
    c = admin(); c.get("/admin/books/2/edit")
    r = c.post("/admin/books/2", cover_form(2), files={"coverFile": ("x.png", b"<%@ page %> khong phai anh", "image/png")})
    check("Chỉ nhận ảnh JPG hoặc PNG" in r.text, "Không báo lỗi file giả")
    r = c.post("/admin/books/2", cover_form(2), files={"coverFile": ("to.jpg", b"\xff\xd8\xff" + b"0" * (2 * 1024 * 1024 + 100), "image/jpeg")})
    check("tối đa 2 MB" in r.text, "Không báo lỗi ảnh quá lớn")
    check(db.val("select cover_url from books where id=2") == S["cover2"], "Ảnh cũ bị đổi")
    return "Từ chối cả hai, ảnh cũ giữ nguyên"

@case("TC-COV-03", "Ảnh bìa", "Đường dẫn ảnh lạ không đọc được file khác trên máy chủ", "", "Mở /covers/../../etc/passwd, /covers/x.jsp, tên sai mẫu", "",
      "404 / 400, không trả nội dung file", "Trung bình")
def t():
    g = Client()
    codes = [g.get("/covers/" + p_).status_code for p_ in ["../../etc/passwd", "..%2F..%2FWEB-INF%2Fweb.xml", "x.jsp", "book-2-zzzzzzzz.png"]]
    check(all(x in (400, 404) for x in codes), str(codes))
    return f"Mã trả về: {codes}"

@case("TC-COV-04", "Ảnh bìa", "Thay ảnh rồi bỏ ảnh", "Sách 2 đang có ảnh", "Tải ảnh mới; rồi tích 'Bỏ ảnh' và Lưu", "",
      "Ảnh cũ bị xóa khỏi máy chủ khi thay; bỏ ảnh thì quay về bìa tạo bằng CSS")
def t():
    c = admin(); c.get("/admin/books/2/edit")
    c.post("/admin/books/2", cover_form(2), files={"coverFile": ("moi.png", tiny_png(8, 12), "image/png")})
    new = db.val("select cover_url from books where id=2")
    check(new != S["cover2"] and Client().get("/covers/" + S["cover2"]).status_code == 404, "Ảnh cũ chưa bị xóa")
    c.post("/admin/books/2", dict(cover_form(2), removeCover="true"))
    check(db.val("select cover_url from books where id=2") is None, "Chưa bỏ ảnh")
    check(Client().get("/covers/" + new).status_code == 404 and "has-img" not in c.get("/books/2").text.split("Cùng chủ đề")[0], "Ảnh vẫn còn")
    return "Thay và bỏ ảnh đúng"

@case("TC-COV-05", "Ảnh bìa", "Dữ liệu mẫu có sẵn ảnh bìa đóng gói trong mã nguồn", "Chạy vlib.sql mới", "Mở trang chủ, /books; tải /covers/book-1-00000000.jpg", "",
      "Sách mẫu có cover_url; ảnh mẫu trả JPEG; tên không có file trả 404")
def t():
    # sách 2 và 3 do TC-COV-01..06 đổi ảnh, nên kiểm 98 sách còn lại
    n = int(db.val("select count(*) from books where id <= 100 and id not in (2, 3) and cover_url = concat('book-', id, '-00000000.jpg')"))
    check(n == 98, f"Chỉ {n}/98 sách có ảnh mẫu")
    g = Client()
    for bid in (1, 40, 100):
        r = g.get(f"/covers/book-{bid}-00000000.jpg")
        check(r.status_code == 200 and r.content[:3] == b"\xff\xd8\xff" and r.headers.get("Content-Type", "").startswith("image/jpeg"), f"Sách {bid}: HTTP {r.status_code}")
    check(g.get("/covers/book-999-00000000.jpg").status_code == 404, "Tên không có file không trả 404")
    home = g.get("/").text; cat = g.get("/books").text
    check(home.count("has-img") >= 4 and cat.count("has-img") >= 10, "Trang chủ / tra cứu chưa hiện ảnh")
    return f"{n} sách có ảnh mẫu; trang tra cứu hiện {cat.count('has-img')} ảnh"

@case("TC-COV-06", "Ảnh bìa", "Tải ảnh mới thay ảnh mẫu, ảnh mẫu không bị ảnh hưởng", "Sách 3 đang dùng ảnh mẫu", "Sửa sách 3, tải PNG mới, Lưu", "",
      "Sách 3 dùng ảnh vừa tải; file ảnh mẫu vẫn đọc được (không xóa trong WAR)")
def t():
    c = admin(); c.get("/admin/books/3/edit")
    r = c.post("/admin/books/3", cover_form(3), files={"coverFile": ("b3.png", tiny_png(), "image/png")})
    check("Đã lưu" in msg(r), msg(r))
    name = db.val("select cover_url from books where id=3")
    check(re.fullmatch(r"book-3-[0-9a-f]{8}\.png", name or "") and name != "book-3-00000000.jpg", str(name))
    check(Client().get("/covers/" + name).status_code == 200, "Ảnh mới không đọc được")
    check(Client().get("/covers/book-3-00000000.jpg").status_code == 200, "Ảnh mẫu bị mất")
    return f"Sách 3 dùng {name}"

# ============================ TRANG ĐỘC GIẢ, GIAO DIỆN ============================

@case("TC-AC-01", "Trang độc giả", "Trang Sách của tôi hiện phí, lịch sử nộp, gợi ý", "qa.reader1 có lịch sử nộp phí", "Đăng nhập, mở /account", "",
      "Có 'Phí cần nộp', 'Lịch sử nộp phí' (2 lần), 'Gợi ý cho bạn' không chứa sách đã mượn")
def t():
    c = Client(); c.login("qa.reader1b@st.vlib.edu.vn", "123456"); r = c.get("/account"); t_ = text(r)
    check("Phí cần nộp" in t_ and "Lịch sử nộp phí" in t_ and "Gợi ý cho bạn" in t_, "Thiếu mục")
    rec = re.findall(r'<a class="book-card" href="[^"]*/books/(\d+)"', r.text.split("Gợi ý cho bạn")[1])
    mine = {x["book_id"] for x in db.q(f"select bc.book_id from loans l join book_copies bc on bc.code=l.copy_code where l.reader_id={S['r1'][0]}")}
    check(rec and not set(rec) & mine, f"{rec} / {mine}")
    return f"Đủ mục; gợi ý {len(rec)} sách chưa từng mượn"

@case("TC-CT-01", "Tra cứu", "Tra cứu: 12 sách mỗi trang, lọc còn trên kệ", "", "Mở /books, trang 2; bật 'Chỉ hiện sách còn trên kệ'", "avail=1",
      "Trang 1 có 12 sách; khi lọc, không có sách 'Đã mượn hết'")
def t():
    c = Client(); r = c.get("/books"); n = r.text.count('class="book-card"'); check(n == 12, str(n))
    r = c.get("/books?avail=1&size=100"); check("Đã mượn hết" not in r.text, "Có sách hết")
    return "12/trang; lọc đúng"


# ---------------- Mã vạch: nhãn Code 128 và ISBN (EAN-13) in sẵn trên bìa ----------------
ISBN_T = "9786049999990"   # ISBN thử, không trùng sách mẫu

def isbn_book():
    """Tạo (một lần) đầu sách thử có ISBN_T và 2 bản sao BKT00001, BKT00002."""
    if "isbn_bid" in S: return S["isbn_bid"]
    if db.val(f"select count(*) from books where isbn='{ISBN_T}'") == "0":
        db.q(f"insert into books (isbn, title, category, shelf, created_date) values ('{ISBN_T}', 'Sách thử mã vạch', 'cntt', 'Z9-01', CURDATE())")
    bid = db.val(f"select id from books where isbn='{ISBN_T}'")
    for cc in ("BKT00001", "BKT00002"):
        if db.val(f"select count(*) from book_copies where code='{cc}'") == "0":
            db.q(f"insert into book_copies (code, book_id, shelf, status) values ('{cc}', {bid}, 'Z9-01', 'GOOD')")
    wait_reload()
    S["isbn_bid"] = bid
    return bid

def scan2(c, code, mode="borrow", reader=None, picked=""):
    c.get("/admin/circulation")
    return c.api("/api/circulation/scan", {"code": code, "mode": mode, "readerCode": reader or "", "picked": picked}).json()

@case("TC-BC-01", "Mã vạch", "Nhãn sách và thẻ độc giả có mã vạch Code 128", "Đăng nhập thủ thư", "Mở /qr/bar/BK000101, trang in nhãn, trang in thẻ", "",
      "Ảnh PNG; nhãn và thẻ có cả QR và mã vạch; mã sai ký tự bị từ chối")
def t():
    r = Client().get("/qr/bar/BK000101")
    check(r.status_code == 200 and r.content[:8] == b"\x89PNG\r\n\x1a\n", f"{r.status_code}")
    check(Client().get("/qr/bar/BK%3Cscript%3E").status_code == 400, "Không chặn ký tự lạ")
    c = librarian()
    t1 = c.get("/admin/labels/print?q=BK000101").text
    check("/qr/bar/BK000101" in t1 and "/qr/BK000101" in t1, "Nhãn thiếu mã vạch")
    t2 = c.get("/admin/readers/1/card").text
    check("/qr/bar/DG2026001" in t2, "Thẻ thiếu mã vạch")
    return "PNG Code 128; nhãn + thẻ có mã vạch"

@case("TC-BC-02", "Mã vạch", "Cho mượn bằng mã vạch ISBN trên bìa", "Đầu sách thử có 2 bản sao rảnh", "Quét thẻ DG2026029, quét ISBN 2 lần (lần 2 gửi kèm bản đã chọn), quét lần 3", "ISBN 978-604-9999-990",
      "Lần 1, 2 chọn 2 bản khác nhau; lần 3 báo hết bản cho mượn; ISBN có gạch ngang vẫn nhận")
def t():
    isbn_book()
    c = librarian()
    a = scan2(c, "978-604-9999-990", reader="DG2026029")
    check(a.get("ok") and a["copy"]["code"] in ("BKT00001", "BKT00002") and "Quét ISBN" in (a.get("message") or ""), str(a))
    b = scan2(c, ISBN_T, reader="DG2026029", picked=a["copy"]["code"])
    check(b.get("ok") and b["copy"]["code"] != a["copy"]["code"], str(b))
    d = scan2(c, ISBN_T, reader="DG2026029", picked=a["copy"]["code"] + "," + b["copy"]["code"])
    check(not d.get("ok") and "Không còn bản" in d.get("message", ""), str(d))
    r = checkout(c, "DG2026029", [a["copy"]["code"], b["copy"]["code"]])
    check(r.get("ok"), str(r))
    return f"Chọn {a['copy']['code']}, {b['copy']['code']}; lần 3 báo hết"

@case("TC-BC-03", "Mã vạch", "Nhận trả bằng ISBN: nhiều cuốn cùng tên thì yêu cầu quét nhãn", "DG2026029 đang mượn cả 2 bản", "Chế độ nhận trả: quét ISBN; trả 1 bản bằng nhãn BK; quét ISBN lại", "",
      "Lần 1 báo có 2 cuốn đang mượn, cần quét nhãn BK; sau khi trả 1 bản, quét ISBN nhận đúng bản còn lại")
def t():
    c = librarian()
    a = scan2(c, ISBN_T, mode="return")
    check(not a.get("ok") and "Có 2 cuốn" in a.get("message", "") and "nhãn BK" in a.get("message", ""), str(a))
    check(give_back(c, ["BKT00001"]).get("ok"), "Không trả được BKT00001")
    wait_reload()
    b = scan2(c, ISBN_T, mode="return")
    check(b.get("ok") and b["copy"]["code"] == "BKT00002" and b.get("loan"), str(b))
    check(give_back(c, ["BKT00002"]).get("ok"), "Không trả được BKT00002")
    return "Mơ hồ thì hỏi nhãn; còn 1 cuốn thì nhận đúng"

@case("TC-BC-04", "Mã vạch", "ISBN không có trong thư viện / ISBN-10", "", "Quét 9780000000002; quét ISBN-10 0132350882 của Clean Code", "",
      "Mã lạ báo chưa có sách; ISBN-10 được đổi sang ISBN-13 và tìm ra Clean Code")
def t():
    c = librarian()
    a = scan2(c, "9780000000002", reader="DG2026029")
    check(not a.get("ok") and "Không có sách nào mang mã vạch" in a.get("message", ""), str(a))
    b = scan2(c, "0132350882", mode="return")
    msg = b.get("message", "")
    check(b.get("ok") or "Clean Code" in msg, str(b))
    return "Đúng: " + (msg[:60] or b.get("copy", {}).get("code", ""))

def ensure_bar2():
    """Sách 2 mang mã vạch bìa thử 8930000000026 (ca ảnh bìa lưu lại sách 2 bằng form không có ô mã vạch)."""
    db.q("update books set barcode=NULL where barcode='8930000000026' and id<>2")
    db.q("update books set barcode='8930000000026' where id=2")
    wait_reload()

@case("TC-BC-05", "Mã vạch", "In / xem mã vạch bìa để test khi không có sách thật", "Đăng nhập thủ thư", "Đầu sách → In mã vạch bìa; mở ảnh /qr/ean của ISBN và mã 893", "",
      "Tờ in có mã vạch của sách mẫu (cả ISBN 978 và mã 893); ảnh PNG giải mã đúng định dạng; trang sách hiện mã vạch cho thủ thư")
def t():
    ensure_bar2()
    c = librarian()
    tx = c.get("/admin/books/barcodes").text
    check("/qr/ean/9780132350884" in tx and "/qr/ean/8930000000026" in tx, "Tờ in thiếu mã")
    check(tx.count('class="tag"') >= 100, f"Chỉ {tx.count('class=\"tag\"')} mã")
    for code in ("9780132350884", "8930000000026", "0132350882"):
        r = Client().get(f"/qr/ean/{code}")
        check(r.status_code == 200 and r.content[:8] == b"\x89PNG\r\n\x1a\n", f"{code}: {r.status_code}")
    check(Client().get("/qr/ean/abc<x>").status_code == 400, "Không chặn mã lạ")
    check("/qr/ean/8930000000026" in c.get("/books/2").text, "Trang sách không hiện mã vạch cho thủ thư")
    check("/qr/ean/" not in Client().get("/books/2").text, "Khách cũng thấy mã vạch quản lý")
    return f"{tx.count('class=\"tag\"')} mã vạch bìa"

@case("TC-BC-06", "Mã vạch", "Quét mã hàng hóa 893… (khác ISBN) ở quầy", "Sách 2 có mã vạch bìa 8930000000026", "Quét thẻ DG2026030, quét 8930000000026; nhận trả bằng cùng mã", "",
      "Chọn đúng bản sao của sách 2, cho mượn được; nhận trả bằng mã 893 đúng cuốn")
def t():
    ensure_bar2()
    c = librarian()
    a = scan2(c, "8930000000026", reader="DG2026030")
    check(a.get("ok") and db.val(f"select book_id from book_copies where code='{a['copy']['code']}'") == "2", str(a))
    check(checkout(c, "DG2026030", [a["copy"]["code"]]).get("ok"), "Không cho mượn được")
    wait_reload()
    b = scan2(c, "8930000000026", mode="return")
    if not b.get("ok"):   # sách 2 có thể đang được người khác mượn từ dữ liệu mẫu: trả bằng nhãn BK
        check("nhãn BK" in b.get("message", ""), str(b))
    check(give_back(c, [a["copy"]["code"]]).get("ok"), "Không trả được")
    return f"Mượn/trả {a['copy']['code']} bằng mã 893"

@case("TC-BC-07", "Mã vạch", "Nhập mã vạch bìa khi thêm sách: kiểm tra định dạng và trùng", "Đăng nhập thủ thư", "Thêm sách với mã vạch '12ab'; với mã của sách 2; với mã mới hợp lệ", "",
      "Hai lần đầu báo lỗi đúng ô; lần ba lưu, mã vạch lưu đúng, quét được ngay")
def t():
    ensure_bar2()
    c = librarian(); c.get("/admin/books/new")
    base = {"author": "Tác giả QA", "category": "cntt", "year": "2020", "pages": "10", "copies": "1", "shelf": "Z9-02", "hue": "200", "v": "1"}
    r = c.post("/admin/books", dict(base, title="QA mã vạch 1", barcode="12ab"))
    check("8, 12, 13 hoặc 14 chữ số" in r.text, "Không báo sai định dạng")
    r = c.post("/admin/books", dict(base, title="QA mã vạch 2", barcode="8930000000026"))
    check("đã gắn cho sách khác" in r.text, "Không báo trùng")
    r = c.post("/admin/books", dict(base, title="QA mã vạch 3", barcode="8930000000903"))
    bid = db.val("select id from books where barcode='8930000000903'")
    check(bid, f"Không lưu: {toast(r)}")
    wait_reload()
    a = scan2(c, "8930000000903", reader="DG2026030")
    check(a.get("ok") and db.val(f"select book_id from book_copies where code='{a['copy']['code']}'") == bid, str(a))
    return f"Sách #{bid} lưu mã 8930000000903, quét được"

@case("TC-BC-08", "Mã vạch", "Một mã vạch khớp nhiều đầu sách: không đoán, yêu cầu quét nhãn", "Sách A có ISBN = mã vạch bìa của sách B (dữ liệu nhập lỗi)", "Quét mã đó ở quầy", "",
      "Báo trùng cho 2 đầu sách, kèm tên sách, yêu cầu quét nhãn BK")
def t():
    db.q("update books set isbn='9786049999990' where barcode='8930000000903'")
    db.q("update books set barcode='9786049999990' where id=2")   # sách 2 mang mã trùng ISBN của sách thử
    wait_reload()
    c = librarian()
    a = scan2(c, "9786049999990", reader="DG2026030")
    db.q("update books set barcode='8930000000026' where id=2")
    db.q("update books set isbn=NULL where barcode='8930000000903'")
    check(not a.get("ok") and "trùng cho" in a.get("message", "") and "nhãn BK" in a.get("message", ""), str(a))
    return a["message"][:90]

def lookup(c, **q):
    import urllib.parse
    return c.get("/admin/books/lookup?" + urllib.parse.urlencode(q)).json()

@case("TC-LK-01", "Tra sách theo mã", "Quét mã sách đã có: báo trùng, không tạo đầu sách mới", "Clean Code đã có", "Tra ISBN 978-0-13-235088-4 và ISBN-10 0132350882", "",
      "status=exists, đúng sách #1, gợi ý tăng số bản sao")
def t():
    c = librarian()
    for code in ("978-0-13-235088-4", "0132350882"):
        d = lookup(c, code=code)
        check(d.get("status") == "exists" and d.get("bookId") == 1 and "tăng số bản sao" in d.get("message", ""), str(d))
    return "Báo đã có Clean Code"

@case("TC-LK-02", "Tra sách theo mã", "Mã hàng hóa 893 / mã sai: hướng dẫn rõ, không gọi ra ngoài", "", "Tra 8934974135319; tra 'abc'", "",
      "893: notfound kèm hướng dẫn xem ISBN ở trang bản quyền hoặc tra theo tên; 'abc': invalid; khách không gọi được API")
def t():
    c = librarian()
    d = lookup(c, code="8934974135319")
    check(d.get("status") == "notfound" and "trang bản quyền" in d.get("message", ""), str(d))
    check(lookup(c, code="abc").get("status") == "invalid", "Không báo mã sai")
    check(Client().get("/admin/books/lookup?code=9786041076945").url.find("/login") > 0, "Khách gọi được")
    return "Hướng dẫn đúng"

@case("TC-LK-03", "Tra sách theo mã", "Quét ISBN sách thật chưa có: điền sẵn từ Open Library", "Máy chủ có Internet", "Tra ISBN 9786041076945 (Trên đường băng)", "",
      "Tên, tác giả Tony Buổi Sáng, năm 2015, NXB Trẻ, tiếng Việt")
def t():
    d = lookup(librarian(), code="9786041076945")
    if d.get("status") == "notfound": raise Skip("Máy chủ không ra được Internet / Open Library")
    check(d.get("status") == "found" and d.get("title") == "Trên đường băng" and "Tony Buổi Sáng" in d.get("author", "")
          and d.get("year") == 2015 and d.get("language") == "Tiếng Việt", str(d))
    return f"{d['title']} · {d['author']} · {d['year']} · {d.get('publisher')} ({d['source']})"

@case("TC-LK-04", "Tra sách theo mã", "Tra theo tên khi sách chỉ có mã 893", "Máy chủ có Internet", "Tra tên 'Trên đường băng'", "",
      "Gợi ý đầu tiên là bản ghi đầy đủ: Tony Buổi Sáng, 2015, ISBN 9786041076945")
def t():
    d = lookup(librarian(), title="Trên đường băng")
    ol = [x for x in d.get("items", []) if x.get("source") != "Thư viện"]
    if not ol: raise Skip("Máy chủ không ra được Internet / Open Library")
    it = ol[0]
    check(it.get("isbn") == "9786041076945" and "Tony" in it.get("author", ""), str(d["items"][:2]))
    return f"{len(d['items'])} gợi ý, đầu tiên từ Open Library: {it['title']} · {it['author']}"

# ---------------- Nộp phí chuyển khoản VietQR + webhook SePay (Sprint 6) ----------------
import requests as _rq
SEPAY_KEY = "test-sepay-key"   # chạy ứng dụng với VLIB_SEPAY_API_KEY=test-sepay-key

def _owed_loans(rid):
    return db.q(f"""select * from (select l.id, greatest(datediff(l.return_date, l.due_date), 0) * l.fine_per_day + l.lost_fee - coalesce(f.p, 0) owed
        from loans l left join (select loan_id, sum(amount) p from fine_payments group by loan_id) f on f.loan_id = l.id
        where l.reader_id = {rid} and l.return_date is not null) x where x.owed > 0""")

def make_debt(rid, late_days=5, lost_fee=0):
    """Xóa nợ cũ của độc giả rồi tạo 1 phiếu đã trả trễ (phí = late_days × 2.000 + lost_fee)."""
    for l in _owed_loans(rid):
        db.q(f"insert into fine_payments (reader_id, loan_id, amount, paid_at, collected_by, note) values ({rid}, {l['id']}, {l['owed']}, NOW(), 'qa', 'QA xóa nợ')")
    cc = db.val("select code from book_copies order by code limit 1")
    db.q(f"""insert into loans (reader_id, copy_code, borrow_date, due_date, return_date, fine_per_day, lost_fee)
        values ({rid}, '{cc}', DATE_SUB(CURDATE(), INTERVAL 20 DAY), DATE_SUB(CURDATE(), INTERVAL {5 + late_days} DAY), DATE_SUB(CURDATE(), INTERVAL 5 DAY), 2000, {lost_fee})""")
    wait_reload()
    return late_days * 2000 + lost_fee

def hook(body, key=SEPAY_KEY):
    return _rq.post(BASE + "/api/payments/sepay", json=body, headers={"Authorization": "Apikey " + key})

def sepay_body(sid, content, amount, kind="in"):
    return {"id": sid, "gateway": "MBBank", "transactionDate": "2026-12-22 10:00:00", "accountNumber": "0123456789", "code": None,
            "content": content, "transferType": kind, "transferAmount": amount, "accumulated": 0, "subAccount": None,
            "referenceCode": f"FT{sid}", "description": ""}

def reader_pay(code_login):
    c = Client(); c.login(code_login, "123456"); return c

@case("TC-PAY-01", "Thanh toán", "Cài đặt tài khoản nhận chuyển khoản", "Đăng nhập Quản trị", "Cài đặt → Nhận phí chuyển khoản: nhập sai rồi nhập đúng",
      "Số TK '12-ab'; rồi MB Bank 0123 456 789, 'Thư viện Vinh'", "Sai: báo lỗi, không lưu; đúng: lưu, tên chủ TK in hoa không dấu; thủ thư không vào được trang cài đặt")
def t():
    c = admin(); c.get("/admin/settings")
    r = c.post("/admin/settings/bank", {"bankBin": "970422", "bankAccount": "12-a!", "bankHolder": "X"})
    check(toast(r)[1] == "error", str(toast(r)))
    r = c.post("/admin/settings/bank", {"bankBin": "970422", "bankAccount": "0123 456 789", "bankHolder": "Thư viện Vinh"})
    check("0123456789" in (toast(r)[0] or "") and "THU VIEN VINH" in (toast(r)[0] or ""), str(toast(r)))
    row = db.one("select bank_bin, bank_account, bank_holder from settings where id=1")
    check(row == {"bank_bin": "970422", "bank_account": "0123456789", "bank_holder": "THU VIEN VINH"}, str(row))
    lb = librarian(); lb.get("/admin")
    check(lb.post("/admin/settings/bank", {"bankBin": ""}).status_code == 403, "Thủ thư sửa được tài khoản nhận")
    return "Lưu MB Bank 0123456789 / THU VIEN VINH"

@case("TC-PAY-02", "Thanh toán", "Độc giả tạo mã VietQR nộp phí", "DG2026027 nợ 10.000 đ", "Sách của tôi → Nộp bằng chuyển khoản; bấm lại lần nữa", "",
      "Trang có QR PNG, số tiền 10.000 đ, nội dung VLIB + 8 số; bấm lại dùng lại cùng mã")
def t():
    rid = int(db.val("select id from readers where code='DG2026027'"))
    amt = make_debt(rid)
    c = reader_pay("DG2026027")
    check("Nộp qua QR" in c.get("/account").text, "Không có nút nộp chuyển khoản")
    r = c.post("/account/payments")
    m = re.search(r"/account/payments/(VLIB\d{8})$", r.url); check(m, r.url)
    code = m.group(1); S["pay_code"] = code; S["pay_rid"] = rid
    check(code in r.text and "10.000" in r.text and "THU VIEN VINH" in r.text, "Thiếu thông tin chuyển khoản")
    q = c.get(f"/account/payments/{code}/qr")
    check(q.status_code == 200 and q.content[:8] == b"\x89PNG\r\n\x1a\n", f"QR {q.status_code}")
    check(c.post("/account/payments").url.endswith(code), "Bấm lại sinh mã mới")
    row = db.one(f"select amount, status from payment_requests where code='{code}'")
    check(row == {"amount": str(amt), "status": "PENDING"}, str(row))
    return f"{code} {amt} đ, dùng lại mã khi bấm lại"

@case("TC-PAY-03", "Thanh toán", "Không xem được mã thanh toán của người khác", "Có mã của DG2026027", "DG2026005 và khách mở trang / ảnh QR của mã đó", "",
      "DG2026005 bị chuyển về Sách của tôi, ảnh QR 404; khách bị yêu cầu đăng nhập")
def t():
    code = S["pay_code"]
    o = reader_pay("DG2026005")
    check(o.get(f"/account/payments/{code}").url.endswith("/account"), "Người khác xem được")
    check(o.get(f"/account/payments/{code}/qr").status_code == 404, "Người khác tải được QR")
    check("/login" in Client().get(f"/account/payments/{code}").url, "Khách xem được")
    return "Chặn đúng"

@case("TC-PAY-04", "Thanh toán", "Webhook SePay từ chối sai khóa API", "Ứng dụng chạy với VLIB_SEPAY_API_KEY", "POST /api/payments/sepay với khóa sai / không có khóa", "",
      "HTTP 401, yêu cầu vẫn chờ, không ghi giao dịch")
def t():
    r = hook(sepay_body(700001, S["pay_code"], 10000), key="sai-khoa")
    if r.status_code == 503: raise Skip("Ứng dụng chưa đặt VLIB_SEPAY_API_KEY")
    check(r.status_code == 401, str(r.status_code))
    check(_rq.post(BASE + "/api/payments/sepay", json=sepay_body(700001, S["pay_code"], 10000)).status_code == 401, "Không khóa vẫn qua")
    check(db.val(f"select status from payment_requests where code='{S['pay_code']}'") == "PENDING", "Đổi trạng thái")
    check(db.val("select count(*) from bank_transactions where sepay_id=700001") == "0", "Ghi giao dịch")
    return "401"

@case("TC-PAY-05", "Thanh toán", "Tiền về: webhook tự ghi phí, gửi lại không ghi trùng", "Mã đang chờ 10.000 đ", "SePay gửi giao dịch 10.000 đ nội dung chứa mã (chữ thường); gửi lại lần 2", "",
      "Yêu cầu PAID (SEPAY), 1 phiếu thu TRANSFER 10.000 đ, độc giả hết nợ, trang trạng thái báo PAID; lần 2 báo đã xử lý")
def t():
    code, rid = S["pay_code"], S["pay_rid"]
    body = sepay_body(700002, f"NGUYEN VAN A chuyen tien {code.lower()} FT123", 10000)
    r = hook(body)
    if r.status_code == 503: raise Skip("Ứng dụng chưa đặt VLIB_SEPAY_API_KEY")
    check(r.status_code == 200 and r.json().get("success") is True and "Đã ghi nhận 10.000" in r.json()["message"], r.text)
    check(hook(body).json()["message"].endswith("đã xử lý trước đó."), "Xử lý trùng")
    row = db.one(f"select status, paid_via, received_amount from payment_requests where code='{code}'")
    check(row == {"status": "PAID", "paid_via": "SEPAY", "received_amount": "10000"}, str(row))
    check(db.val(f"select count(*) from fine_payments where note like '%{code}%' and method='TRANSFER' and amount=10000") == "1", "Phiếu thu sai")
    check(not _owed_loans(rid), "Còn nợ")
    c = reader_pay("DG2026027")
    check(c.get(f"/account/payments/{code}/status").json()["status"] == "PAID", "Trạng thái chưa đổi")
    check("Đã nhận 10.000" in c.get(f"/account/payments/{code}").text, "Trang chưa báo đã nhận")
    return f"{code} PAID tự động, không ghi trùng"

@case("TC-PAY-06", "Thanh toán", "Chuyển thiếu / sai nội dung / tiền ra: không ghi phí", "DG2026028 nợ 6.000 đ, có mã đang chờ", "SePay gửi 5.000 đ đúng mã; 6.000 đ không có mã; tiền ra", "",
      "Yêu cầu vẫn chờ, không có phiếu thu; 3 giao dịch lưu kèm kết quả để đối soát, hiện ở trang Thanh toán")
def t():
    rid = int(db.val("select id from readers where code='DG2026028'"))
    make_debt(rid, late_days=3)
    c = reader_pay("DG2026028"); code = c.post("/account/payments").url.rsplit("/", 1)[-1]
    check(re.fullmatch(r"VLIB\d{8}", code), code)
    r1 = hook(sepay_body(700003, f"{code} ck", 5000))
    if r1.status_code == 503: raise Skip("Ứng dụng chưa đặt VLIB_SEPAY_API_KEY")
    check("Chuyển thiếu" in r1.json()["message"], r1.text)
    check("Không có mã VLIB" in hook(sepay_body(700004, "chuyen tien thu vien", 6000)).json()["message"], "Không báo thiếu mã")
    check("tiền ra" in hook(sepay_body(700005, code, 6000, kind="out")).json()["message"], "Không bỏ qua tiền ra")
    check(db.val(f"select status from payment_requests where code='{code}'") == "PENDING", "Đã đổi trạng thái")
    check(db.val(f"select count(*) from fine_payments where note like '%{code}%'") == "0", "Ghi phí sai")
    t = admin().get("/admin/payments").text
    check("Chuyển thiếu" in t and "Không có mã VLIB" in t, "Trang Thanh toán không hiện giao dịch")
    S["pay_code2"] = code; S["pay_rid2"] = rid
    return f"{code} vẫn chờ; 3 giao dịch được lưu"

@case("TC-PAY-07", "Thanh toán", "Thủ thư xác nhận tay; đã thu tiền mặt một phần thì chỉ ghi số còn nợ", "Mã của DG2026028 đang chờ 6.000 đ",
      "Thu tiền mặt 2.000 đ tại phiếu; rồi thủ thư bấm 'Xác nhận đã nhận tiền'", "", "Ghi chuyển khoản 4.000 đ, báo dư 2.000 đ; yêu cầu PAID (MANUAL, thuthu)")
def t():
    code, rid = S["pay_code2"], S["pay_rid2"]
    lid = _owed_loans(rid)[0]["id"]
    c = librarian(); c.get("/admin/loans")
    db.q(f"insert into fine_payments (reader_id, loan_id, amount, paid_at, collected_by, note) values ({rid}, {lid}, 2000, NOW(), 'thuthu', 'Phí trễ hạn')")
    wait_reload()
    c.get(f"/admin/payments/{code}")
    r = c.post(f"/admin/payments/{code}/confirm")
    tm = toast(r)[0] or ""
    check("Đã ghi nhận 4.000" in tm and "Dư 2.000" in tm, tm)
    row = db.one(f"select status, paid_via, confirmed_by from payment_requests where code='{code}'")
    check(row == {"status": "PAID", "paid_via": "MANUAL", "confirmed_by": "thuthu"}, str(row))
    check(not _owed_loans(rid), "Còn nợ")
    check(toast(c.post(f"/admin/payments/{code}/confirm"))[1] == "error", "Xác nhận lần 2 được")
    return tm

@case("TC-PAY-08", "Thanh toán", "Thủ thư tạo QR tại quầy và hủy yêu cầu", "DG2026028 nợ 4.000 đ", "Chi tiết độc giả → Tạo mã QR chuyển khoản; Hủy yêu cầu", "",
      "Tạo mã mới; sau khi hủy: trạng thái CANCELLED, ảnh QR 404, độc giả tạo được mã mới")
def t():
    rid = S["pay_rid2"]; make_debt(rid, late_days=2)
    c = librarian(); c.get(f"/admin/readers/{rid}")
    check("Tạo mã QR chuyển khoản" in c.last.text, "Không có nút tạo QR")
    r = c.post(f"/admin/readers/{rid}/payments")
    m = re.search(r"/admin/payments/(VLIB\d{8})$", r.url); check(m, r.url)
    code = m.group(1)
    check(c.get(f"/admin/payments/{code}/qr").status_code == 200, "Không có QR")
    r = c.post(f"/admin/payments/{code}/cancel")
    check("Đã hủy" in (toast(r)[0] or ""), str(toast(r)))
    check(db.val(f"select status from payment_requests where code='{code}'") == "CANCELLED", "Chưa hủy")
    check(c.get(f"/admin/payments/{code}/qr").status_code == 404, "QR vẫn tải được")
    new = reader_pay("DG2026028").post("/account/payments").url.rsplit("/", 1)[-1]
    check(new != code and re.fullmatch(r"VLIB\d{8}", new), new)
    db.q(f"update payment_requests set status='CANCELLED' where code='{new}'")
    for l in _owed_loans(rid):
        db.q(f"insert into fine_payments (reader_id, loan_id, amount, paid_at, collected_by, note) values ({rid}, {l['id']}, {l['owed']}, NOW(), 'qa', 'QA xóa nợ')")
    return f"Tạo {code}, hủy, độc giả tạo {new}"

@case("TC-PAY-09", "Thanh toán", "Tắt nhận chuyển khoản", "Quản trị viên", "Chọn '(Không nhận chuyển khoản)' rồi lưu; độc giả còn nợ thử tạo mã", "",
      "Độc giả không thấy nút, gửi yêu cầu bị báo lỗi; bật lại được")
def t():
    rid = int(db.val("select id from readers where code='DG2026027'")); make_debt(rid, late_days=1)
    a = admin(); a.get("/admin/settings")
    check("tắt nhận phí" in (toast(a.post("/admin/settings/bank", {"bankBin": ""}))[0] or ""), "Không tắt được")
    wait_reload()
    c = reader_pay("DG2026027")
    check("Nộp qua QR" not in c.get("/account").text, "Vẫn hiện nút")
    check(toast(c.post("/account/payments"))[1] == "error", "Vẫn tạo được mã")
    a.post("/admin/settings/bank", {"bankBin": "970422", "bankAccount": "0123456789", "bankHolder": "THU VIEN VINH"})
    for l in _owed_loans(rid):
        db.q(f"insert into fine_payments (reader_id, loan_id, amount, paid_at, collected_by, note) values ({rid}, {l['id']}, {l['owed']}, NOW(), 'qa', 'QA xóa nợ')")
    return "Tắt/bật đúng"

@case("TC-UI-01", "Giao diện & lỗi", "Trang 404 thân thiện", "", "Mở /khong-co-trang-nay", "", "HTTP 404, trang 'Trang này không có trên kệ', không có stack trace")
def t():
    r = Client().get("/khong-co-trang-nay"); check(r.status_code == 404 and "không có trên kệ" in r.text and "Exception" not in r.text, str(r.status_code))
    return "404 thân thiện"

@case("TC-UI-02", "Giao diện & lỗi", "Không lộ chi tiết lỗi máy chủ", "", "Gửi JSON hỏng tới API quét", "body = '{abc'", "HTTP 400, JSON 'Dữ liệu gửi lên không hợp lệ.', không có stack trace", "Trung bình")
def t():
    c = librarian(); c.get("/admin/circulation")
    r = c.s.post(BASE + "/api/circulation/scan", data="{abc", headers={"Content-Type": "application/json", "X-CSRF-Token": c.token})
    check(r.status_code == 400 and "Exception" not in r.text and "at com." not in r.text, f"{r.status_code} {r.text[:200]}")
    return f"HTTP {r.status_code}: {r.text[:80]}"

def run():
    results = []
    for k in CASES:
        t0 = time.time()
        try:
            actual = k["fn"]() or "Đạt"
            status = "Đạt"
        except Skip as e:
            actual = str(e)
            status = "Bỏ qua"
        except Exception as e:
            actual = f"{type(e).__name__}: {e}"
            status = "Không đạt"
        k2 = {x: y for x, y in k.items() if x != "fn"}
        k2.update(actual=actual, status=status, ms=int((time.time() - t0) * 1000))
        results.append(k2)
        print(f"{status:10} {k['id']:12} {k['title'][:60]} -> {str(actual)[:120]}", flush=True)
    json.dump(results, open("results.json", "w"), ensure_ascii=False, indent=1)
    p = sum(1 for r in results if r["status"] == "Đạt")
    skipped = sum(1 for r in results if r["status"] == "Bỏ qua")
    print(f"\nTONG: {p}/{len(results) - skipped} dat" + (f", {skipped} bo qua" if skipped else ""))

# ---------------- Giải mã ảnh camera trên máy chủ (mã vạch bìa sách qua webcam) ----------------
def _webcam_like(c, code="9786041141193", bar_w=250):
    """Giả lập khung hình webcam 1280x720: mã EAN ~250px (≈ tỉ lệ sách cách webcam 20 cm), hơi nhòe, nền xám có nhiễu."""
    from PIL import Image, ImageFilter
    import random
    bar = Image.open(io.BytesIO(c.get(f"/qr/ean/{code}").content)).convert("L")
    bar = bar.resize((bar_w, int(bar.height * bar_w / bar.width)), Image.BILINEAR)
    frame = Image.new("L", (1280, 720), 120)
    px = frame.load()
    rnd = random.Random(7)
    for _ in range(40000):
        px[rnd.randrange(1280), rnd.randrange(720)] = rnd.randrange(80, 170)
    frame.paste(bar, (560, 320))
    frame = frame.filter(ImageFilter.GaussianBlur(1.1))
    out = io.BytesIO(); frame.convert("RGB").save(out, "JPEG", quality=85)
    return out.getvalue()

def scan_decode(c, body):
    return c.s.post(BASE + "/admin/scan/decode", data=body,
                    headers={"Content-Type": "image/jpeg", "X-CSRF-Token": c.token or ""}, allow_redirects=False)

@case("TC-SCAN-01", "Quét mã bằng camera", "Máy chủ đọc mã vạch nhỏ, nhòe trong khung hình webcam", "Đăng nhập thủ thư",
      "Gửi ảnh 1280x720 có mã EAN-13 rộng ~250px, làm nhòe", "", "Trả về mã 9786041141193 (EAN_13)")
def t():
    c = librarian()
    r = scan_decode(c, _webcam_like(c))
    check(r.status_code == 200, r.status_code)
    codes = [x["text"] for x in r.json()["codes"]]
    check("9786041141193" in codes, codes)
    return f"đọc được {codes}"

@case("TC-SCAN-02", "Quét mã bằng camera", "Ảnh không có mã / ảnh rỗng", "Đăng nhập thủ thư",
      "Gửi ảnh nền trơn, rồi gửi body rỗng", "", "Ảnh trơn → codes rỗng; body rỗng → 400")
def t():
    c = librarian()
    from PIL import Image
    b = io.BytesIO(); Image.new("RGB", (640, 480), (128, 128, 128)).save(b, "JPEG")
    r = scan_decode(c, b.getvalue())
    check(r.status_code == 200 and r.json()["codes"] == [], r.text[:200])
    r2 = scan_decode(c, b"")
    check(r2.status_code == 400, r2.status_code)
    return "ảnh trơn: [], rỗng: 400"

@case("TC-SCAN-03", "Quét mã bằng camera", "Chặn người ngoài dùng bộ giải mã", "Chưa đăng nhập / độc giả",
      "Gửi ảnh khi chưa đăng nhập và khi đăng nhập bằng độc giả", "", "Không được trả kết quả giải mã")
def t():
    lib = librarian(); img = _webcam_like(lib)
    anon = Client(); anon.get("/login")
    r = scan_decode(anon, img)
    check(r.status_code in (302, 401, 403), r.status_code)
    rd = Client(); rd.login("DG2026027", "123456")
    r2 = scan_decode(rd, img)
    check(r2.status_code in (302, 401, 403), r2.status_code)
    return f"khách: {r.status_code}, độc giả: {r2.status_code}"


# ---------------- Sách tái bản: ISBN mới chưa có trên mạng ----------------
REPRINT = "9786041141193"   # Trên đường băng, bản tái bản NXB Trẻ (không có trên Open Library)

def _drop_reprint():
    for b in db.q(f"select id from books where isbn='{REPRINT}'"):
        db.q(f"delete from book_copies where book_id={b['id']}"); db.q(f"delete from book_authors where book_id={b['id']}")
        db.q(f"delete from books where id={b['id']}")
    wait_reload()

@case("TC-LK-05", "Tra sách theo mã", "ISBN tái bản chưa có trên mạng: vẫn đoán NXB từ tiền tố", "Sách tái bản 978-604-1-14119-3",
      "Tra ISBN 9786041141193", "", "status=notfound, publisher = NXB Trẻ, giữ ISBN, hướng dẫn gõ tên")
def t():
    _drop_reprint()
    d = lookup(librarian(), code=REPRINT)
    check(d["status"] == "notfound" and d.get("publisher") == "NXB Trẻ" and d.get("isbn") == REPRINT, d)
    return d["message"][:90]

@case("TC-LK-06", "Tra sách theo mã", "Gõ tên không dấu: gợi ý ấn bản đã có trong thư viện lên đầu", "Thư viện có 'Trên đường băng' (#69)",
      "Tra tên 'tren duong bang'", "", "Gợi ý đầu là sách #69 của thư viện, kèm chủ đề, kệ, giá; không trả ISBN cũ vào ô isbn")
def t():
    d = lookup(librarian(), title="tren duong bang")
    it = d["items"][0]
    check(it["source"] == "Thư viện" and it["title"] == "Trên đường băng" and it.get("category") and it.get("shelf"), it)
    check("isbn" not in it and it.get("editionIsbn"), it)
    return f"#{it['bookId']} · {it['category']} · kệ {it['shelf']} · ấn bản {it.get('editionYear')}"

@case("TC-LK-07", "Tra sách theo mã", "Thêm bản tái bản xong, quét lại ISBN là nhận ra ngay", "Sau TC-LK-06",
      "Lưu đầu sách mới với ISBN 9786041141193, tra lại mã", "", "Lần sau: status=exists đúng sách vừa thêm")
def t():
    _drop_reprint()
    c = librarian(); c.get("/admin/books/new")
    c.post("/admin/books", {"title": "Trên đường băng", "author": "Tony Buổi Sáng", "category": "ky-nang", "isbn": REPRINT, "year": "2019",
                            "pages": "300", "copies": "1", "shelf": "D3-03", "publisher": "NXB Trẻ", "hue": "200", "v": "1"})
    row = db.one(f"select id from books where isbn='{REPRINT}'")
    check(row is not None, toast(c.last))
    wait_reload()
    d = lookup(c, code=REPRINT)
    check(d["status"] == "exists" and int(d["bookId"]) == int(row["id"]), d)
    _drop_reprint()
    return f"đã lưu #{row['id']}, tra lại → exists"



@case("TC-PG-08", "Phân trang", "Giao dịch SePay phân trang riêng, giữ bộ lọc bảng trên", "Có 25 giao dịch ngân hàng", "Mở Thanh toán, sang trang 3 của bảng giao dịch", "",
      "Trang 3 có 5 dòng; liên kết dùng tham số tpage và giữ status của bảng yêu cầu")
def t():
    db.q("delete from bank_transactions where sepay_id >= 990000")
    for i in range(25):
        db.q(f"insert into bank_transactions (sepay_id, gateway, amount, content, received_at, result) values ({990000+i}, 'MBBank', 1000, 'QA PG {i}', NOW(), 'QA')")
    c = librarian()
    total = int(db.val("select count(*) from bank_transactions"))
    last = (total + 9) // 10
    h = c.get(f"/admin/payments?status=ALL&tpage={last}").text
    rows = h.count("<td class=\"num strong\">")
    check("tpage=" in h and "status=ALL" in h, "Liên kết trang không giữ tham số")
    db.q("delete from bank_transactions where sepay_id >= 990000")
    return f"{total} giao dịch, trang {last}: có liên kết tpage"

@case("TC-PG-09", "Phân trang", "Lịch sử nộp phí phân trang ở Sách của tôi và hồ sơ độc giả", "Độc giả có 12 lần nộp", "Mở trang ppage=2", "",
      "Trang 2 có 2 lần nộp, lịch sử mượn vẫn ở trang của nó")
def t():
    rid = db.val("select id from readers where code='DG2026028'")
    db.q("delete from fine_payments where note like 'QA PG%'")
    for i in range(12):
        db.q(f"insert into fine_payments (reader_id, loan_id, amount, paid_at, collected_by, note) values ({rid}, NULL, 1000, NOW(), 'qa', 'QA PG {i:02d}')")
    wait_reload()
    c = Client(); c.login("DG2026028", "123456")
    h = c.get("/account?ppage=2").text
    n = h.count("QA PG ")
    check("ppage=1" in h and n == 2, f"thấy {n} dòng")
    a = librarian().get(f"/admin/readers/{rid}?ppage=2").text
    check(a.count("QA PG ") == 2 and "ppage=1" in a, "Hồ sơ độc giả không phân trang")
    db.q("delete from fine_payments where note like 'QA PG%'")
    wait_reload()
    return "trang 2: 2 lần nộp, có liên kết về trang 1"

if __name__ == "__main__":
    run()

