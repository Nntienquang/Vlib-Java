<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Thanh toán chuyển khoản. Model: pg (PageResult<PaymentRequest>), status, q, pageBase, transactions, autoConfirm, bankReady --%>
<c:set var="pageTitle" value="Thanh toán" />
<c:set var="nav" value="payments" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Thanh toán chuyển khoản</h1>
          <p class="muted">Độc giả tự tạo mã VietQR ở trang “Sách của tôi”, hoặc thủ thư tạo ở trang chi tiết độc giả.
            <c:choose>
              <c:when test="${autoConfirm}"><span class="badge badge-success plain">Tự động xác nhận qua SePay</span></c:when>
              <c:otherwise><span class="badge badge-warning plain">Xác nhận tay</span> (chưa nối SePay)</c:otherwise>
            </c:choose>
          </p>
        </div>
      </div>
      <c:if test="${!bankReady}">
        <div class="alert alert-info mt-16"><i data-lucide="info"></i><span>Chưa cài tài khoản nhận tiền. Quản trị viên vào <a class="strong" href="${ctx}/admin/settings#bank">Cài đặt → Nhận phí chuyển khoản</a> để bật.</span></div>
      </c:if>

      <div class="panel mt-16">
        <div class="toolbar">
          <div class="tabs">
            <a href="${ctx}/admin/payments?status=PENDING&q=${fn:escapeXml(q)}" class="${status == 'PENDING' ? 'active' : ''}">Đang chờ</a>
            <a href="${ctx}/admin/payments?status=PAID&q=${fn:escapeXml(q)}" class="${status == 'PAID' ? 'active' : ''}">Đã thanh toán</a>
            <a href="${ctx}/admin/payments?status=CANCELLED&q=${fn:escapeXml(q)}" class="${status == 'CANCELLED' ? 'active' : ''}">Đã hủy</a>
            <a href="${ctx}/admin/payments?status=ALL&q=${fn:escapeXml(q)}" class="${status == 'ALL' ? 'active' : ''}">Tất cả</a>
          </div>
          <form class="input-icon" action="${ctx}/admin/payments" method="get" role="search">
            <input type="hidden" name="status" value="${fn:escapeXml(status)}">
            <i data-lucide="search"></i>
            <input class="input" name="q" value="${fn:escapeXml(q)}" placeholder="Mã VLIB, tên hoặc mã thẻ độc giả" aria-label="Tìm thanh toán">
          </form>
        </div>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Mã</th><th>Độc giả</th><th class="num">Số tiền</th><th>Tạo lúc</th><th>Trạng thái</th><th>Ghi nhận</th></tr></thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="6" class="muted" style="text-align:center;padding:40px">Không có yêu cầu nào.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="p">
                <tr>
                  <td><a class="mono strong" href="${ctx}/admin/payments/${p.code}">${p.code}</a></td>
                  <td class="small"><a href="${ctx}/admin/readers/${p.readerId}"><c:out value="${p.readerName}"/></a><div class="tiny muted mono">${p.readerCode}</div></td>
                  <td class="num strong">${p.amountText}</td>
                  <td class="mono small">${p.createdAtText}</td>
                  <td>
                    <c:choose>
                      <c:when test="${p.displayStatus == 'PAID'}"><span class="badge badge-success">${p.statusLabel}</span></c:when>
                      <c:when test="${p.displayStatus == 'EXPIRED'}"><span class="badge badge-warning">${p.statusLabel}</span></c:when>
                      <c:when test="${p.displayStatus == 'CANCELLED'}"><span class="badge">${p.statusLabel}</span></c:when>
                      <c:otherwise><span class="badge badge-info">${p.statusLabel}</span></c:otherwise>
                    </c:choose>
                  </td>
                  <td class="small"><c:if test="${p.paid}"><span class="mono">${p.paidAtText}</span><div class="tiny muted">${p.paidViaLabel}<c:if test="${p.paidVia == 'MANUAL'}"> · <c:out value="${p.confirmedBy}"/></c:if></div></c:if></td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="yêu cầu" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>

      <div class="panel mt-24" id="bank">
        <div class="panel-head"><h2 class="h3">Giao dịch SePay báo về</h2><span class="small muted">${txPg.total} giao dịch, mới nhất trước, kể cả giao dịch không khớp mã</span></div>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Thời điểm</th><th class="num">Số tiền</th><th>Nội dung</th><th>Mã khớp</th><th>Kết quả</th></tr></thead>
            <tbody>
              <c:if test="${empty txPg.items}"><tr><td colspan="5" class="muted" style="text-align:center;padding:28px">${autoConfirm ? 'Chưa có giao dịch nào.' : 'Chưa nối SePay nên chưa có giao dịch tự động.'}</td></tr></c:if>
              <c:forEach items="${txPg.items}" var="t">
                <tr>
                  <td class="mono small">${t.receivedAtText}<div class="tiny muted"><c:out value="${t.gateway}"/> <c:out value="${t.referenceCode}"/></div></td>
                  <td class="num strong">${t.amountText}</td>
                  <td class="small"><c:out value="${t.content}"/></td>
                  <td><c:if test="${not empty t.matchedCode}"><a class="mono small" href="${ctx}/admin/payments/${t.matchedCode}">${t.matchedCode}</a></c:if></td>
                  <td class="small"><c:out value="${t.result}"/></td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pg" value="${txPg}" /><c:set var="pageBase" value="${txBase}" /><c:set var="pgParam" value="tpage" /><c:set var="pgSizeParam" value="tsize" /><c:set var="pgHash" value="#bank" /><c:set var="pgNoSize" value="${true}" /><c:set var="pgLabel" value="giao dịch" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
        <c:remove var="pg" scope="page" /><c:remove var="pageBase" scope="page" /><c:remove var="pgParam" scope="page" /><c:remove var="pgSizeParam" scope="page" /><c:remove var="pgHash" scope="page" /><c:remove var="pgNoSize" scope="page" /><c:remove var="pgLabel" scope="page" />
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
