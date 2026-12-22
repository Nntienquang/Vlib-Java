<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Tờ nhãn khổ A4, 4 cột: mã QR (camera, máy quét 2D) + mã vạch Code 128 (máy quét laser/USB) (US-44). Trình duyệt mở hộp thoại in: chọn "Lưu dưới dạng PDF" để có file PDF. --%>
<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="UTF-8">
  <title>Nhãn QR - ${fn:length(copies)} bản sao</title>
  <style>
    @page { size: A4; margin: 10mm; }
    * { box-sizing: border-box; }
    body { margin: 0; font-family: Arial, Helvetica, sans-serif; color: #111; }
    .bar { padding: 12px 16px; background: #f3f5fb; display: flex; gap: 12px; align-items: center; font-size: 14px; }
    .bar button { padding: 8px 14px; border: 0; border-radius: 8px; background: #2f4cf5; color: #fff; font-weight: bold; cursor: pointer; }
    .sheet { display: grid; grid-template-columns: repeat(4, 1fr); gap: 4mm; padding: 6mm; }
    .label { border: 1px dashed #999; border-radius: 2mm; padding: 2mm; text-align: center; break-inside: avoid; page-break-inside: avoid; height: 58mm; overflow: hidden; }
    .label img { width: 27mm; height: 27mm; display: block; margin: 0 auto 1mm; image-rendering: pixelated; }
    .label img.bc { width: 40mm; height: 9mm; margin-top: 1mm; }
    .code { font-family: "Courier New", monospace; font-weight: bold; font-size: 11pt; letter-spacing: .5px; }
    .t { font-size: 8pt; line-height: 1.2; max-height: 2.4em; overflow: hidden; }
    .s { font-size: 7pt; color: #555; }
    @media print { .bar { display: none; } .sheet { padding: 0; } }
  </style>
</head>
<body>
  <div class="bar">
    <b>${fn:length(copies)} nhãn</b>
    <span>Hộp thoại in chọn khổ A4, lề mặc định. Chọn "Lưu dưới dạng PDF" để lưu file.</span>
    <button type="button" onclick="window.print()">In / Lưu PDF</button>
  </div>
  <div class="sheet">
    <c:forEach items="${copies}" var="cp">
      <div class="label">
        <img src="${ctx}/qr/${cp.code}" alt="QR ${cp.code}">
        <img class="bc" src="${ctx}/qr/bar/${cp.code}" alt="Mã vạch ${cp.code}">
        <div class="code">${cp.code}</div>
        <div class="t"><c:out value="${cp.book.title}"/></div>
        <div class="s">Kệ <c:out value="${cp.shelf}"/> · <c:out value="${settings.libraryName}"/></div>
      </div>
    </c:forEach>
  </div>
  <c:if test="${empty copies}"><p style="padding:24px">Không có bản sao nào để in.</p></c:if>
  <script>
    // Chờ ảnh QR tải xong rồi mới mở hộp thoại in
    window.addEventListener('load', function () { if (document.images.length) setTimeout(function () { window.print(); }, 300); });
  </script>
</body>
</html>
