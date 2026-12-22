<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Thủ thư xem một yêu cầu chuyển khoản: hiện QR cho độc giả quét tại quầy, xác nhận tay hoặc hủy.
     Model: pay, reader, loans, qrUrl, statusUrl, autoConfirm --%>
<c:set var="pageTitle" value="Thanh toán ${pay.code}" />
<c:set var="nav" value="payments" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content" style="max-width:1080px">
      <div class="content-head">
        <div>
          <nav class="crumbs" aria-label="Đường dẫn"><a href="${ctx}/admin/payments">Thanh toán</a><i data-lucide="chevron-right" style="width:14px"></i><span class="mono">${pay.code}</span></nav>
          <h1 class="h1 mt-8">Yêu cầu <span class="mono">${pay.code}</span></h1>
          <p class="muted">Độc giả <a class="strong" href="${ctx}/admin/readers/${pay.readerId}"><c:out value="${pay.readerName}"/></a> <span class="mono">${pay.readerCode}</span>
            · tạo ${pay.createdAtText} bởi <c:out value="${pay.createdBy}"/></p>
        </div>
        <c:if test="${pay.pending}">
          <div class="row" style="flex-wrap:wrap">
            <form method="post" action="${ctx}/admin/payments/${pay.code}/confirm">
              <button class="btn btn-primary" type="submit" data-confirm="Xác nhận đã thấy ${pay.amountText} với nội dung ${pay.code} về tài khoản thư viện?"><i data-lucide="badge-check"></i>Xác nhận đã nhận tiền</button></form>
            <form method="post" action="${ctx}/admin/payments/${pay.code}/cancel">
              <button class="btn" type="submit" data-confirm="Hủy yêu cầu ${pay.code}?"><i data-lucide="x"></i>Hủy yêu cầu</button></form>
          </div>
        </c:if>
      </div>

      <div class="grid grid-main" style="align-items:start">
        <div class="panel panel-body"><%@ include file="/WEB-INF/views/common/pay-qr.jspf" %></div>
        <div class="panel">
          <div class="panel-head"><h2 class="h3">Phiếu mượn trong yêu cầu</h2><span class="badge plain">${fn:length(loans)} phiếu</span></div>
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>Phiếu</th><th>Sách</th><th class="num">Còn nợ lúc này</th></tr></thead>
              <tbody>
                <c:forEach items="${loans}" var="l">
                  <tr><td class="mono small">#${l.id}</td><td class="small"><c:out value="${l.book.title}"/><div class="tiny muted">${l.lost ? 'Đền sách mất' : 'Trả trễ '.concat(l.overdueDays).concat(' ngày')}</div></td>
                    <td class="num small ${l.fineOwed > 0 ? 'strong' : 'muted'}">${l.fineOwedText}</td></tr>
                </c:forEach>
              </tbody>
              <tfoot><tr><td colspan="2" class="strong">Số tiền yêu cầu</td><td class="num strong">${pay.amountText}</td></tr></tfoot>
            </table>
          </div>
          <div class="panel-body small muted">
            <c:choose>
              <c:when test="${autoConfirm}">Đã nối SePay: tiền về tài khoản là yêu cầu tự chuyển sang “Đã thanh toán”. Chỉ bấm xác nhận tay khi SePay gặp sự cố.</c:when>
              <c:otherwise>Chưa nối SePay: mở app ngân hàng của thư viện, thấy giao dịch đúng số tiền và nội dung <span class="mono">${pay.code}</span> thì bấm “Xác nhận đã nhận tiền”.</c:otherwise>
            </c:choose>
          </div>
        </div>
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
