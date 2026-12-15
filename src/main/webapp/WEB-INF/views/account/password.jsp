<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Đổi mật khẩu (mọi vai trò). Model: errors (khi nhập sai) --%>
<c:set var="pageTitle" value="Đổi mật khẩu" />
<c:set var="nav" value="account" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<%@ include file="/WEB-INF/views/common/site-header.jspf" %>

<main class="container" style="padding-bottom:64px">
  <div class="page-head">
    <nav class="crumbs" aria-label="Đường dẫn">
      <a href="${ctx}${user.staff ? '/admin' : '/account'}">${user.staff ? 'Quản trị' : 'Sách của tôi'}</a>
      <i data-lucide="chevron-right" style="width:14px"></i><span>Đổi mật khẩu</span>
    </nav>
    <h1 class="h1 mt-8">Đổi mật khẩu</h1>
    <p class="muted mt-8">Tài khoản <b style="color:var(--ink)">${fn:escapeXml(user.username)}</b>. Mật khẩu mới cần ít nhất 6 ký tự.</p>
  </div>

  <form class="panel panel-body stack-lg" style="max-width:480px" action="${ctx}/account/password" method="post" data-validate>
    <div class="field">
      <label class="label" for="oldPassword">Mật khẩu hiện tại</label>
      <input class="input${not empty errors.oldPassword ? ' invalid' : ''}" id="oldPassword" name="oldPassword" type="password" autocomplete="current-password" required>
      <c:if test="${not empty errors.oldPassword}"><span class="field-error">${errors.oldPassword}</span></c:if>
    </div>
    <div class="field">
      <label class="label" for="newPassword">Mật khẩu mới</label>
      <input class="input${not empty errors.newPassword ? ' invalid' : ''}" id="newPassword" name="newPassword" type="password" minlength="6" autocomplete="new-password" required>
      <c:if test="${not empty errors.newPassword}"><span class="field-error">${errors.newPassword}</span></c:if>
    </div>
    <div class="field">
      <label class="label" for="confirm">Nhập lại mật khẩu mới</label>
      <input class="input${not empty errors.confirm ? ' invalid' : ''}" id="confirm" name="confirm" type="password" minlength="6" data-match="#newPassword" autocomplete="new-password" required>
      <c:if test="${not empty errors.confirm}"><span class="field-error">${errors.confirm}</span></c:if>
    </div>
    <div class="row">
      <a class="btn" href="${ctx}${user.staff ? '/admin' : '/account'}">Hủy</a>
      <button class="btn btn-primary" type="submit">Đổi mật khẩu</button>
    </div>
  </form>
</main>

<%@ include file="/WEB-INF/views/common/site-footer.jspf" %>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
