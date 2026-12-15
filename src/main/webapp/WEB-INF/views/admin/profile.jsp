<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Hồ sơ của tôi (thủ thư, quản trị viên). Model: me (UserAccount); khi lỗi: errors --%>
<c:set var="pageTitle" value="Hồ sơ của tôi" />
<c:set var="nav" value="profile" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content" style="max-width:880px">
      <div class="content-head">
        <div class="row">
          <span class="avatar" style="--h:${me.hue};width:56px;height:56px;font-size:1.1rem">${me.initials}</span>
          <div>
            <h1 class="h1"><c:out value="${me.fullName}"/></h1>
            <p class="muted"><span class="mono strong">${me.staffCode}</span> · ${me.roleLabel}<c:if test="${not empty me.position}"> · <c:out value="${me.position}"/></c:if></p>
          </div>
        </div>
        <a class="btn" href="${ctx}/account/password"><i data-lucide="key-round"></i>Đổi mật khẩu</a>
      </div>

      <div class="panel">
        <div class="panel-head"><h2 class="h3">Tài khoản</h2></div>
        <div class="panel-body">
          <dl class="info-grid">
            <div><dt>Mã nhân viên</dt><dd class="mono">${me.staffCode}</dd></div>
            <div><dt>Tên đăng nhập</dt><dd class="mono"><c:out value="${me.username}"/></dd></div>
            <div><dt>Vai trò</dt><dd>${me.roleLabel}</dd></div>
            <div><dt>Ngày tạo tài khoản</dt><dd>${empty me.createdAt ? '—' : me.createdAt}</dd></div>
            <div><dt>Đăng nhập gần nhất</dt><dd class="mono">${empty me.lastLoginAt ? '—' : me.lastLoginAt}</dd></div>
          </dl>
        </div>
      </div>

      <form class="panel" action="${ctx}/admin/profile" method="post" data-validate>
        <div class="panel-head"><h2 class="h3">Thông tin cá nhân</h2></div>
        <div class="panel-body form-grid">
          <div class="field span-2"><label class="label" for="pFullName">Họ và tên</label>
            <input class="input${not empty errors.fullName ? ' invalid' : ''}" id="pFullName" name="fullName" maxlength="100" required value="<c:out value='${me.fullName}'/>">
            <c:if test="${not empty errors.fullName}"><span class="field-error">${fn:escapeXml(errors.fullName)}</span></c:if></div>
          <div class="field"><label class="label" for="pEmail">Email công việc</label>
            <input class="input${not empty errors.email ? ' invalid' : ''}" id="pEmail" name="email" type="email" maxlength="150" required value="<c:out value='${me.email}'/>">
            <c:if test="${not empty errors.email}"><span class="field-error">${fn:escapeXml(errors.email)}</span></c:if>
            <span class="hint">Dùng để lấy lại mật khẩu khi quên.</span></div>
          <div class="field"><label class="label" for="pPhone">Số điện thoại</label>
            <input class="input${not empty errors.phone ? ' invalid' : ''}" id="pPhone" name="phone" inputmode="tel" value="<c:out value='${me.phone}'/>">
            <c:if test="${not empty errors.phone}"><span class="field-error">${fn:escapeXml(errors.phone)}</span></c:if></div>
          <div class="field"><label class="label" for="pGender">Giới tính</label>
            <select class="select" id="pGender" name="gender"><option value="">Chưa cập nhật</option>
              <c:forEach items="${['Nam','Nữ','Khác']}" var="g"><option ${me.gender == g ? 'selected' : ''}>${g}</option></c:forEach>
            </select></div>
          <div class="field"><label class="label" for="pBirth">Ngày sinh</label>
            <input class="input${not empty errors.birthDate ? ' invalid' : ''}" id="pBirth" name="birthDate" type="date" value="<c:out value='${me.birthDate}'/>">
            <c:if test="${not empty errors.birthDate}"><span class="field-error">${fn:escapeXml(errors.birthDate)}</span></c:if></div>
          <p class="hint span-2">Chức vụ và vai trò do quản trị viên đặt ở trang Người dùng.</p>
          <div class="span-2"><button class="btn btn-primary" type="submit"><i data-lucide="save"></i>Lưu thay đổi</button></div>
        </div>
      </form>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
