<%@ include file="/WEB-INF/views/common/init.jspf" %>
<c:set var="pageTitle" value="Không tìm thấy trang" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<main class="error-page">
  <div class="stack" style="align-items:center">
    <div class="big">404</div>
    <h1 class="h2">Trang này không có trên kệ</h1>
    <p class="muted" style="max-width:42ch">Đường dẫn có thể đã thay đổi hoặc sách đã bị gỡ khỏi hệ thống. Hãy quay về trang chủ hoặc tìm sách khác.</p>
    <div class="row mt-16">
      <a class="btn" href="${ctx}/">Về trang chủ</a>
      <a class="btn btn-primary" href="${ctx}/books">Tra cứu sách</a>
    </div>
  </div>
</main>

</body>
</html>
