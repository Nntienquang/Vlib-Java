<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Quản lý người dùng (chỉ ADMIN). Model: pg (PageResult<UserAccount>), pageBase, counts, q, role --%>
<c:set var="pageTitle" value="Người dùng" />
<c:set var="nav" value="users" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Người dùng</h1>
          <p class="muted">${counts.all} tài khoản: ${counts.admin} quản trị viên, ${counts.librarian} thủ thư, ${counts.reader} độc giả.</p>
        </div>
        <button class="btn btn-primary" type="button" data-open="#staffModal"><i data-lucide="user-plus"></i>Tạo tài khoản thủ thư</button>
      </div>

      <div class="panel">
        <form class="toolbar" action="${ctx}/admin/users" method="get">
          <div class="tabs">
            <a href="${ctx}/admin/users?q=${fn:escapeXml(q)}" class="${empty role ? 'active' : ''}">Tất cả ${counts.all}</a>
            <a href="${ctx}/admin/users?role=ADMIN&q=${fn:escapeXml(q)}" class="${role == 'ADMIN' ? 'active' : ''}">Quản trị ${counts.admin}</a>
            <a href="${ctx}/admin/users?role=LIBRARIAN&q=${fn:escapeXml(q)}" class="${role == 'LIBRARIAN' ? 'active' : ''}">Thủ thư ${counts.librarian}</a>
            <a href="${ctx}/admin/users?role=READER&q=${fn:escapeXml(q)}" class="${role == 'READER' ? 'active' : ''}">Độc giả ${counts.reader}</a>
          </div>
          <div class="input-icon">
            <i data-lucide="search"></i>
            <input class="input" name="q" value="<c:out value='${q}'/>" placeholder="Tên đăng nhập, họ tên, mã thẻ">
            <input type="hidden" name="role" value="${fn:escapeXml(role)}">
          </div>
        </form>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Người dùng</th><th>Tên đăng nhập</th><th>Vai trò</th><th>Trạng thái</th><th></th></tr></thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="5" class="muted" style="text-align:center;padding:40px">Không có tài khoản nào khớp bộ lọc.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="u">
                <tr>
                  <td>
                    <div class="row">
                      <span class="avatar" style="--h:${u.hue}">${u.initials}</span>
                      <div>
                        <div class="strong"><c:out value="${u.fullName}"/><c:if test="${u.username == user.username}"> <span class="badge badge-info plain">Bạn</span></c:if></div>
                        <c:if test="${not empty u.readerCode}"><div class="tiny muted mono">Thẻ ${u.readerCode}</div></c:if>
                      </div>
                    </div>
                  </td>
                  <td class="mono small"><c:out value="${u.username}"/></td>
                  <td>
                    <c:choose>
                      <c:when test="${u.role == 'READER' or u.username == user.username}">
                        <span class="badge ${u.role == 'ADMIN' ? 'badge-primary' : (u.role == 'LIBRARIAN' ? 'badge-info' : 'plain')}">${u.roleLabel}</span>
                      </c:when>
                      <c:otherwise>
                        <form action="${ctx}/admin/users/${u.id}/role" method="post">
                          <select class="select" name="role" style="width:auto;height:32px" aria-label="Vai trò của ${fn:escapeXml(u.username)}" onchange="this.form.requestSubmit()">
                            <option value="LIBRARIAN" ${u.role == 'LIBRARIAN' ? 'selected' : ''}>Thủ thư</option>
                            <option value="ADMIN" ${u.role == 'ADMIN' ? 'selected' : ''}>Quản trị viên</option>
                          </select>
                        </form>
                      </c:otherwise>
                    </c:choose>
                  </td>
                  <td><span class="badge ${u.locked ? 'badge-danger' : 'badge-success'}">${u.locked ? 'Bị khóa' : 'Hoạt động'}</span></td>
                  <td>
                    <c:if test="${u.username != user.username}">
                      <div class="row" style="gap:2px;justify-content:flex-end">
                        <c:if test="${u.role != 'READER'}">
                          <button class="btn btn-ghost btn-icon btn-sm" type="button" title="Sửa họ tên" aria-label="Sửa họ tên ${fn:escapeXml(u.username)}"
                                  data-edit-user="${u.id}" data-username="<c:out value='${u.username}'/>" data-name="<c:out value='${u.fullName}'/>"><i data-lucide="pencil"></i></button>
                        </c:if>
                        <c:if test="${u.role == 'READER'}">
                          <a class="btn btn-ghost btn-icon btn-sm" href="${ctx}/admin/readers/${u.readerId}" title="Sửa ở trang Độc giả" aria-label="Mở hồ sơ độc giả ${fn:escapeXml(u.username)}"><i data-lucide="pencil"></i></a>
                        </c:if>
                        <form action="${ctx}/admin/users/${u.id}/reset-password" method="post">
                          <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="Đặt lại mật khẩu" aria-label="Đặt lại mật khẩu"
                                  data-confirm="Đặt lại mật khẩu cho ${fn:escapeXml(u.username)}? Mật khẩu tạm mới sẽ hiện một lần."><i data-lucide="key-round"></i></button>
                        </form>
                        <form action="${ctx}/admin/users/${u.id}/toggle-lock" method="post">
                          <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="${u.locked ? 'Mở khóa' : 'Khóa tài khoản'}" aria-label="${u.locked ? 'Mở khóa' : 'Khóa tài khoản'}"
                                  data-confirm="${u.locked ? 'Mở khóa' : 'Khóa'} tài khoản ${fn:escapeXml(u.username)}?"><i data-lucide="${u.locked ? 'lock-open' : 'lock'}"></i></button>
                        </form>
                        <c:if test="${u.role != 'READER'}">
                          <form action="${ctx}/admin/users/${u.id}/delete" method="post">
                            <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="Xóa tài khoản" aria-label="Xóa tài khoản ${fn:escapeXml(u.username)}"
                                    data-confirm="Xóa tài khoản ${fn:escapeXml(u.username)}? Người này sẽ bị đăng xuất ngay; nhật ký thao tác cũ vẫn giữ."><i data-lucide="trash-2"></i></button>
                          </form>
                        </c:if>
                      </div>
                    </c:if>
                  </td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="tài khoản" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>
      <p class="small muted">Tài khoản độc giả được tạo khi cấp thẻ hoặc khi độc giả tự đăng ký, nên không đổi vai trò ở đây. Muốn sửa hoặc xóa độc giả, hãy làm ở trang Độc giả (bấm bút chì). Hệ thống luôn giữ ít nhất một quản trị viên hoạt động; tài khoản bị khóa hoặc bị xóa sẽ bị đăng xuất ngay.</p>
    </div>
  </main>
</div>

<dialog class="modal" id="staffModal">
  <form action="${ctx}/admin/users" method="post" data-validate>
    <div class="modal-head"><h2 class="h3">Tạo tài khoản</h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
    <div class="modal-body form-grid">
      <div class="field span-2"><label class="label" for="sFullName">Họ và tên</label><input class="input" id="sFullName" name="fullName" maxlength="100" required></div>
      <div class="field"><label class="label" for="sUsername">Tên đăng nhập</label><input class="input" id="sUsername" name="username" pattern="[A-Za-z0-9._\-]{3,30}" placeholder="thuthu2" required></div>
      <div class="field"><label class="label" for="sRole">Vai trò</label><select class="select" id="sRole" name="role"><option value="LIBRARIAN">Thủ thư</option><option value="ADMIN">Quản trị viên</option></select></div>
      <p class="hint span-2">Hệ thống tạo mật khẩu tạm 8 ký tự và hiện một lần sau khi lưu. Người dùng nên đổi mật khẩu ngay lần đăng nhập đầu.</p>
    </div>
    <div class="modal-foot"><button class="btn" type="button" data-close>Hủy</button><button class="btn btn-primary" type="submit">Tạo tài khoản</button></div>
  </form>
</dialog>

<dialog class="modal" id="editUserModal">
  <form method="post" id="editUserForm" data-validate>
    <div class="modal-head"><h2 class="h3">Sửa tài khoản <span class="mono" id="euUsername"></span></h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
    <div class="modal-body stack">
      <div class="field"><label class="label" for="euFullName">Họ và tên</label><input class="input" id="euFullName" name="fullName" maxlength="100" required></div>
      <p class="hint">Tên đăng nhập không đổi được. Vai trò đổi ngay ở cột Vai trò.</p>
    </div>
    <div class="modal-foot"><button class="btn" type="button" data-close>Hủy</button><button class="btn btn-primary" type="submit">Lưu</button></div>
  </form>
</dialog>

<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script>
  document.querySelectorAll('[data-edit-user]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      var d = btn.dataset;
      document.getElementById('editUserForm').action = VLIB.ctx + '/admin/users/' + d.editUser;
      document.getElementById('euUsername').textContent = d.username;
      document.getElementById('euFullName').value = d.name;
      document.getElementById('editUserModal').showModal();
    });
  });
</script>
</body>
</html>
