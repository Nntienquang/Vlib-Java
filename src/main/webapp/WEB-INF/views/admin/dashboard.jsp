<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Tổng quan quản trị. Model: stats, monthlyLabelsJson, monthlyValuesJson, topBooks, categoryStats, overdueLoans, activities, today --%>
<c:set var="pageTitle" value="Tổng quan" />
<c:set var="nav" value="dashboard" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Chào buổi làm việc, ${fn:escapeXml(user.shortName)}</h1>
          <p class="muted">${today}. Có <b style="color:var(--red)">${stats.overdue} phiếu quá hạn</b> cần nhắc độc giả.</p>
        </div>
        <div class="row">
          <a class="btn" href="${ctx}/admin/books/new"><i data-lucide="plus"></i>Thêm sách</a>
          <a class="btn btn-primary" href="${ctx}/admin/circulation"><i data-lucide="scan-line"></i>Mở màn hình quét</a>
        </div>
      </div>

      <div class="grid grid-4">
        <div class="stat">
          <div class="top"><span class="k">Đầu sách / bản sao</span><span class="ico"><i data-lucide="library"></i></span></div>
          <div class="v">${stats.totalBooks}<span class="muted" style="font-size:1.1rem"> / ${stats.totalCopies}</span></div>
          <div class="sub">${stats.availableCopies} bản đang trên kệ</div>
        </div>
        <div class="stat">
          <div class="top"><span class="k">Đang cho mượn</span><span class="ico"><i data-lucide="book-up"></i></span></div>
          <div class="v">${stats.activeLoans}</div>
          <div class="sub">Hôm nay: ${stats.todayBorrow} mượn, ${stats.todayReturn} trả</div>
        </div>
        <div class="stat alert-stat">
          <div class="top"><span class="k">Quá hạn</span><span class="ico"><i data-lucide="alarm-clock"></i></span></div>
          <div class="v">${stats.overdue}</div>
          <div class="sub">Phí phát sinh ${stats.fineText}</div>
        </div>
        <div class="stat">
          <div class="top"><span class="k">Độc giả có thẻ</span><span class="ico"><i data-lucide="id-card"></i></span></div>
          <div class="v">${stats.readers}</div>
          <div class="sub">${stats.reservations} yêu cầu đặt trước</div>
        </div>
      </div>

      <div class="grid grid-main">
        <div class="panel">
          <div class="panel-head">
            <div><h2 class="h3">Lượt mượn 12 tháng gần nhất</h2><p class="small muted">Tháng cao điểm trùng với đầu học kỳ</p></div>
            <c:choose>
              <c:when test="${empty stats.monthDelta}"><span class="badge plain" title="Tháng trước chưa có lượt mượn cùng kỳ để so sánh">Tháng này: ${stats.loansThisMonth} lượt</span></c:when>
              <c:otherwise><span class="badge ${stats.monthDelta >= 0 ? 'badge-success' : 'badge-danger'} plain" title="Từ ngày 1 đến hôm nay: ${stats.loansThisMonth} lượt, cùng kỳ tháng trước: ${stats.loansSamePeriodLastMonth} lượt">${stats.monthDelta >= 0 ? '+' : ''}${stats.monthDelta}% so với cùng kỳ tháng trước</span></c:otherwise>
            </c:choose>
          </div>
          <div class="panel-body"><div class="chart-box"><canvas id="loanChart" aria-label="Biểu đồ lượt mượn theo tháng" role="img"></canvas></div></div>
        </div>
        <div class="panel">
          <div class="panel-head"><h2 class="h3">Sách được mượn nhiều</h2><a class="small muted" href="${ctx}/admin/books?sort=popular">Xem tất cả</a></div>
          <div class="panel-body rank-list">
            <c:forEach items="${topBooks}" var="b">
              <div class="rank-item">
                <div class="cover mini${not empty b.coverUrl ? ' has-img' : ''}" style="--h:${b.hue};width:34px${not empty b.coverUrl ? ';--img:url('.concat(ctx).concat('/covers/').concat(b.coverUrl).concat(')') : ''}" data-v="${b.v}"></div>
                <div style="min-width:0">
                  <div class="small strong" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${fn:escapeXml(b.title)}</div>
                  <div class="bar"><span style="width:${b.popularityPct}%"></span></div>
                </div>
                <span class="small mono muted">${b.borrowCount}</span>
              </div>
            </c:forEach>
          </div>
        </div>
      </div>

      <div class="grid grid-main">
        <div class="panel">
          <div class="panel-head">
            <h2 class="h3">Phiếu quá hạn cần xử lý</h2>
            <form action="${ctx}/admin/loans/remind" method="post">
              <button class="btn btn-sm btn-soft" type="submit" data-confirm="Gửi email nhắc trả sách cho ${stats.overdue} độc giả quá hạn?"><i data-lucide="mail"></i>Gửi email nhắc tất cả</button>
            </form>
          </div>
          <div class="table-wrap mt-16">
            <table class="table">
              <thead><tr><th>Độc giả</th><th>Sách</th><th>Hạn trả</th><th>Quá hạn</th><th class="num">Phí</th></tr></thead>
              <tbody>
                <c:forEach items="${overdueLoans}" var="l">
                  <tr>
                    <td><div class="row"><span class="avatar" style="--h:${l.reader.hue}">${l.reader.initials}</span><div><div class="strong small">${fn:escapeXml(l.reader.name)}</div><div class="tiny muted mono">${l.reader.code}</div></div></div></td>
                    <td class="small">${fn:escapeXml(l.book.title)}</td>
                    <td class="mono small">${l.dueDate}</td>
                    <td><span class="badge badge-danger">${l.overdueDays} ngày</span></td>
                    <td class="num strong">${l.fineText}</td>
                  </tr>
                </c:forEach>
              </tbody>
            </table>
          </div>
        </div>
        <div class="panel">
          <div class="panel-head"><h2 class="h3">Hoạt động gần đây</h2></div>
          <div class="panel-body activity">
            <c:forEach items="${activities}" var="a">
              <div class="activity-item">
                <span class="activity-dot dot-${fn:escapeXml(a.type)}"><i data-lucide="${a.icon}"></i></span>
                <div class="small">${a.text}</div>
                <time class="tiny muted">${a.time}</time>
              </div>
            </c:forEach>
          </div>
        </div>
      </div>

      <div class="panel">
        <div class="panel-head"><h2 class="h3">Kho sách theo chủ đề</h2><span class="small muted">Số đầu sách và tỉ lệ đang được mượn</span></div>
        <div class="panel-body grid grid-4" style="gap:12px 28px">
          <c:forEach items="${categoryStats}" var="cs">
            <div>
              <div class="row-between small"><span class="strong">${fn:escapeXml(cs.name)}</span><span class="muted mono">${cs.count} đầu sách</span></div>
              <div class="due-bar mt-8" style="width:100%"><span style="width:${cs.loanPct}%;background:var(--primary)"></span></div>
              <div class="tiny muted mt-8">${cs.loanPct}% bản sao đang được mượn</div>
            </div>
          </c:forEach>
        </div>
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script src="${ctx}/resources/vendor/chart.umd.min.js?v=${applicationScope.assetV}"></script>
<script>
  VLib.barChart('loanChart', ${monthlyLabelsJson}, ${monthlyValuesJson}, 'Lượt mượn');
</script>
</body>
</html>
