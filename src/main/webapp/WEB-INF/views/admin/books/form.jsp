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
                <input class="input${not empty errors.isbn ? ' invalid' : ''}" id="isbn" name="isbn" value="<c:out value='${book.isbn}'/>" inputmode="numeric" pattern="[0-9\-]{10,17}" autocomplete="off">
                <button class="btn btn-soft" type="button" id="scanIsbnBtn" title="Quét mã vạch trên bìa bằng camera"><i data-lucide="scan-barcode"></i></button>
                <button class="btn btn-soft" type="button" id="lookupBtn" title="Tra tên sách, tác giả, năm, NXB theo ISBN (hoặc theo tên nếu chưa có ISBN)"><i data-lucide="search"></i></button>
              </div>
              <c:if test="${not empty errors.isbn}"><span class="field-error">${errors.isbn}</span></c:if>
              <span class="hint">Bấm nút camera và đưa bìa sau vào webcam, hoặc đặt con trỏ vào ô rồi quét bằng máy quét USB. Mã 978… là ISBN; mã 893… tự chuyển sang ô Mã vạch trên bìa.</span>
            </div>
            <div class="field">
              <label class="label" for="barcode">Mã vạch trên bìa <span class="muted small">(nếu khác ISBN)</span></label>
              <input class="input mono${not empty errors.barcode ? ' invalid' : ''}" id="barcode" name="barcode" value="<c:out value='${book.barcode}'/>" inputmode="numeric" maxlength="20" placeholder="Ví dụ 893…" autocomplete="off">
              <c:if test="${not empty errors.barcode}"><span class="field-error">${errors.barcode}</span></c:if>
              <span class="hint">Nhiều sách Việt Nam in mã hàng hóa 893… thay cho ISBN. Quầy mượn trả nhận cả hai loại.</span>
            </div>
            <div class="span-2" id="lookupBox" hidden style="grid-column:span 2">
              <div class="alert alert-info" id="lookupNote"><i data-lucide="info"></i><span id="lookupText"></span></div>
              <div class="lookup-hits" id="lookupHits"></div>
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
              <p class="hint span-2" style="grid-column:span 2">Mỗi bản sao được cấp mã dạng BK + mã sách + số thứ tự, có nhãn in kèm mã QR và mã vạch riêng. Muốn bớt bản sao (mất, hỏng, thanh lý) hãy làm ở trang Bản sao.</p>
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
<dialog class="modal" id="scanIsbnModal">
  <div class="modal-head"><h2 class="h3">Quét mã vạch trên bìa</h2><button class="btn btn-ghost btn-icon btn-sm" type="button" data-close aria-label="Đóng"><i data-lucide="x"></i></button></div>
  <div class="modal-body stack">
    <div class="scanner live" style="aspect-ratio:4/3"><div id="isbnReader"></div></div>
    <select class="select" id="scanIsbnCam" hidden aria-label="Chọn camera"></select>
    <p class="small" id="scanIsbnStatus" style="margin:0">Đang mở camera...</p>
    <p class="tiny muted" style="margin:0">Đưa mã vạch ở bìa sau vào giữa khung, cách camera 10–25 cm, đủ sáng; điện thoại thì giữ máy song song với bìa sách. Không quét được thì gõ dãy số dưới vạch vào ô ISBN.</p>
  </div>
</dialog>
<%@ include file="/WEB-INF/views/common/scripts.jspf" %>
<script src="${ctx}/resources/vendor/html5-qrcode.min.js?v=${applicationScope.assetV}"></script>
<script>
  // Quét mã vạch bìa bằng camera (webcam laptop / điện thoại): đọc xong điền vào ô ISBN rồi tự phân loại 978 / 893
  (function () {
    var btn = document.getElementById('scanIsbnBtn'), dlg = document.getElementById('scanIsbnModal');
    if (!btn || !dlg) return;
    if (!VLib.scanCam) {   // trình duyệt còn giữ app.js bản cũ
      btn.addEventListener('click', function () { VLib.toast('Trình duyệt đang dùng bản cũ. Bấm Ctrl+F5 để tải lại trang rồi thử lại.', 'error'); });
      return;
    }
    var st = document.getElementById('scanIsbnStatus');
    var F = window.Html5QrcodeSupportedFormats;
    var scan = VLib.scanCam({
      el: 'isbnReader', select: document.getElementById('scanIsbnCam'),
      formats: F ? [F.EAN_13, F.EAN_8, F.UPC_A, F.UPC_E, F.CODE_128] : undefined,
      status: function (t, kind) { st.textContent = t; st.style.color = kind === 'error' ? 'var(--red)' : ''; },
      server: true, once: true,
      onReject: function (t) {
        var c = String(t).toUpperCase();
        var why = /^BK/.test(c) ? 'Đây là nhãn bản sao ' + c + ' của thư viện (dán trên sách đã nhập).'
          : /^DG/.test(c) ? 'Đây là thẻ độc giả ' + c + '.'
          : /^https?:/i.test(t) ? 'Đây là mã QR quảng cáo in trên bìa.' : 'Mã “' + t + '” không phải ISBN / mã vạch sách.';
        st.textContent = why + ' Hãy đưa mã vạch EAN (dãy 13 số dưới vạch, ở bìa sau) vào khung.';
        st.style.color = 'var(--amber-ink, #9a6200)';
      },
      // Chỉ nhận ISBN / mã vạch sách; bỏ qua QR quảng cáo in trên bìa (link nhà xuất bản)
      accept: function (t) { return /^(\d{8}|\d{9}[\dXx]|\d{12,13})$/.test(String(t).replace(/[\s-]/g, '')); },
      onCode: function (text) {
        var isbn = document.getElementById('isbn');
        isbn.value = String(text).trim();
        isbn.dispatchEvent(new Event('change'));
        scan.stop(); dlg.close();
        VLib.toast('Đã đọc mã ' + text + '.', 'success');
        var t = document.getElementById('title'); if (t && !t.value) t.focus();
      }
    });
    dlg.addEventListener('close', function () { scan.stop(); });
    btn.addEventListener('click', function () { dlg.showModal(); scan.start().catch(function () { }); });
  })();
</script>
<script>
  // Máy quét mã vạch gõ ISBN rồi nhấn Enter: không gửi form, chỉ chuyển sang ô kế tiếp
  (function () {
    var isbn = document.getElementById('isbn'), bar = document.getElementById('barcode');
    if (!isbn) return;
    var isNew = ${mode == 'edit' ? 'false' : 'true'};
    var box = document.getElementById('lookupBox'), txt = document.getElementById('lookupText'), hits = document.getElementById('lookupHits');
    var thisYear = String(new Date().getFullYear());
    var titleMode = false, titleTimer = null;

    function note(text, kind) {
      box.hidden = false; txt.textContent = text;
      document.getElementById('lookupNote').className = 'alert ' + (kind === 'ok' ? 'alert-success' : kind === 'error' ? 'alert-error' : 'alert-info');
    }
    function put(id, val, always) {
      var el = document.getElementById(id);
      if (!el || val === undefined || val === null || val === '') return false;
      var empty = !el.value || (id === 'year' && el.value === thisYear);
      if (!empty && !always) return false;
      if (el.tagName === 'SELECT') { if (![].some.call(el.options, function (o) { return o.value === val || o.text === val; })) return false; }
      el.value = val;
      el.dispatchEvent(new Event('input', { bubbles: true })); el.dispatchEvent(new Event('change', { bubbles: true }));
      return true;
    }
    function fill(d, always) {
      var n = 0;
      ['title', 'author', 'year', 'publisher', 'pages', 'language', 'description'].forEach(function (k) { if (put(k, d[k], always)) n++; });
      if (d.isbn && !isbn.value) { isbn.value = d.isbn; n++; }
      return n;
    }
    function lookupCode(code) {
      if (!code) return;
      note('Đang tra thông tin mã ' + code + '...', 'info'); hits.innerHTML = '';
      fetch('${ctx}/admin/books/lookup?code=' + encodeURIComponent(code), { headers: { Accept: 'application/json' } })
        .then(function (r) { return r.json(); })
        .then(function (d) {
          if (d.status === 'found') {
            var n = fill(d, false);
            note(d.message + (n ? ' (' + n + ' ô)' : ' Các ô đã có sẵn nội dung nên không ghi đè.') + ' Chủ đề và vị trí kệ bạn tự chọn.', 'ok');
          } else if (d.status === 'exists') {
            note(d.message, 'error');
            hits.innerHTML = '<a class="btn btn-sm" href="${ctx}/admin/books/' + d.bookId + '/edit"><i data-lucide="pencil"></i>Mở sách #' + d.bookId + '</a>';
            VLib.icons();
          } else {
            note(d.message, 'info');
            if (d.status === 'notfound') {
              if (d.publisher) put('publisher', d.publisher, false);
              hits.innerHTML = '<button class="btn btn-sm" type="button" id="byTitleBtn"><i data-lucide="search"></i>Tra theo tên sách</button>';
              document.getElementById('byTitleBtn').addEventListener('click', lookupTitle);
              VLib.icons();
              // Bản tái bản / sách mới: gõ tên trên bìa là tự gợi ý, khỏi bấm nút
              titleMode = true;
              var tt = document.getElementById('title');
              if (tt.value.trim().length >= 3) lookupTitle(); else tt.focus();
            }
          }
        }).catch(function () { note('Không tra được (mất mạng?). Hãy nhập tay.', 'info'); });
    }
    function lookupTitle() {
      var t = document.getElementById('title').value.trim(), a = document.getElementById('author').value.trim();
      if (!t) { note('Gõ tên sách (và tác giả nếu biết) rồi bấm nút tra lần nữa.', 'info'); document.getElementById('title').focus(); return; }
      note('Đang tìm “' + t + '”...', 'info'); hits.innerHTML = '';
      fetch('${ctx}/admin/books/lookup?title=' + encodeURIComponent(t) + '&author=' + encodeURIComponent(a), { headers: { Accept: 'application/json' } })
        .then(function (r) { return r.json(); })
        .then(function (d) {
          note(d.message, d.status === 'found' ? 'info' : 'info');
          (d.items || []).forEach(function (it) {
            var b = document.createElement('button'); b.type = 'button'; b.className = 'lookup-hit';
            b.innerHTML = '<span class="strong"></span><span class="small muted"></span>';
            var local = it.source === 'Thư viện';
            b.firstChild.textContent = (local ? '📚 Đã có trong thư viện: ' : '') + it.title;
            b.lastChild.textContent = (local
              ? [it.author, it.publisher, it.editionYear ? 'ấn bản ' + it.editionYear : '', it.editionIsbn ? 'ISBN ' + it.editionIsbn : '', 'chép cả chủ đề, kệ, giá']
              : [it.author, it.year, it.publisher, it.isbn ? 'ISBN ' + it.isbn : '', it.source]).filter(Boolean).join(' · ');
            b.addEventListener('click', function () {
              var scanned = isbn.value;
              var n = fill(it, true);
              if (local) ['category', 'shelf', 'price'].forEach(function (k) { if (put(k, it[k], true)) n++; });
              titleMode = false; hits.innerHTML = '';
              note('Đã điền ' + n + ' ô từ ' + (local ? 'ấn bản đã có (#' + it.bookId + ')' : it.source || 'Open Library') + '.'
                + (scanned ? ' Giữ nguyên ISBN ' + scanned + ' vừa quét, nhớ sửa Năm xuất bản theo bản đang cầm.' : ' Kiểm tra lại trước khi lưu.'), 'ok');
              var y = document.getElementById('year'); if (scanned && y) { y.focus(); y.select(); }
            });
            hits.appendChild(b);
          });
        }).catch(function () { note('Không tra được (mất mạng?). Hãy nhập tay.', 'info'); });
    }
    document.getElementById('title').addEventListener('input', function (e) {
      if (!titleMode || !e.isTrusted) return;
      clearTimeout(titleTimer);
      if (this.value.trim().length >= 3) titleTimer = setTimeout(lookupTitle, 700);
    });
    document.getElementById('lookupBtn').addEventListener('click', function () {
      var code = (isbn.value || (bar && bar.value) || '').replace(/[\s-]+/g, '');
      if (code) lookupCode(code); else lookupTitle();
    });

    function settle() {
      var v = isbn.value.replace(/[\s-]+/g, '');
      // Mã 13 số không bắt đầu bằng 978/979 (vd 893...) hoặc mã 8/12 số không phải ISBN: chuyển sang ô mã vạch
      if (bar && /^\d{8}$|^\d{12}$|^\d{14}$|^(?!97[89])\d{13}$/.test(v)) {
        bar.value = v; isbn.value = '';
        if (window.VLib) VLib.toast('Mã ' + v + ' không phải ISBN, đã chuyển sang ô Mã vạch trên bìa.', 'info');
      } else { isbn.value = v; }
      // Thêm sách mới: có mã là tự tra thông tin để khỏi gõ tay
      if (isNew && v && v !== settle.last) { settle.last = v; lookupCode(v); }
    }
    if (bar) bar.addEventListener('change', function () { var v = bar.value.replace(/[\s-]+/g, ''); if (isNew && v && v !== settle.last) { settle.last = v; lookupCode(v); } });
    [isbn, bar].forEach(function (el) {
      if (!el) return;
      el.addEventListener('keydown', function (e) {
        if (e.key !== 'Enter') return;
        e.preventDefault();
        if (el === isbn) settle();
        var next = document.getElementById('title');
        if (next && !next.value) next.focus();
      });
    });
    isbn.addEventListener('change', settle);
  })();
</script>
</body>
</html>
