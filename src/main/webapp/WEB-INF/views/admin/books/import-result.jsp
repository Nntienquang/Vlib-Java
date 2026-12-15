<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Kết quả nhập sách từ Excel (US-42). Model (flash): results, fileName, okCount, skipCount, errorCount --%>
<c:set var="pageTitle" value="Kết quả nhập sách" />
<c:set var="nav" value="books" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <nav class="crumbs"><a href="${ctx}/admin/books">Đầu sách</a><i data-lucide="chevron-right" style="width:14px"></i><span>Kết quả nhập Excel</span></nav>
      <div class="content-head">
        <div>
          <h1 class="h1">Kết quả nhập file</h1>
          <p class="muted"><c:out value="${fileName}"/>: <b>${okCount}</b> sách mới, <b>${skipCount}</b> bỏ qua, <b>${errorCount}</b> dòng lỗi.</p>
        </div>
        <div class="row">
          <a class="btn" href="${ctx}/admin/books/import-template"><i data-lucide="file-down"></i>Tải file mẫu</a>
          <a class="btn btn-primary" href="${ctx}/admin/books?sort=new"><i data-lucide="book-copy"></i>Xem sách mới thêm</a>
        </div>
      </div>
      <div class="panel">
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th class="num">Dòng</th><th>Tên sách</th><th>Kết quả</th><th>Chi tiết</th></tr></thead>
            <tbody>
              <c:forEach items="${results}" var="r">
                <tr>
                  <td class="num mono">${r.row}</td>
                  <td class="strong small"><c:out value="${r.title}"/></td>
                  <td>
                    <c:choose>
                      <c:when test="${r.status == 'OK'}"><span class="badge badge-success">Đã thêm</span></c:when>
                      <c:when test="${r.status == 'SKIP'}"><span class="badge badge-warning">Bỏ qua</span></c:when>
                      <c:otherwise><span class="badge badge-danger">Lỗi</span></c:otherwise>
                    </c:choose>
                  </td>
                  <td class="small"><c:out value="${r.message}"/></td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
