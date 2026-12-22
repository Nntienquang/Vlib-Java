<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Tờ in mã vạch bìa sách (ISBN-13 / EAN-13 893... / EAN-8 / UPC-A) vẽ lại từ dữ liệu, khổ A4, 3 cột.
     Dùng khi demo hoặc test không có sách thật: in ra hoặc quét thẳng trên màn hình. Model: books --%>
<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="UTF-8">
  <title>Mã vạch bìa - ${fn:length(books)} đầu sách</title>
  <style>
    @page { size: A4; margin: 10mm; }
    * { box-sizing: border-box; }
    body { margin: 0; font-family: Arial, Helvetica, sans-serif; color: #111; }
    .bar { padding: 12px 16px; background: #f3f5fb; display: flex; gap: 12px; align-items: center; font-size: 14px; flex-wrap: wrap; }
    .bar button { padding: 8px 14px; border: 0; border-radius: 8px; background: #2f4cf5; color: #fff; font-weight: bold; cursor: pointer; }
    .sheet { display: grid; grid-template-columns: repeat(3, 1fr); gap: 4mm; padding: 6mm; }
    .tag { border: 1px dashed #999; border-radius: 2mm; padding: 3mm; text-align: center; break-inside: avoid; page-break-inside: avoid; }
    .tag img { width: 48mm; height: 16mm; display: block; margin: 0 auto 1mm; image-rendering: pixelated; }
    .code { font-family: "Courier New", monospace; font-weight: bold; font-size: 11pt; letter-spacing: 1px; }
    .t { font-size: 8.5pt; line-height: 1.25; max-height: 2.5em; overflow: hidden; margin-top: 1mm; }
    .s { font-size: 7pt; color: #555; margin-top: .5mm; }
    @media print { .bar { display: none; } .sheet { padding: 0; } }
  </style>
</head>
<body>
  <div class="bar">
    <b>${fn:length(books)} mã vạch bìa</b>
    <span>Mã vạch vẽ lại từ ISBN / mã vạch đã nhập, giống mã in trên bìa sách thật. Quét thẳng trên màn hình hoặc in ra để test ở quầy mượn trả.</span>
    <button type="button" onclick="window.print()">In / Lưu PDF</button>
  </div>
  <div class="sheet">
    <c:forEach items="${books}" var="b">
      <div class="tag">
        <img src="${ctx}/qr/ean/${b.scanCode}" alt="Mã vạch ${b.scanCode}">
        <div class="code">${b.scanCode}</div>
        <div class="t"><c:out value="${b.title}"/></div>
        <div class="s">${empty b.barcode ? 'ISBN' : 'Mã vạch bìa'} · ${b.totalCopies} bản</div>
      </div>
    </c:forEach>
  </div>
  <c:if test="${empty books}"><p style="padding:24px">Không có sách nào có ISBN hoặc mã vạch để in.</p></c:if>
</body>
</html>
