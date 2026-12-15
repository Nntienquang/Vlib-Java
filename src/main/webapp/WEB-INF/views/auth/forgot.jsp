<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Quên mật khẩu (US-05). Model: errors; flash: sent --%>
<c:set var="pageTitle" value="Quên mật khẩu" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="auth">
  <aside class="auth-side">
    <a class="brand" href="${ctx}/"><span class="brand-mark"><i data-lucide="library-big"></i></span>VLib</a>
    <div></div>
    <div>
      <p class="quote">Quên mật khẩu không sao, thẻ của bạn vẫn còn đó.</p>
      <p class="small mt-16" style="opacity:.7">Nhập email đã đăng ký thẻ, hệ thống gửi link đặt mật khẩu mới. Link dùng một lần, hết hạn sau 30 phút.</p>
    </div>
  </aside>
  <main class="auth-main">
    <div class="auth-box">
      <div>
        <h1 class="h1">Quên mật khẩu</h1>
        <p class="muted mt-8">Nhớ ra rồi? <a class="strong" style="color:var(--primary)" href="${ctx}/login">Đăng nhập</a></p>
      </div>
      <c:if test="${sent}">
        <div class="alert alert-success" role="status"><i data-lucide="mail-check"></i><span>Nếu email có trong hệ thống, link đặt lại mật khẩu đã được gửi. Hãy kiểm tra hộp thư (cả mục Spam).</span></div>
      </c:if>
      <form class="stack-lg" action="${ctx}/forgot-password" method="post">
        <div class="field">
          <label class="label" for="email">Email đăng ký thẻ</label>
          <div class="input-icon">
            <i data-lucide="mail"></i>
            <input class="input${not empty errors.email ? ' invalid' : ''}" id="email" name="email" type="email" value="<c:out value='${param.email}'/>" autocomplete="email" required>
          </div>
          <c:if test="${not empty errors.email}"><span class="field-error"><c:out value="${errors.email}"/></span></c:if>
        </div>
        <button class="btn btn-primary btn-lg btn-block" type="submit">Gửi link đặt lại</button>
        <p class="tiny muted">Tài khoản thủ thư không gắn email: hãy nhờ quản trị viên đặt lại mật khẩu ở trang Người dùng.</p>
      </form>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
