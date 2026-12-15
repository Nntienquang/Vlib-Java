<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Phiếu mượn và đặt trước. Model: pg (PageResult<Loan>), pageBase, filterBase, exportBase, back, status, q, from, to, counts, unpaidCount, reservations --%>
<c:set var="pageTitle" value="Phiếu mượn" />
<c:set var="nav" value="loans" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Phiếu mượn</h1>
          <p class="muted">Theo dõi sách đang mượn, quá hạn và yêu cầu đặt trước.</p>
        </div>
        <div class="row">
          <a class="btn" href="${ctx}${exportBase}" title="Xuất các phiếu khớp bộ lọc đang chọn"><i data-lucide="download"></i>Xuất Excel</a>
          <form action="${ctx}/admin/loans/remind" method="post">
            <button class="btn" type="submit" data-confirm="Gửi email nhắc cho ${counts.overdue} độc giả có sách quá hạn?"><i data-lucide="mail"></i>Nhắc độc giả quá hạn</button>
          </form>
          <a class="btn btn-primary" href="${ctx}/admin/circulation"><i data-lucide="scan-line"></i>Tạo phiếu bằng QR</a>
        </div>
      </div>

      <div class="panel">
        <form class="toolbar" action="${ctx}/admin/loans" method="get">
          <div class="tabs">
            <a href="${ctx}${filterBase}" class="${empty status ? 'active' : ''}">Tất cả ${counts.all}</a>
            <a href="${ctx}${filterBase}status=BORROWING" class="${status == 'BORROWING' ? 'active' : ''}">Đang mượn ${counts.borrowing}</a>
            <a href="${ctx}${filterBase}status=OVERDUE" class="${status == 'OVERDUE' ? 'active' : ''}">Quá hạn ${counts.overdue}</a>
            <a href="${ctx}${filterBase}status=RETURNED" class="${status == 'RETURNED' ? 'active' : ''}">Đã trả ${counts.returned}</a>
            <a href="${ctx}${filterBase}status=UNPAID" class="${status == 'UNPAID' ? 'active' : ''}">Nợ phí ${unpaidCount}</a>
          </div>
          <div class="input-icon">
            <i data-lucide="search"></i>
            <input class="input" name="q" value="<c:out value='${q}'/>" placeholder="Mã thẻ, tên độc giả, mã bản sao">
            <input type="hidden" name="status" value="${fn:escapeXml(status)}">
          </div>
          <label class="row small muted" style="gap:6px">Mượn từ
            <input class="input" type="date" name="from" value="${fn:escapeXml(from)}" style="width:auto;height:38px" aria-label="Từ ngày">
          </label>
          <label class="row small muted" style="gap:6px">đến
            <input class="input" type="date" name="to" value="${fn:escapeXml(to)}" style="width:auto;height:38px" aria-label="Đến ngày">
          </label>
          <button class="btn" type="submit">Lọc</button>
          <c:if test="${not empty q or not empty from or not empty to}"><a class="btn btn-ghost" href="${ctx}/admin/loans?status=${fn:escapeXml(status)}">Xóa lọc</a></c:if>
        </form>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Phiếu</th><th>Độc giả</th><th>Sách</th><th>Ngày mượn</th><th>Hạn trả</th><th>Trạng thái</th><th class="num">Phí</th><th></th></tr></thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="8" class="muted" style="text-align:center;padding:40px">Không có phiếu mượn nào khớp bộ lọc.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="l">
                <tr>
                  <td class="mono small">#${l.id}</td>
                  <td><div class="row"><span class="avatar" style="--h:${l.reader.hue}">${l.reader.initials}</span><div><a class="strong small" href="${ctx}/admin/readers/${l.reader.id}"><c:out value="${l.reader.name}"/></a><div class="tiny muted mono">${l.reader.code}</div></div></div></td>
                  <td><div class="cell-book"><div class="cover mini${not empty l.book.coverUrl ? ' has-img' : ''}" style="--h:${l.book.hue}${not empty l.book.coverUrl ? ';--img:url('.concat(ctx).concat('/covers/').concat(l.book.coverUrl).concat(')') : ''}" data-v="${l.book.v}"></div><div><div class="small strong"><c:out value="${l.book.title}"/></div><div class="tiny muted mono">${l.copyCode}</div></div></div></td>
                  <td class="mono small">${l.borrowDate}<c:if test="${not empty l.issuedBy}"><div class="tiny muted" title="Thủ thư cho mượn">bởi <c:out value="${l.issuedBy}"/></div></c:if></td>
                  <td class="mono small">${l.dueDate}</td>
                  <td>
                    <c:choose>
                      <c:when test="${l.status == 'OVERDUE'}"><span class="badge badge-danger">Quá hạn ${l.overdueDays} ngày</span></c:when>
                      <c:when test="${l.lost}"><span class="badge badge-danger">Báo mất ${l.returnDate}</span></c:when>
                      <c:when test="${l.status == 'RETURNED'}"><span class="badge badge-success">Đã trả ${l.returnDate}</span><c:if test="${not empty l.returnedBy}"><div class="tiny muted" title="Thủ thư nhận trả">nhận bởi <c:out value="${l.returnedBy}"/></div></c:if></c:when>
                      <c:otherwise><span class="badge badge-info">Còn ${l.daysLeft} ngày</span></c:otherwise>
                    </c:choose>
                  </td>
                  <td class="num">
                    <div class="${l.fine > 0 ? 'strong' : 'muted'}">${l.fineText}</div>
                    <c:if test="${l.status == 'RETURNED' and l.fine > 0}"><div class="tiny ${l.fineOwed > 0 ? '' : 'muted'}" style="${l.fineOwed > 0 ? 'color:var(--red)' : ''}">${l.fineOwed > 0 ? 'nợ '.concat(l.fineOwedText) : 'đã thu đủ'}</div></c:if>
                  </td>
                  <td>
                    <div class="row" style="gap:2px;justify-content:flex-end">
                      <c:if test="${l.status != 'RETURNED'}">
                        <form action="${ctx}/admin/loans/${l.id}/remind" method="post"><input type="hidden" name="back" value="${fn:escapeXml(back)}"><button class="btn btn-ghost btn-icon btn-sm" type="submit" title="Gửi email nhắc" aria-label="Gửi email nhắc"><i data-lucide="mail"></i></button></form>
                        <form action="${ctx}/admin/loans/${l.id}/renew" method="post"><input type="hidden" name="back" value="${fn:escapeXml(back)}"><button class="btn btn-ghost btn-icon btn-sm" type="submit" title="Gia hạn hộ" aria-label="Gia hạn hộ"><i data-lucide="calendar-plus"></i></button></form>
                        <form action="${ctx}/admin/loans/${l.id}/lost" method="post"><input type="hidden" name="back" value="${fn:escapeXml(back)}"><button class="btn btn-ghost btn-icon btn-sm" type="submit" title="Báo mất sách" aria-label="Báo mất sách" data-confirm="Ghi nhận ${fn:escapeXml(l.reader.name)} làm mất ${l.copyCode}? Tiền đền bằng giá sách (chưa có giá thì 100.000 đ) cộng phí trễ."><i data-lucide="file-x"></i></button></form>
                        <form action="${ctx}/admin/loans/${l.id}/return" method="post"><input type="hidden" name="back" value="${fn:escapeXml(back)}"><button class="btn btn-sm" type="submit" data-confirm="Xác nhận nhận trả ${l.copyCode}?">Nhận trả</button></form>
                      </c:if>
                      <c:if test="${l.fineOwed > 0}">
                        <button class="btn btn-sm" type="button" data-pay="${l.id}" data-owed="${l.fineOwed}" data-label="Phiếu #${l.id}: ${fn:escapeXml(l.reader.name)}, ${fn:escapeXml(l.book.title)}">Thu phí</button>
                      </c:if>
                    </div>
                  </td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="phiếu" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>

      <div class="panel">
        <div class="panel-head"><h2 class="h3">Hàng chờ đặt trước</h2><span class="small muted">Khi sách được trả, người đứng đầu hàng chờ nhận email và được giữ sách ${settings.reserveHoldDays} ngày</span></div>
        <div class="table-wrap mt-16">
          <table class="table">
            <thead><tr><th>Độc giả</th><th>Sách</th><th>Ngày đặt</th><th>Vị trí</th><th>Trạng thái</th><th></th></tr></thead>
            <tbody>
              <c:if test="${empty reservations}"><tr><td colspan="6" class="muted" style="text-align:center;padding:28px">Không có yêu cầu đặt trước nào.</td></tr></c:if>
              <c:forEach items="${reservations}" var="r">
                <tr>
                  <td><div class="row"><span class="avatar" style="--h:${r.reader.hue}">${r.reader.initials}</span><a class="strong small" href="${ctx}/admin/readers/${r.reader.id}"><c:out value="${r.reader.name}"/></a></div></td>
                  <td class="small"><c:out value="${r.book.title}"/></td>
                  <td class="mono small">${r.createdDate}</td>
                  <td class="mono">${r.position}</td>
                  <td>${r.status == 'READY' ? '<span class="badge badge-success">Đang giữ sách từ '.concat(r.readyDate).concat('</span>') : '<span class="badge badge-info">Đang chờ</span>'}</td>
                  <td><form action="${ctx}/admin/loans/reservations/${r.id}/cancel" method="post"><input type="hidden" name="back" value="${fn:escapeXml(back)}">
                    <button class="btn btn-ghost btn-sm" type="submit" data-confirm="Hủy yêu cầu đặt trước của ${fn:escapeXml(r.reader.name)}?">Hủy</button></form></td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/pay-modal.jspf" %>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
