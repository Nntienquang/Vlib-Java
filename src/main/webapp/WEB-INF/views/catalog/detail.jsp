<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Chi tiết sách. Model: book, copies, related, myReservation, pg (đánh giá, 5 mỗi trang), pageBase, myReview, canReview --%>
<c:set var="pageTitle" value="${fn:escapeXml(book.title)}" />
<c:set var="nav" value="catalog" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<%@ include file="/WEB-INF/views/common/site-header.jspf" %>

<main class="container">
  <div class="detail">
    <div class="stack">
      <c:set var="b" value="${book}" />
      <%@ include file="/WEB-INF/views/common/book-cover.jspf" %>
    </div>

    <div class="stack-lg">
      <nav class="crumbs" aria-label="Đường dẫn">
        <a href="${ctx}/books">Tra cứu</a><i data-lucide="chevron-right" style="width:14px"></i>
        <a href="${ctx}/books?cat=${book.category}">${fn:escapeXml(book.categoryName)}</a>
      </nav>
      <div>
        <h1 class="display" style="font-size:clamp(2rem,4vw,3rem)">${fn:escapeXml(book.title)}</h1>
        <%-- Mỗi tác giả là một liên kết tìm các sách khác của tác giả đó (bảng book_authors) --%>
        <p class="lead mt-8 author-links">
          <c:forEach items="${fn:split(book.author, ',')}" var="an" varStatus="st">
            <c:url var="authorUrl" value="/books"><c:param name="q" value="${fn:trim(an)}"/></c:url>
            <a href="${authorUrl}">${fn:escapeXml(fn:trim(an))}</a>${st.last ? '' : ', '}
          </c:forEach>
        </p>
        <div class="row wrap mt-16">
          <c:choose>
            <c:when test="${book.availableCopies > 0}"><span class="badge badge-success">Còn ${book.availableCopies}/${book.totalCopies} cuốn trên kệ</span></c:when>
            <c:otherwise><span class="badge badge-warning">Đã được mượn hết</span></c:otherwise>
          </c:choose>
          <a class="badge plain" href="#reviews"><i data-lucide="star" style="width:13px"></i>
            ${book.ratingCount > 0 ? book.ratingText : 'Chưa có'} · ${book.ratingCount} đánh giá</a>
          <span class="badge plain">${book.borrowCount} lượt mượn</span>
        </div>
      </div>

      <p style="max-width:66ch">${fn:escapeXml(book.description)}</p>

      <div class="meta-grid">
        <div><div class="k">Nhà xuất bản</div><div class="v">${fn:escapeXml(book.publisher)}</div></div>
        <div><div class="k">Năm</div><div class="v mono">${book.year}</div></div>
        <div><div class="k">Số trang</div><div class="v mono">${book.pages}</div></div>
        <div><div class="k">Ngôn ngữ</div><div class="v"><c:out value="${book.language}"/></div></div>
        <div><div class="k">Vị trí kệ</div><div class="v mono">${fn:escapeXml(book.shelf)}</div></div>
      </div>

      <div class="row wrap">
        <c:choose>
          <c:when test="${not empty user && user.staff}">
            <a class="btn btn-primary btn-lg" href="${ctx}/admin/circulation"><i data-lucide="scan-line"></i>Cho mượn tại quầy</a>
            <span class="small muted" style="max-width:340px">${book.availableCopies} cuốn sẵn sàng ở kệ <b class="mono">${fn:escapeXml(book.shelf)}</b>.</span>
          </c:when>
          <c:when test="${not empty myReservation && myReservation.status == 'READY'}">
            <span class="btn btn-soft" aria-disabled="true"><i data-lucide="bookmark-check"></i>Đang giữ cho bạn đến hết ${myReservation.holdUntil(settings.reserveHoldDays)}</span>
            <a class="btn" href="${ctx}/account#reservations"><i data-lucide="library"></i>Xem ở Sách của tôi</a>
          </c:when>
          <c:when test="${not empty myReservation}">
            <span class="btn btn-soft" aria-disabled="true"><i data-lucide="bookmark-check"></i>Bạn đang ở vị trí ${myReservation.position} trong hàng chờ</span>
            <a class="btn" href="${ctx}/account#reservations"><i data-lucide="library"></i>Xem ở Sách của tôi</a>
          </c:when>
          <c:when test="${book.availableCopies > 0}">
            <form action="${ctx}/books/${book.id}/reserve" method="post">
              <button class="btn btn-primary btn-lg" type="submit"><i data-lucide="book-up"></i>Đăng ký mượn</button>
            </form>
            <span class="small muted" style="max-width:340px">Thư viện giữ 1 cuốn cho bạn ${settings.reserveHoldDays} ngày, mang thẻ đến quầy để nhận. Hoặc tự lấy ở kệ <b class="mono">${fn:escapeXml(book.shelf)}</b>.</span>
          </c:when>
          <c:otherwise>
            <form action="${ctx}/books/${book.id}/reserve" method="post">
              <button class="btn btn-primary btn-lg" type="submit"><i data-lucide="bookmark-plus"></i>Đặt trước sách này</button>
            </form>
            <span class="small muted" style="max-width:340px">Hết sách trên kệ. Khi có người trả, sách được giữ cho bạn và bạn nhận email.</span>
          </c:otherwise>
        </c:choose>
        <span class="small muted">ISBN <span class="mono">${book.isbn}</span><c:if test="${not empty book.barcode}"> · Mã vạch <span class="mono">${book.barcode}</span></c:if></span>
        <c:if test="${not empty book.scanCode && not empty user && user.staff}">
          <img class="cover-barcode" src="${ctx}/qr/ean/${book.scanCode}" alt="Mã vạch bìa ${book.scanCode}" title="Quét thử mã này ở quầy mượn trả">
        </c:if>
      </div>

      <div class="panel" id="copies">
        <div class="panel-head"><h2 class="h3">Các bản sao</h2><span class="small muted">${book.totalCopies} cuốn</span></div>
        <div class="panel-body copy-list">
          <c:forEach items="${copies}" var="cp">
            <div class="copy-item">
              <i data-lucide="book" style="width:18px;color:var(--muted)"></i>
              <span class="copy-code">${cp.code}</span>
              <span class="small muted grow">Kệ ${fn:escapeXml(cp.shelf)}</span>
              <c:choose>
                <c:when test="${cp.status == 'AVAILABLE'}"><span class="badge badge-success">Có sẵn</span></c:when>
                <c:when test="${cp.status == 'HOLD'}"><span class="badge badge-info">Đang giữ cho người đặt</span></c:when>
                <c:otherwise><span class="badge badge-warning">Đang mượn, hạn ${cp.dueDate}</span></c:otherwise>
              </c:choose>
            </div>
          </c:forEach>
        </div>
      </div>
    </div>
  </div>

  <%-- Đánh giá của độc giả (bảng reviews) --%>
  <section class="section" id="reviews" style="padding-top:16px">
    <div class="section-head"><h2 class="h1">Đánh giá của độc giả</h2></div>
    <div class="grid grid-aside">
      <div class="panel">
        <div class="panel-body">
          <c:if test="${empty pg.items}"><p class="muted">Chưa có đánh giá nào. Hãy là người đầu tiên chia sẻ cảm nhận.</p></c:if>
          <c:forEach items="${pg.items}" var="rv">
            <div class="review-item">
              <div class="row-between">
                <span class="strong"><c:out value="${rv.readerName}"/></span>
                <span class="small muted">${rv.dateText}</span>
              </div>
              <span class="stars" aria-label="${rv.stars} trên 5 sao">${rv.starsText}</span>
              <c:if test="${not empty rv.comment}"><p><c:out value="${rv.comment}"/></p></c:if>
            </div>
          </c:forEach>
        </div>
        <c:set var="pgLabel" value="đánh giá" /><c:set var="pgNoSize" value="${true}" />
        <%@ include file="/WEB-INF/views/common/pagination.jspf" %>
      </div>

      <div class="panel">
        <div class="panel-body stack">
          <div class="row">
            <span class="rating-big">${book.ratingCount > 0 ? book.ratingText : '–'}</span>
            <div><div class="stars" style="font-size:1.2rem">
              <c:forEach begin="1" end="5" var="i"><span class="${i <= book.rating + 0.25 ? '' : 'off'}">★</span></c:forEach>
            </div><div class="small muted">${book.ratingCount} đánh giá</div></div>
          </div>
          <c:choose>
            <c:when test="${empty user}">
              <p class="small muted"><a href="${ctx}/login?next=/books/${book.id}">Đăng nhập</a> bằng tài khoản độc giả để đánh giá sách bạn đã mượn.</p>
            </c:when>
            <c:when test="${empty user.readerId}">
              <p class="small muted">Tài khoản thủ thư không viết đánh giá. Ẩn hoặc xóa nhận xét ở trang quản trị Đánh giá.</p>
            </c:when>
            <c:when test="${not canReview}">
              <p class="small muted">Bạn cần mượn cuốn sách này ít nhất một lần trước khi đánh giá.</p>
            </c:when>
            <c:otherwise>
              <form action="${ctx}/books/${book.id}/review" method="post" class="stack">
                <div>
                  <div class="label">${empty myReview ? 'Đánh giá của bạn' : 'Sửa đánh giá của bạn'}</div>
                  <%-- 5 nút radio hiển thị thành ngôi sao; thứ tự ngược để tô màu các sao bên trái khi rê chuột --%>
                  <div class="star-input" role="radiogroup" aria-label="Số sao">
                    <c:forEach begin="0" end="4" var="k">
                      <c:set var="sv" value="${5 - k}"/>
                      <input type="radio" name="stars" id="star${sv}" value="${sv}" ${myReview.stars == sv ? 'checked' : ''} required>
                      <label for="star${sv}" title="${sv} sao">★</label>
                    </c:forEach>
                  </div>
                </div>
                <div class="field">
                  <label class="label" for="comment">Nhận xét (không bắt buộc)</label>
                  <textarea class="input" id="comment" name="comment" rows="4" maxlength="1000" placeholder="Cuốn sách giúp gì cho bạn?"><c:out value="${myReview.comment}"/></textarea>
                </div>
                <button class="btn btn-primary" type="submit"><i data-lucide="star"></i>${empty myReview ? 'Gửi đánh giá' : 'Lưu thay đổi'}</button>
              </form>
              <c:if test="${not empty myReview}">
                <form action="${ctx}/books/${book.id}/review/delete" method="post">
                  <button class="btn btn-ghost btn-sm" type="submit" data-confirm="Xóa đánh giá của bạn?"><i data-lucide="trash-2"></i>Xóa đánh giá</button>
                </form>
                <c:if test="${myReview.hidden}"><p class="small muted">Thủ thư đã ẩn đánh giá này khỏi trang sách.</p></c:if>
              </c:if>
            </c:otherwise>
          </c:choose>
        </div>
      </div>
    </div>
  </section>

  <section class="section" style="padding-top:16px">
    <div class="section-head"><h2 class="h1">Cùng chủ đề ${fn:escapeXml(book.categoryName)}</h2></div>
    <div class="book-grid">
      <c:forEach items="${related}" var="b">
        <%@ include file="/WEB-INF/views/common/book-card.jspf" %>
      </c:forEach>
    </div>
  </section>
</main>

<%@ include file="/WEB-INF/views/common/site-footer.jspf" %>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
