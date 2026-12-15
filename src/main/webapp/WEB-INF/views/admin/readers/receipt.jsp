<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Biên nhận mượn / trả trong ngày của một độc giả (US-26). Model: reader, day, borrowed, returned, fineTotal --%>
<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="UTF-8">
  <title>Biên nhận ${reader.code} ngày ${day}</title>
  <style>
    @page { size: A5; margin: 12mm; }
    body { font-family: Arial, Helvetica, sans-serif; color: #111; font-size: 12px; margin: 0; padding: 20px; }
    h1 { font-size: 16px; text-align: center; margin: 4px 0 2px; }
    .c { text-align: center; color: #555; }
    table { width: 100%; border-collapse: collapse; margin-top: 8px; }
    th, td { border-bottom: 1px solid #ddd; padding: 5px 4px; text-align: left; vertical-align: top; }
    th { background: #f3f5fb; -webkit-print-color-adjust: exact; print-color-adjust: exact; }
    .r { text-align: right; }
    .sign { display: flex; justify-content: space-between; margin-top: 28px; text-align: center; }
    .sign div { width: 45%; }
    .bar { margin-bottom: 12px; }
    @media print { .bar { display: none; } body { padding: 0; } }
  </style>
</head>
<body>
  <div class="bar"><button onclick="window.print()">In / Lưu PDF</button></div>
  <div class="c"><b><c:out value="${settings.libraryName}"/></b></div>
  <h1>BIÊN NHẬN MƯỢN / TRẢ SÁCH</h1>
  <div class="c">Ngày ${day}</div>
  <p>Độc giả: <b><c:out value="${reader.name}"/></b> · Mã thẻ <b>${reader.code}</b></p>

  <b>Sách mượn (${fn:length(borrowed)})</b>
  <table>
    <tr><th>Mã bản</th><th>Tên sách</th><th>Hạn trả</th></tr>
    <c:forEach items="${borrowed}" var="l"><tr><td>${l.copyCode}</td><td><c:out value="${l.book.title}"/></td><td>${l.dueDate}</td></tr></c:forEach>
    <c:if test="${empty borrowed}"><tr><td colspan="3">Không có</td></tr></c:if>
  </table>

  <p style="margin-top:14px"><b>Sách trả (${fn:length(returned)})</b></p>
  <table>
    <tr><th>Mã bản</th><th>Tên sách</th><th>Hạn</th><th class="r">Phí</th></tr>
    <c:forEach items="${returned}" var="l"><tr><td>${l.copyCode}</td><td><c:out value="${l.book.title}"/><c:if test="${l.lost}"> (báo mất)</c:if></td><td>${l.dueDate}</td><td class="r">${l.fineText}</td></tr></c:forEach>
    <c:if test="${empty returned}"><tr><td colspan="4">Không có</td></tr></c:if>
  </table>
  <p class="r">Tổng phí phát sinh: <b>${fineTotalText}</b> · Còn nợ hiện tại: <b>${reader.debtText}</b></p>

  <div class="sign"><div>Độc giả<br><br><br>&nbsp;</div><div>Thủ thư<br><br><br><c:out value="${user.name}"/></div></div>
</body>
</html>
