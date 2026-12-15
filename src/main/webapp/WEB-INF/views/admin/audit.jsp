<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Nhật ký thao tác (US-56, chỉ Quản trị viên). Model: pg (PageResult<AuditLog>), pageBase, users, q, user_ --%>
<c:set var="pageTitle" value="Nhật ký thao tác" />
<c:set var="nav" value="audit" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Nhật ký thao tác</h1>
          <p class="muted">Ai đã thêm, sửa, xóa, cho mượn, nhận trả, thu phí, lúc nào. Ghi tự động sau mỗi thao tác thành công.</p>
        </div>
      </div>
      <div class="panel">
        <form class="toolbar" action="${ctx}/admin/audit" method="get">
          <select class="select" name="user" onchange="this.form.submit()" aria-label="Người thực hiện">
            <option value="">Mọi người dùng</option>
            <c:forEach items="${users}" var="u"><option value="<c:out value='${u}'/>" ${u == user_ ? 'selected' : ''}><c:out value="${u}"/></option></c:forEach>
          </select>
          <div class="input-icon" style="flex:1">
            <i data-lucide="search"></i>
            <input class="input" name="q" value="<c:out value='${q}'/>" placeholder="Tìm theo thao tác hoặc nội dung, ví dụ: Clean Code, DG2026001">
          </div>
          <button class="btn" type="submit">Lọc</button>
        </form>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Thời gian</th><th>Người thực hiện</th><th>Thao tác</th><th>Nội dung</th></tr></thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="4" class="muted" style="text-align:center;padding:40px">Chưa có thao tác nào khớp bộ lọc.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="a">
                <tr>
                  <td class="mono small" style="white-space:nowrap">${a.atText}</td>
                  <td class="small strong"><c:out value="${a.username}"/></td>
                  <td class="small" style="white-space:nowrap"><c:out value="${a.action}"/></td>
                  <td class="small"><c:out value="${a.detail}"/></td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="dòng" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
