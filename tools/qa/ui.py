"""Kiểm thử giao diện bằng trình duyệt thật (Playwright/Chromium): chạy JavaScript, form, hộp thoại, màn hình điện thoại."""
import asyncio, json, re, time
from datetime import date, timedelta
from playwright.async_api import async_playwright
import db
import os
BASE = os.environ.get("VLIB_BASE", "http://localhost:8080/vlib")
RESULTS = []
def rec(cid, module, title, pre, steps, data, expected, ok, actual, prio="Cao"):
    RESULTS.append(dict(id=cid, module=module, title=title, pre=pre, steps=steps, data=data, expected=expected, prio=prio,
                        status="Đạt" if ok else "Không đạt", actual=actual))
    print(("Đạt " if ok else "Không đạt ") + cid + " " + title + " -> " + actual, flush=True)

async def login(page, u, p):
    await page.goto(BASE + "/login"); await page.fill("#username", u); await page.fill("#password", p)
    await page.click("#loginForm button[type=submit]"); await page.wait_for_load_state("networkidle")

async def main():
    async with async_playwright() as pw:
        b = await pw.chromium.launch()
        # ---------- UI-03: mượn bằng màn hình quét QR (nhập tay như máy quét USB) ----------
        ctx = await b.new_context(viewport={"width": 1366, "height": 900}); page = await ctx.new_page()
        errors = []; page.on("pageerror", lambda e: errors.append(str(e)))
        await login(page, "thuthu", "123456")
        reader = db.val("""select r.code from readers r where r.status='ACTIVE' and not exists (select 1 from loans l where l.reader_id=r.id and l.return_date is null and l.due_date<CURDATE())
            and (select count(*) from loans l where l.reader_id=r.id and l.return_date is null) <= 2
            and coalesce((select sum(greatest(datediff(l.return_date,l.due_date),0)*l.fine_per_day + l.lost_fee) from loans l where l.reader_id=r.id and l.return_date is not null),0)
                <= coalesce((select sum(amount) from fine_payments f where f.reader_id=r.id),0) order by r.id limit 1""")
        copy = db.val("select bc.code from book_copies bc where bc.status='GOOD' and not exists (select 1 from loans l where l.copy_code=bc.code and l.return_date is null) and not exists (select 1 from reservations r where r.book_id=bc.book_id) order by bc.code limit 1")
        await page.goto(BASE + "/admin/circulation"); await page.wait_for_load_state("networkidle")
        for code in (reader, copy):
            await page.fill("#codeInput", code); await page.press("#codeInput", "Enter"); await page.wait_for_timeout(700)
        await page.click("#confirmBtn"); await page.wait_for_timeout(1200)
        toast = await page.locator(".toast").last.inner_text() if await page.locator(".toast").count() else ""
        ok = db.val(f"select count(*) from loans where copy_code='{copy}' and return_date is null") == "1" and "mượn 1 cuốn" in toast
        rec("TC-UI-03", "Giao diện & lỗi", "Cho mượn trên màn hình quét QR (nhập mã như máy quét USB)", "Đăng nhập thủ thư",
            "1. Mở Mượn / trả bằng QR  2. Gõ mã thẻ + Enter  3. Gõ mã sách + Enter  4. Xác nhận cho mượn", f"{reader}, {copy}",
            "Hiện thông tin độc giả và sách trong phiếu; xác nhận xong có thông báo, phiếu lưu vào CSDL", ok, toast.strip() or "không có thông báo")
        # trả lại sách bằng chế độ Nhận trả
        await page.click("#modeTabs [data-mode=return]"); await page.wait_for_timeout(300)
        await page.fill("#codeInput", copy); await page.press("#codeInput", "Enter"); await page.wait_for_timeout(700)
        await page.click("#confirmBtn"); await page.wait_for_timeout(1200)
        ok2 = db.val(f"select count(*) from loans where copy_code='{copy}' and return_date is null") == "0"
        rec("TC-UI-04", "Giao diện & lỗi", "Nhận trả trên màn hình quét QR", "Sách vừa cho mượn ở TC-UI-03",
            "Chọn tab Nhận trả, gõ mã sách + Enter, Xác nhận", copy, "Phiếu đóng, ngày trả = hôm nay", ok2, "Đã đóng phiếu" if ok2 else "Phiếu vẫn mở")

        # ---------- UI-05: form thêm sách trong trình duyệt (mã CSRF được JS chèn tự động) ----------
        await ctx.close(); ctx = await b.new_context(viewport={"width": 1366, "height": 900}); page = await ctx.new_page()
        page.on("pageerror", lambda e: errors.append(str(e)))
        await login(page, "admin", "admin123")
        await page.goto(BASE + "/admin/books/new")
        hidden = await page.locator("form[method=post] input[name=_csrf]").count()
        await page.fill("#title", "Sách UI Playwright"); await page.fill("#author", "Trình duyệt")
        await page.fill("#isbn", ""); await page.fill("#copies", "2")
        await page.click("form[method=post] button[type=submit].btn-primary"); await page.wait_for_load_state("networkidle")
        okb = db.val("select count(*) from books where title='Sách UI Playwright'") == "1"
        rec("TC-UI-05", "Giao diện & lỗi", "Gửi form trong trình duyệt có mã CSRF tự chèn", "Đăng nhập admin",
            "Mở Thêm đầu sách, điền tên, tác giả, bấm Thêm sách", "Sách UI Playwright", "Form có ô ẩn _csrf; sách được lưu, quay về danh sách",
            okb and hidden >= 1, f"Ô _csrf: {hidden}; sách lưu: {okb}")

        # ---------- UI-06: hộp thoại Thu phí ----------
        lid = db.val("""select l.id from loans l left join (select loan_id, sum(amount) paid from fine_payments group by loan_id) p on p.loan_id=l.id
                       where l.return_date is not null and (greatest(datediff(l.return_date,l.due_date),0)*l.fine_per_day + l.lost_fee - coalesce(p.paid,0)) > 0 limit 1""")
        if lid:
            await page.goto(BASE + "/admin/loans?status=UNPAID"); await page.wait_for_load_state("networkidle")
            await page.click(f"[data-pay='{lid}']"); await page.wait_for_timeout(300)
            visible = await page.locator("#payModal").is_visible()
            await page.click("#payForm button[type=submit]"); await page.wait_for_load_state("networkidle")
            t = await page.locator(".toast").last.inner_text() if await page.locator(".toast").count() else ""
            okp = visible and "Đã thu" in t
            rec("TC-UI-06", "Giao diện & lỗi", "Hộp thoại Thu phí", "Có phiếu nợ phí", "Tab Nợ phí, bấm Thu phí, Xác nhận đã thu", f"phiếu #{lid}",
                "Hộp thoại hiện số tiền còn nợ; xác nhận xong có thông báo Đã thu, phiếu hết khỏi tab Nợ phí", okp, t.strip())

        # ---------- UI-07: không lỗi JavaScript trên mọi trang ----------
        pages = ["/admin", "/admin/books", "/admin/books/1/edit", "/admin/labels", "/admin/categories", "/admin/loans", "/admin/readers",
                 "/admin/readers/1", "/admin/users", "/admin/settings", "/admin/reports", "/admin/emails", "/admin/audit", "/admin/circulation",
                 "/admin/authors", "/admin/publishers", "/admin/reviews", "/", "/books", "/books/1", "/books/4"]
        errs_before = len(errors)
        for p_ in pages:
            await page.goto(BASE + p_); await page.wait_for_load_state("networkidle")
        js = errors[errs_before:]
        rec("TC-UI-07", "Giao diện & lỗi", "Không có lỗi JavaScript trên các trang", "Đăng nhập admin", f"Mở lần lượt {len(pages)} trang", ", ".join(pages[:4]) + "...",
            "Không có lỗi JavaScript nào", not js, "0 lỗi" if not js else "; ".join(js[:3]))

        # ---------- UI-08: màn hình điện thoại 390px không tràn ngang ----------
        m = await b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2, is_mobile=True, has_touch=True)
        mp = await m.new_page(); await login(mp, "DG2026003", "123456")
        over = []
        for p_ in ["/", "/books", "/books/1", "/books/4", "/account", "/account/password", "/account/profile"]:
            await mp.goto(BASE + p_); await mp.wait_for_load_state("networkidle")
            w = await mp.evaluate("document.documentElement.scrollWidth")
            if w > 392: over.append(f"{p_}={w}px")
            await mp.screenshot(path=f"shots/mobile{p_.replace('/', '_') or '_home'}.png", full_page=False)
        ma = await b.new_context(viewport={"width": 390, "height": 844}, is_mobile=True); ap = await ma.new_page()
        await login(ap, "admin", "admin123")
        for p_ in ["/admin", "/admin/loans", "/admin/readers/2", "/admin/authors", "/admin/publishers", "/admin/reviews", "/admin/reservations", "/admin/labels", "/admin/categories", "/admin/payments?status=ALL", "/admin/settings"]:
            await ap.goto(BASE + p_); await ap.wait_for_load_state("networkidle")
            w = await ap.evaluate("document.documentElement.scrollWidth")
            if w > 392: over.append(f"{p_}={w}px")
        rec("TC-UI-08", "Giao diện & lỗi", "Hiển thị trên điện thoại (390px)", "", "Mở trang chủ, tra cứu, chi tiết sách, tài khoản, tổng quan, phiếu mượn trên màn hình 390px",
            "iPhone 12/13/14", "Không tràn ngang (bảng dài cuộn trong khung riêng)", not over, "Không trang nào tràn" if not over else ", ".join(over), "Trung bình")
        await b.close()
    json.dump(RESULTS, open("ui_results.json", "w"), ensure_ascii=False, indent=1)

asyncio.run(main())
