<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Cài đặt quy định mượn trả. Model: settings, mailEnabled; khi lỗi: errors, form (giá trị vừa nhập) --%>
<c:set var="pageTitle" value="Cài đặt" />
<c:set var="nav" value="settings" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content" style="max-width:880px">
      <div class="content-head"><div><h1 class="h1">Cài đặt</h1><p class="muted">Các quy định này áp dụng ngay cho phiếu mượn tạo sau khi lưu. Phiếu cũ giữ hạn trả và mức phí lúc tạo.</p></div></div>

      <form class="stack-lg" action="${ctx}/admin/settings" method="post">
        <div class="panel">
          <div class="panel-head"><h2 class="h3">Quy định mượn trả</h2></div>
          <div class="panel-body form-grid">
            <c:set var="f" value="${empty form ? null : form}" />
            <div class="field"><label class="label" for="loanDays">Số ngày được mượn (1–180)</label>
              <input class="input${not empty errors.loanDays ? ' invalid' : ''}" id="loanDays" name="loanDays" type="number" min="1" max="180" value="<c:out value='${empty f ? settings.loanDays : f.loanDays}'/>">
              <c:if test="${not empty errors.loanDays}"><span class="field-error">${errors.loanDays}</span></c:if></div>
            <div class="field"><label class="label" for="maxBooks">Số sách tối đa mỗi độc giả (1–50)</label>
              <input class="input${not empty errors.maxBooks ? ' invalid' : ''}" id="maxBooks" name="maxBooks" type="number" min="1" max="50" value="<c:out value='${empty f ? settings.maxBooks : f.maxBooks}'/>">
              <c:if test="${not empty errors.maxBooks}"><span class="field-error">${errors.maxBooks}</span></c:if></div>
            <div class="field"><label class="label" for="finePerDay">Phí trả trễ mỗi ngày (đồng)</label>
              <input class="input${not empty errors.finePerDay ? ' invalid' : ''}" id="finePerDay" name="finePerDay" type="number" step="500" min="0" value="<c:out value='${empty f ? settings.finePerDay : f.finePerDay}'/>">
              <c:if test="${not empty errors.finePerDay}"><span class="field-error">${errors.finePerDay}</span></c:if></div>
            <div class="field"><label class="label" for="renewTimes">Số lần được gia hạn (0–10)</label>
              <input class="input${not empty errors.renewTimes ? ' invalid' : ''}" id="renewTimes" name="renewTimes" type="number" min="0" max="10" value="<c:out value='${empty f ? settings.renewTimes : f.renewTimes}'/>">
              <c:if test="${not empty errors.renewTimes}"><span class="field-error">${errors.renewTimes}</span></c:if></div>
            <div class="field"><label class="label" for="reserveHoldDays">Giữ sách đặt trước (1–30 ngày)</label>
              <input class="input${not empty errors.reserveHoldDays ? ' invalid' : ''}" id="reserveHoldDays" name="reserveHoldDays" type="number" min="1" max="30" value="<c:out value='${empty f ? settings.reserveHoldDays : f.reserveHoldDays}'/>">
              <c:if test="${not empty errors.reserveHoldDays}"><span class="field-error">${errors.reserveHoldDays}</span></c:if></div>
          </div>
        </div>

        <div class="panel">
          <div class="panel-head"><h2 class="h3">Email nhắc hạn trả</h2>
            <span class="badge ${mailEnabled ? 'badge-success' : 'badge-warning'} plain">${mailEnabled ? 'Đang gửi thật' : 'Chế độ thử: chỉ ghi nhật ký'}</span></div>
          <div class="panel-body form-grid">
            <div class="field"><label class="label" for="remindBeforeDays">Gửi nhắc trước hạn (0–30 ngày)</label>
              <input class="input${not empty errors.remindBeforeDays ? ' invalid' : ''}" id="remindBeforeDays" name="remindBeforeDays" type="number" min="0" max="30" value="<c:out value='${empty f ? settings.remindBeforeDays : f.remindBeforeDays}'/>">
              <c:if test="${not empty errors.remindBeforeDays}"><span class="field-error">${errors.remindBeforeDays}</span></c:if></div>
            <div class="field"><label class="label" for="email">Email liên hệ của thư viện</label>
              <input class="input${not empty errors.email ? ' invalid' : ''}" id="email" name="email" type="email" value="<c:out value='${empty f ? settings.email : f.email}'/>">
              <c:if test="${not empty errors.email}"><span class="field-error">${fn:escapeXml(errors.email)}</span></c:if></div>
            <p class="span-2 small muted" style="margin:0">Hệ thống tự chạy lúc 7:00 mỗi ngày: nhắc sách sắp đến hạn, nhắc sách quá hạn; mỗi giờ hủy các yêu cầu đặt trước đã giữ quá hạn.
              Máy chủ gửi thư cấu hình trong <span class="mono">resources/mail.properties</span>, mật khẩu đặt bằng biến môi trường <span class="mono">VLIB_MAIL_PASSWORD</span>.
              Xem email đã gửi và chạy tay tác vụ ở <a class="strong" style="color:var(--primary)" href="${ctx}/admin/emails">Nhật ký email</a>.</p>
          </div>
        </div>

        <div class="row" style="justify-content:flex-end"><button class="btn btn-primary btn-lg" type="submit">Lưu cài đặt</button></div>
      </form>

      <form class="panel mt-24" id="bank" action="${ctx}/admin/settings/bank" method="post">
        <div class="panel-head"><h2 class="h3">Nhận phí chuyển khoản (VietQR)</h2>
          <span class="badge ${settings.bankReady ? 'badge-success' : 'badge-warning'} plain">${settings.bankReady ? 'Đang bật' : 'Chưa bật'}</span></div>
        <div class="panel-body form-grid">
          <div class="field"><label class="label" for="bankBin">Ngân hàng</label>
            <select class="select" id="bankBin" name="bankBin">
              <option value="">(Không nhận chuyển khoản)</option>
              <c:forEach items="${banks}" var="b"><option value="${b.key}" ${settings.bankBin == b.key ? 'selected' : ''}><c:out value="${b.value}"/></option></c:forEach>
            </select></div>
          <div class="field"><label class="label" for="bankAccount">Số tài khoản</label>
            <input class="input mono" id="bankAccount" name="bankAccount" inputmode="numeric" maxlength="19" value="<c:out value='${settings.bankAccount}'/>"></div>
          <div class="field span-2"><label class="label" for="bankHolder">Tên chủ tài khoản (không dấu, đúng như trong app ngân hàng)</label>
            <input class="input" id="bankHolder" name="bankHolder" maxlength="100" style="text-transform:uppercase" value="<c:out value='${settings.bankHolder}'/>"></div>
          <div class="span-2 small muted" style="margin:0">
            <p style="margin:0 0 6px">Độc giả còn nợ phí sẽ thấy mã QR có sẵn số tiền và nội dung <span class="mono">VLIBxxxxxxxx</span>. Quét bằng app ngân hàng bất kỳ là chuyển được.</p>
            <p style="margin:0">Tự động xác nhận:
              <c:choose>
                <c:when test="${autoConfirm}"><span class="badge badge-success plain">Đã nối SePay</span> tiền về là hệ thống tự ghi phí.</c:when>
                <c:otherwise><span class="badge badge-warning plain">Chưa nối SePay</span> thủ thư xác nhận tay ở trang <a class="strong" style="color:var(--primary)" href="${ctx}/admin/payments">Thanh toán</a>.
                  Muốn tự động: đặt biến môi trường <span class="mono">VLIB_SEPAY_API_KEY</span> và tạo webhook SePay trỏ tới <span class="mono">/api/payments/sepay</span>.</c:otherwise>
              </c:choose></p>
          </div>
        </div>
        <div class="panel-body row" style="justify-content:flex-end;padding-top:0"><button class="btn btn-primary" type="submit">Lưu tài khoản nhận</button></div>
      </form>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
