<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Quản lý đặt trước. Model: pg (PageResult<Reservation>), counts (Map trạng thái -> số), status, q, holdDays, pageBase, back --%>
<c:set var="pageTitle" value="Đặt trước" />
<c:set var="nav" value="reservations" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Đặt trước</h1>
          <p class="muted">Khi sách được trả, người đứng đầu hàng chờ nhận email và được giữ sách ${holdDays} ngày. Quá hạn không đến lấy thì sách chuyển cho người kế tiếp. Độc giả đến lấy: quét thẻ và quét sách ở trang <a href="${ctx}/admin/circulation">Mượn / trả bằng QR</a>.</p>
        </div>
      </div>

      <div class="panel">
        <div class="toolbar">
          <div class="tabs">
            <c:set var="activeTotal" value="${(empty counts.WAITING ? 0 : counts.WAITING) + (empty counts.READY ? 0 : counts.READY)}" />
            <a href="${ctx}/admin/reservations?q=${fn:escapeXml(q)}" class="${empty status ? 'active' : ''}">Tất cả</a>
            <a href="${ctx}/admin/reservations?status=READY&q=${fn:escapeXml(q)}" class="${status == 'READY' ? 'active' : ''}">Đang giữ sách <span class="mono">${empty counts.READY ? 0 : counts.READY}</span></a>
            <a href="${ctx}/admin/reservations?status=WAITING&q=${fn:escapeXml(q)}" class="${status == 'WAITING' ? 'active' : ''}">Đang chờ <span class="mono">${empty counts.WAITING ? 0 : counts.WAITING}</span></a>
            <a href="${ctx}/admin/reservations?status=FULFILLED&q=${fn:escapeXml(q)}" class="${status == 'FULFILLED' ? 'active' : ''}">Đã nhận</a>
            <a href="${ctx}/admin/reservations?status=CANCELLED&q=${fn:escapeXml(q)}" class="${status == 'CANCELLED' ? 'active' : ''}">Đã hủy</a>
            <a href="${ctx}/admin/reservations?status=EXPIRED&q=${fn:escapeXml(q)}" class="${status == 'EXPIRED' ? 'active' : ''}">Hết hạn giữ</a>
          </div>
          <form class="input-icon" action="${ctx}/admin/reservations" method="get" role="search">
            <input type="hidden" name="status" value="${fn:escapeXml(status)}">
            <i data-lucide="search"></i>
            <input class="input" name="q" value="${fn:escapeXml(q)}" placeholder="Tên, mã thẻ độc giả hoặc tên sách" aria-label="Tìm đặt trước">
          </form>
        </div>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Độc giả</th><th>Sách</th><th>Ngày đặt</th><th>Trạng thái</th><th>Chi tiết</th><th></th></tr></thead>
            <tbody>
              <c:if test="${empty pg.items}"><tr><td colspan="6" class="muted" style="text-align:center;padding:40px">Không có yêu cầu đặt trước nào.</td></tr></c:if>
              <c:forEach items="${pg.items}" var="r">
                <tr>
                  <td><div class="row"><span class="avatar" style="--h:${r.reader.hue}">${r.reader.initials}</span>
                    <div><a class="strong small" href="${ctx}/admin/readers/${r.reader.id}"><c:out value="${r.reader.name}"/></a><div class="tiny muted mono">${r.reader.code}</div></div></div></td>
                  <td class="small"><a href="${ctx}/books/${r.book.id}"><c:out value="${r.book.title}"/></a></td>
                  <td class="mono small">${r.createdDate}</td>
                  <td>
                    <c:choose>
                      <c:when test="${r.status == 'READY'}"><span class="badge badge-success">Đang giữ sách</span></c:when>
                      <c:when test="${r.status == 'WAITING'}"><span class="badge badge-info">Đang chờ</span></c:when>
                      <c:when test="${r.status == 'FULFILLED'}"><span class="badge">Đã nhận sách</span></c:when>
                      <c:when test="${r.status == 'EXPIRED'}"><span class="badge badge-warning">Hết hạn giữ</span></c:when>
                      <c:otherwise><span class="badge badge-danger">Đã hủy</span></c:otherwise>
                    </c:choose>
                  </td>
                  <td class="small">
                    <c:choose>
                      <c:when test="${r.status == 'READY'}">Giữ từ ${r.readyDate}, đến lấy trước <b>${r.holdUntil(holdDays)}</b></c:when>
                      <c:when test="${r.status == 'WAITING'}">Vị trí <b class="mono">${r.position}</b> trong hàng chờ</c:when>
                      <c:otherwise><span class="mono">${r.closedDate}</span><c:if test="${not empty r.closedBy}"> · bởi <c:out value="${r.closedBy}"/></c:if></c:otherwise>
                    </c:choose>
                  </td>
                  <td>
                    <c:if test="${r.active}">
                      <form action="${ctx}/admin/reservations/${r.id}/cancel" method="post"><input type="hidden" name="back" value="${fn:escapeXml(back)}">
                        <button class="btn btn-ghost btn-sm" type="submit" data-confirm="Hủy yêu cầu đặt trước “${fn:escapeXml(r.book.title)}” của ${fn:escapeXml(r.reader.name)}?">Hủy</button></form>
                    </c:if>
                  </td>
                </tr>
              </c:forEach>
            </tbody>
          </table>
        </div>
        <c:set var="pgLabel" value="yêu cầu" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
