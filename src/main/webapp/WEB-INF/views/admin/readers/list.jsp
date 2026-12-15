<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Quản lý độc giả. Model: pg (PageResult<Reader>), pageBase, q, status, counts --%>
<c:set var="pageTitle" value="Độc giả" />
<c:set var="nav" value="readers" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Độc giả</h1>
          <p class="muted">${counts.all} thẻ thư viện, ${counts.active} thẻ đang hoạt động.</p>
        </div>
        <div class="row">
          <a class="btn" href="${ctx}${exportBase}" title="Xuất các độc giả khớp bộ lọc đang chọn"><i data-lucide="download"></i>Xuất Excel</a>
          <button class="btn btn-primary" type="button" data-open="#readerModal"><i data-lucide="user-plus"></i>Cấp thẻ mới</button>
        </div>
      </div>

      <div class="panel">
        <form class="toolbar" action="${ctx}/admin/readers" method="get">
          <div class="tabs">
            <a href="${ctx}/admin/readers" class="${empty status ? 'active' : ''}">Tất cả ${counts.all}</a>
            <a href="${ctx}/admin/readers?status=ACTIVE" class="${status == 'ACTIVE' ? 'active' : ''}">Hoạt động ${counts.active}</a>
            <a href="${ctx}/admin/readers?status=EXPIRED" class="${status == 'EXPIRED' ? 'active' : ''}">Hết hạn ${counts.expired}</a>
            <a href="${ctx}/admin/readers?status=LOCKED" class="${status == 'LOCKED' ? 'active' : ''}">Bị khóa ${counts.locked}</a>
          </div>
          <div class="input-icon">
            <i data-lucide="search"></i>
            <input class="input" name="q" value="<c:out value='${q}'/>" placeholder="Tên, mã thẻ, mã SV, email, SĐT">
            <input type="hidden" name="status" value="${fn:escapeXml(status)}">
          </div>
        </form>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Độc giả</th><th>Mã thẻ / Mã SV</th><th>Đối tượng</th><th>Liên hệ</th><th>Hạn thẻ</th><th class="num">Đang mượn</th><th>Trạng thái</th><th></th></tr></thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="8" class="muted" style="text-align:center;padding:40px">Không có độc giả nào khớp bộ lọc.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="r">
                <tr>
                  <td><div class="row"><span class="avatar" style="--h:${r.hue}">${r.initials}</span><div><a class="strong" href="${ctx}/admin/readers/${r.id}"><c:out value="${r.name}"/></a><div class="tiny muted"><c:out value="${r.faculty}"/><c:if test="${not empty r.className}">, <c:out value="${r.className}"/></c:if></div></div></div></td>
                  <td class="small"><div class="mono strong">${r.code}</div><c:if test="${not empty r.studentCode}"><div class="tiny muted mono" title="${r.studentCodeLabel}">${r.studentCode}</div></c:if></td>
                  <td class="small"><c:out value="${r.type}"/></td>
                  <td class="small"><div><c:out value="${r.email}"/></div><div class="muted"><c:out value="${r.phone}"/></div></td>
                  <td class="mono small">${r.expiryDate}</td>
                  <td class="num">
                    ${r.activeLoans}
                    <c:if test="${r.overdueLoans > 0}"><span class="badge badge-danger" style="margin-left:6px">${r.overdueLoans} quá hạn</span></c:if>
                  </td>
                  <td>
                    <c:choose>
                      <c:when test="${r.status == 'ACTIVE'}"><span class="badge badge-success">Hoạt động</span></c:when>
                      <c:when test="${r.status == 'EXPIRED'}"><span class="badge badge-warning">Hết hạn</span></c:when>
                      <c:otherwise><span class="badge badge-danger">Bị khóa</span></c:otherwise>
                    </c:choose>
                  </td>
                  <td>
                    <div class="row" style="gap:2px;justify-content:flex-end">
                      <a class="btn btn-ghost btn-icon btn-sm" href="${ctx}/admin/readers/${r.id}" title="Hồ sơ độc giả" aria-label="Hồ sơ độc giả"><i data-lucide="id-card"></i></a>
                      <a class="btn btn-ghost btn-icon btn-sm" href="${ctx}/admin/readers/${r.id}/card" target="_blank" title="In thẻ có mã QR" aria-label="In thẻ"><i data-lucide="qr-code"></i></a>
                      <a class="btn btn-ghost btn-icon btn-sm" href="${ctx}/admin/loans?q=${r.code}" title="Phiếu mượn" aria-label="Phiếu mượn"><i data-lucide="history"></i></a>
                      <form action="${ctx}/admin/readers/${r.id}/toggle-lock" method="post">
                        <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="${r.status == 'LOCKED' ? 'Mở khóa' : 'Khóa thẻ'}" aria-label="Khóa hoặc mở khóa"
                                data-confirm="${r.status == 'LOCKED' ? 'Mở khóa' : 'Khóa'} thẻ của ${fn:escapeXml(r.name)}?"><i data-lucide="${r.status == 'LOCKED' ? 'lock-open' : 'lock'}"></i></button>
                      </form>
                    </div>
                  </td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="độc giả" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>
    </div>
  </main>
</div>

<dialog class="modal" id="readerModal">
  <form action="${ctx}/admin/readers" method="post" data-validate>
    <div class="modal-head"><h2 class="h3">Cấp thẻ thư viện mới</h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
    <div class="modal-body form-grid">
      <div class="field span-2"><label class="label" for="rName">Họ và tên</label><input class="input" id="rName" name="name" required></div>
      <div class="field"><label class="label" for="rType">Đối tượng</label><select class="select" id="rType" name="type"><option>Sinh viên</option><option>Giảng viên</option><option>Cán bộ</option></select></div>
      <div class="field"><label class="label" for="rStudentCode">Mã sinh viên / cán bộ</label><input class="input mono" id="rStudentCode" name="studentCode" maxlength="20" pattern="[A-Za-z0-9]{4,20}" placeholder="235748020001" data-required-if="#rType=Sinh viên" required></div>
      <div class="field"><label class="label" for="rGender">Giới tính</label><select class="select" id="rGender" name="gender"><option value="">Chưa cập nhật</option><option>Nam</option><option>Nữ</option><option>Khác</option></select></div>
      <div class="field"><label class="label" for="rBirth">Ngày sinh</label><input class="input" id="rBirth" name="birthDate" type="date"></div>
      <div class="field span-2"><label class="label" for="rEmail">Email</label><input class="input" id="rEmail" name="email" type="email" required></div>
      <div class="field"><label class="label" for="rPhone">Số điện thoại</label><input class="input" id="rPhone" name="phone"></div>
      <div class="field"><label class="label" for="rClass">Lớp</label><input class="input" id="rClass" name="className" placeholder="66K-CNTT"></div>
      <div class="field span-2"><label class="label" for="rFaculty">Khoa</label><input class="input" id="rFaculty" name="faculty" list="rFacultyList"></div>
      <div class="field span-2"><label class="label" for="rAddress">Địa chỉ</label><input class="input" id="rAddress" name="address" maxlength="255"></div>
      <datalist id="rFacultyList"><c:forEach items="${faculties}" var="f"><option value="${f}"></option></c:forEach></datalist>
      <p class="hint span-2">Mã thẻ được cấp tự động và gửi kèm mã QR qua email cho độc giả.</p>
    </div>
    <div class="modal-foot"><button class="btn" type="button" data-close>Hủy</button><button class="btn btn-primary" type="submit">Cấp thẻ</button></div>
  </form>
</dialog>

<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
