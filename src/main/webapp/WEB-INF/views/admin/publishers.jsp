<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Quản lý nhà xuất bản (Sprint 4). Model: pg (PageResult<Publisher>), q, pageBase --%>
<c:set var="pageTitle" value="Nhà xuất bản" />
<c:set var="nav" value="publishers" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Nhà xuất bản</h1>
          <p class="muted">${pg.total} nhà xuất bản. Chỉ xóa được nhà xuất bản không còn đầu sách nào.</p>
        </div>
      </div>

      <div class="grid grid-aside">
        <div class="panel">
          <form class="toolbar" action="${ctx}/admin/publishers" method="get">
            <div class="input-icon grow">
              <i data-lucide="search"></i>
              <input class="input" name="q" value="<c:out value='${q}'/>" placeholder="Tên hoặc địa chỉ">
            </div>
          </form>
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>Nhà xuất bản</th><th>Liên hệ</th><th class="num">Số đầu sách</th><th></th></tr></thead>
              <tbody>
                <c:if test="${empty pg.items}"><tr><td colspan="4" class="muted" style="text-align:center;padding:40px">Không có nhà xuất bản nào khớp.</td></tr></c:if>
                <c:forEach items="${pg.items}" var="p">
                  <tr>
                    <td>
                      <div class="strong"><c:out value="${p.name}"/></div>
                      <c:if test="${not empty p.address}"><div class="small muted"><c:out value="${p.address}"/></div></c:if>
                    </td>
                    <td class="small">
                      <c:if test="${not empty p.phone}"><div><c:out value="${p.phone}"/></div></c:if>
                      <c:if test="${not empty p.email}"><div><c:out value="${p.email}"/></div></c:if>
                      <c:if test="${not empty p.website}"><div><a href="<c:out value='${p.website}'/>" target="_blank" rel="noopener noreferrer"><c:out value="${p.website}"/></a></div></c:if>
                      <c:if test="${empty p.phone and empty p.email and empty p.website}"><span class="muted">Chưa có</span></c:if>
                    </td>
                    <td class="num">
                      <c:url var="booksUrl" value="/admin/books"><c:param name="q" value="${p.name}"/></c:url>
                      <a href="${booksUrl}">${p.bookCount}</a>
                    </td>
                    <td>
                      <div class="row" style="gap:2px;justify-content:flex-end">
                        <button class="btn btn-ghost btn-icon btn-sm" type="button" title="Sửa" aria-label="Sửa ${fn:escapeXml(p.name)}"
                                data-edit-publisher="${p.id}" data-name="<c:out value='${p.name}'/>" data-address="<c:out value='${p.address}'/>"
                                data-phone="<c:out value='${p.phone}'/>" data-email="<c:out value='${p.email}'/>" data-website="<c:out value='${p.website}'/>"><i data-lucide="pencil"></i></button>
                        <form action="${ctx}/admin/publishers/${p.id}/delete" method="post">
                          <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="${p.bookCount > 0 ? 'Còn sách, không xóa được' : 'Xóa'}" aria-label="Xóa ${fn:escapeXml(p.name)}"
                                  ${p.bookCount > 0 ? 'disabled' : ''} data-confirm="Xóa nhà xuất bản “${fn:escapeXml(p.name)}”?"><i data-lucide="trash-2"></i></button>
                        </form>
                      </div>
                    </td>
                  </tr>
                </c:forEach>
              </tbody>
            </table>
          </div>
          <c:set var="pgLabel" value="nhà xuất bản" />
          <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
        </div>

        <form class="panel" action="${ctx}/admin/publishers" method="post" data-validate>
          <div class="panel-head"><h2 class="h3">Thêm nhà xuất bản</h2></div>
          <div class="panel-body stack">
            <div class="field"><label class="label" for="pName">Tên</label><input class="input" id="pName" name="name" maxlength="150" placeholder="NXB Giáo dục Việt Nam" required></div>
            <div class="field"><label class="label" for="pAddr">Địa chỉ</label><input class="input" id="pAddr" name="address" maxlength="255"></div>
            <div class="field"><label class="label" for="pPhone">Điện thoại</label><input class="input" id="pPhone" name="phone" maxlength="20"></div>
            <div class="field"><label class="label" for="pEmail">Email</label><input class="input" id="pEmail" name="email" type="email" maxlength="150"></div>
            <div class="field"><label class="label" for="pWeb">Website</label><input class="input" id="pWeb" name="website" type="url" maxlength="255" placeholder="https://"></div>
            <button class="btn btn-primary" type="submit"><i data-lucide="plus"></i>Thêm nhà xuất bản</button>
          </div>
        </form>
      </div>
    </div>
  </main>
</div>

<dialog class="modal" id="editModal">
  <form method="post" id="editForm" data-validate>
    <div class="modal-head"><h2 class="h3">Sửa nhà xuất bản</h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
    <div class="modal-body stack">
      <div class="field"><label class="label" for="eName">Tên</label><input class="input" id="eName" name="name" maxlength="150" required></div>
      <div class="field"><label class="label" for="eAddr">Địa chỉ</label><input class="input" id="eAddr" name="address" maxlength="255"></div>
      <div class="field"><label class="label" for="ePhone">Điện thoại</label><input class="input" id="ePhone" name="phone" maxlength="20"></div>
      <div class="field"><label class="label" for="eEmail">Email</label><input class="input" id="eEmail" name="email" type="email" maxlength="150"></div>
      <div class="field"><label class="label" for="eWeb">Website</label><input class="input" id="eWeb" name="website" type="url" maxlength="255"></div>
    </div>
    <div class="modal-foot"><button class="btn" type="button" data-close>Hủy</button><button class="btn btn-primary" type="submit">Lưu</button></div>
  </form>
</dialog>

<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script>
  document.querySelectorAll('[data-edit-publisher]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      var d = btn.dataset;
      document.getElementById('editForm').action = VLIB.ctx + '/admin/publishers/' + d.editPublisher;
      document.getElementById('eName').value = d.name;
      document.getElementById('eAddr').value = d.address || '';
      document.getElementById('ePhone').value = d.phone || '';
      document.getElementById('eEmail').value = d.email || '';
      document.getElementById('eWeb').value = d.website || '';
      document.getElementById('editModal').showModal();
    });
  });
</script>
</body>
</html>
