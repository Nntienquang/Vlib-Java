<%@ page isErrorPage="true" %>
<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Trang 500: lỗi không mong muốn. Chi tiết lỗi chỉ ghi vào log máy chủ (kèm mã lỗi), không hiện cho người dùng. --%>
<c:set var="pageTitle" value="Có lỗi xảy ra" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<main class="error-page">
  <div class="stack" style="align-items:center">
    <div class="big">500</div>
    <h1 class="h2">Có lỗi xảy ra phía máy chủ</h1>
    <p class="muted" style="max-width:46ch">
      <c:choose>
        <c:when test="${not empty hint}"><c:out value="${hint}"/></c:when>
        <c:otherwise>Thao tác chưa hoàn thành. Hãy thử lại; nếu vẫn lỗi, báo cho quản trị viên<c:if test="${not empty errorId}"> kèm mã lỗi <b class="mono"><c:out value="${errorId}"/></b></c:if>.</c:otherwise>
      </c:choose>
    </p>
    <div class="row mt-16">
      <a class="btn" href="javascript:history.back()">Quay lại</a>
      <a class="btn btn-primary" href="${ctx}/">Về trang chủ</a>
    </div>
  </div>
</main>
</body>
</html>
