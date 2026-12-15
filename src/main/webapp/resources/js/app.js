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
