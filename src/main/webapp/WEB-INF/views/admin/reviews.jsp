<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Kiểm duyệt đánh giá (Sprint 4). Model: pg (PageResult<Review>), q, stars, status, pageBase --%>
<c:set var="pageTitle" value="Đánh giá" />
<c:set var="nav" value="reviews" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Đánh giá sách</h1>
          <p class="muted">Độc giả chấm 1–5 sao cho sách đã mượn. Nhận xét bị ẩn không hiện trên trang sách và không tính vào điểm trung bình.</p>
        </div>
      </div>

      <%-- Đường dẫn trang hiện tại (giữ bộ lọc) để sau khi ẩn/xóa quay lại đúng chỗ --%>
      <c:set var="backUrl" value="${pageBase}page=${pg.page}&size=${pg.size}" />
      <div class="panel">
        <form class="toolbar" action="${ctx}/admin/reviews" method="get">
          <div class="tabs">
            <a href="${ctx}/admin/reviews" class="${empty status ? 'active' : ''}">Tất cả</a>
            <a href="${ctx}/admin/reviews?status=VISIBLE" class="${status == 'VISIBLE' ? 'active' : ''}">Đang hiện</a>
            <a href="${ctx}/admin/reviews?status=HIDDEN" class="${status == 'HIDDEN' ? 'active' : ''}">Đã ẩn</a>
          </div>
          <select class="input" name="stars" style="width:auto" onchange="this.form.submit()" aria-label="Lọc theo số sao">
            <option value="">Mọi số sao</option>
            <c:forEach begin="1" end="5" var="i"><option value="${6 - i}" ${stars == 6 - i ? 'selected' : ''}>${6 - i} sao</option></c:forEach>
          </select>
          <div class="input-icon">
            <i data-lucide="search"></i>
            <input class="input" name="q" value="<c:out value='${q}'/>" placeholder="Tên sách, độc giả, nội dung">
            <input type="hidden" name="status" value="${fn:escapeXml(status)}">
          </div>
        </form>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Sách</th><th>Độc giả</th><th>Đánh giá</th><th>Ngày</th><th></th></tr></thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="5" class="muted" style="text-align:center;padding:40px">Không có đánh giá nào khớp.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="rv">
                <tr style="${rv.hidden ? 'opacity:.6' : ''}">
                  <td><a class="strong" href="${ctx}/books/${rv.bookId}#reviews"><c:out value="${rv.bookTitle}"/></a></td>
                  <td><a href="${ctx}/admin/readers/${rv.readerId}"><c:out value="${rv.readerName}"/></a><div class="tiny muted mono">${rv.readerCode}</div></td>
                  <td style="max-width:44ch">
                    <span class="stars">${rv.starsText}</span>
                    <c:if test="${rv.hidden}"><span class="badge badge-warning">Đã ẩn</span></c:if>
                    <c:if test="${not empty rv.comment}"><div class="small"><c:out value="${rv.comment}"/></div></c:if>
                  </td>
                  <td class="small mono">${rv.dateText}</td>
                  <td>
                    <div class="row" style="gap:2px;justify-content:flex-end">
                      <form action="${ctx}/admin/reviews/${rv.id}/${rv.hidden ? 'show' : 'hide'}" method="post">
                        <input type="hidden" name="back" value="${fn:escapeXml(backUrl)}">
                        <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="${rv.hidden ? 'Hiện lại' : 'Ẩn'}" aria-label="${rv.hidden ? 'Hiện lại' : 'Ẩn'} đánh giá"><i data-lucide="${rv.hidden ? 'eye' : 'eye-off'}"></i></button>
                      </form>
                      <form action="${ctx}/admin/reviews/${rv.id}/delete" method="post">
                        <input type="hidden" name="back" value="${fn:escapeXml(backUrl)}">
                        <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="Xóa" aria-label="Xóa đánh giá" data-confirm="Xóa hẳn đánh giá này?"><i data-lucide="trash-2"></i></button>
                      </form>
                    </div>
                  </td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="đánh giá" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
