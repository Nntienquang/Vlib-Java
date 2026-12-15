<%@ include file="/WEB-INF/views/common/init.jspf" %>
<%-- Thêm / sửa đầu sách. Model: book, mode = new | edit, formAction, categories, errors (Map tên ô -> lỗi, khi kiểm tra không đạt) --%>
<c:set var="pageTitle" value="${mode == 'edit' ? 'Sửa đầu sách' : 'Thêm đầu sách'}" />
<c:set var="nav" value="books" />
<%@ include file="/WEB-INF/views/common/head.jspf" %>
<body>
<div class="admin">
  <%@ include file="/WEB-INF/views/common/admin-sidebar.jspf" %>
  <main class="main">
    <%@ include file="/WEB-INF/views/common/admin-topbar.jspf" %>
    <div class="content">
      <nav class="crumbs"><a href="${ctx}/admin/books">Đầu sách</a><i data-lucide="chevron-right" style="width:14px"></i><span>${pageTitle}</span></nav>
      <div class="content-head"><h1 class="h1">${pageTitle}</h1></div>

      <form class="grid grid-aside" method="post" enctype="multipart/form-data"
            action="${ctx}${formAction}" data-validate>
        <div class="panel">
          <div class="panel-head"><h2 class="h3">Thông tin sách</h2></div>
          <div class="panel-body form-grid">
            <div class="field span-2">
              <label class="label" for="title">Tên sách</label>
              <input class="input${not empty errors.title ? ' invalid' : ''}" id="title" name="title" value="<c:out value='${book.title}'/>" required data-cover-title>
              <c:if test="${not empty errors.title}"><span class="field-error">${fn:escapeXml(errors.title)}</span></c:if>
            </div>
            <div class="field">
              <label class="label" for="author">Tác giả</label>
              <input class="input${not empty errors.author ? ' invalid' : ''}" id="author" name="author" value="<c:out value='${book.author}'/>" required data-cover-author list="authorList" autocomplete="off">
              <datalist id="authorList"><c:forEach items="${authorNames}" var="n"><option value="<c:out value='${n}'/>"></c:forEach></datalist>
              <span class="hint">Nhiều tác giả thì cách nhau bằng dấu phẩy, ví dụ: Kathy Sierra, Bert Bates. Tên chưa có sẽ được thêm vào danh sách Tác giả.</span>
              <c:if test="${not empty errors.author}"><span class="field-error">${fn:escapeXml(errors.author)}</span></c:if>
            </div>
            <div class="field">
              <label class="label" for="isbn">ISBN</label>
              <div class="row" style="gap:6px">
                <input class="input${not empty errors.isbn ? ' invalid' : ''}" id="isbn" name="isbn" value="<c:out value='${book.isbn}'/>" inputmode="numeric" pattern="[0-9\-]{10,17}">
                <button class="btn btn-soft" type="button" title="Gợi ý thông tin bằng AI" data-toast="Sau này: gọi AI để tự điền tóm tắt, chủ đề và từ khóa từ ISBN." data-toast-type="info"><i data-lucide="sparkles"></i></button>
              </div>
              <c:if test="${not empty errors.isbn}"><span class="field-error">${errors.isbn}</span></c:if>
            </div>
            <div class="field">
              <label class="label" for="category">Chủ đề</label>
              <select class="select${not empty errors.category ? ' invalid' : ''}" id="category" name="category" required>
                <c:forEach items="${categories}" var="cc">
                  <option value="${cc.slug}" ${book.category == cc.slug ? 'selected' : ''}>${fn:escapeXml(cc.name)}</option>
                </c:forEach>
              </select>
              <c:if test="${not empty errors.category}"><span class="field-error">${errors.category}</span></c:if>
            </div>
            <div class="field">
              <label class="label" for="publisher">Nhà xuất bản</label>
              <input class="input${not empty errors.publisher ? ' invalid' : ''}" id="publisher" name="publisher" value="<c:out value='${book.publisher}'/>" list="publisherList" autocomplete="off">
              <datalist id="publisherList"><c:forEach items="${publisherNames}" var="n"><option value="<c:out value='${n}'/>"></c:forEach></datalist>
              <c:if test="${not empty errors.publisher}"><span class="field-error">${fn:escapeXml(errors.publisher)}</span></c:if>
            </div>
            <div class="field">
              <label class="label" for="year">Năm xuất bản</label>
              <input class="input${not empty errors.year ? ' invalid' : ''}" id="year" name="year" type="number" min="1900" max="2100" value="${book.year}">
              <c:if test="${not empty errors.year}"><span class="field-error">${errors.year}</span></c:if>
            </div>
            <div class="field">
              <label class="label" for="pages">Số trang</label>
              <input class="input${not empty errors.pages ? ' invalid' : ''}" id="pages" name="pages" type="number" min="1" value="${book.pages > 0 ? book.pages : ''}">
              <c:if test="${not empty errors.pages}"><span class="field-error">${errors.pages}</span></c:if>
            </div>
            <div class="field">
              <label class="label" for="language">Ngôn ngữ</label>
              <select class="select${not empty errors.language ? ' invalid' : ''}" id="language" name="language">
                <c:forEach items="${languages}" var="lg"><option ${book.language == lg ? 'selected' : ''}>${lg}</option></c:forEach>
              </select>
              <c:if test="${not empty errors.language}"><span class="field-error">${errors.language}</span></c:if>
            </div>
            <div class="field span-2">
              <div class="row-between">
                <label class="label" for="description">Tóm tắt nội dung</label>
                <%-- US-50: AI gợi ý tóm tắt và chủ đề từ tên sách + tác giả; thủ thư sửa lại trước khi lưu --%>
                <c:if test="${aiEnabled}">
                  <button class="btn btn-soft btn-sm" type="button" id="aiSuggest" title="AI điền sẵn tóm tắt và chủ đề, bạn kiểm tra lại trước khi lưu">✨ AI gợi ý</button>
                </c:if>
              </div>
              <textarea class="textarea${not empty errors.description ? ' invalid' : ''}" id="description" name="description" rows="5"><c:out value="${book.description}"/></textarea>
              <c:if test="${not empty errors.description}"><span class="field-error">${fn:escapeXml(errors.description)}</span></c:if>
            </div>
          </div>
        </div>

        <div class="stack-lg">
          <div class="panel">
            <div class="panel-head"><h2 class="h3">Xem trước bìa</h2></div>
            <div class="panel-body stack">
              <div class="cover${not empty book.coverUrl ? ' has-img' : ''}" id="coverPreview" style="--h:${empty book.hue ? 220 : book.hue};width:160px;margin:0 auto${not empty book.coverUrl ? ';--img:url('.concat(ctx).concat('/covers/').concat(book.coverUrl).concat(')') : ''}" data-v="${empty book.v ? 1 : book.v}">
                <div class="cover-text"><div class="cover-title">${empty book.title ? 'Tên sách' : fn:escapeXml(book.title)}</div><div class="cover-author">${empty book.author ? 'Tác giả' : fn:escapeXml(book.author)}</div></div>
              </div>
              <label class="label" for="hue">Màu bìa và họa tiết</label>
              <input id="hue" name="hue" type="range" min="0" max="359" value="${empty book.hue ? 220 : book.hue}" data-cover-hue>
              <div class="tabs" role="radiogroup" aria-label="Họa tiết bìa" id="patternTabs">
                <c:forEach begin="1" end="4" var="i">
                  <button type="button" class="${(empty book.v ? 1 : book.v) == i ? 'active' : ''}" data-cover-v="${i}" aria-label="Họa tiết ${i}">${i}</button>
                </c:forEach>
              </div>
              <input type="hidden" name="v" id="vInput" value="${empty book.v ? 1 : book.v}">
              <%-- US-15: ảnh bìa thật (không bắt buộc). Không có ảnh thì dùng bìa tạo bằng màu và họa tiết ở trên --%>
              <div class="field">
                <label class="label" for="coverFile">Ảnh bìa (JPG/PNG, tối đa 2 MB)</label>
                <input class="input${not empty errors.coverFile ? ' invalid' : ''}" id="coverFile" name="coverFile" type="file" accept="image/jpeg,image/png">
                <c:if test="${not empty errors.coverFile}"><span class="field-error">${fn:escapeXml(errors.coverFile)}</span></c:if>
                <c:if test="${not empty book.coverUrl}">
                  <label class="row small" style="gap:6px"><input type="checkbox" name="removeCover" value="true" id="removeCover"> Bỏ ảnh, dùng bìa tạo bằng màu</label>
                </c:if>
              </div>
            </div>
          </div>
          <div class="panel">
            <div class="panel-head"><h2 class="h3">Bản sao</h2></div>
            <div class="panel-body form-grid" style="grid-template-columns:1fr 1fr">
              <div class="field">
                <label class="label" for="copies">Số bản sao</label>
                <input class="input${not empty errors.copies ? ' invalid' : ''}" id="copies" name="copies" type="number" min="1" value="${empty book.totalCopies ? 1 : book.totalCopies}">
                <c:if test="${not empty errors.copies}"><span class="field-error">${errors.copies}</span></c:if>
            </div>
              <div class="field">
                <label class="label" for="shelf">Vị trí kệ</label>
                <input class="input${not empty errors.shelf ? ' invalid' : ''}" id="shelf" name="shelf" value="<c:out value='${book.shelf}'/>" placeholder="A1-03">
                <c:if test="${not empty errors.shelf}"><span class="field-error">${fn:escapeXml(errors.shelf)}</span></c:if>
            </div>
              <div class="field" style="grid-column:span 2">
                <label class="label" for="price">Giá sách (đồng)</label>
                <input class="input${not empty errors.price ? ' invalid' : ''}" id="price" name="price" type="number" min="0" step="1000" value="${book.price > 0 ? book.price : ''}" placeholder="Dùng tính tiền đền khi độc giả làm mất">
                <c:if test="${not empty errors.price}"><span class="field-error">${errors.price}</span></c:if>
              </div>
              <p class="hint span-2" style="grid-column:span 2">Mỗi bản sao được cấp mã dạng BK + mã sách + số thứ tự và có nhãn QR riêng. Muốn bớt bản sao (mất, hỏng, thanh lý) hãy làm ở trang Bản sao.</p>
            </div>
          </div>
          <div class="row">
            <a class="btn grow" href="${ctx}/admin/books">Hủy</a>
            <button class="btn btn-primary grow" type="submit">${mode == 'edit' ? 'Lưu thay đổi' : 'Thêm sách'}</button>
          </div>
        </div>
      </form>
    </div>
  </main>
</div>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
</body>
</html>
