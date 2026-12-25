/* =========================================================
   VLib – Màn hình mượn / trả bằng QR
   Luồng cho mượn: quét thẻ (DG...) -> quét sách (nhãn BK... hoặc mã vạch ISBN trên bìa) -> Xác nhận
   Luồng nhận trả: quét sách -> hệ thống tìm phiếu đang mở, tính phí -> Xác nhận
   API (CirculationApiController):
     POST /api/circulation/scan     { code, mode, readerCode }
     POST /api/circulation/checkout { readerCode, copyCodes[] }
     POST /api/circulation/return   { copyCodes[] }
   ========================================================= */
(function () {
  'use strict';
  var cfg = window.CIRC || { maxBooks: 5, dueDate: '' };
  var $ = function (id) { return document.getElementById(id); };

  var state = { mode: 'borrow', reader: null, items: [], busy: false };
  var lastScan = { code: '', at: 0 };
  var scanner = $('scanner'), codeInput = $('codeInput');

  /* ---------- Âm thanh bíp (Web Audio, không cần file mp3) ---------- */
  var audioCtx;
  function beep(ok) {
    try {
      audioCtx = audioCtx || new (window.AudioContext || window.webkitAudioContext)();
      var o = audioCtx.createOscillator(), g = audioCtx.createGain();
      o.type = 'sine';
      o.frequency.value = ok ? 1046 : 220;
      g.gain.setValueAtTime(0.15, audioCtx.currentTime);
      g.gain.exponentialRampToValueAtTime(0.001, audioCtx.currentTime + (ok ? 0.12 : 0.35));
      o.connect(g); g.connect(audioCtx.destination);
      o.start(); o.stop(audioCtx.currentTime + (ok ? 0.12 : 0.35));
    } catch (e) { /* trình duyệt không hỗ trợ */ }
  }

  function flash(ok) {
    scanner.classList.remove('flash-ok', 'flash-err');
    void scanner.offsetWidth;
    scanner.classList.add(ok ? 'flash-ok' : 'flash-err');
    setTimeout(function () { scanner.classList.remove('flash-ok', 'flash-err'); }, 600);
  }

  /* ---------- Nhật ký quét ---------- */
  function log(text, ok) {
    var list = $('scanLog');
    if (list.firstElementChild && list.firstElementChild.classList.contains('muted')) list.innerHTML = '';
    var li = document.createElement('li');
    var t = new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
    li.innerHTML = '<time>' + t + '</time><span></span>';
    li.lastChild.textContent = text;
    li.lastChild.style.color = ok ? '' : 'var(--red)';
    list.prepend(li);
  }
  $('clearLog').addEventListener('click', function () { $('scanLog').innerHTML = '<li class="muted">Chưa có lượt quét nào.</li>'; });

  /* ---------- Vẽ lại phiếu ---------- */
  function render() {
    var borrow = state.mode === 'borrow';
    $('ticketTitle').textContent = borrow ? 'Phiếu mượn mới' : 'Phiếu nhận trả';
    $('ticketSub').textContent = borrow ? 'Hạn trả ' + cfg.loanDays + ' ngày, tối đa ' + cfg.maxBooks + ' cuốn' : 'Phí trả trễ ' + VLib.money(cfg.finePerDay) + ' mỗi ngày';
    $('readerSlot').style.display = borrow ? '' : 'none';
    $('confirmBtn').textContent = borrow ? 'Xác nhận cho mượn' : 'Xác nhận nhận trả';
    $('sumLabel').textContent = borrow ? 'Ngày hẹn trả' : 'Số sách nhận trả';
    $('sumValue').textContent = borrow ? cfg.dueDate : state.items.length + ' cuốn';
    $('fineRow').classList.toggle('hide', borrow);

    // Ô độc giả
    var slot = $('readerSlot');
    if (state.reader) {
      var r = state.reader;
      slot.classList.add('filled');
      slot.innerHTML =
        '<span class="avatar" style="--h:' + r.hue + '">' + VLib.esc(r.initials) + '</span>' +
        '<div class="grow"><div class="strong small">' + VLib.esc(r.name) + '</div>' +
        '<div class="tiny muted mono">' + VLib.esc(r.code) + ', ' + VLib.esc(r.type) + '</div></div>' +
        '<span class="badge ' + (r.remaining > 0 ? 'badge-success' : 'badge-danger') + '">Được mượn thêm ' + r.remaining + '</span>';
      // Sách đang giữ cho độc giả (đăng ký mượn trực tuyến): nhắc thủ thư lấy đúng cuốn
      if (r.holds && r.holds.length) {
        slot.innerHTML += '<div class="hold-list">' + '<div class="tiny strong">Đang giữ cho bạn đọc này (' + r.holds.length + ')</div>' +
          r.holds.map(function (h) {
            var added = h.copy && state.items.some(function (it) { return it.code === h.copy; });
            return '<div class="hold-row"><div class="tiny grow"><i data-lucide="package-check"></i> ' + VLib.esc(h.title) + ' · kệ <span class="mono">' + VLib.esc(h.shelf || '') + '</span>' +
              (h.copy ? ' · <span class="mono">' + VLib.esc(h.copy) + '</span>' : '') + ' · hạn ' + VLib.esc(h.until) + '</div>' +
              (h.copy && !added ? '<button class="btn btn-sm" type="button" data-hold="' + VLib.esc(h.copy) + '">Thêm vào phiếu</button>' : (added ? '<span class="tiny strong">Đã thêm</span>' : '')) + '</div>';
          }).join('') + '</div>';
      }
    } else {
      slot.classList.remove('filled');
      slot.innerHTML =
        '<span class="avatar" style="background:var(--bg-soft);color:var(--muted)"><i data-lucide="user-round" style="width:18px"></i></span>' +
        '<div class="grow"><div class="strong small">Chưa có độc giả</div><div class="tiny muted">Quét mã QR trên thẻ thư viện</div></div>';
    }

    // Danh sách sách
    var box = $('scanItems');
    box.innerHTML = '';
    if (!state.items.length) {
      box.innerHTML = '<p class="small muted">' + (borrow ? 'Danh sách trống. Quét mã trên sách để thêm vào phiếu.' : 'Quét mã trên sách độc giả mang trả.') + '</p>';
    }
    var fine = 0;
    state.items.forEach(function (it, i) {
      fine += it.fine || 0;
      var right = borrow
        ? '<span class="badge badge-success">Hợp lệ</span>'
        : (it.overdueDays > 0 ? '<span class="badge badge-danger">Trễ ' + it.overdueDays + ' ngày, ' + VLib.money(it.fine) + '</span>' : '<span class="badge badge-success">Đúng hạn</span>');
      var sub = borrow ? it.code + ', kệ ' + it.shelf : it.code + ', ' + it.readerName;
      var row = document.createElement('div');
      row.className = 'scan-item';
      row.innerHTML =
        '<span class="cover mini' + VLib.coverImg(it).cls + '" style="--h:' + it.hue + ';width:36px' + VLib.coverImg(it).style + '" data-v="' + it.v + '"></span>' +
        '<div style="min-width:0"><div class="small strong" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">' + VLib.esc(it.title) + '</div>' +
        '<div class="tiny muted mono">' + VLib.esc(sub) + '</div></div>' +
        '<div class="row" style="gap:4px">' + right +
        '<button class="btn btn-ghost btn-icon btn-sm" type="button" data-remove="' + i + '" aria-label="Bỏ khỏi phiếu"><i data-lucide="x"></i></button></div>';
      box.appendChild(row);
    });
    $('itemsCount').textContent = state.items.length;
    $('fineTotal').textContent = VLib.money(fine);
    $('confirmBtn').disabled = state.busy || !state.items.length || (borrow && !state.reader);
    VLib.icons();
  }

  $('scanItems').addEventListener('click', function (e) {
    var b = e.target.closest('[data-remove]');
    if (!b) return;
    state.items.splice(Number(b.dataset.remove), 1);
    render();
  });

  function reset() { state.reader = null; state.items = []; render(); codeInput.focus(); }
  $('resetTicket').addEventListener('click', reset);
  // Sách đang giữ cho độc giả: bấm để thêm đúng bản BK đã giữ vào phiếu, khỏi phải tìm và quét nhãn
  $('readerSlot').addEventListener('click', function (e) {
    var b = e.target.closest('[data-hold]');
    if (b) handleCode(b.getAttribute('data-hold'));
  });

  /* ---------- Đổi chế độ Mượn / Trả ---------- */
  document.querySelectorAll('#modeTabs [data-mode]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      if (state.mode === btn.dataset.mode) return;
      document.querySelectorAll('#modeTabs [data-mode]').forEach(function (b) {
        b.classList.toggle('active', b === btn);
        b.setAttribute('aria-selected', String(b === btn));
      });
      state.mode = btn.dataset.mode;
      reset();
    });
  });

  /* ---------- Xử lý một mã vừa quét ---------- */
  function handleCode(raw) {
    var code = String(raw || '').trim().toUpperCase();
    if (!code || state.busy) return;
    var now = Date.now();
    if (code === lastScan.code && now - lastScan.at < 2500) return; // camera đọc lặp
    lastScan = { code: code, at: now };

    if (state.items.some(function (it) { return it.code === code; })) {
      beep(false); flash(false); log(code + ': đã có trong phiếu', false);
      VLib.toast('Cuốn ' + code + ' đã có trong phiếu.', 'warning');
      return;
    }
    var isBook = code.indexOf('BK') === 0 || /^(97[89]\d{10}|\d{9}[\dX])$/.test(code.replace(/-/g, ''));  // nhãn BK hoặc mã vạch ISBN trên bìa
    if (state.mode === 'borrow' && isBook) {
      if (!state.reader) { beep(false); flash(false); log(code + ': chưa quét thẻ độc giả', false); VLib.toast('Hãy quét thẻ độc giả trước khi quét sách.', 'error'); return; }
      if (state.items.length >= state.reader.remaining) { beep(false); flash(false); log(code + ': vượt số sách được mượn', false); VLib.toast(state.reader.name + ' chỉ được mượn thêm ' + state.reader.remaining + ' cuốn.', 'error'); return; }
    }

    state.busy = true;
    VLib.api('/api/circulation/scan', { code: code, mode: state.mode, readerCode: state.reader ? state.reader.code : null,
      picked: state.items.map(function (it) { return it.code; }).join(',') })
      .then(function (res) {
        if (!res.ok) { beep(false); flash(false); log(code + ': ' + res.message, false); VLib.toast(res.message, 'error'); return; }
        beep(true); flash(true);
        if (res.kind === 'reader') {
          state.reader = res.reader; state.items = [];
          log(code + ': ' + res.reader.name, true);
        } else {
          var c = res.copy, it = { code: c.code, title: c.title, hue: c.hue, v: c.v, shelf: c.shelf };
          if (state.items.some(function (x) { return x.code === c.code; })) { log(code + ': ' + c.code + ' đã có trong phiếu', false); return; }
          if (res.loan) { it.readerName = res.loan.readerName; it.overdueDays = res.loan.overdueDays; it.fine = res.loan.fine; }
          state.items.push(it);
          log(code + ': ' + c.title, true);
        }
        if (res.message) VLib.toast(res.message, res.warning ? 'warning' : 'success');
      })
      .catch(function (err) { beep(false); log(code + ': ' + err.message, false); VLib.toast('Không gọi được máy chủ: ' + err.message, 'error'); })
      .then(function () { state.busy = false; render(); });
  }

  /* ---------- Nhập tay / máy quét USB (gõ mã + Enter) ---------- */
  $('manualForm').addEventListener('submit', function (e) {
    e.preventDefault();
    lastScan = { code: '', at: 0 }; // nhập tay thì luôn xử lý
    handleCode(codeInput.value);
    codeInput.value = '';
    codeInput.focus();
  });

  /* ---------- Xác nhận phiếu ---------- */
  $('confirmBtn').addEventListener('click', function () {
    var codes = state.items.map(function (it) { return it.code; });
    var borrow = state.mode === 'borrow';
    state.busy = true; render();
    var req = borrow
      ? VLib.api('/api/circulation/checkout', { readerCode: state.reader.code, copyCodes: codes })
      : VLib.api('/api/circulation/return', { copyCodes: codes });
    req.then(function (res) {
      state.busy = false;
      if (!res.ok) { VLib.toast(res.message, 'error'); render(); return; }
      log(res.message, true);
      VLib.toast(res.message, 'success');
      reset();
    }).catch(function (err) { state.busy = false; render(); VLib.toast('Không lưu được phiếu: ' + err.message, 'error'); });
  });

  /* ---------- Camera (html5-qrcode) ---------- */
  var cam = null, camOn = false;
  function setCam(on, text) {
    camOn = on;
    scanner.classList.toggle('live', on);
    scanner.classList.toggle('idle', !on);
    $('camStatus').textContent = text;
    $('camToggle').innerHTML = on ? '<i data-lucide="camera-off"></i>Tắt camera' : '<i data-lucide="camera"></i>Bật camera';
    VLib.icons();
  }
  var F = window.Html5QrcodeSupportedFormats;
  // QR (thẻ, nhãn), Code 128 (nhãn in từ VLib), EAN-13 (mã vạch ISBN / 893 in sẵn trên bìa sách)
  var scan = VLib.scanCam({
    server: true,
    el: 'reader', select: $('camSelect'),
    formats: F ? [F.QR_CODE, F.CODE_128, F.EAN_13, F.EAN_8, F.CODE_39, F.UPC_A] : undefined,
    guide: false,   // trang đã có khung ngắm .scan-frame
    status: function (t, kind) {
      $('camStatus').textContent = t;
      $('camStatus').style.color = kind === 'error' ? '#ff8a8a' : '';
      if (kind === 'error') VLib.toast(t, 'error');
    },
    onCode: function (text) { handleCode(text); }
  });
  $('camToggle').addEventListener('click', function () {
    if (camOn) { scan.stop().then(function () { setCam(false, 'Đã tắt camera'); }); return; }
    setCam(false, 'Đang mở camera...');
    scan.start().then(function () { setCam(true, $('camStatus').textContent); })
      .catch(function (err) { setCam(false, err.message); });
  });

  // Giữ con trỏ trong ô nhập để máy quét USB luôn gõ vào đúng chỗ
  document.addEventListener('keydown', function (e) {
    var tag = (document.activeElement && document.activeElement.tagName) || '';
    if (tag !== 'INPUT' && tag !== 'TEXTAREA' && tag !== 'SELECT' && /^[a-zA-Z0-9]$/.test(e.key)) codeInput.focus();
  });

  render();
})();
