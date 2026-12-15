/* =========================================================
   VLib – Chatbot trợ lý thư viện
   Gửi câu hỏi tới POST /api/chat { message } và nhận { reply, books? }.
   Backend hiện trả lời theo luật; khi tích hợp AI (Spring AI + Gemini)
   chỉ cần sửa ChatApiController, file này giữ nguyên.
   ========================================================= */
(function () {
  'use strict';
  var fab = document.getElementById('chatFab');
  var panel = document.getElementById('chatPanel');
  if (!fab || !panel) return;

  var body = document.getElementById('chatBody');
  var form = document.getElementById('chatForm');
  var input = form.querySelector('input');
  var suggest = document.getElementById('chatSuggest');
  var ctx = (window.VLIB && window.VLIB.ctx) || '';

  function setOpen(open) {
    panel.hidden = !open;
    fab.setAttribute('aria-expanded', String(open));
    if (open) setTimeout(function () { input.focus(); }, 150);
  }
  fab.addEventListener('click', function () { setOpen(panel.hidden); });
  document.getElementById('chatClose').addEventListener('click', function () { setOpen(false); });
  document.addEventListener('keydown', function (e) { if (e.key === 'Escape' && !panel.hidden) setOpen(false); });

  function add(text, who) {
    var m = document.createElement('div');
    m.className = 'msg ' + who;
    m.textContent = text;
    body.appendChild(m);
    body.scrollTop = body.scrollHeight;
    return m;
  }

  function addBooks(books) {
    if (!books || !books.length) return;
    var wrap = document.createElement('div');
    wrap.className = 'msg bot';
    wrap.style.whiteSpace = 'normal';
    wrap.innerHTML = books.map(function (b) {
      return '<a class="row" style="padding:6px 0" href="' + ctx + '/books/' + b.id + '">' +
        '<span class="cover mini' + VLib.coverImg(b).cls + '" style="--h:' + b.hue + ';width:28px' + VLib.coverImg(b).style + '" data-v="' + b.v + '"></span>' +
        '<span class="grow"><span class="small strong" style="display:block">' + VLib.esc(b.title) + '</span>' +
        '<span class="tiny muted">' + (b.availableCopies > 0 ? 'Còn ' + b.availableCopies + ' cuốn, kệ ' + VLib.esc(b.shelf) : 'Đã mượn hết') + '</span></span></a>';
    }).join('');
    body.appendChild(wrap);
    body.scrollTop = body.scrollHeight;
  }

  function send(text) {
    text = text.trim();
    if (!text) return;
    add(text, 'me');
    input.value = '';
    suggest.style.display = 'none';
    var typing = document.createElement('div');
    typing.className = 'msg bot typing';
    typing.innerHTML = '<span></span><span></span><span></span>';
    body.appendChild(typing);
    body.scrollTop = body.scrollHeight;

    VLib.api('/api/chat', { message: text })
      .then(function (res) { typing.remove(); add(res.reply, 'bot'); addBooks(res.books); })
      .catch(function () { typing.remove(); add('Mình chưa kết nối được máy chủ. Bạn thử lại sau ít phút nhé.', 'bot'); });
  }

  form.addEventListener('submit', function (e) { e.preventDefault(); send(input.value); });
  suggest.addEventListener('click', function (e) {
    var b = e.target.closest('button');
    if (b) send(b.textContent);
  });
})();
