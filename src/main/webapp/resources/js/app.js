/* =========================================================
   VLib – tiện ích giao diện dùng chung
   Không phụ thuộc thư viện nào (trừ Lucide icons nếu có).
   Các hành vi gắn bằng thuộc tính data-* trong JSP:
     data-theme-toggle     nút đổi sáng/tối
     data-toggle="#id"     bật/tắt class "open" (menu mobile)
     data-open="#dialog"   mở <dialog>, data-close đóng
     data-confirm="..."    hỏi xác nhận trước khi submit/đi tiếp
     data-toast="..."      hiện thông báo khi bấm
     data-validate         kiểm tra form (data-match cho mật khẩu)
   ========================================================= */
(function () {
  'use strict';

  var VLib = window.VLib = window.VLib || {};
  var ctx = (window.VLIB && window.VLIB.ctx) || '';

  /* ---------- Icons ---------- */
  VLib.icons = function () {
    if (window.lucide) window.lucide.createIcons({ attrs: { 'stroke-width': 1.9 } });
  };

  /* ---------- Toast ---------- */
  var ICON = { success: 'circle-check', error: 'circle-x', info: 'info', warning: 'triangle-alert' };
  VLib.toast = function (message, type) {
    type = type || 'success';
    var box = document.getElementById('toasts');
    if (!box) { box = document.createElement('div'); box.id = 'toasts'; box.className = 'toasts'; document.body.appendChild(box); }
    var el = document.createElement('div');
    el.className = 'toast ' + type;
    el.setAttribute('role', type === 'error' ? 'alert' : 'status');
    el.innerHTML = '<i data-lucide="' + (ICON[type] || 'info') + '"></i><div></div>';
    el.lastChild.textContent = message;
    box.appendChild(el);
    VLib.icons();
    setTimeout(function () {
      el.classList.add('leaving');
      setTimeout(function () { el.remove(); }, 260);
    }, 3800);
  };

  /* ---------- Escape HTML khi chèn dữ liệu vào innerHTML ---------- */
  /** Ảnh bìa đã tải lên (US-15): chỉ nhận tên file đúng mẫu máy chủ đặt, rồi gắn vào CSS của .cover */
  VLib.coverImg = function (b) {
    var ok = b && typeof b.coverUrl === 'string' && /^book-\d+-[0-9a-f]{8}\.(jpg|png)$/.test(b.coverUrl);
    return ok ? { cls: ' has-img', style: ';--img:url(' + VLIB.ctx + '/covers/' + b.coverUrl + ')' } : { cls: '', style: '' };
  };

  VLib.esc = function (s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  };

  /* ---------- Gọi API JSON ---------- */
  VLib.api = function (url, body) {
    return fetch(ctx + url, {
      method: body === undefined ? 'GET' : 'POST',
      headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body)
    }).then(function (r) {
      // Lỗi có kèm JSON {message} (hết phiên, sai quyền...) thì hiện đúng câu đó
      return r.json().catch(function () { return null; }).then(function (j) {
        if (!r.ok) throw new Error(j && j.message ? j.message : 'Máy chủ trả về lỗi ' + r.status);
        return j;
      });
    });
  };

  /* ---------- Định dạng tiền ---------- */
  VLib.money = function (n) { return Number(n || 0).toLocaleString('vi-VN') + ' đ'; };

  /* ---------- Theme ---------- */
  function currentTheme() { return document.documentElement.getAttribute('data-theme') || 'light'; }
  function paintThemeButtons() {
    document.querySelectorAll('[data-theme-toggle]').forEach(function (b) {
      b.innerHTML = '<i data-lucide="' + (currentTheme() === 'dark' ? 'sun' : 'moon') + '"></i>';
    });
    VLib.icons();
  }
  document.addEventListener('click', function (e) {
    var t = e.target.closest('[data-theme-toggle]');
    if (!t) return;
    var next = currentTheme() === 'dark' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', next);
    try { localStorage.setItem('vlib-theme', next); } catch (err) { /* chế độ riêng tư */ }
    paintThemeButtons();
    document.dispatchEvent(new CustomEvent('vlib:theme', { detail: next }));
  });

  /* ---------- Toggle / dialog / toast / confirm ---------- */
  document.addEventListener('click', function (e) {
    var tg = e.target.closest('[data-toggle]');
    if (tg) { var el = document.querySelector(tg.dataset.toggle); if (el) el.classList.toggle('open'); }

    var op = e.target.closest('[data-open]');
    if (op) { var d = document.querySelector(op.dataset.open); if (d && d.showModal) d.showModal(); }

    var cl = e.target.closest('[data-close]');
    if (cl) { var dlg = cl.closest('dialog'); if (dlg) dlg.close(); }

    var ts = e.target.closest('[data-toast]');
    if (ts) { e.preventDefault(); VLib.toast(ts.dataset.toast, ts.dataset.toastType || 'info'); }

    var cf = e.target.closest('[data-confirm]');
    if (cf && !cf.dataset.confirmed) {
      e.preventDefault();
      VLib.confirm(cf.dataset.confirm).then(function (ok) {
        if (!ok) return;
        cf.dataset.confirmed = '1';
        cf.click();
        delete cf.dataset.confirmed;
      });
    }
  });

  // Đóng dialog khi bấm ra ngoài
  document.addEventListener('click', function (e) {
    if (e.target.tagName === 'DIALOG') e.target.close();
  });

  /* ---------- Hộp xác nhận đẹp thay cho window.confirm ---------- */
  VLib.confirm = function (message) {
    return new Promise(function (resolve) {
      var d = document.createElement('dialog');
      d.className = 'modal';
      d.style.width = 'min(420px, calc(100% - 32px))';
      d.innerHTML =
        '<div class="modal-head"><h2 class="h3">Xác nhận</h2></div>' +
        '<div class="modal-body"><p></p></div>' +
        '<div class="modal-foot"><button class="btn" value="no">Hủy</button><button class="btn btn-primary" value="yes">Đồng ý</button></div>';
      d.querySelector('p').textContent = message;
      document.body.appendChild(d);
      d.addEventListener('click', function (e) {
        var b = e.target.closest('button');
        if (b) { d.close(b.value); }
      });
      d.addEventListener('close', function () { resolve(d.returnValue === 'yes'); d.remove(); });
      d.showModal();
    });
  };

  /* ---------- Kiểm tra form ---------- */
  document.addEventListener('submit', function (e) {
    var f = e.target;
    if (!f.matches('[data-validate]')) return;
    var bad = null;
    f.querySelectorAll('[data-match]').forEach(function (inp) {
      var other = f.querySelector(inp.dataset.match);
      inp.setCustomValidity(other && other.value !== inp.value ? 'Mật khẩu nhập lại không khớp' : '');
      if (!inp.checkValidity()) bad = bad || inp;
    });
    if (bad || !f.checkValidity()) { e.preventDefault(); f.reportValidity(); }
  }, true);

  /* ---------- Xem trước bìa sách ở form thêm/sửa ---------- */
  function initCoverPreview() {
    var cover = document.getElementById('coverPreview');
    if (!cover) return;
    var title = cover.querySelector('.cover-title'), author = cover.querySelector('.cover-author');
    var tIn = document.querySelector('[data-cover-title]'), aIn = document.querySelector('[data-cover-author]');
    var hue = document.querySelector('[data-cover-hue]'), vIn = document.getElementById('vInput');
    if (tIn) tIn.addEventListener('input', function () { title.textContent = tIn.value || 'Tên sách'; });
    if (aIn) aIn.addEventListener('input', function () { author.textContent = aIn.value || 'Tác giả'; });
    if (hue) hue.addEventListener('input', function () { cover.style.setProperty('--h', hue.value); });
    document.querySelectorAll('[data-cover-v]').forEach(function (b) {
      b.addEventListener('click', function () {
        document.querySelectorAll('[data-cover-v]').forEach(function (x) { x.classList.remove('active'); });
        b.classList.add('active');
        cover.dataset.v = b.dataset.coverV;
        if (vIn) vIn.value = b.dataset.coverV;
      });
    });
    // US-50: nút ✨ AI gợi ý tóm tắt + chủ đề
    var ai = document.getElementById('aiSuggest');
    if (ai) ai.addEventListener('click', function () {
      var desc = document.getElementById('description'), cat = document.getElementById('category');
      if (!tIn || !tIn.value.trim()) { VLib.toast('Nhập tên sách trước đã.', 'info'); tIn && tIn.focus(); return; }
      if (desc.value.trim() && !confirm('Thay tóm tắt đang có bằng gợi ý của AI?')) return;
      ai.disabled = true; ai.textContent = '✨ Đang hỏi AI…';
      VLib.api('/api/ai/book-suggest', { title: tIn.value, author: aIn ? aIn.value : '' })
        .then(function (r) {
          if (r.description) desc.value = r.description;
          if (r.category && cat) cat.value = r.category;
          VLib.toast('AI đã điền gợi ý. Hãy đọc lại và sửa nếu cần trước khi lưu.', 'success');
        })
        .catch(function (e) { VLib.toast(e.message, 'error'); })
        .finally(function () { ai.disabled = false; ai.textContent = '✨ AI gợi ý'; });
    });
    // Ảnh bìa (US-15): xem trước ngay ảnh vừa chọn; máy chủ vẫn kiểm tra lại loại và dung lượng
    var file = document.getElementById('coverFile'), remove = document.getElementById('removeCover');
    var original = cover.style.getPropertyValue('--img'), hadImg = cover.classList.contains('has-img');
    function showImg(url) {
      if (url) { cover.style.setProperty('--img', url); cover.classList.add('has-img'); }
      else { cover.style.removeProperty('--img'); cover.classList.remove('has-img'); }
    }
    if (file) file.addEventListener('change', function () {
      var f = file.files && file.files[0];
      file.setCustomValidity('');
      if (!f) { showImg(hadImg && !(remove && remove.checked) ? original : null); return; }
      if (!/^image\/(jpeg|png)$/.test(f.type)) file.setCustomValidity('Chỉ nhận ảnh JPG hoặc PNG.');
      else if (f.size > 2 * 1024 * 1024) file.setCustomValidity('Ảnh bìa tối đa 2 MB.');
      if (!file.checkValidity()) { file.reportValidity(); return; }
      showImg('url(' + URL.createObjectURL(f) + ')');
      if (remove) remove.checked = false;
    });
    if (remove) remove.addEventListener('change', function () {
      if (remove.checked) { if (file) file.value = ''; showImg(null); } else showImg(hadImg ? original : null);
    });
  }

  /* ---------- Chọn nhãn QR cần in ---------- */
  function initLabelChecks() {
    var all = document.querySelector('[data-check-all]');
    var checks = document.querySelectorAll('[data-label-check]');
    if (!checks.length) return;
    function sync() {
      checks.forEach(function (c) {
        var lbl = document.querySelector('[data-label="' + c.dataset.labelCheck + '"]');
        if (lbl) lbl.style.display = c.checked ? '' : 'none';
      });
    }
    checks.forEach(function (c) { c.addEventListener('change', sync); });
    if (all) all.addEventListener("change", function () { checks.forEach(function (c) { if (!c.disabled) c.checked = all.checked; }); sync(); });
  }

  /* ---------- Biểu đồ cột (Chart.js) theo màu của theme ---------- */
  VLib.barChart = function (canvasId, labels, values, label) {
    var el = document.getElementById(canvasId);
    if (!el || !window.Chart) return;
    function css(v) { return getComputedStyle(document.documentElement).getPropertyValue(v).trim(); }
    var chart;
    function draw() {
      if (chart) chart.destroy();
      chart = new Chart(el, {
        type: 'bar',
        data: { labels: labels, datasets: [{ label: label, data: values, backgroundColor: css('--primary'), hoverBackgroundColor: css('--primary-strong'), borderRadius: { topLeft: 4, topRight: 4 }, borderSkipped: 'bottom', maxBarThickness: 28 }] },
        options: {
          maintainAspectRatio: false,
          plugins: {
            legend: { display: false },
            tooltip: { backgroundColor: css('--ink'), titleColor: css('--bg'), bodyColor: css('--bg'), padding: 10, cornerRadius: 10, displayColors: false,
              callbacks: { label: function (c) { return c.parsed.y.toLocaleString('vi-VN') + ' lượt mượn'; } } }
          },
          scales: {
            x: { grid: { display: false }, border: { display: false }, ticks: { color: css('--muted'), font: { family: 'Be Vietnam Pro' } } },
            y: { beginAtZero: true, grid: { color: css('--line') }, border: { display: false }, ticks: { color: css('--muted'), maxTicksLimit: 5, font: { family: 'Be Vietnam Pro' } } }
          }
        }
      });
    }
    draw();
    document.addEventListener('vlib:theme', draw);
  };

  /* ---------- Khởi động ---------- */
  document.addEventListener('DOMContentLoaded', function () {
    paintThemeButtons();
    initCoverPreview();
    initLabelChecks();
    VLib.icons();
  });
})();

/* Sprint 5: ô bắt buộc tùy theo ô khác, ví dụ data-required-if="#rType=Sinh viên"
   (mã sinh viên chỉ bắt buộc với sinh viên; máy chủ vẫn kiểm tra lại). */
(function () {
  function sync(input) {
    var rule = input.getAttribute('data-required-if'), i = rule.indexOf('=');
    var src = document.querySelector(rule.slice(0, i));
    if (src) input.required = src.value === rule.slice(i + 1);
  }
  document.querySelectorAll('[data-required-if]').forEach(function (input) {
    var src = document.querySelector(input.getAttribute('data-required-if').split('=')[0]);
    if (src) src.addEventListener('change', function () { sync(input); });
    sync(input);
  });
})();

/* ---------- Camera quét mã dùng chung (quầy mượn trả, form thêm sách) ----------
   VLib.scanCam({ el: 'reader', select: <select>, status: fn(text, kind), formats: [...], guide: 'wide'|'square', onCode: fn, server: true, accept: fn(text) → false để bỏ qua mã không liên quan, onReject: fn(text) })
   - server: true → gửi thêm khung hình lên máy chủ giải mã (ZXing Java), đọc mã vạch bìa sách trên webcam tốt hơn.
   - Tự chọn camera thật (bỏ qua camera ảo OBS/Camo/Snap...), nhớ lựa chọn trong trình duyệt.
   - Báo lỗi dễ hiểu: chưa cho phép, camera đang bị ứng dụng khác dùng, không có camera, hình đen. */
(function () {
  'use strict';
  var VLib = window.VLib = window.VLib || {};
  var VIRTUAL = /virtual|obs|snap|camo|droidcam|manycam|xsplit|nvidia broadcast/i;

  function explain(err) {
    var n = (err && (err.name || '')) + ' ' + String(err || '');
    if (/NotAllowed|Permission/i.test(n)) return 'Bạn chưa cho phép dùng camera. Bấm biểu tượng camera / ổ khóa ở đầu thanh địa chỉ → Cho phép, rồi bật lại.';
    if (/NotReadable|TrackStart|Could not start/i.test(n)) return 'Camera đang bị ứng dụng khác dùng (Zalo, Zoom, Teams, Meet, OBS...). Tắt ứng dụng đó rồi thử lại.';
    if (/NotFound|DevicesNotFound|no camera/i.test(n)) return 'Không tìm thấy camera. Kiểm tra nắp che, phím tắt camera (Fn + phím hình camera) hoặc cắm webcam.';
    if (/secure|https/i.test(n)) return 'Trình duyệt chỉ cho phép camera trên HTTPS hoặc localhost.';
    return 'Không mở được camera: ' + String(err);
  }

  // Mã sách (ISBN/EAN 8-13 số) ưu tiên hơn QR quảng cáo in trên bìa (thường là link http)
  function best(codes, accept) {
    var t = codes.map(function (c) { return c.text; }).filter(function (x) { return !accept || accept(x); });
    return t.filter(function (x) { return /^\d{8}$|^\d{12,13}$/.test(x); })[0]
      || t.filter(function (x) { return !/^https?:/i.test(x); })[0] || null;
  }

  VLib.scanCam = function (o) {
    var cam = null, timer = null, running = false, assist = null, busy = false, done = false;
    var status = o.status || function () { };
    function pick(list) {
      var saved = null; try { saved = localStorage.getItem('vlib.cam'); } catch (e) { }
      if (saved && list.some(function (c) { return c.id === saved; })) return saved;
      var real = list.filter(function (c) { return !VIRTUAL.test(c.label || ''); });
      var pool = real.length ? real : list;
      var back = pool.filter(function (c) { return /back|rear|sau|environment/i.test(c.label || ''); });
      return (back[0] || pool[0]).id;
    }
    function fill(list, id) {
      if (!o.select) return;
      o.select.innerHTML = '';
      list.forEach(function (c, i) {
        var op = document.createElement('option');
        op.value = c.id; op.textContent = c.label || ('Camera ' + (i + 1));
        if (c.id === id) op.selected = true;
        o.select.appendChild(op);
      });
      o.select.hidden = list.length < 2;
    }
    // Sau khi bật, kiểm tra hình có đen thui không (nắp che, phím tắt camera, chọn nhầm camera ảo)
    function watchDark() {
      clearTimeout(timer);
      timer = setTimeout(function () {
        var v = document.querySelector('#' + o.el + ' video');
        if (!running || !v) return;
        if (!v.videoWidth) { status('Camera không gửi hình. Thử chọn camera khác hoặc tắt ứng dụng đang dùng camera.', 'error'); return; }
        try {
          var c = document.createElement('canvas'); c.width = 32; c.height = 24;
          var g = c.getContext('2d'); g.drawImage(v, 0, 0, 32, 24);
          var d = g.getImageData(0, 0, 32, 24).data, sum = 0;
          for (var i = 0; i < d.length; i += 4) sum += d[i] + d[i + 1] + d[i + 2];
          if (sum / (d.length / 4) / 3 < 10) status('Hình đen: kiểm tra nắp che webcam, phím tắt camera (Fn + phím hình camera), hoặc chọn camera khác ở ô bên dưới.', 'error');
        } catch (e) { }
      }, 2500);
    }
    function start(id) {
      cam = cam || new Html5Qrcode(o.el, { verbose: false, formatsToSupport: o.formats,
        experimentalFeatures: { useBarCodeDetectorIfSupported: true } });
      status('Đang mở camera...', 'info');
      done = false;
      // Xin độ phân giải cao (mặc định thư viện chỉ lấy ~640x480 nên vạch EAN bị nhòe). Điện thoại: 1280 là đủ nét, đỡ nóng máy.
      var touch = matchMedia('(pointer: coarse)').matches;
      var vc = { deviceId: { exact: id }, width: { ideal: touch ? 1280 : 1920 }, height: { ideal: touch ? 720 : 1080 }, advanced: [{ focusMode: 'continuous' }] };
      // Không truyền qrbox: khung tô của thư viện tính theo video gốc nên lệch khi CSS cắt video (object-fit: cover),
      // nhất là điện thoại dọc. Thư viện quét cả khung hình, còn khung ngắm do VLib tự vẽ (guide) khớp phần đang thấy.
      return cam.start({ deviceId: { exact: id } }, { fps: touch ? 8 : 10, videoConstraints: vc },
        function (t) { if (!o.accept || o.accept(t)) emit(t, false); else reject(t); }, function () { })
        .then(function () {
          running = true;
          guide();
          if (o.server) startAssist();
          try { localStorage.setItem('vlib.cam', id); } catch (e) { }
          var label = o.select && o.select.selectedOptions[0] ? o.select.selectedOptions[0].textContent : '';
          status(touch ? 'Đang quét. Đưa mã vào giữa khung.' : 'Đang quét' + (label ? ' bằng ' + label : '') + '. Đưa mã vào giữa khung.', 'ok');
          watchDark();
        });
    }
    /* Máy chủ hỗ trợ: cứ ~1,2 giây gửi 1 khung hình gốc (tối đa 1600px) lên /admin/scan/decode,
       nơi ZXing bản Java phóng to, làm nét, quét từng vùng (giống xử lý bằng OpenCV). Đọc tốt mã vạch
       bìa sách trên webcam laptop, thứ mà bộ quét JavaScript trong trình duyệt hay bỏ sót. */
    var lastT = null, lastAt = 0, lastRej = null, lastRejAt = 0;
    // Quét trúng mã không dùng ở đây (vd. nhãn BK khi đang thêm đầu sách): báo rõ thay vì im lặng, tối đa 1 lần / 4 giây / mã
    function reject(t) {
      var now = Date.now();
      if (t === lastRej && now - lastRejAt < 4000) return;
      lastRej = t; lastRejAt = now;
      if (o.onReject) o.onReject(t);
    }
    // Khung ngắm tự vẽ, nằm giữa phần video đang hiển thị (lớp phủ CSS, không phụ thuộc kích thước video gốc)
    function guide() {
      if (o.guide === false) return;   // trang đã có khung riêng (quầy mượn trả)
      var host = document.getElementById(o.el);
      if (!host || !host.parentNode || host.parentNode.querySelector('.scan-guide')) return;
      var g = document.createElement('div');
      g.className = 'scan-guide' + (o.guide === 'square' ? ' square' : '');
      g.innerHTML = '<i></i><i></i><i></i><i></i>';
      host.parentNode.appendChild(g);
    }
    // Phần khung hình thực sự nhìn thấy khi video bị cắt bằng object-fit: cover
    function visible(v) {
      var cw = v.clientWidth || v.videoWidth, ch = v.clientHeight || v.videoHeight;
      var k = Math.max(cw / v.videoWidth, ch / v.videoHeight);
      var w = Math.min(v.videoWidth, cw / k), h = Math.min(v.videoHeight, ch / k);
      return { x: (v.videoWidth - w) / 2, y: (v.videoHeight - h) / 2, w: w, h: h };
    }
    // once: dừng sau mã đầu tiên (form thêm sách). Không once (quầy mượn/trả): quét liên tục,
    // riêng kết quả từ máy chủ bỏ qua mã trùng trong 3 giây.
    function emit(t, fromServer) {
      if (done) return;
      var now = Date.now();
      if (fromServer && t === lastT && now - lastAt < 3000) return;
      lastT = t; lastAt = now;
      if (o.once) done = true;
      o.onCode(t);
    }
    function startAssist() {
      clearInterval(assist);
      assist = setInterval(function () {
        var v = document.querySelector('#' + o.el + ' video');
        if (!running || done || busy || !v || !v.videoWidth || document.hidden) return;
        // Chỉ gửi phần đang nhìn thấy trên màn hình: máy chủ tìm mã đúng chỗ người dùng đưa vào khung
        var r = visible(v), k = Math.min(1, 1600 / r.w), c = document.createElement('canvas');
        c.width = Math.round(r.w * k); c.height = Math.round(r.h * k);
        c.getContext('2d').drawImage(v, r.x, r.y, r.w, r.h, 0, 0, c.width, c.height);
        busy = true;
        c.toBlob(function (blob) {
          if (!blob) { busy = false; return; }
          fetch((window.VLIB ? VLIB.ctx : '') + '/admin/scan/decode', { method: 'POST', headers: { 'Content-Type': 'image/jpeg' }, body: blob })
            .then(function (r) { return r.ok ? r.json() : { codes: [] }; })
            .then(function (j) {
              var t = best(j.codes || [], o.accept);
              if (t && running) emit(t, true);
              else if (!t && running && o.accept && (j.codes || []).length) reject(j.codes[0].text);
            })
            .catch(function () { })
            .then(function () { busy = false; });
        }, 'image/jpeg', 0.92);
      }, 1200);
    }
    var api = {
      start: function () {
        if (!window.Html5Qrcode) { status('Chưa tải được thư viện quét mã.', 'error'); return Promise.reject(new Error('lib')); }
        status('Đang xin quyền camera... (bấm Cho phép nếu trình duyệt hỏi)', 'info');
        return Html5Qrcode.getCameras().then(function (list) {
          if (!list || !list.length) throw { name: 'NotFoundError' };
          var id = pick(list); fill(list, id);
          return start(id);
        }).catch(function (err) { running = false; var m = explain(err); status(m, 'error'); throw new Error(m); });
      },
      stop: function () {
        clearTimeout(timer); clearInterval(assist); running = false; busy = false;
        return cam && cam.isScanning ? cam.stop().catch(function () { }) : Promise.resolve();
      },
      isOn: function () { return running; }
    };
    if (o.select) o.select.addEventListener('change', function () {
      var id = o.select.value;
      api.stop().then(function () { return start(id); }).catch(function (err) { status(explain(err), 'error'); });
    });
    return api;
  };
})();
