<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Báo cáo theo khoảng ngày (US-47). Model: summary, topBooks, lateReaders, byCategory, dayLabels, dayValues, dayMax, from, to, fromText, toText --%>
<c:set var="pageTitle" value="Báo cáo" />
<c:set var="nav" value="reports" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <div class="content-head">
        <div>
          <h1 class="h1">Báo cáo</h1>
          <p class="muted">Từ ${fromText} đến ${toText}.</p>
        </div>
        <form class="row" action="${ctx}/admin/reports" method="get">
          <input class="input" type="date" name="from" value="${fn:escapeXml(from)}" aria-label="Từ ngày" style="width:auto">
          <span class="muted">đến</span>
          <input class="input" type="date" name="to" value="${fn:escapeXml(to)}" aria-label="Đến ngày" style="width:auto">
          <button class="btn" type="submit">Xem</button>
          <a class="btn btn-primary" href="${ctx}/admin/reports/export?from=${fn:escapeXml(from)}&amp;to=${fn:escapeXml(to)}"><i data-lucide="download"></i>Xuất Excel</a>
        </form>
      </div>

      <div class="grid grid-4">
        <div class="stat"><div class="top"><span class="k">Lượt mượn</span><span class="ico"><i data-lucide="book-up"></i></span></div>
          <div class="v">${summary.loans}</div><div class="sub">${summary.activeReaders} độc giả có mượn</div></div>
        <div class="stat"><div class="top"><span class="k">Lượt trả</span><span class="ico"><i data-lucide="book-down"></i></span></div>
          <div class="v">${summary.returns}</div><div class="sub">${summary.lateReturns} lượt trả trễ</div></div>
        <div class="stat"><div class="top"><span class="k">Phí phát sinh / đã thu</span><span class="ico"><i data-lucide="wallet"></i></span></div>
          <div class="v" style="font-size:1.35rem"><span class="money" data-v="${summary.fineIncurred}"></span></div><div class="sub">Đã thu <span class="money" data-v="${summary.fineCollected}"></span></div></div>
        <div class="stat"><div class="top"><span class="k">Độc giả mới</span><span class="ico"><i data-lucide="user-plus"></i></span></div>
          <div class="v">${summary.newReaders}</div><div class="sub">Thẻ cấp trong kỳ</div></div>
      </div>

      <div class="panel">
        <div class="panel-head"><h2 class="h3">Lượt mượn theo ngày</h2><span class="small muted">Cao nhất ${dayMax} lượt/ngày</span></div>
        <div class="panel-body">
          <div class="day-chart" role="img" aria-label="Biểu đồ cột lượt mượn theo ngày">
            <c:forEach items="${dayValues}" var="v" varStatus="s">
              <div class="day-col" title="${dayLabels[s.index]}: ${v} lượt"><span style="height:${v * 100 / dayMax}%"></span><c:if test="${fn:length(dayValues) <= 35 or s.index % 7 == 0}"><small>${dayLabels[s.index]}</small></c:if></div>
            </c:forEach>
          </div>
        </div>
      </div>

      <div class="grid grid-main">
        <div class="panel">
          <div class="panel-head"><h2 class="h3">Sách được mượn nhiều nhất</h2></div>
          <div class="table-wrap mt-16">
            <table class="table">
              <thead><tr><th class="num">#</th><th>Sách</th><th>Chủ đề</th><th class="num">Lượt</th></tr></thead>
              <tbody>
                <c:if test="${empty topBooks}"><tr><td colspan="4" class="muted" style="text-align:center;padding:28px">Không có lượt mượn trong kỳ.</td></tr></c:if>
                <c:forEach items="${topBooks}" var="b" varStatus="s">
                  <tr><td class="num mono">${s.index + 1}</td><td><div class="small strong"><c:out value="${b.title}"/></div><div class="tiny muted"><c:out value="${b.author}"/></div></td><td class="small"><c:out value="${b.category}"/></td><td class="num strong">${b.total}</td></tr>
                </c:forEach>
              </tbody>
            </table>
          </div>
        </div>
        <div class="stack">
          <div class="panel">
            <div class="panel-head"><h2 class="h3">Độc giả hay trễ hạn</h2></div>
            <div class="table-wrap mt-16">
              <table class="table">
                <thead><tr><th>Độc giả</th><th class="num">Phiếu trễ</th><th class="num">Ngày trễ</th></tr></thead>
                <tbody>
                  <c:if test="${empty lateReaders}"><tr><td colspan="3" class="muted" style="text-align:center;padding:28px">Không có ai trễ hạn.</td></tr></c:if>
                  <c:forEach items="${lateReaders}" var="r">
                    <tr><td><a class="small strong" href="${ctx}/admin/readers/${r.id}"><c:out value="${r.name}"/></a><div class="tiny muted mono">${r.code}</div></td><td class="num">${r.late_count}</td><td class="num">${r.late_days}</td></tr>
                  </c:forEach>
                </tbody>
              </table>
            </div>
          </div>
          <div class="panel">
            <div class="panel-head"><h2 class="h3">Theo chủ đề</h2></div>
            <div class="panel-body stack">
              <c:if test="${empty byCategory}"><p class="muted small">Không có dữ liệu.</p></c:if>
              <c:forEach items="${byCategory}" var="c">
                <div class="row-between small"><span><c:out value="${c.category}"/></span><span class="strong mono">${c.total}</span></div>
              </c:forEach>
            </div>
          </div>
        </div>
      </div>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script>document.querySelectorAll('.money').forEach(function (e) { e.textContent = VLib.money(e.dataset.v); });</script>
</body>
</html>
