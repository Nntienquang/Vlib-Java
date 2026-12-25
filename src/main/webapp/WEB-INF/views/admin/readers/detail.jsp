<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Hồ sơ độc giả (US-21). Model: reader, activeLoans, pg (lịch sử đã trả, PageResult), pageBase, reservations, payments, canBorrow (null = được mượn) --%>
<c:set var="pageTitle" value="Hồ sơ độc giả" />
<c:set var="nav" value="readers" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <nav class="crumbs"><a href="${ctx}/admin/readers">Độc giả</a><i data-lucide="chevron-right" style="width:14px"></i><span>${reader.code}</span></nav>
      <div class="content-head">
        <div class="row">
          <span class="avatar" style="--h:${reader.hue};width:56px;height:56px;font-size:1.1rem">${reader.initials}</span>
          <div>
            <h1 class="h1"><c:out value="${reader.name}"/></h1>
            <p class="muted"><span class="mono strong">${reader.code}</span> · <c:out value="${reader.type}"/><c:if test="${not empty reader.faculty}">, <c:out value="${reader.faculty}"/></c:if><c:if test="${not empty reader.className}">, <c:out value="${reader.className}"/></c:if></p>
          </div>
        </div>
        <div class="row">
          <a class="btn" href="${ctx}/admin/readers/${reader.id}/card" target="_blank"><i data-lucide="qr-code"></i>In thẻ</a>
          <a class="btn" href="${ctx}/admin/readers/${reader.id}/receipt" target="_blank"><i data-lucide="receipt"></i>Biên nhận hôm nay</a>
          <button class="btn btn-primary" type="button" data-open="#editModal"><i data-lucide="pencil"></i>Sửa thông tin</button>
        </div>
      </div>

      <div class="grid grid-4">
        <div class="stat">
          <div class="top"><span class="k">Trạng thái thẻ</span><span class="ico"><i data-lucide="id-card"></i></span></div>
          <div class="v" style="font-size:1.2rem">
            <c:choose>
              <c:when test="${reader.status == 'ACTIVE'}"><span class="badge badge-success">Hoạt động</span></c:when>
              <c:when test="${reader.status == 'EXPIRED'}"><span class="badge badge-warning">Hết hạn</span></c:when>
              <c:otherwise><span class="badge badge-danger">Bị khóa</span></c:otherwise>
            </c:choose>
          </div>
          <div class="sub">Cấp ${reader.joinDate}, hạn ${reader.expiryDate}</div>
        </div>
        <div class="stat">
          <div class="top"><span class="k">Đang mượn</span><span class="ico"><i data-lucide="book-up"></i></span></div>
          <div class="v">${reader.activeLoans}<span class="muted" style="font-size:1rem">/${settings.maxBooks}</span></div>
          <div class="sub">${reader.overdueLoans > 0 ? reader.overdueLoans.toString().concat(' cuốn quá hạn') : 'Không có sách quá hạn'}</div>
        </div>
        <div class="stat ${reader.debt > 0 ? 'alert-stat' : ''}">
          <div class="top"><span class="k">Phí còn nợ</span><span class="ico"><i data-lucide="wallet"></i></span></div>
          <div class="v">${reader.debtText}</div>
          <div class="sub">${reader.fineDue > 0 ? 'Đang tăng thêm '.concat(reader.fineText).concat(' (sách chưa trả)') : 'Phiếu đã đóng chưa nộp'}</div>
        </div>
        <div class="stat">
          <div class="top"><span class="k">Tổng lượt mượn</span><span class="ico"><i data-lucide="history"></i></span></div>
          <div class="v">${reader.totalLoans}</div>
          <div class="sub"><c:out value="${empty canBorrow ? 'Được mượn tiếp' : canBorrow}"/></div>
        </div>
      </div>

      <div class="panel">
        <div class="panel-head"><h2 class="h3">Thông tin cá nhân</h2></div>
        <div class="panel-body">
          <dl class="info-grid">
            <c:set var="dash" value="Chưa cập nhật" />
            <div><dt>${reader.studentCodeLabel}</dt><dd class="mono ${empty reader.studentCode ? 'empty' : ''}"><c:out value="${empty reader.studentCode ? dash : reader.studentCode}"/></dd></div>
            <div><dt>Giới tính</dt><dd class="${empty reader.gender ? 'empty' : ''}"><c:out value="${empty reader.gender ? dash : reader.gender}"/></dd></div>
            <div><dt>Ngày sinh</dt><dd class="${empty reader.birthDate ? 'empty' : ''}">${empty reader.birthDate ? dash : reader.birthDateText}</dd></div>
            <div><dt>Email</dt><dd><a href="mailto:<c:out value='${reader.email}'/>"><c:out value="${reader.email}"/></a></dd></div>
            <div><dt>Số điện thoại</dt><dd class="${empty reader.phone ? 'empty' : ''}"><c:out value="${empty reader.phone ? dash : reader.phone}"/></dd></div>
            <div><dt>Khoa / Lớp</dt><dd class="${empty reader.faculty ? 'empty' : ''}"><c:out value="${empty reader.faculty ? dash : reader.faculty}"/><c:if test="${not empty reader.className}"> · <c:out value="${reader.className}"/></c:if></dd></div>
            <div style="grid-column:1/-1"><dt>Địa chỉ</dt><dd class="${empty reader.address ? 'empty' : ''}"><c:out value="${empty reader.address ? dash : reader.address}"/></dd></div>
          </dl>
        </div>
      </div>

      <div class="panel">
        <div class="panel-head"><h2 class="h3">Sách đang mượn</h2><a class="small strong" style="color:var(--primary)" href="${ctx}/admin/circulation">Cho mượn thêm bằng QR</a></div>
        <div class="table-wrap mt-16">
          <table class="table">
            <thead><tr><th>Phiếu</th><th>Sách</th><th>Ngày mượn</th><th>Hạn trả</th><th>Trạng thái</th><th class="num">Phí trễ</th><th></th></tr></thead>
            <tbody>
              <c:if test="${empty activeLoans}"><tr><td colspan="7" class="muted" style="text-align:center;padding:28px">Không mượn cuốn nào.</td></tr></c:if>
              <c:forEach items="${activeLoans}" var="l">
                <tr>
                  <td class="mono small">#${l.id}</td>
                  <td><div class="small strong"><c:out value="${l.book.title}"/></div><div class="tiny muted mono">${l.copyCode}</div></td>
                  <td class="mono small">${l.borrowDate}</td>
                  <td class="mono small">${l.dueDate}<c:if test="${l.renewed > 0}"><div class="tiny muted">đã gia hạn ${l.renewed} lần</div></c:if></td>
                  <td>${l.status == 'OVERDUE' ? '<span class="badge badge-danger">Quá hạn '.concat(l.overdueDays).concat(' ngày</span>') : '<span class="badge badge-info">Còn '.concat(l.daysLeft).concat(' ngày</span>')}</td>
                  <td class="num ${l.fine > 0 ? 'strong' : 'muted'}">${l.fineText}</td>
                  <td>
                    <div class="row" style="gap:2px;justify-content:flex-end">
                      <form action="${ctx}/admin/loans/${l.id}/renew" method="post"><input type="hidden" name="back" value="/admin/readers/${reader.id}">
                        <button class="btn btn-ghost btn-sm" type="submit">Gia hạn</button></form>
                      <form action="${ctx}/admin/loans/${l.id}/return" method="post"><input type="hidden" name="back" value="/admin/readers/${reader.id}">
                        <button class="btn btn-sm" type="submit" data-confirm="Nhận trả ${l.copyCode}?">Nhận trả</button></form>
                      <form action="${ctx}/admin/loans/${l.id}/lost" method="post"><input type="hidden" name="back" value="/admin/readers/${reader.id}">
                        <button class="btn btn-ghost btn-sm" type="submit" data-confirm="Ghi nhận độc giả làm mất ${l.copyCode}? Tiền đền bằng giá sách (chưa có giá thì 100.000 đ) cộng phí trễ.">Báo mất</button></form>
                    </div>
                  </td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
      </div>

      <div class="grid grid-main">
        <div class="panel">
          <div class="panel-head"><h2 class="h3">Lịch sử mượn</h2><span class="small muted">${pg.total} lượt đã trả, mới nhất trước</span></div>
          <div class="table-wrap mt-16">
            <table class="table">
              <thead><tr><th>Phiếu</th><th>Sách</th><th>Mượn</th><th>Trả</th><th class="num">Phí</th><th class="num">Còn nợ</th><th></th></tr></thead>
              <tbody>
                <c:if test="${empty pg.items}"><tr><td colspan="7" class="muted" style="text-align:center;padding:28px">Chưa có.</td></tr></c:if>
                <c:forEach items="${pg.items}" var="l">
                  <tr>
                    <td class="mono small">#${l.id}</td>
                    <td><div class="small"><c:out value="${l.book.title}"/></div><c:if test="${l.lost}"><span class="badge badge-danger">Báo mất</span></c:if><c:if test="${!l.lost and l.overdueDays > 0}"><span class="tiny muted">trễ ${l.overdueDays} ngày</span></c:if></td>
                    <td class="mono small">${l.borrowDate}</td>
                    <td class="mono small" style="white-space:nowrap" title="${empty l.returnedBy ? '' : 'Nhận trả bởi '.concat(fn:escapeXml(l.returnedBy))}">${l.returnDate}</td>
                    <td class="num small">${l.fineText}</td>
                    <td class="num small ${l.fineOwed > 0 ? 'strong' : 'muted'}">${l.fineOwedText}</td>
                    <td><c:if test="${l.fineOwed > 0}"><button class="btn btn-sm" type="button" data-pay="${l.id}" data-owed="${l.fineOwed}" data-label="Phiếu #${l.id}: ${fn:escapeXml(l.book.title)}">Thu phí</button></c:if></td>
                  </tr>
                </c:forEach>
              </tbody>
            </table>
          </div>
          <c:set var="pgLabel" value="lượt" />
          <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
        </div>

        <div class="stack">
          <div class="panel">
            <div class="panel-head"><h2 class="h3">Đặt trước</h2><a class="small" href="${ctx}/admin/reservations?q=${reader.code}">Lịch sử</a></div>
            <div class="panel-body stack">
              <c:if test="${empty reservations}"><p class="muted small">Không có.</p></c:if>
              <c:forEach items="${reservations}" var="r">
                <div class="row">
                  <div class="grow"><div class="small strong"><c:out value="${r.book.title}"/></div><div class="tiny muted">Đặt ${r.createdDate} · ${r.status == 'READY' ? 'đang giữ sách' : 'thứ '.concat(r.position)}</div></div>
                  <form action="${ctx}/admin/reservations/${r.id}/cancel" method="post"><input type="hidden" name="back" value="/admin/readers/${reader.id}">
                    <button class="btn btn-ghost btn-sm" type="submit" data-confirm="Hủy yêu cầu đặt trước này?">Hủy</button></form>
                </div>
              </c:forEach>
            </div>
          </div>
          <div class="panel" id="payments">
            <div class="panel-head"><h2 class="h3">Đã nộp phí</h2><c:if test="${payPg.total > 0}"><span class="small muted">${payPg.total} lần</span></c:if></div>
            <div class="panel-body stack">
              <c:if test="${reader.debt > 0 && settings.bankReady}">
                <form action="${ctx}/admin/readers/${reader.id}/payments" method="post">
                  <button class="btn btn-primary" type="submit" style="width:100%"><i data-lucide="qr-code"></i>Tạo mã QR chuyển khoản ${reader.debtText}</button>
                </form>
              </c:if>
              <c:if test="${empty payPg.items}"><p class="muted small">Chưa có lần nộp nào.</p></c:if>
              <c:forEach items="${payPg.items}" var="p">
                <div class="row-between small"><span><span class="mono">${p.paidAtText}</span><br><span class="tiny muted"><span class="badge plain ${p.transfer ? 'badge-info' : ''}" style="font-size:.7rem">${p.methodLabel}</span> <c:out value="${p.note}"/>, thu bởi <c:out value="${p.collectedBy}"/></span></span><span class="strong">${p.amountText}</span></div>
              </c:forEach>
              <c:set var="pg" value="${payPg}" /><c:set var="pageBase" value="${payBase}" /><c:set var="pgParam" value="ppage" /><c:set var="pgSizeParam" value="psize" /><c:set var="pgHash" value="#payments" /><c:set var="pgNoSize" value="${true}" /><c:set var="pgLabel" value="lần nộp" />
              <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
              <c:remove var="pg" scope="page" /><c:remove var="pageBase" scope="page" /><c:remove var="pgParam" scope="page" /><c:remove var="pgSizeParam" scope="page" /><c:remove var="pgHash" scope="page" /><c:remove var="pgNoSize" scope="page" /><c:remove var="pgLabel" scope="page" />
            </div>
          </div>
          <div class="panel">
            <div class="panel-head"><h2 class="h3">Quản lý thẻ</h2></div>
            <div class="panel-body stack">
              <form action="${ctx}/admin/readers/${reader.id}/renew-card" method="post">
                <button class="btn" type="submit" style="width:100%" data-confirm="Gia hạn thẻ ${reader.code} thêm 1 năm?"><i data-lucide="calendar-plus"></i>Gia hạn thẻ thêm 1 năm</button>
              </form>
              <form action="${ctx}/admin/readers/${reader.id}/toggle-lock" method="post"><input type="hidden" name="from" value="detail">
                <button class="btn" type="submit" style="width:100%" data-confirm="${reader.status == 'LOCKED' ? 'Mở khóa' : 'Khóa'} thẻ ${reader.code}?"><i data-lucide="${reader.status == 'LOCKED' ? 'lock-open' : 'lock'}"></i>${reader.status == 'LOCKED' ? 'Mở khóa thẻ' : 'Khóa thẻ'}</button>
              </form>
              <form action="${ctx}/admin/readers/${reader.id}/delete" method="post">
                <button class="btn btn-ghost" type="submit" style="width:100%;color:var(--red)" ${reader.totalLoans > 0 ? 'disabled' : ''} data-confirm="Xóa hẳn thẻ ${reader.code} và tài khoản đăng nhập? Không hoàn tác được."><i data-lucide="trash-2"></i>Xóa thẻ</button>
              </form>
              <p class="tiny muted">Thẻ đã có lịch sử mượn không xóa được (giữ lịch sử và phí), chỉ khóa.</p>
            </div>
          </div>
        </div>
      </div>
    </div>
  </main>
</div>

<dialog class="modal" id="editModal">
  <form action="${ctx}/admin/readers/${reader.id}" method="post" data-validate>
    <div class="modal-head"><h2 class="h3">Sửa thông tin ${reader.code}</h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
    <div class="modal-body form-grid">
      <div class="field span-2"><label class="label" for="eName">Họ và tên</label><input class="input" id="eName" name="name" required maxlength="100" value="<c:out value='${reader.name}'/>"></div>
      <div class="field"><label class="label" for="eType">Đối tượng</label>
        <select class="select" id="eType" name="type">
          <c:forEach items="${['Sinh viên','Giảng viên','Cán bộ']}" var="t"><option ${reader.type == t ? 'selected' : ''}>${t}</option></c:forEach>
        </select></div>
      <div class="field"><label class="label" for="eStudentCode">Mã sinh viên / cán bộ</label><input class="input mono" id="eStudentCode" name="studentCode" maxlength="20" pattern="[A-Za-z0-9]{4,20}" data-required-if="#eType=Sinh viên" value="<c:out value='${reader.studentCode}'/>"></div>
      <div class="field"><label class="label" for="eGender">Giới tính</label>
        <select class="select" id="eGender" name="gender"><option value="">Chưa cập nhật</option>
          <c:forEach items="${['Nam','Nữ','Khác']}" var="g"><option ${reader.gender == g ? 'selected' : ''}>${g}</option></c:forEach>
        </select></div>
      <div class="field"><label class="label" for="eBirth">Ngày sinh</label><input class="input" id="eBirth" name="birthDate" type="date" value="${reader.birthDate}"></div>
      <div class="field"><label class="label" for="eClass">Lớp</label><input class="input" id="eClass" name="className" maxlength="30" value="<c:out value='${reader.className}'/>"></div>
      <div class="field span-2"><label class="label" for="eEmail">Email</label><input class="input" id="eEmail" name="email" type="email" required maxlength="150" value="<c:out value='${reader.email}'/>"></div>
      <div class="field"><label class="label" for="ePhone">Số điện thoại</label><input class="input" id="ePhone" name="phone" value="<c:out value='${reader.phone}'/>"></div>
      <div class="field"><label class="label" for="eFaculty">Khoa</label><input class="input" id="eFaculty" name="faculty" maxlength="100" list="facultyList" value="<c:out value='${reader.faculty}'/>"></div>
      <div class="field span-2"><label class="label" for="eAddress">Địa chỉ</label><input class="input" id="eAddress" name="address" maxlength="255" value="<c:out value='${reader.address}'/>"></div>
      <datalist id="facultyList"><c:forEach items="${faculties}" var="f"><option value="${f}"></option></c:forEach></datalist>
      <p class="hint span-2">Sinh viên bắt buộc có mã sinh viên. Mã thẻ, ngày cấp và hạn thẻ không sửa ở đây. Đổi email thì tên đăng nhập (nếu đang là email cũ) đổi theo.</p>
    </div>
    <div class="modal-foot"><button class="btn" type="button" data-close>Hủy</button><button class="btn btn-primary" type="submit">Lưu</button></div>
  </form>
</dialog>

<%@ include file="/WEB-INF/views/common/pay-modal.jspf" %>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
