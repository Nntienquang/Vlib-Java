<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Trang cá nhân độc giả. Model: reader, activeLoans, pg (lịch sử đã trả), pageBase, reservations, closedReservations, payments, unpaid, recommended --%>
<c:set var="pageTitle" value="Sách của tôi" />
<c:set var="nav" value="account" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<%@ include file="/WEB-INF/views/common/site-header.jspf" %>

<main class="container" style="padding-bottom:64px">
  <div class="page-head row-between" style="flex-wrap:wrap;gap:12px">
    <div>
      <h1 class="h1">Chào <c:out value="${reader.shortName}"/></h1>
      <p class="muted mt-8">Đưa mã QR trên thẻ cho thủ thư mỗi khi mượn hoặc trả sách.</p>
    </div>
    <div class="row" style="flex-wrap:wrap">
      <a class="btn" href="${ctx}/account/profile"><i data-lucide="user-pen"></i>Thông tin cá nhân</a>
      <a class="btn" href="${ctx}/account/password"><i data-lucide="key-round"></i>Đổi mật khẩu</a>
      <form method="post" action="${ctx}/logout" style="display:inline"><button type="submit" class="btn"><i data-lucide="log-out"></i>Đăng xuất</button></form>
    </div>
  </div>

  <c:set var="readyN" value="${0}" />
  <c:forEach items="${reservations}" var="r"><c:if test="${r.status == 'READY'}"><c:set var="readyN" value="${readyN + 1}" /></c:if></c:forEach>
  <c:if test="${readyN > 0}">
    <a class="alert alert-success" href="#reservations" style="margin-bottom:16px;text-decoration:none">
      <i data-lucide="package-check"></i>
      <span><b>${readyN} cuốn đang được giữ cho bạn.</b> Mang thẻ (mã ${reader.code}) đến quầy để nhận trước hạn ghi bên dưới.</span>
    </a>
  </c:if>

  <div class="account-hero">
    <div class="stack">
      <div class="kpis">
        <div class="kpi">
          <div class="k">Đang mượn</div>
          <div class="v mono">${reader.activeLoans}<span class="muted" style="font-size:1rem;font-weight:600">/${settings.maxBooks}</span></div>
          <div class="delta">Còn mượn thêm được ${settings.maxBooks - reader.activeLoans} cuốn</div>
        </div>
        <div class="kpi">
          <div class="k">Sắp đến hạn hoặc quá hạn</div>
          <div class="v mono">${reader.dueSoon}</div>
          <div class="delta ${reader.overdueLoans > 0 ? 'down' : ''}">${reader.overdueLoans > 0 ? 'Có sách đã quá hạn' : 'Trong 3 ngày tới'}</div>
        </div>
        <div class="kpi">
          <div class="k">Phí cần nộp</div>
          <div class="v mono">${reader.totalOwedText}</div>
          <c:choose>
            <c:when test="${reader.debt > 0 && settings.bankReady}">
              <form method="post" action="${ctx}/account/payments" class="mt-8">
                <button class="btn btn-primary btn-sm" type="submit" style="max-width:100%;white-space:normal" title="Nộp ${reader.debtText} bằng chuyển khoản"><i data-lucide="qr-code"></i>Nộp qua QR</button>
              </form>
            </c:when>
            <c:otherwise>
              <div class="delta ${reader.debt > 0 ? 'down' : 'muted'}">${reader.debt > 0 ? 'Nộp tại quầy trước khi mượn tiếp' : (settings.bankReady ? 'Nộp tại quầy hoặc chuyển khoản' : 'Thanh toán tại quầy')}</div>
            </c:otherwise>
          </c:choose>
          <c:if test="${reader.fineDue > 0}"><div class="tiny muted mt-8">Gồm ${reader.fineText} của sách chưa trả, nộp được sau khi trả sách.</div></c:if>
        </div>
      </div>

      <div class="panel">
        <div class="panel-head">
          <h2 class="h3">Sách đang mượn</h2>
          <span class="small muted">Có thể gia hạn ${settings.renewTimes} lần nếu không ai đặt trước</span>
        </div>
        <div class="mt-8">
          <c:choose>
            <c:when test="${empty activeLoans}">
              <div class="panel-body muted">Bạn chưa mượn cuốn nào. <a class="strong" style="color:var(--primary)" href="${ctx}/books">Tìm sách ngay</a></div>
            </c:when>
            <c:otherwise>
              <c:forEach items="${activeLoans}" var="l">
                <div class="loan-row">
                  <c:set var="b" value="${l.book}" />
                  <div class="cover mini${not empty b.coverUrl ? ' has-img' : ''}" style="--h:${b.hue};width:48px${not empty b.coverUrl ? ';--img:url('.concat(ctx).concat('/covers/').concat(b.coverUrl).concat(')') : ''}" data-v="${b.v}"></div>
                  <div class="grow">
                    <a class="strong" href="${ctx}/books/${b.id}"><c:out value="${b.title}"/></a>
                    <div class="small muted">Mã ${l.copyCode}, mượn ngày ${l.borrowDate}</div>
                  </div>
                  <div>
                    <div class="small ${l.status == 'OVERDUE' ? 'strong' : ''}" style="${l.status == 'OVERDUE' ? 'color:var(--red)' : ''}">
                      <c:choose>
                        <c:when test="${l.status == 'OVERDUE'}">Quá hạn ${l.overdueDays} ngày</c:when>
                        <c:otherwise>Còn ${l.daysLeft} ngày, hạn ${l.dueDate}</c:otherwise>
                      </c:choose>
                    </div>
                    <div class="due-bar mt-8 ${l.status == 'OVERDUE' ? 'late' : (l.daysLeft <= 3 ? 'warn' : '')}"><span style="width:${l.progress}%"></span></div>
                  </div>
                  <form action="${ctx}/account/loans/${l.id}/renew" method="post">
                    <button class="btn btn-sm" type="submit" ${l.renewable and l.renewed < settings.renewTimes ? '' : 'disabled'}
                            title="${l.renewed >= settings.renewTimes ? 'Đã gia hạn đủ số lần' : (l.status == 'OVERDUE' ? 'Sách quá hạn, cần trả' : 'Gia hạn thêm hạn trả')}">Gia hạn</button>
                  </form>
                </div>
              </c:forEach>
            </c:otherwise>
          </c:choose>
        </div>
      </div>
    </div>

    <div class="stack">
      <div class="member-card">
        <div class="row-between" style="align-items:flex-start">
          <div>
            <div class="small" style="opacity:.8">Thẻ thư viện VLib</div>
            <div class="h2 mt-8"><c:out value="${reader.name}"/></div>
            <div class="small" style="opacity:.8"><c:out value="${reader.type}"/>, <c:out value="${reader.faculty}"/></div>
            <c:if test="${not empty reader.studentCode}"><div class="small mono" style="opacity:.8">${reader.studentCodeLabel}: <c:out value="${reader.studentCode}"/></div></c:if>
          </div>
          <div class="qr"><img src="${ctx}/qr/${reader.code}" alt="Mã QR thẻ ${reader.code}"></div>
        </div>
        <div class="row-between">
          <span class="code">${reader.code}</span>
          <span class="small" style="opacity:.8">Hạn thẻ ${reader.expiryDate}</span>
        </div>
      </div>
      <div class="panel" id="reservations">
        <div class="panel-head"><h2 class="h3">Đăng ký mượn &amp; đặt trước</h2></div>
        <div class="panel-body stack">
          <c:if test="${empty reservations}"><p class="muted small">Chưa có yêu cầu nào. Mở một cuốn sách và bấm <b>Đăng ký mượn</b> để thư viện giữ sách cho bạn.</p></c:if>
          <c:forEach items="${reservations}" var="r">
            <div class="row">
              <div class="cover mini${not empty r.book.coverUrl ? ' has-img' : ''}" style="--h:${r.book.hue};width:36px${not empty r.book.coverUrl ? ';--img:url('.concat(ctx).concat('/covers/').concat(r.book.coverUrl).concat(')') : ''}" data-v="${r.book.v}"></div>
              <div class="grow">
                <div class="small strong"><c:out value="${r.book.title}"/></div>
                <div class="tiny muted"><c:choose><c:when test="${r.status == 'READY'}">Đến quầy nhận trước hết ngày <b>${r.holdUntil(settings.reserveHoldDays)}</b> · kệ <span class="mono">${fn:escapeXml(r.book.shelf)}</span></c:when><c:otherwise>Đặt ngày ${r.createdDate}, chờ có sách trả về</c:otherwise></c:choose></div>
              </div>
              <c:choose>
                <c:when test="${r.status == 'READY'}"><span class="badge badge-success">Đang giữ</span></c:when>
                <c:otherwise><span class="badge badge-info">Thứ ${r.position}</span></c:otherwise>
              </c:choose>
              <form action="${ctx}/account/reservations/${r.id}/cancel" method="post">
                <button class="btn btn-ghost btn-icon btn-sm" type="submit" title="Hủy yêu cầu" aria-label="Hủy yêu cầu" data-confirm="Hủy yêu cầu mượn / đặt trước cuốn này?"><i data-lucide="x"></i></button>
              </form>
            </div>
          </c:forEach>
          <c:if test="${not empty closedReservations}">
            <div class="tiny muted" style="margin-top:6px">Đã kết thúc gần đây</div>
            <c:forEach items="${closedReservations}" var="r">
              <div class="small"><div><c:out value="${r.book.title}"/></div><div class="tiny muted">${r.statusLabel} · <span class="mono">${r.closedDate}</span></div></div>
            </c:forEach>
          </c:if>
        </div>
      </div>
    </div>
  </div>

  <div class="panel mt-24">
    <div class="panel-head"><h2 class="h3">Lịch sử mượn</h2><span class="small muted">${pg.total} lượt đã trả</span></div>
    <div class="table-wrap mt-16">
      <table class="table">
        <thead><tr><th>Sách</th><th>Mã bản sao</th><th>Ngày mượn</th><th>Ngày trả</th><th>Tình trạng</th><th class="num">Phí</th><th class="num">Còn nợ</th></tr></thead>
        <tbody>
          <c:if test="${empty pg.items}"><tr><td colspan="7" class="muted" style="text-align:center;padding:28px">Chưa có lượt mượn nào đã trả.</td></tr></c:if>
          <c:forEach items="${pg.items}" var="l">
            <tr>
              <td><a class="strong" href="${ctx}/books/${l.book.id}"><c:out value="${l.book.title}"/></a></td>
              <td class="mono">${l.copyCode}</td>
              <td class="mono">${l.borrowDate}</td>
              <td class="mono">${l.returnDate}</td>
              <td>
                <c:choose>
                  <c:when test="${l.lost}"><span class="badge badge-danger">Báo mất</span></c:when>
                  <c:otherwise><span class="badge ${l.overdueDays > 0 ? 'badge-warning' : 'badge-success'}">${l.overdueDays > 0 ? 'Trả trễ' : 'Đúng hạn'}</span></c:otherwise>
                </c:choose>
              </td>
              <td class="num">${l.fineText}</td>
              <td class="num ${l.fineOwed > 0 ? 'strong' : 'muted'}">${l.fineOwedText}</td>
            </tr>
          </c:forEach>
        </tbody>
      </table>
    </div>
    <c:set var="pgLabel" value="lượt" />
    <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
  </div>

  <c:if test="${payPg.total > 0}">
    <div class="panel mt-24" id="payments">
      <div class="panel-head"><h2 class="h3">Lịch sử nộp phí</h2><span class="small muted">${payPg.total} lần</span></div>
      <div class="table-wrap mt-16">
        <table class="table">
          <thead><tr><th>Thời gian</th><th>Sách</th><th>Nội dung</th><th class="num">Số tiền</th></tr></thead>
          <tbody>
            <c:forEach items="${payPg.items}" var="p">
              <tr><td class="mono small">${p.paidAtText}</td><td class="small"><c:out value="${p.bookTitle}"/></td><td class="small"><c:out value="${p.note}"/><div class="tiny muted">${p.methodLabel}</div></td><td class="num strong">${p.amountText}</td></tr>
            </c:forEach>
          </tbody>
        </table>
      </div>
      <div style="padding:0 16px"><c:set var="pg" value="${payPg}" /><c:set var="pageBase" value="${payBase}" /><c:set var="pgParam" value="ppage" /><c:set var="pgSizeParam" value="psize" /><c:set var="pgHash" value="#payments" /><c:set var="pgNoSize" value="${true}" /><c:set var="pgLabel" value="lần nộp" />
              <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
              <c:remove var="pg" scope="page" /><c:remove var="pageBase" scope="page" /><c:remove var="pgParam" scope="page" /><c:remove var="pgSizeParam" scope="page" /><c:remove var="pgHash" scope="page" /><c:remove var="pgNoSize" scope="page" /><c:remove var="pgLabel" scope="page" /></div>
    </div>
  </c:if>

  <c:if test="${not empty recommended}">
    <section class="mt-24">
      <div class="row-between"><h2 class="h2">Gợi ý cho bạn</h2><span class="small muted">Cùng chủ đề với sách bạn hay mượn, đang còn trên kệ</span></div>
      <div class="book-grid mt-16">
        <c:forEach items="${recommended}" var="b">
          <%@ include file="/WEB-INF/views/common/book-card.jspf" %>
        </c:forEach>
      </div>
    </section>
  </c:if>
</main>

<%@ include file="/WEB-INF/views/common/site-footer.jspf" %>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
