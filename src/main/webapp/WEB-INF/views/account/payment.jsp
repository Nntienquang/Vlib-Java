<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Độc giả nộp phí bằng chuyển khoản VietQR. Model: pay (PaymentRequest), reader, loans, qrUrl, statusUrl, autoConfirm --%>
<c:set var="pageTitle" value="Nộp phí chuyển khoản" />
<c:set var="nav" value="account" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<%@ include file="/WEB-INF/views/common/site-header.jspf" %>

<main class="container" style="padding-bottom:64px">
  <div class="page-head">
    <nav class="crumbs" aria-label="Đường dẫn">
      <a href="${ctx}/account">Sách của tôi</a>
      <i data-lucide="chevron-right" style="width:14px"></i><span>Nộp phí chuyển khoản</span>
    </nav>
    <h1 class="h1 mt-8">Nộp phí chuyển khoản</h1>
    <p class="muted mt-8">Mở app ngân hàng, chọn quét mã QR rồi xác nhận. Số tiền và nội dung đã có sẵn trong mã.</p>
  </div>

  <div class="grid grid-main" style="align-items:start">
    <div class="panel panel-body">
      <%@ include file="/WEB-INF/views/common/pay-qr.jspf" %>
    </div>
    <div class="panel">
      <div class="panel-head"><h2 class="h3">Các khoản trong yêu cầu</h2><span class="small muted mono">${pay.code}</span></div>
      <div class="table-wrap">
        <table class="table">
          <thead><tr><th>Sách</th><th>Ngày trả</th><th class="num">Còn nợ</th></tr></thead>
          <tbody>
            <c:forEach items="${loans}" var="l">
              <tr><td class="small"><c:out value="${l.book.title}"/><div class="tiny muted">${l.lost ? 'Đền sách mất' : 'Trả trễ '.concat(l.overdueDays).concat(' ngày')}</div></td>
                <td class="mono small">${l.returnDate}</td><td class="num small">${l.fineOwedText}</td></tr>
            </c:forEach>
          </tbody>
          <tfoot><tr><td colspan="2" class="strong">Tổng</td><td class="num strong">${pay.amountText}</td></tr></tfoot>
        </table>
      </div>
      <div class="panel-body small muted">Tạo lúc ${pay.createdAtText}. Đã nộp tiền mặt tại quầy một phần thì hệ thống chỉ ghi số còn nợ, phần dư thư viện sẽ hoàn lại.</div>
    </div>
  </div>
</main>
<%@ include file="/WEB-INF/views/common/site-footer.jspf" %>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
