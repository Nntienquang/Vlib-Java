<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Trang chủ. Model: newBooks, popularBooks, stats, categoryCounts --%>
<c:set var="pageTitle" value="Trang chủ" />
<c:set var="nav" value="home" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<%@ include file="/WEB-INF/views/common/site-header.jspf" %>

<main>
  <section class="hero">
    <div class="container hero-grid">
      <div>
        <span class="hero-tag"><b>Mới</b> Mượn trả chỉ bằng một lần quét mã QR</span>
        <h1 class="display">Cả thư viện, nằm gọn trong một ô tìm kiếm.</h1>
        <p class="lead">Tra cứu ${stats.totalBooks} đầu sách, xem cuốn nào còn trên kệ, đặt giữ chỗ khi sách đã được mượn và nhận email nhắc trước ngày trả.</p>

        <form class="hero-search" action="${ctx}/books" method="get" role="search">
          <i data-lucide="search"></i>
          <input name="q" placeholder="Tên sách, tác giả hoặc ISBN" aria-label="Tìm sách">
          <button class="btn btn-primary btn-lg" type="submit">Tìm sách</button>
        </form>
        <div class="hero-quick">
          Thường được tìm:
          <a href="${ctx}/books?q=Java">Java</a>
          <a href="${ctx}/books?q=Spring">Spring</a>
          <a href="${ctx}/books?cat=van-hoc">Văn học Việt Nam</a>
          <a href="${ctx}/books?q=IELTS">IELTS</a>
        </div>
      </div>

      <div class="float-scene" aria-hidden="true">
        <c:forEach items="${popularBooks}" var="b" begin="0" end="2" varStatus="st">
          <div class="cover f${st.index + 1}${not empty b.coverUrl ? ' has-img' : ''}" style="--h:${b.hue}${not empty b.coverUrl ? ';--img:url('.concat(ctx).concat('/covers/').concat(b.coverUrl).concat(')') : ''}" data-v="${b.v}">
            <div class="cover-text"><div class="cover-title">${fn:escapeXml(b.title)}</div><div class="cover-author">${fn:escapeXml(b.author)}</div></div>
          </div>
        </c:forEach>
        <div class="shadow-blob"></div>
        <div class="lib-card">
          <div class="meta">
            <span class="tiny muted">Thẻ thư viện điện tử</span>
            <span class="strong">Nguyễn Minh Anh</span>
            <span class="small mono muted">DG2026001</span>
            <span class="badge badge-success mt-8" style="width:max-content">2 sách đang mượn</span>
          </div>
          <div class="qr"><img src="${ctx}/qr/DG2026001" alt=""></div>
        </div>
      </div>
    </div>
  </section>

  <section class="section" style="padding-top:0">
    <div class="container">
      <div class="stat-strip">
        <div><div class="v mono">${stats.totalBooks}</div><div class="k">đầu sách</div></div>
        <div><div class="v mono">${stats.totalCopies}</div><div class="k">bản sao trên kệ</div></div>
        <div><div class="v mono">${stats.readers}</div><div class="k">độc giả có thẻ</div></div>
        <div><div class="v mono">${stats.loansThisMonth}</div><div class="k">lượt mượn tháng này</div></div>
      </div>
    </div>
  </section>

  <section class="section">
    <div class="container">
      <div class="section-head">
        <div>
          <h2 class="h1">Mới về thư viện</h2>
          <p class="muted">Những cuốn được bổ sung gần đây nhất.</p>
        </div>
        <a class="btn" href="${ctx}/books?sort=new">Xem tất cả sách mới</a>
      </div>
      <div class="book-grid">
        <c:forEach items="${newBooks}" var="b">
          <%@ include file="/WEB-INF/views/common/book-card.jspf" %>
        </c:forEach>
      </div>
    </div>
  </section>

  <section class="section">
    <div class="container">
      <div class="section-head">
        <div>
          <h2 class="h1">Duyệt theo chủ đề</h2>
          <p class="muted">Chọn một chủ đề để xem toàn bộ sách thuộc chủ đề đó.</p>
        </div>
      </div>
      <div class="row wrap">
        <c:forEach items="${categoryCounts}" var="cat">
          <a class="chip" href="${ctx}/books?cat=${cat.slug}">${fn:escapeXml(cat.name)} <span class="count">${cat.count}</span></a>
        </c:forEach>
      </div>
    </div>
  </section>

  <section class="section">
    <div class="container">
      <div class="section-head">
        <div>
          <h2 class="h1">Được mượn nhiều nhất</h2>
          <p class="muted">Xếp theo tổng lượt mượn từ trước đến nay.</p>
        </div>
        <a class="btn" href="${ctx}/books?sort=popular">Xem bảng xếp hạng</a>
      </div>
      <div class="book-grid">
        <c:forEach items="${popularBooks}" var="b">
          <%@ include file="/WEB-INF/views/common/book-card.jspf" %>
        </c:forEach>
      </div>
    </div>
  </section>

  <section class="section">
    <div class="container">
      <div class="section-head">
        <div>
          <h2 class="h1">Mượn sách trong ba bước</h2>
          <p class="muted">Không cần điền phiếu giấy, thủ thư chỉ cần quét mã.</p>
        </div>
      </div>
      <div class="steps">
        <div class="step">
          <div class="step-num">1</div>
          <h3 class="h3">Tìm và kiểm tra trên web</h3>
          <p>Xem sách còn bao nhiêu cuốn và nằm ở kệ nào. Nếu đã hết, bấm đặt trước để giữ chỗ.</p>
        </div>
        <div class="step">
          <div class="step-num">2</div>
          <h3 class="h3">Đưa thẻ và sách cho thủ thư</h3>
          <p>Thủ thư quét mã QR trên thẻ của bạn và trên từng cuốn sách. Phiếu mượn được tạo ngay.</p>
        </div>
        <div class="step">
          <div class="step-num">3</div>
          <h3 class="h3">Nhận email nhắc hạn trả</h3>
          <p>Hệ thống gửi email trước hạn ${settings.remindBeforeDays} ngày. Trả trễ tính ${settings.fineText} mỗi ngày.</p>
        </div>
      </div>
    </div>
  </section>
</main>

<%@ include file="/WEB-INF/views/common/site-footer.jspf" %>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
