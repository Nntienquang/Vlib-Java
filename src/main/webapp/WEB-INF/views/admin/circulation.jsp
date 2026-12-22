<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Màn hình mượn/trả bằng QR. Toàn bộ xử lý qua AJAX (circulation.js gọi /api/circulation/*).
     Hỗ trợ 3 cách nhập mã: webcam (html5-qrcode), máy quét USB (gõ như bàn phím + Enter), nhập tay. --%>
<c:set var="pageTitle" value="Mượn / trả bằng QR" />
<c:set var="nav" value="circulation" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Mượn / trả bằng QR</h1>
          <p class="muted">Quét thẻ độc giả trước, sau đó quét từng cuốn: nhãn VLib (QR hoặc mã vạch BK…) hoặc mã vạch ISBN in sẵn trên bìa. Máy quét USB cũng dùng được.</p>
        </div>
        <div class="tabs" role="tablist" id="modeTabs">
          <button class="active" type="button" data-mode="borrow" role="tab" aria-selected="true">Cho mượn</button>
          <button type="button" data-mode="return" role="tab" aria-selected="false">Nhận trả</button>
        </div>
      </div>

      <div class="circ">
        <div class="stack-lg">
          <div class="scanner idle" id="scanner">
            <div id="reader"></div>
            <div class="scan-frame" aria-hidden="true"><i></i><i></i><i></i><i></i><div class="scan-line"></div></div>
            <div class="scanner-placeholder">
              <i data-lucide="camera"></i>
              <p class="strong">Camera đang tắt</p>
              <p class="small" style="opacity:.7">Bật camera rồi đưa mã QR trên thẻ hoặc trên sách vào khung. Có thể dùng ảnh mã trên điện thoại.</p>
            </div>
            <div class="scanner-cta">
              <span class="status" id="camStatus">Chưa bật camera</span>
              <select class="select" id="camSelect" hidden aria-label="Chọn camera" style="max-width:220px"></select>
              <button class="btn btn-primary" type="button" id="camToggle"><i data-lucide="camera"></i>Bật camera</button>
            </div>
          </div>

          <form class="manual" id="manualForm" autocomplete="off">
            <div class="input-icon grow">
              <i data-lucide="scan-barcode"></i>
              <input class="input" id="codeInput" placeholder="Quét bằng máy USB hoặc gõ mã DG… / BK…" aria-label="Mã thẻ hoặc mã sách" autofocus>
            </div>
            <button class="btn btn-primary" type="submit">Nhập mã</button>
          </form>

          <div class="panel">
            <div class="panel-head"><h2 class="h3">Nhật ký quét</h2><button class="btn btn-ghost btn-sm" type="button" id="clearLog">Xóa</button></div>
            <div class="panel-body"><ul class="log-list" id="scanLog"><li class="muted">Chưa có lượt quét nào.</li></ul></div>
          </div>
        </div>

        <aside class="ticket" aria-live="polite">
          <div class="ticket-head">
            <div>
              <div class="h3" id="ticketTitle">Phiếu mượn mới</div>
              <div class="tiny muted" id="ticketSub">Hạn trả ${settings.loanDays} ngày, tối đa ${settings.maxBooks} cuốn</div>
            </div>
            <button class="btn btn-ghost btn-sm" type="button" id="resetTicket"><i data-lucide="rotate-ccw"></i>Làm lại</button>
          </div>
          <div class="ticket-sep"></div>
          <div class="ticket-body">
            <div class="reader-slot" id="readerSlot">
              <span class="avatar" style="--h:228;background:var(--bg-soft);color:var(--muted)"><i data-lucide="user-round" style="width:18px"></i></span>
              <div class="grow">
                <div class="strong small">Chưa có độc giả</div>
                <div class="tiny muted">Quét mã QR trên thẻ thư viện</div>
              </div>
            </div>
            <div class="row-between"><span class="small strong" id="itemsLabel">Sách đã quét</span><span class="small muted mono" id="itemsCount">0</span></div>
            <div class="scan-items" id="scanItems">
              <p class="small muted" id="itemsEmpty">Danh sách trống. Quét mã trên sách để thêm vào phiếu.</p>
            </div>
          </div>
          <div class="ticket-sep"></div>
          <div class="ticket-foot">
            <div class="sum-row"><span class="muted" id="sumLabel">Ngày hẹn trả</span><span class="strong mono" id="sumValue">${dueDatePreview}</span></div>
            <div class="sum-row total hide" id="fineRow"><span>Tổng phí trả trễ</span><span class="mono" id="fineTotal">0 đ</span></div>
            <button class="btn btn-primary btn-lg btn-block" type="button" id="confirmBtn" disabled>Xác nhận cho mượn</button>
          </div>
        </aside>
      </div>
    </div>
  </main>
</div>

<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script src="${ctx}/resources/vendor/html5-qrcode.min.js?v=${applicationScope.assetV}"></script>
<script>window.CIRC = { loanDays: ${settings.loanDays}, maxBooks: ${settings.maxBooks}, finePerDay: ${settings.finePerDay}, dueDate: '${dueDatePreview}' };</script>
<script src="${ctx}/resources/js/circulation.js?v=${applicationScope.assetV}"></script>
</body>
</html>
