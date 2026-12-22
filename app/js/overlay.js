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
  window.BOTW_OV = {
    set: set,
    locate: function () { press('btnFollow'); },
    zoomIn: function () { press('zoomIn'); },
    zoomOut: function () { press('zoomOut'); }
  };
  function init() { set(sp.get('mode') === 'sheet' ? 'sheet' : 'mini'); }
  if (document.body) init(); else document.addEventListener('DOMContentLoaded', init);
})();
