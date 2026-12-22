<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Thẻ thư viện khổ 85,6 x 54 mm có mã QR, mở hộp thoại in ngay --%>
<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="UTF-8">
  <title>Thẻ ${reader.code}</title>
  <style>
    @page { size: A4; margin: 15mm; }
    body { font-family: Arial, Helvetica, sans-serif; margin: 0; padding: 20px; color: #111; }
    .card { width: 85.6mm; height: 54mm; border-radius: 3.5mm; padding: 4mm 5mm; box-sizing: border-box;
            background: linear-gradient(135deg, #2f4cf5, #6a3df0); color: #fff; display: flex; justify-content: space-between;
            -webkit-print-color-adjust: exact; print-color-adjust: exact; }
    .l { display: flex; flex-direction: column; justify-content: space-between; min-width: 0; }
    .lib { font-size: 8pt; opacity: .85; text-transform: uppercase; letter-spacing: .5px; }
    .name { font-size: 13pt; font-weight: bold; margin-top: 2mm; line-height: 1.15; }
    .sub { font-size: 7.5pt; opacity: .85; margin-top: 1mm; }
    .code { font-family: "Courier New", monospace; font-size: 12pt; font-weight: bold; letter-spacing: 1px; }
    .exp { font-size: 7pt; opacity: .85; }
    .qr { background: #fff; border-radius: 2mm; padding: 1.5mm; align-self: center; }
    .qr img { width: 27mm; height: 27mm; display: block; image-rendering: pixelated; }
    .qr img.bc { width: 29mm; height: 8mm; margin: 1.5mm -1mm 0; }
    .note { font-size: 13px; color: #555; margin-top: 16px; }
    @media print { .note { display: none; } body { padding: 0; } }
  </style>
</head>
<body>
  <div class="card">
    <div class="l">
      <div>
        <div class="lib"><c:out value="${settings.libraryName}"/></div>
        <div class="name"><c:out value="${reader.name}"/></div>
        <div class="sub"><c:out value="${reader.type}"/><c:if test="${not empty reader.faculty}"> · <c:out value="${reader.faculty}"/></c:if></div>
        <c:if test="${not empty reader.studentCode}"><div class="sub">${reader.studentCodeLabel}: <c:out value="${reader.studentCode}"/></div></c:if>
      </div>
      <div><div class="code">${reader.code}</div><div class="exp">Hạn thẻ ${reader.expiryDate}</div></div>
    </div>
    <div class="qr"><img src="${ctx}/qr/${reader.code}" alt="QR ${reader.code}"><img class="bc" src="${ctx}/qr/bar/${reader.code}" alt="Mã vạch ${reader.code}"></div>
  </div>
  <p class="note">Khổ thẻ 85,6 x 54 mm. In ra giấy cứng hoặc chọn "Lưu dưới dạng PDF".</p>
  <script>window.addEventListener('load', function () { setTimeout(function () { window.print(); }, 300); });</script>
</body>
</html>
