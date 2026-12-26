/* overlay.js: mode tampilan untuk overlay Android (?ov=1). API: window.BOTW_OV */
(function () {
  'use strict';
  var sp = new URLSearchParams(location.search);
  if (sp.get('ov') !== '1') return;
  var root = document.documentElement;

  /* ---------- Tampilan minimap: ikon kecil, tanpa label, zoom lebih dekat ---------- */
  var ICON_K = 0.55;     // skala ikon penanda di minimap (1 = ukuran asli)
  var MINI_SCALE = 0.12; // zoom minimum saat masuk minimap (lebih besar = lebih dekat)
  var inst = null;       // instance peta, ditangkap saat menggambar
  function isMini() { return !!(document.body && document.body.classList.contains('ov-mini')); }

  if (typeof BotwMap === 'function') {
    var P = BotwMap.prototype;
    var draw0 = P.draw, glyph0 = P._glyph, regions0 = P._drawRegions, label0 = P.registerLabel;
    P.draw = function (opts) { inst = this; return draw0.apply(this, arguments); };
    P._drawRegions = function (ctx) { if (!isMini()) return regions0.apply(this, arguments); };
    P.registerLabel = function (item) { if (!isMini()) return label0.apply(this, arguments); };
    P._glyph = function (ctx, mk, x, y) {
      if (!isMini()) return glyph0.apply(this, arguments);
      ctx.save();
      ctx.translate(x, y); ctx.scale(ICON_K, ICON_K); ctx.translate(-x, -y);
      try { return glyph0.apply(this, arguments); } finally { ctx.restore(); }
    };
  }

  /* Dekatkan zoom bila terlalu jauh. Pusat: posisi Link bila ada, kalau tidak pusat tampilan. */
  function zoomMini() {
    var m = inst;
    if (!m || !m.w || !m.h || !isMini()) return;
    var s0 = m.view.scale;
    var s = Math.min(Math.max(s0, MINI_SCALE), m.maxScale);
    if (s === s0) return;
    var L = m.live;
    var cx = (L && L.mx != null) ? L.mx : (m.w / 2 - m.view.x) / s0;
    var cy = (L && L.mx != null) ? L.my : (m.h / 2 - m.view.y) / s0;
    m.view.scale = s;
    m.view.x = m.w / 2 - cx * s;
    m.view.y = m.h / 2 - cy * s;
    m.draw();
  }
  function redraw() {
    if (!inst) return;
    inst._staticCache = null;
    inst.draw();
  }

  function refresh() {
    try { window.dispatchEvent(new Event('resize')); } catch (e) {}
    [60, 250, 700].forEach(function (t) {
      setTimeout(function () { try { window.dispatchEvent(new Event('resize')); } catch (e) {} }, t);
    });
  }
  function set(mode) {
    var mini = mode !== 'sheet';
    root.classList.toggle('ov-mini', mini);
    document.body.classList.toggle('ov-mini', mini);
    document.body.classList.toggle('ov-sheet', !mini);
    refresh();
    // setelah ukuran kanvas menyesuaikan
    [120, 350, 900, 2000].forEach(function (t) { setTimeout(function () { redraw(); zoomMini(); }, t); });
  }
  function press(id) {
    var b = document.getElementById(id);
    if (b) b.click();
  }
  /* ---------- Lembar penuh (v0.9.0): satu bar, panel kategori jadi laci, menu kecil ---------- */
  function sheetUi() {
    var body = document.body, bar = document.getElementById('topBar'), area = document.getElementById('mapArea');
    if (!bar || !area || document.getElementById('ovClose')) return;
    var N = window.BotwOvNative;
    function en() { return root.lang === 'en'; }
    function $(id) { return document.getElementById(id); }
    function el(tag, id, parent, text) {
      var e = document.createElement(tag);
      e.id = id;
      if (tag === 'button') e.type = 'button';
      if (text) e.textContent = text;
      if (parent) parent.appendChild(e);
      return e;
    }
    var more = el('button', 'ovMore', bar, '\u22EE');
    var close = el('button', 'ovClose', bar, '\u00D7');
    var menu = el('div', 'ovMenu', area);
    var handle = el('button', 'ovHandle', area);
    var grip = el('div', 'ovGrip', area);

    /* Geser lewat bar atas (bagian judul), ubah ukuran lewat pojok kanan bawah */
    function startDrag(kind) {
      return function (e) {
        if (!N || !N.drag || (e.target.closest && e.target.closest('#onlinePill2'))) return;
        menu.classList.remove('open');
        N.drag(kind);
      };
    }
    var brand = bar.querySelector('.tb-brand');
    if (brand) brand.addEventListener('pointerdown', startDrag(1));
    grip.addEventListener('pointerdown', startDrag(2));

    function drawer(open) {
      body.classList.toggle('ov-side-open', open);
      handle.textContent = open ? '\u2039' : '\u203A';
      handle.setAttribute('aria-label', open ? 'Tutup panel' : 'Buka panel');
      if (!open && N && N.keyboardOn()) N.keyboard(false);
    }
    drawer(false);
    handle.addEventListener('click', function () { menu.classList.remove('open'); drawer(!body.classList.contains('ov-side-open')); });
    $('mapCanvas').addEventListener('pointerdown', function () { drawer(false); menu.classList.remove('open'); });

    /* Tutup laci setelah memilih layer atau hasil pencarian */
    document.addEventListener('click', function (e) {
      var t = e.target;
      if (!t || !t.closest) return;
      if (t.closest('#sidebar .lrow, #sidebar .mat-item, #searchResults > *, #matSearchResults > *')) {
        setTimeout(function () { drawer(false); }, 150);
      }
      var tab = t.closest('.tb-tab');
      if (tab) {
        menu.classList.remove('open');
        drawer(tab.getAttribute('data-act') === 'prog');
      }
    }, true);

    function item(label, fn) {
      var b = el('button', '', menu, label);
      b.removeAttribute('id');
      b.addEventListener('click', fn);
    }
    function paintMenu() {
      menu.textContent = '';
      if (!N) return;
      var kb = N.keyboardOn();
      item('Minimap', function () { menu.classList.remove('open'); N.mini(); });
      item('Keyboard: ' + (kb ? (en() ? 'on' : 'nyala') : (en() ? 'off' : 'mati')), function () {
        menu.classList.remove('open'); N.keyboard(!kb);
      });
      item((en() ? 'Map FPS: ' : 'FPS peta: ') + N.fps(), function () { this.textContent = (en() ? 'Map FPS: ' : 'FPS peta: ') + N.nextFps(); });
      item(en() ? 'Turn off overlay' : 'Matikan overlay', function () { N.stop(); });
    }
    more.setAttribute('aria-label', 'Menu overlay');
    close.setAttribute('aria-label', 'Tutup');
    more.addEventListener('click', function () { paintMenu(); menu.classList.toggle('open'); });
    close.addEventListener('click', function () { drawer(false); menu.classList.remove('open'); if (N) N.close(); });

    /* Titik status dan persen zoom jadi tombol */
    var pill = $('onlinePill2');
    if (pill) pill.addEventListener('click', function () { var s = $('liveStatus'); if (s) s.click(); });
    var pct = $('zoomPct');
    if (pct) pct.addEventListener('click', function () { press('zoomFit'); });

    /* Mode bersih milik aplikasi utama tidak berlaku di overlay (barnya ikut hilang, tombol mata tidak ada).
       Preferensi tersimpan tidak diubah. */
    function noClean() { if (body.classList.contains('clean-mode')) body.classList.remove('clean-mode'); }
    new MutationObserver(noClean).observe(body, { attributes: true, attributeFilter: ['class'] });
    noClean();

    if (N) N.ready();
  }

  window.BOTW_OV = {
    set: set,
    locate: function () { press('btnFollow'); },
    zoomIn: function () { press('zoomIn'); },
    zoomOut: function () { press('zoomOut'); }
  };
  function init() { set(sp.get('mode') === 'sheet' ? 'sheet' : 'mini'); sheetUi(); }
  if (document.body) init(); else document.addEventListener('DOMContentLoaded', init);
})();
