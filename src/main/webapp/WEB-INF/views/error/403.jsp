<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Trang 403: không đủ quyền, hoặc form gửi lên thiếu mã CSRF (phiên đã hết hạn) --%>
<c:set var="pageTitle" value="Không có quyền truy cập" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<main class="error-page">
  <div class="stack" style="align-items:center">
    <div class="big">403</div>
    <c:choose>
      <c:when test="${requestScope.csrfFailed}">
        <h1 class="h2">Phiên làm việc đã hết hạn</h1>
        <p class="muted" style="max-width:46ch">Form được gửi từ một trang đã mở quá lâu hoặc từ trang web khác, nên hệ thống không lưu để bảo vệ tài khoản của bạn. Hãy quay lại, tải lại trang (F5) rồi thao tác lại.</p>
      </c:when>
      <c:otherwise>
        <h1 class="h2">Bạn không có quyền xem trang này</h1>
        <p class="muted" style="max-width:46ch">Trang này chỉ dành cho <c:out value="${empty user ? 'người đã đăng nhập' : (user.staff ? 'Quản trị viên' : 'thủ thư và quản trị viên')}"/>. Nếu bạn cần quyền, hãy liên hệ quản trị viên thư viện.</p>
      </c:otherwise>
    </c:choose>
    <div class="row mt-16">
      <a class="btn" href="javascript:history.back()">Quay lại</a>
      <a class="btn btn-primary" href="${ctx}${empty user ? '/login' : (user.staff ? '/admin' : '/account')}">${empty user ? 'Đăng nhập' : 'Về trang của tôi'}</a>
    </div>
  </div>
</main>
</body>
</html>
