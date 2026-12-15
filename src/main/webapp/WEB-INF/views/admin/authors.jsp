<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Quản lý tác giả (Sprint 4). Model: pg (PageResult<Author>), q, pageBase --%>
<c:set var="pageTitle" value="Tác giả" />
<c:set var="nav" value="authors" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Tác giả</h1>
          <p class="muted">${pg.total} tác giả. Một sách có thể nhiều tác giả; chỉ xóa được tác giả không còn sách nào.</p>
        </div>
      </div>

      <div class="grid grid-aside">
        <div class="panel">
          <form class="toolbar" action="${ctx}/admin/authors" method="get">
            <div class="input-icon grow">
              <i data-lucide="search"></i>
              <input class="input" name="q" value="<c:out value='${q}'/>" placeholder="Tên hoặc quốc tịch">
            </div>
          </form>
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>Tác giả</th><th>Quốc tịch</th><th>Năm sinh</th><th class="num">Số đầu sách</th><th></th></tr></thead>
              <tbody>
                <c:if test="${empty pg.items}"><tr><td colspan="5" class="muted" style="text-align:center;padding:40px">Không có tác giả nào khớp.</td></tr></c:if>
                <c:forEach items="${pg.items}" var="a">
                  <tr>
                    <td>
                      <div class="strong"><c:out value="${a.name}"/></div>
                      <c:if test="${not empty a.bio}"><div class="small muted" style="max-width:52ch"><c:out value="${fn:length(a.bio) > 120 ? fn:substring(a.bio, 0, 120).concat('…') : a.bio}"/></div></c:if>
                    </td>
                    <td><c:out value="${a.nationality}"/></td>
                    <td class="mono small">${a.birthYear}</td>
                    <td class="num">
                      <c:url var="booksUrl" value="/admin/books"><c:param name="q" value="${a.name}"/></c:url>
                      <a href="${booksUrl}">${a.bookCount}</a>
                    </td>
                    <td>
                      <div class="row" style="gap:2px;justify-content:flex-end">
                        <button class="btn btn-ghost btn-icon btn-sm" type="button" title="Sửa" aria-label="Sửa ${fn:escapeXml(a.name)}"
                                data-edit-author="${a.id}" data-name="<c:out value='${a.name}'/>"
                                data-nationality="<c:out value='${a.nationality}'/>" data-year="${a.birthYear}" data-bio="<c:out value='${a.bio}'/>"><i data-lucide="pencil"></i></button>
                        <form action="${ctx}/admin/authors/${a.id}/delete" method="post">
                          <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="${a.bookCount > 0 ? 'Còn sách, không xóa được' : 'Xóa'}" aria-label="Xóa ${fn:escapeXml(a.name)}"
                                  ${a.bookCount > 0 ? 'disabled' : ''} data-confirm="Xóa tác giả “${fn:escapeXml(a.name)}”?"><i data-lucide="trash-2"></i></button>
                        </form>
                      </div>
                    </td>
                  </tr>
                </c:forEach>
              </tbody>
            </table>
          </div>
          <c:set var="pgLabel" value="tác giả" />
          <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
        </div>

        <form class="panel" action="${ctx}/admin/authors" method="post" data-validate>
          <div class="panel-head"><h2 class="h3">Thêm tác giả</h2></div>
          <div class="panel-body stack">
            <div class="field">
              <label class="label" for="aName">Tên tác giả</label>
              <input class="input" id="aName" name="name" maxlength="150" placeholder="Nguyễn Nhật Ánh" required>
            </div>
            <div class="field">
              <label class="label" for="aNat">Quốc tịch</label>
              <input class="input" id="aNat" name="nationality" maxlength="60" placeholder="Việt Nam">
            </div>
            <div class="field">
              <label class="label" for="aYear">Năm sinh</label>
              <input class="input" id="aYear" name="birthYear" type="number" min="1000" max="2100" placeholder="1955">
            </div>
            <div class="field">
              <label class="label" for="aBio">Giới thiệu</label>
              <textarea class="input" id="aBio" name="bio" rows="4" maxlength="5000"></textarea>
            </div>
            <button class="btn btn-primary" type="submit"><i data-lucide="plus"></i>Thêm tác giả</button>
            <p class="hint">Khi thêm sách, tên tác giả chưa có cũng được tự động thêm vào đây.</p>
          </div>
        </form>
      </div>
    </div>
  </main>
</div>

<dialog class="modal" id="editModal">
  <form method="post" id="editForm" data-validate>
    <div class="modal-head"><h2 class="h3">Sửa tác giả</h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
    <div class="modal-body stack">
      <div class="field"><label class="label" for="eName">Tên tác giả</label><input class="input" id="eName" name="name" maxlength="150" required></div>
      <div class="field"><label class="label" for="eNat">Quốc tịch</label><input class="input" id="eNat" name="nationality" maxlength="60"></div>
      <div class="field"><label class="label" for="eYear">Năm sinh</label><input class="input" id="eYear" name="birthYear" type="number" min="1000" max="2100"></div>
      <div class="field"><label class="label" for="eBio">Giới thiệu</label><textarea class="input" id="eBio" name="bio" rows="5" maxlength="5000"></textarea></div>
      <p class="hint">Đổi tên ở đây thì mọi đầu sách của tác giả hiện tên mới, vì sách chỉ lưu mã tác giả.</p>
    </div>
    <div class="modal-foot"><button class="btn" type="button" data-close>Hủy</button><button class="btn btn-primary" type="submit">Lưu</button></div>
  </form>
</dialog>

<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script>
  document.querySelectorAll('[data-edit-author]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      document.getElementById('editForm').action = VLIB.ctx + '/admin/authors/' + btn.dataset.editAuthor;
      document.getElementById('eName').value = btn.dataset.name;
      document.getElementById('eNat').value = btn.dataset.nationality || '';
      document.getElementById('eYear').value = btn.dataset.year || '';
      document.getElementById('eBio').value = btn.dataset.bio || '';
      document.getElementById('editModal').showModal();
    });
  });
</script>
</body>
</html>
