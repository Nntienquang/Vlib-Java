<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Đặt mật khẩu mới bằng link trong email (US-05). Model: token, valid, errors --%>
<c:set var="pageTitle" value="Đặt mật khẩu mới" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="auth">
  <aside class="auth-side">
    <a class="brand" href="${ctx}/"><span class="brand-mark"><i data-lucide="library-big"></i></span>VLib</a>
    <div></div>
    <div><p class="quote">Một mật khẩu mới, ít nhất 6 ký tự.</p></div>
  </aside>
  <main class="auth-main">
    <div class="auth-box">
      <h1 class="h1">Đặt mật khẩu mới</h1>
      <c:choose>
        <c:when test="${not valid}">
          <div class="alert alert-error" role="alert"><i data-lucide="circle-alert"></i><span>Link không hợp lệ, đã hết hạn hoặc đã được dùng. Hãy yêu cầu link mới.</span></div>
          <a class="btn btn-primary btn-lg btn-block" href="${ctx}/forgot-password">Gửi lại link</a>
        </c:when>
        <c:otherwise>
          <form class="stack-lg" action="${ctx}/reset-password" method="post">
            <input type="hidden" name="token" value="<c:out value='${token}'/>">
            <div class="field">
              <label class="label" for="password">Mật khẩu mới</label>
              <input class="input${not empty errors.password ? ' invalid' : ''}" id="password" name="password" type="password" minlength="6" autocomplete="new-password" required>
              <c:if test="${not empty errors.password}"><span class="field-error"><c:out value="${errors.password}"/></span></c:if>
            </div>
            <div class="field">
              <label class="label" for="confirm">Nhập lại mật khẩu</label>
              <input class="input${not empty errors.confirm ? ' invalid' : ''}" id="confirm" name="confirm" type="password" autocomplete="new-password" required>
              <c:if test="${not empty errors.confirm}"><span class="field-error"><c:out value="${errors.confirm}"/></span></c:if>
            </div>
            <button class="btn btn-primary btn-lg btn-block" type="submit">Lưu mật khẩu</button>
          </form>
        </c:otherwise>
      </c:choose>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
