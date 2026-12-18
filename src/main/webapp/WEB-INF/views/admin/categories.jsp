<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Quản lý chủ đề sách. Model: categoryList (slug, name, count) --%>
<c:set var="pageTitle" value="Chủ đề" />
<c:set var="nav" value="categories" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Chủ đề</h1>
          <p class="muted">${totalCategories} chủ đề. Chỉ xóa được chủ đề không còn đầu sách nào.</p>
        </div>
      </div>

      <div class="grid grid-aside">
        <div class="panel">
          <form class="toolbar" action="${ctx}/admin/categories" method="get" role="search">
            <div class="input-icon"><i data-lucide="search"></i>
              <input class="input" name="q" value="${fn:escapeXml(q)}" placeholder="Tìm chủ đề" aria-label="Tìm chủ đề"></div>
          </form>
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>Tên chủ đề</th><th>Mã</th><th class="num">Số đầu sách</th><th></th></tr></thead>
              <tbody>
                <c:if test="${empty pg.items}"><tr><td colspan="4" class="muted" style="text-align:center;padding:40px">Chưa có chủ đề nào. Thêm chủ đề đầu tiên ở khung bên cạnh.</td></tr></c:if>
                <c:forEach items="${pg.items}" var="cg">
                  <tr>
                    <td><div class="strong"><c:out value="${cg.name}"/></div><c:if test="${not empty cg.description}"><div class="tiny muted"><c:out value="${cg.description}"/></div></c:if></td>
                    <td class="mono small">${cg.slug}</td>
                    <td class="num"><a href="${ctx}/admin/books?cat=${cg.slug}">${cg.count}</a></td>
                    <td>
                      <div class="row" style="gap:2px;justify-content:flex-end">
                        <button class="btn btn-ghost btn-icon btn-sm" type="button" title="Sửa" aria-label="Sửa ${fn:escapeXml(cg.name)}"
                                data-edit-category="${cg.slug}" data-name="<c:out value='${cg.name}'/>" data-description="<c:out value='${cg.description}'/>"><i data-lucide="pencil"></i></button>
                        <form action="${ctx}/admin/categories/${cg.slug}/delete" method="post">
                          <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="Xóa" aria-label="Xóa ${fn:escapeXml(cg.name)}" ${cg.count > 0 ? 'disabled' : ''}
                                  data-confirm="Xóa chủ đề “${fn:escapeXml(cg.name)}”?"><i data-lucide="trash-2"></i></button>
                        </form>
                      </div>
                    </td>
                  </tr>
                </c:forEach>
              </tbody>
            </table>
          </div>
          <c:set var="pgLabel" value="chủ đề" />
          <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
        </div>

        <form class="panel" action="${ctx}/admin/categories" method="post" data-validate>
          <div class="panel-head"><h2 class="h3">Thêm chủ đề</h2></div>
          <div class="panel-body stack">
            <div class="field">
              <label class="label" for="cName">Tên chủ đề</label>
              <input class="input" id="cName" name="name" maxlength="100" placeholder="Tâm lý học" required>
            </div>
            <div class="field">
              <label class="label" for="cSlug">Mã (không bắt buộc)</label>
              <input class="input" id="cSlug" name="slug" pattern="[a-z0-9\-]{2,30}" placeholder="tam-ly-hoc">
              <span class="hint">Để trống thì tạo tự động từ tên. Mã không đổi được sau khi tạo.</span>
            </div>
            <div class="field">
              <label class="label" for="cDesc">Mô tả ngắn</label>
              <textarea class="input" id="cDesc" name="description" maxlength="255" rows="2" placeholder="Hiện dưới tên chủ đề ở trang tra cứu"></textarea>
            </div>
            <button class="btn btn-primary" type="submit"><i data-lucide="plus"></i>Thêm chủ đề</button>
          </div>
        </form>
      </div>
    </div>
  </main>
</div>

<dialog class="modal" id="renameModal">
  <form method="post" id="renameForm" data-validate>
    <div class="modal-head"><h2 class="h3">Sửa chủ đề</h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
    <div class="modal-body stack">
      <div class="field">
        <label class="label" for="rName">Tên chủ đề</label>
        <input class="input" id="rName" name="name" maxlength="100" required>
      </div>
      <div class="field">
        <label class="label" for="rDesc">Mô tả ngắn</label>
        <textarea class="input" id="rDesc" name="description" maxlength="255" rows="2"></textarea>
      </div>
      <p class="hint">Mã <b class="mono" id="rSlug"></b> giữ nguyên để các sách thuộc chủ đề không bị ảnh hưởng.</p>
    </div>
    <div class="modal-foot"><button class="btn" type="button" data-close>Hủy</button><button class="btn btn-primary" type="submit">Lưu</button></div>
  </form>
</dialog>

<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script>
  document.querySelectorAll('[data-edit-category]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      var slug = btn.dataset.editCategory;
      document.getElementById('renameForm').action = VLIB.ctx + '/admin/categories/' + slug;
      document.getElementById('rName').value = btn.dataset.name;
      document.getElementById('rDesc').value = btn.dataset.description || '';
      document.getElementById('rSlug').textContent = slug;
      document.getElementById('renameModal').showModal();
    });
  });
</script>
</body>
</html>
