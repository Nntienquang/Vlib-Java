<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Đăng nhập. Model: error (nếu sai), popularBooks (để trang trí) --%>
<c:set var="pageTitle" value="Đăng nhập" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="auth">
  <aside class="auth-side">
    <a class="brand" href="${ctx}/"><span class="brand-mark"><i data-lucide="library-big"></i></span>VLib</a>
    <div class="shelf" aria-hidden="true">
      <c:forEach items="${popularBooks}" var="b" begin="0" end="2">
        <%@ include file="/WEB-INF/views/common/book-cover.jspf" %>
      </c:forEach>
    </div>
    <div>
      <p class="quote">Một tấm thẻ, một lần quét, và sách đã về tay bạn.</p>
      <p class="small mt-16" style="opacity:.7">Đăng nhập để xem sách đang mượn, gia hạn và đặt trước sách.</p>
    </div>
  </aside>

  <main class="auth-main">
    <div class="auth-box">
      <div>
        <h1 class="h1">Đăng nhập</h1>
        <p class="muted mt-8">Chưa có thẻ thư viện? <a class="strong" style="color:var(--primary)" href="${ctx}/register">Đăng ký tài khoản</a></p>
      </div>

      <c:if test="${not empty error}">
        <div class="alert alert-error" role="alert"><i data-lucide="circle-alert"></i><span><c:out value="${error}"/></span></div>
      </c:if>
      <c:if test="${param.locked == '1'}">
        <div class="alert alert-error" role="alert"><i data-lucide="circle-alert"></i><span>Phiên đăng nhập đã kết thúc vì tài khoản bị khóa hoặc không còn tồn tại. Hãy liên hệ quản trị viên thư viện.</span></div>
      </c:if>
      <c:if test="${param.registered == '1'}">
        <div class="alert alert-success" role="status"><i data-lucide="circle-check"></i><span>Đăng ký thành công. Hãy đăng nhập bằng email và mật khẩu bạn vừa tạo.</span></div>
      </c:if>

      <form class="stack-lg" action="${ctx}/login" method="post" id="loginForm">
        <c:if test="${not empty param.next}"><input type="hidden" name="next" value="<c:out value='${param.next}'/>"></c:if>
        <div class="field">
          <label class="label" for="username">Tên đăng nhập hoặc email</label>
          <div class="input-icon">
            <i data-lucide="user-round"></i>
            <input class="input" id="username" name="username" value="<c:out value='${param.username}'/>" autocomplete="username" required>
          </div>
        </div>
        <div class="field">
          <div class="row-between">
            <label class="label" for="password">Mật khẩu</label>
            <a class="small muted" href="${ctx}/forgot-password">Quên mật khẩu?</a>
          </div>
          <div class="input-icon">
            <i data-lucide="lock-keyhole"></i>
            <input class="input" id="password" name="password" type="password" autocomplete="current-password" required>
          </div>
        </div>
        <button class="btn btn-primary btn-lg btn-block" type="submit">Đăng nhập</button>
      </form>

      <c:if test="${demoAccounts}">
      <div class="divider">Tài khoản dùng thử khi demo</div>
      <div class="demo-roles">
        <button type="button" data-demo="admin|admin123">Quản trị<small>admin</small></button>
        <button type="button" data-demo="thuthu|123456">Thủ thư<small>thuthu</small></button>
        <button type="button" data-demo="docgia|123456">Độc giả<small>docgia</small></button>
      </div>
      </c:if>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script>
  document.querySelectorAll('[data-demo]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      var p = btn.dataset.demo.split('|');
      document.getElementById('username').value = p[0];
      document.getElementById('password').value = p[1];
      document.getElementById('loginForm').requestSubmit();
    });
  });
</script>
</body>
</html>
