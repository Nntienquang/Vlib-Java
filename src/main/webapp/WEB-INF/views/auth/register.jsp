<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Đăng ký thẻ thư viện. Model: errors (Map tên ô -> lỗi), popularBooks. Giá trị đã nhập lấy lại từ param --%>
<c:set var="pageTitle" value="Đăng ký thẻ" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="auth">
  <aside class="auth-side">
    <a class="brand" href="${ctx}/"><span class="brand-mark"><i data-lucide="library-big"></i></span>VLib</a>
    <div class="shelf" aria-hidden="true">
      <c:forEach items="${popularBooks}" var="b" begin="3" end="5">
        <%@ include file="/WEB-INF/views/common/book-cover.jspf" %>
      </c:forEach>
    </div>
    <div>
      <p class="quote">Thẻ thư viện điện tử, dùng ngay sau khi đăng ký.</p>
      <p class="small mt-16" style="opacity:.7">Mã QR trên thẻ dùng để mượn sách tại quầy. Sinh viên mượn tối đa ${settings.maxBooks} cuốn, mỗi lần ${settings.loanDays} ngày.</p>
    </div>
  </aside>

  <main class="auth-main">
    <div class="auth-box" style="width:min(480px,100%)">
      <div>
        <h1 class="h1">Đăng ký thẻ thư viện</h1>
        <p class="muted mt-8">Đã có tài khoản? <a class="strong" style="color:var(--primary)" href="${ctx}/login">Đăng nhập</a></p>
      </div>

      <c:if test="${not empty error}">
        <div class="alert alert-error" role="alert"><i data-lucide="circle-alert"></i><span>${error}</span></div>
      </c:if>

      <form class="form-grid" action="${ctx}/register" method="post" data-validate>
        <div class="field span-2">
          <label class="label" for="fullName">Họ và tên</label>
          <input class="input${not empty errors.fullName ? ' invalid' : ''}" id="fullName" name="fullName" value="<c:out value='${param.fullName}'/>" required>
          <c:if test="${not empty errors.fullName}"><span class="field-error">${fn:escapeXml(errors.fullName)}</span></c:if>
        </div>
        <div class="field">
          <label class="label" for="studentCode">Mã sinh viên / cán bộ</label>
          <input class="input${not empty errors.studentCode ? ' invalid' : ''}" id="studentCode" name="studentCode" value="<c:out value='${param.studentCode}'/>"
                 maxlength="20" pattern="[A-Za-z0-9]{4,20}" placeholder="235748020001" data-required-if="#type=Sinh viên" required>
          <c:if test="${not empty errors.studentCode}"><span class="field-error">${fn:escapeXml(errors.studentCode)}</span></c:if>
        </div>
        <div class="field">
          <label class="label" for="type">Đối tượng</label>
          <select class="select" id="type" name="type">
            <option>Sinh viên</option>
            <option ${param.type == 'Giảng viên' ? 'selected' : ''}>Giảng viên</option>
            <option ${param.type == 'Cán bộ' ? 'selected' : ''}>Cán bộ</option>
          </select>
        </div>
        <div class="field">
          <label class="label" for="gender">Giới tính</label>
          <select class="select${not empty errors.gender ? ' invalid' : ''}" id="gender" name="gender">
            <option value="">Không muốn nêu</option>
            <c:forEach items="${['Nam','Nữ','Khác']}" var="g"><option ${param.gender == g ? 'selected' : ''}>${g}</option></c:forEach>
          </select>
        </div>
        <div class="field">
          <label class="label" for="birthDate">Ngày sinh</label>
          <input class="input${not empty errors.birthDate ? ' invalid' : ''}" id="birthDate" name="birthDate" type="date" value="<c:out value='${param.birthDate}'/>">
          <c:if test="${not empty errors.birthDate}"><span class="field-error">${fn:escapeXml(errors.birthDate)}</span></c:if>
        </div>
        <div class="field span-2">
          <label class="label" for="email">Email</label>
          <input class="input${not empty errors.email ? ' invalid' : ''}" id="email" name="email" type="email" value="<c:out value='${param.email}'/>" required>
          <c:if test="${not empty errors.email}"><span class="field-error">${fn:escapeXml(errors.email)}</span></c:if>
          <span class="hint">Dùng để nhận email nhắc hạn trả sách.</span>
        </div>
        <div class="field">
          <label class="label" for="phone">Số điện thoại</label>
          <input class="input${not empty errors.phone ? ' invalid' : ''}" id="phone" name="phone" inputmode="tel" value="<c:out value='${param.phone}'/>">
          <c:if test="${not empty errors.phone}"><span class="field-error">${fn:escapeXml(errors.phone)}</span></c:if>
        </div>
        <div class="field">
          <label class="label" for="faculty">Khoa</label>
          <select class="select" id="faculty" name="faculty">
            <c:forEach items="${faculties}" var="f"><option ${param.faculty == f ? 'selected' : ''}>${f}</option></c:forEach>
          </select>
        </div>
        <div class="field">
          <label class="label" for="regPassword">Mật khẩu</label>
          <input class="input${not empty errors.password ? ' invalid' : ''}" id="regPassword" name="password" type="password" minlength="6" required>
          <c:if test="${not empty errors.password}"><span class="field-error">${errors.password}</span></c:if>
        </div>
        <div class="field">
          <label class="label" for="confirm">Nhập lại mật khẩu</label>
          <input class="input${not empty errors.confirm ? ' invalid' : ''}" id="confirm" name="confirm" type="password" minlength="6" data-match="#regPassword" required>
          <c:if test="${not empty errors.confirm}"><span class="field-error">${errors.confirm}</span></c:if>
        </div>
        <label class="check span-2"><input type="checkbox" required> Tôi đồng ý với nội quy thư viện</label>
        <button class="btn btn-primary btn-lg btn-block span-2" type="submit">Tạo thẻ thư viện</button>
      </form>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
