<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Bản sao & nhãn QR. Model: pg (PageResult<BookCopy>), pageBase, printAllUrl, q, books, bookId, status. Ảnh QR lấy từ /qr/{code} (ZXing) --%>
<c:set var="pageTitle" value="Bản sao và nhãn QR" />
<c:set var="nav" value="labels" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Bản sao và nhãn QR</h1>
          <p class="muted">Theo dõi tình trạng từng cuốn, đánh dấu hỏng, mất, thanh lý và in nhãn QR dán lên sách.</p>
        </div>
        <div class="row">
          <a class="btn" href="${ctx}${printAllUrl}" target="_blank" title="In mọi bản sao khớp bộ lọc, không chỉ trang này"><i data-lucide="files"></i>In tất cả theo bộ lọc</a>
          <button class="btn btn-primary" type="button" id="printLabels"><i data-lucide="printer"></i>In bản đã chọn</button>
        </div>
      </div>

      <div class="panel">
        <form class="toolbar" action="${ctx}/admin/labels" method="get">
          <select class="select" name="bookId" onchange="this.form.submit()" aria-label="Đầu sách" style="flex:1;max-width:420px">
            <option value="">Tất cả đầu sách</option>
            <c:forEach items="${books}" var="bk">
              <option value="${bk.id}" ${bookId == bk.id ? 'selected' : ''}><c:out value="${bk.title}"/></option>
            </c:forEach>
          </select>
          <select class="select" name="status" onchange="this.form.submit()" aria-label="Tình trạng">
            <option value="">Mọi tình trạng</option>
            <option value="AVAILABLE" ${status == 'AVAILABLE' ? 'selected' : ''}>Có sẵn</option>
            <option value="BORROWED" ${status == 'BORROWED' ? 'selected' : ''}>Đang mượn</option>
            <option value="HOLD" ${status == 'HOLD' ? 'selected' : ''}>Đang giữ cho người đặt</option>
            <option value="DAMAGED" ${status == 'DAMAGED' ? 'selected' : ''}>Hỏng</option>
            <option value="LOST" ${status == 'LOST' ? 'selected' : ''}>Mất</option>
            <option value="RETIRED" ${status == 'RETIRED' ? 'selected' : ''}>Đã thanh lý</option>
          </select>
          <div class="input-icon"><i data-lucide="search"></i>
            <input class="input" name="q" value="${fn:escapeXml(q)}" placeholder="Mã bản sao hoặc tên sách" aria-label="Tìm bản sao"></div>
        </form>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th><input type="checkbox" checked data-check-all aria-label="Chọn tất cả để in"></th><th>Mã bản sao</th><th>Sách</th><th>Kệ</th><th>Ngày nhập</th><th class="num">Lượt mượn</th><th>Tình trạng</th><th></th></tr></thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="8" class="muted" style="text-align:center;padding:40px">Không có bản sao nào khớp bộ lọc.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="cp">
                <tr>
                  <td><input type="checkbox" ${cp.condition == 'GOOD' || cp.condition == 'DAMAGED' ? 'checked' : 'disabled'} data-label-check="${cp.code}" aria-label="Chọn ${cp.code}"></td>
                  <td class="mono strong">${cp.code}</td>
                  <td class="small"><c:out value="${cp.book.title}"/></td>
                  <td class="mono small" style="white-space:nowrap"><c:out value="${cp.shelf}"/></td>
                  <td class="mono small">${cp.acquiredDate}</td>
                  <td class="num small">${cp.loanCount}</td>
                  <td>
                    <c:choose>
                      <c:when test="${cp.status == 'AVAILABLE'}"><span class="badge badge-success">Có sẵn</span></c:when>
                      <c:when test="${cp.status == 'HOLD'}"><span class="badge badge-info">Đang giữ</span></c:when>
                      <c:when test="${cp.status == 'BORROWED'}"><span class="badge badge-warning">Đang mượn, hạn ${cp.dueDate}</span></c:when>
                      <c:when test="${cp.status == 'DAMAGED'}"><span class="badge badge-danger">Hỏng</span></c:when>
                      <c:when test="${cp.status == 'LOST'}"><span class="badge badge-danger">Mất</span></c:when>
                      <c:otherwise><span class="badge">Đã thanh lý</span></c:otherwise>
                    </c:choose>
                  </td>
                  <td>
                    <c:if test="${cp.status != 'BORROWED'}">
                      <div class="row" style="gap:2px;justify-content:flex-end">
                        <c:choose>
                          <c:when test="${cp.condition == 'GOOD'}">
                            <form action="${ctx}/admin/labels/${cp.code}/condition" method="post">
                              <input type="hidden" name="condition" value="DAMAGED"><input type="hidden" name="bookId" value="${bookId}"><input type="hidden" name="status" value="${fn:escapeXml(status)}"><input type="hidden" name="q" value="${fn:escapeXml(q)}"><input type="hidden" name="page" value="${pg.page}">
                              <button class="btn btn-ghost btn-sm" type="submit" data-confirm="Đánh dấu ${cp.code} bị hỏng? Bản hỏng không cho mượn.">Hỏng</button>
                            </form>
                            <form action="${ctx}/admin/labels/${cp.code}/condition" method="post">
                              <input type="hidden" name="condition" value="LOST"><input type="hidden" name="bookId" value="${bookId}"><input type="hidden" name="status" value="${fn:escapeXml(status)}"><input type="hidden" name="q" value="${fn:escapeXml(q)}"><input type="hidden" name="page" value="${pg.page}">
                              <button class="btn btn-ghost btn-sm" type="submit" data-confirm="Đánh dấu ${cp.code} bị mất (không có người mượn)?">Mất</button>
                            </form>
                          </c:when>
                          <c:otherwise>
                            <form action="${ctx}/admin/labels/${cp.code}/condition" method="post">
                              <input type="hidden" name="condition" value="GOOD"><input type="hidden" name="bookId" value="${bookId}"><input type="hidden" name="status" value="${fn:escapeXml(status)}"><input type="hidden" name="q" value="${fn:escapeXml(q)}"><input type="hidden" name="page" value="${pg.page}">
                              <button class="btn btn-ghost btn-sm" type="submit" data-confirm="Khôi phục ${cp.code} về tình trạng tốt, cho mượn lại?">Khôi phục</button>
                            </form>
                          </c:otherwise>
                        </c:choose>
                        <c:if test="${cp.condition != 'RETIRED'}">
                          <form action="${ctx}/admin/labels/${cp.code}/condition" method="post">
                            <input type="hidden" name="condition" value="RETIRED"><input type="hidden" name="bookId" value="${bookId}"><input type="hidden" name="status" value="${fn:escapeXml(status)}"><input type="hidden" name="q" value="${fn:escapeXml(q)}"><input type="hidden" name="page" value="${pg.page}">
                            <button class="btn btn-ghost btn-sm" type="submit" data-confirm="Thanh lý ${cp.code}? Bản này không còn tính vào kho.">Thanh lý</button>
                          </form>
                        </c:if>
                        <form action="${ctx}/admin/labels/${cp.code}/delete" method="post">
                          <input type="hidden" name="bookId" value="${bookId}"><input type="hidden" name="status" value="${fn:escapeXml(status)}"><input type="hidden" name="q" value="${fn:escapeXml(q)}"><input type="hidden" name="page" value="${pg.page}">
                          <button class="btn btn-ghost btn-icon btn-sm" type="submit" ${cp.loanCount > 0 ? 'disabled title="Đã có lịch sử mượn, chỉ thanh lý được"' : 'title="Xóa bản nhập nhầm"'} aria-label="Xóa bản sao"
                                  data-confirm="Xóa hẳn bản sao ${cp.code}? Chỉ dùng khi nhập nhầm."><i data-lucide="trash-2"></i></button>
                        </form>
                      </div>
                    </c:if>
                  </td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="bản sao" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
        <p class="small muted" style="padding:12px 20px">Bản đang được mượn không đổi tình trạng ở đây: nếu độc giả làm mất, bấm <b>Báo mất</b> ở trang Phiếu mượn để tính tiền đền. Bản đã có lịch sử mượn chỉ thanh lý, không xóa.</p>
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script>
  // Mở trang in với các bản sao đang tích chọn (lưới A4, chọn "Lưu dưới dạng PDF" trong hộp thoại in)
  document.getElementById('printLabels').addEventListener('click', function () {
    var codes = Array.prototype.slice.call(document.querySelectorAll('[data-label-check]:checked')).map(function (c) { return c.getAttribute('data-label-check'); });
    if (!codes.length) { VLib.toast('Hãy tích chọn ít nhất một bản sao để in.', 'error'); return; }
    window.open(VLIB.ctx + '/admin/labels/print?codes=' + encodeURIComponent(codes.join(',')), '_blank');
  });
</script>
</body>
</html>
