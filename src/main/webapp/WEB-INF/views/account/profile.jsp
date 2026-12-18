<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Thông tin cá nhân của độc giả (tự sửa SĐT, địa chỉ, giới tính, ngày sinh). Model: reader, errors (khi nhập sai) --%>
<c:set var="pageTitle" value="Thông tin cá nhân" />
<c:set var="nav" value="account" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<%@ include file="/WEB-INF/views/common/site-header.jspf" %>

<main class="container" style="padding-bottom:64px">
  <div class="page-head">
    <nav class="crumbs" aria-label="Đường dẫn">
      <a href="${ctx}/account">Sách của tôi</a>
      <i data-lucide="chevron-right" style="width:14px"></i><span>Thông tin cá nhân</span>
    </nav>
    <h1 class="h1 mt-8">Thông tin cá nhân</h1>
    <p class="muted mt-8">Họ tên, mã sinh viên, email, khoa và lớp in trên thẻ nên chỉ thủ thư sửa được. Cần đổi, hãy liên hệ quầy thư viện.</p>
  </div>

  <div class="grid grid-main" style="align-items:start">
    <form class="panel panel-body form-grid" action="${ctx}/account/profile" method="post" data-validate>
      <div class="field"><label class="label" for="phone">Số điện thoại</label>
        <input class="input${not empty errors.phone ? ' invalid' : ''}" id="phone" name="phone" inputmode="tel" value="<c:out value='${reader.phone}'/>">
        <c:if test="${not empty errors.phone}"><span class="field-error">${fn:escapeXml(errors.phone)}</span></c:if></div>
      <div class="field"><label class="label" for="gender">Giới tính</label>
        <select class="select" id="gender" name="gender"><option value="">Chưa cập nhật</option>
          <c:forEach items="${['Nam','Nữ','Khác']}" var="g"><option ${reader.gender == g ? 'selected' : ''}>${g}</option></c:forEach>
        </select></div>
      <div class="field"><label class="label" for="birthDate">Ngày sinh</label>
        <input class="input${not empty errors.birthDate ? ' invalid' : ''}" id="birthDate" name="birthDate" type="date" value="<c:out value='${reader.birthDate}'/>">
        <c:if test="${not empty errors.birthDate}"><span class="field-error">${fn:escapeXml(errors.birthDate)}</span></c:if></div>
      <div class="field span-2"><label class="label" for="address">Địa chỉ</label>
        <input class="input${not empty errors.address ? ' invalid' : ''}" id="address" name="address" maxlength="255" value="<c:out value='${reader.address}'/>">
        <c:if test="${not empty errors.address}"><span class="field-error">${fn:escapeXml(errors.address)}</span></c:if></div>
      <div class="row span-2">
        <a class="btn" href="${ctx}/account">Hủy</a>
        <button class="btn btn-primary" type="submit"><i data-lucide="save"></i>Lưu thay đổi</button>
      </div>
    </form>

    <div class="panel panel-body">
      <dl class="info-grid" style="grid-template-columns:1fr">
        <div><dt>Mã thẻ</dt><dd class="mono">${reader.code}</dd></div>
        <div><dt>${reader.studentCodeLabel}</dt><dd class="mono"><c:out value="${empty reader.studentCode ? '—' : reader.studentCode}"/></dd></div>
        <div><dt>Họ và tên</dt><dd><c:out value="${reader.name}"/></dd></div>
        <div><dt>Email</dt><dd><c:out value="${reader.email}"/></dd></div>
        <div><dt>Khoa / Lớp</dt><dd><c:out value="${reader.faculty}"/><c:if test="${not empty reader.className}"> · <c:out value="${reader.className}"/></c:if></dd></div>
        <div><dt>Hạn thẻ</dt><dd class="mono">${reader.expiryDate}</dd></div>
      </dl>
    </div>
  </div>
</main>
<%@ include file="/WEB-INF/views/common/site-footer.jspf" %>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
