<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Tra cứu sách. Model: pg (12 sách/trang), books, total, pageBase, q, cat, sort, avail, categoryCounts, totalAll --%>
<c:set var="pageTitle" value="Tra cứu sách" />
<c:set var="nav" value="${sort == 'new' ? 'new' : 'catalog'}" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<%@ include file="/WEB-INF/views/common/site-header.jspf" %>

<main class="container">
  <div class="page-head">
    <h1 class="h1">Tra cứu sách</h1>
    <c:forEach items="${categoryCounts}" var="cc"><c:if test="${cat == cc.slug and not empty cc.description}"><p class="muted"><c:out value="${cc.name}"/>: <c:out value="${cc.description}"/></p></c:if></c:forEach>
    <form class="hero-search" action="${ctx}/books" method="get" role="search" style="max-width:720px;margin-top:20px">
      <i data-lucide="search"></i>
      <input name="q" value="<c:out value='${q}'/>" placeholder="Tên sách, tác giả hoặc ISBN" aria-label="Tìm sách">
      <c:if test="${not empty cat}"><input type="hidden" name="cat" value="${fn:escapeXml(cat)}"></c:if>
      <button class="btn btn-primary" type="submit">Tìm</button>
    </form>
  </div>

  <div class="catalog">
    <aside class="filters">
      <div class="filter-group">
        <h4>Chủ đề</h4>
        <div class="filter-list">
          <a href="${ctx}/books?q=${fn:escapeXml(q)}&sort=${fn:escapeXml(sort)}" class="${empty cat ? 'active' : ''}"><span>Tất cả</span><span class="muted">${totalAll}</span></a>
          <c:forEach items="${categoryCounts}" var="cc">
            <a href="${ctx}/books?cat=${cc.slug}&q=${fn:escapeXml(q)}&sort=${fn:escapeXml(sort)}" class="${cat == cc.slug ? 'active' : ''}" title="${fn:escapeXml(cc.description)}"><span>${fn:escapeXml(cc.name)}</span><span class="muted">${cc.count}</span></a>
          </c:forEach>
        </div>
      </div>
      <div class="filter-group">
        <h4>Tình trạng</h4>
        <form action="${ctx}/books" method="get">
          <input type="hidden" name="q" value="${fn:escapeXml(q)}"><input type="hidden" name="cat" value="${fn:escapeXml(cat)}"><input type="hidden" name="sort" value="${fn:escapeXml(sort)}">
          <label class="check"><input type="checkbox" name="avail" value="1" ${avail ? 'checked' : ''} onchange="this.form.submit()"> Chỉ hiện sách còn trên kệ</label>
        </form>
      </div>
    </aside>

    <section>
      <div class="result-bar">
        <p class="muted">
          <b style="color:var(--ink)">${total}</b> kết quả
          <c:if test="${not empty q}"> cho "<c:out value='${q}'/>"</c:if>
        </p>
        <form action="${ctx}/books" method="get" class="row">
          <input type="hidden" name="q" value="${fn:escapeXml(q)}"><input type="hidden" name="cat" value="${fn:escapeXml(cat)}">
          <label class="small muted" for="sort">Sắp xếp</label>
          <select class="select" id="sort" name="sort" style="width:auto" onchange="this.form.submit()">
            <option value="relevant" ${sort == 'relevant' ? 'selected' : ''}>Phù hợp nhất</option>
            <option value="new" ${sort == 'new' ? 'selected' : ''}>Mới nhất</option>
            <option value="popular" ${sort == 'popular' ? 'selected' : ''}>Mượn nhiều</option>
            <option value="title" ${sort == 'title' ? 'selected' : ''}>Tên A–Z</option>
          </select>
        </form>
      </div>

      <c:choose>
        <c:when test="${empty books}">
          <div class="empty">
            <i data-lucide="search-x"></i>
            <h3 class="h3">Không tìm thấy sách phù hợp</h3>
            <p class="muted mt-8">Thử từ khóa ngắn hơn, bỏ dấu, hoặc hỏi trợ lý ở góc dưới bên phải.</p>
            <a class="btn mt-16" href="${ctx}/books">Xóa bộ lọc</a>
          </div>
        </c:when>
        <c:otherwise>
          <div class="book-grid">
            <c:forEach items="${books}" var="b">
              <%@ include file="/WEB-INF/views/common/book-card.jspf" %>
            </c:forEach>
          </div>
          <c:set var="pgLabel" value="sách" />
          <c:set var="pgNoSize" value="${true}" />
          <div class="panel mt-24"><%@ include file="/WEB-INF/views/common/pagination.jspf" %></div>
        </c:otherwise>
      </c:choose>
    </section>
  </div>
</main>

<%@ include file="/WEB-INF/views/common/site-footer.jspf" %>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
