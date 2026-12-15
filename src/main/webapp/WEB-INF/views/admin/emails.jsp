<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Nhật ký email (US-41). Model: pg (PageResult<EmailLog>), pageBase, kind, mailEnabled, mailHost --%>
<c:set var="pageTitle" value="Nhật ký email" />
<c:set var="nav" value="emails" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Nhật ký email</h1>
          <p class="muted">
            <c:choose>
              <c:when test="${mailEnabled}">Đang gửi thật qua <span class="mono"><c:out value="${mailHost}"/></span>.</c:when>
              <c:otherwise>Chế độ thử: email không gửi ra ngoài mà ghi lại ở đây (trạng thái <b>Đã ghi</b>). Bật gửi thật trong <span class="mono">mail.properties</span>.</c:otherwise>
            </c:choose>
            Mỗi phiếu chỉ được nhắc tối đa 1 lần mỗi ngày.
          </p>
        </div>
        <div class="row">
          <c:if test="${user.role == 'ADMIN'}"><form action="${ctx}/admin/emails/test" method="post"><button class="btn" type="submit"><i data-lucide="send"></i>Gửi email thử</button></form></c:if>
          <form action="${ctx}/admin/emails/run" method="post">
            <button class="btn btn-primary" type="submit" data-confirm="Chạy ngay tác vụ 7:00: nhắc sắp hạn, nhắc quá hạn, hủy giữ sách quá hạn?"><i data-lucide="play"></i>Chạy tác vụ hằng ngày</button>
          </form>
        </div>
      </div>
      <div class="panel">
        <div class="toolbar">
          <div class="tabs">
            <a href="${ctx}/admin/emails" class="${empty kind ? 'active' : ''}">Tất cả</a>
            <a href="${ctx}/admin/emails?kind=DUE_SOON" class="${kind == 'DUE_SOON' ? 'active' : ''}">Sắp hạn</a>
            <a href="${ctx}/admin/emails?kind=OVERDUE" class="${kind == 'OVERDUE' ? 'active' : ''}">Quá hạn</a>
            <a href="${ctx}/admin/emails?kind=READY" class="${kind == 'READY' ? 'active' : ''}">Sách sẵn sàng</a>
            <c:if test="${user.role == 'ADMIN'}"><a href="${ctx}/admin/emails?kind=RESET" class="${kind == 'RESET' ? 'active' : ''}">Đặt lại mật khẩu</a></c:if>
          </div>
        </div>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Thời gian</th><th>Người nhận</th><th>Loại</th><th>Tiêu đề</th><th>Trạng thái</th><th></th></tr></thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="6" class="muted" style="text-align:center;padding:40px">Chưa có email nào.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="e">
                <tr>
                  <td class="mono small">${e.createdText}</td>
                  <td class="small"><c:out value="${e.to}"/></td>
                  <td class="small">${e.kindLabel}</td>
                  <td class="small"><c:out value="${e.subject}"/></td>
                  <td>
                    <c:choose>
                      <c:when test="${e.status == 'SENT'}"><span class="badge badge-success">Đã gửi</span></c:when>
                      <c:when test="${e.status == 'LOGGED'}"><span class="badge badge-info">Đã ghi</span></c:when>
                      <c:otherwise><span class="badge badge-danger" title="<c:out value='${e.error}'/>">Lỗi</span></c:otherwise>
                    </c:choose>
                  </td>
                  <td><button class="btn btn-ghost btn-sm" type="button" data-preview="${e.id}" data-subject="${fn:escapeXml(e.subject)}">Xem</button></td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="email" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>
    </div>
  </main>
</div>
<dialog class="modal" id="previewModal" style="max-width:720px;width:92vw">
  <div class="modal-head"><h2 class="h3" id="previewTitle">Email</h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
  <%-- sandbox: nội dung email hiển thị trong khung cô lập, không chạy được script --%>
  <iframe id="previewFrame" sandbox="" style="width:100%;height:60vh;border:0;background:#fff"></iframe>
</dialog>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script>
  document.addEventListener('click', function (e) {
    var b = e.target.closest('[data-preview]');
    if (!b) return;
    document.getElementById('previewTitle').textContent = b.getAttribute('data-subject');
    document.getElementById('previewFrame').src = VLIB.ctx + '/admin/emails/' + b.getAttribute('data-preview') + '/body';
    document.getElementById('previewModal').showModal();
  });
</script>
</body>
</html>
