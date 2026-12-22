<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Quản lý đầu sách. Model: pg (PageResult<Book>), pageBase, sortBase, q, cat, sort, categoryCounts --%>
<c:set var="pageTitle" value="Đầu sách" />
<c:set var="nav" value="books" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Đầu sách</h1>
          <p class="muted">${pg.total} đầu sách, mỗi đầu sách có thể có nhiều bản sao với mã QR riêng.</p>
        </div>
        <div class="row wrap">
          <button class="btn" type="button" data-open="#importModal"><i data-lucide="file-spreadsheet"></i>Nhập từ Excel</button>
          <a class="btn" href="${ctx}/admin/books/barcodes?q=${fn:escapeXml(q)}&amp;cat=${fn:escapeXml(cat)}&amp;sort=${fn:escapeXml(sort)}" target="_blank" title="In mã vạch bìa (ISBN / 893…) của các sách khớp bộ lọc, để quét thử khi không có sách thật"><i data-lucide="barcode"></i>In mã vạch bìa</a>
          <a class="btn" href="${ctx}/admin/books/export?q=${fn:escapeXml(q)}&amp;cat=${fn:escapeXml(cat)}&amp;sort=${fn:escapeXml(sort)}" title="Xuất các sách khớp bộ lọc đang chọn"><i data-lucide="download"></i>Xuất Excel</a>
          <a class="btn btn-primary" href="${ctx}/admin/books/new"><i data-lucide="plus"></i>Thêm đầu sách</a>
        </div>
      </div>

      <div class="panel">
        <form class="toolbar" action="${ctx}/admin/books" method="get">
          <div class="input-icon">
            <i data-lucide="search"></i>
            <input class="input" name="q" value="<c:out value='${q}'/>" placeholder="Tên sách, tác giả, ISBN">
          </div>
          <select class="select" name="cat" onchange="this.form.submit()" aria-label="Chủ đề">
            <option value="">Tất cả chủ đề</option>
            <c:forEach items="${categoryCounts}" var="cc">
              <option value="${cc.slug}" ${cat == cc.slug ? 'selected' : ''}>${fn:escapeXml(cc.name)} (${cc.count})</option>
            </c:forEach>
          </select>
          <input type="hidden" name="sort" value="${fn:escapeXml(sort)}">
          <button class="btn" type="submit">Lọc</button>
        </form>
        <div class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th><a class="th-sort ${sort == 'title' ? 'on' : ''}" href="${ctx}${sortBase}sort=title">Sách <i data-lucide="arrow-down-a-z"></i></a></th>
                <th>ISBN</th><th>Chủ đề</th><th>Kệ</th>
                <th class="num"><a class="th-sort ${sort == 'year' ? 'on' : ''}" href="${ctx}${sortBase}sort=year">Năm <i data-lucide="arrow-down-wide-narrow"></i></a></th>
                <th>Bản sao</th>
                <th class="num"><a class="th-sort ${sort == 'popular' ? 'on' : ''}" href="${ctx}${sortBase}sort=popular">Lượt mượn <i data-lucide="arrow-down-wide-narrow"></i></a></th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="8" class="muted" style="text-align:center;padding:40px">Không có đầu sách nào khớp bộ lọc.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="b">
                <tr>
                  <td>
                    <div class="cell-book">
                      <div class="cover mini${not empty b.coverUrl ? ' has-img' : ''}" style="--h:${b.hue}${not empty b.coverUrl ? ';--img:url('.concat(ctx).concat('/covers/').concat(b.coverUrl).concat(')') : ''}" data-v="${b.v}"></div>
                      <div><a class="strong" href="${ctx}/books/${b.id}">${fn:escapeXml(b.title)}</a><div class="small muted">${fn:escapeXml(b.author)}</div></div>
                    </div>
                  </td>
                  <td class="mono small">${b.isbn}</td>
                  <td><span class="badge plain">${fn:escapeXml(b.categoryName)}</span></td>
                  <td class="mono small">${fn:escapeXml(b.shelf)}</td>
                  <td class="num">${b.year}</td>
                  <td>
                    <span class="badge ${b.availableCopies > 0 ? 'badge-success' : 'badge-warning'}">${b.availableCopies}/${b.totalCopies} có sẵn</span>
                  </td>
                  <td class="num">${b.borrowCount}</td>
                  <td>
                    <div class="row" style="gap:2px;justify-content:flex-end">
                      <a class="btn btn-ghost btn-icon btn-sm" href="${ctx}/admin/labels?bookId=${b.id}" title="In nhãn QR" aria-label="In nhãn QR"><i data-lucide="qr-code"></i></a>
                      <a class="btn btn-ghost btn-icon btn-sm" href="${ctx}/admin/books/${b.id}/edit" title="Sửa" aria-label="Sửa"><i data-lucide="pencil"></i></a>
                      <form action="${ctx}/admin/books/${b.id}/delete" method="post">
                        <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="Xóa" aria-label="Xóa" data-confirm="Xóa đầu sách “${fn:escapeXml(b.title)}” cùng ${b.totalCopies} bản sao?"><i data-lucide="trash-2"></i></button>
                      </form>
                    </div>
                  </td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="đầu sách" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>
    </div>
  </main>
</div>

<dialog class="modal" id="importModal">
  <form action="${ctx}/admin/books/import" method="post" enctype="multipart/form-data">
    <div class="modal-head"><h2 class="h3">Nhập sách từ Excel</h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
    <div class="modal-body stack">
      <p class="small muted">Dòng 1 là tiêu đề cột: ISBN, Tên sách, Tác giả, Chủ đề, Nhà xuất bản, Năm xuất bản, Số trang, Số bản sao, Vị trí kệ, Giá (đồng), Tóm tắt. Bắt buộc có Tên sách, Tác giả, Chủ đề. Sách trùng ISBN được bỏ qua, dòng lỗi được báo lý do.</p>
      <input class="input" type="file" name="file" accept=".xlsx" required style="padding-top:8px">
      <a class="small strong" style="color:var(--primary)" href="${ctx}/admin/books/import-template"><i data-lucide="file-down" style="width:14px;height:14px;vertical-align:-2px"></i> Tải file mẫu (có sẵn mã chủ đề)</a>
    </div>
    <div class="modal-foot"><button class="btn" type="button" data-close>Hủy</button><button class="btn btn-primary" type="submit">Nhập dữ liệu</button></div>
  </form>
</dialog>

<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
