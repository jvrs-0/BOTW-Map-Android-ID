/* ui-split.js v3 (v3: penjaga scroll dokumen) — sidebar yang bisa ditarik (UI-03) + canvas ikut menyesuaikan (UI-04).
   v2: penjaga sinkron ukuran canvas. Setiap kali ukuran buffer canvas tidak sama
   dengan ukuran tampilnya, map._resize() dipanggil. Memperbaiki peta yang
   gepeng/mengecil setelah menu diketuk atau jendela berubah. Mesin peta tidak diubah. */
(function () {
  'use strict';
  var KEY = 'botw.sideW', MIN = 240, DEF = 250;
  var root = document.documentElement;
  var side = document.getElementById('sidebar');
  var area = document.getElementById('mapArea');
  if (!side || !area) return;

  function maxW() { return Math.max(MIN, Math.min(560, Math.round(window.innerWidth * 0.6))); }
  function clamp(w) { return Math.max(MIN, Math.min(maxW(), w)); }
  function setW(w) { root.style.setProperty('--side-w', clamp(w) + 'px'); }
  function curW() {
    /* tanpa padding notch: --side-w hanya lebar isi panel */
    var w = side.getBoundingClientRect().width - (parseFloat(getComputedStyle(side).paddingLeft) || 0);
    return w > 0 ? w : DEF;
  }
  function load() {
    try { var v = parseInt(localStorage.getItem(KEY), 10); return isNaN(v) ? DEF : v; }
    catch (e) { return DEF; }
  }
  function save(w) { try { localStorage.setItem(KEY, String(Math.round(clamp(w)))); } catch (e) {} }

  /* Bandingkan buffer canvas dengan kotak tampilnya; _resize() hanya bila beda. */
  function syncMap() {
    try {
      var m = window.__botwMap;
      if (!m || typeof m._resize !== 'function' || !m.canvas) return;
      var c = m.canvas, r = c.getBoundingClientRect();
      if (r.width < 2 || r.height < 2) return;
      var dpr = m.dpr || window.devicePixelRatio || 1;
      if (Math.abs(c.width - Math.round(r.width * dpr)) > 1 ||
          Math.abs(c.height - Math.round(r.height * dpr)) > 1) m._resize();
    } catch (e) {}
  }

  /* Penjaga scroll dokumen (v3): body overflow:hidden tetap bisa tergulir lewat skrip
     (scrollIntoView, fokus). Kalau itu terjadi seluruh layout naik dan bar atas hilang.
     Kembalikan ke 0 setiap kali dokumen, #app, atau #mapArea tergulir. */
  var appEl = document.getElementById('app');
  function lockScroll() {
    try {
      var se = document.scrollingElement || document.documentElement;
      if (se.scrollTop || se.scrollLeft) { se.scrollTop = 0; se.scrollLeft = 0; }
      if (document.body.scrollTop || document.body.scrollLeft) { document.body.scrollTop = 0; document.body.scrollLeft = 0; }
      if (appEl && (appEl.scrollTop || appEl.scrollLeft)) { appEl.scrollTop = 0; appEl.scrollLeft = 0; }
      if (area.scrollTop || area.scrollLeft) { area.scrollTop = 0; area.scrollLeft = 0; }
    } catch (e) {}
  }
  window.__botwLockScroll = lockScroll;
  document.addEventListener('scroll', function (e) {
    var t = e.target, se = document.scrollingElement || document.documentElement;
    if (t === document || t === se || t === document.body || t === appEl || t === area) lockScroll();
  }, true);

  var rafAt = 0;
  function resizeMap(quick) {
    var now = Date.now();
    if (!rafAt || now - rafAt > 250) {
      rafAt = now;
      requestAnimationFrame(function () { rafAt = 0; syncMap(); });
    }
    if (!quick) { setTimeout(syncMap, 150); setTimeout(syncMap, 500); }
  }

  setW(load());

  var h = document.createElement('div');
  h.id = 'sideResizer';
  h.setAttribute('role', 'separator');
  h.setAttribute('aria-orientation', 'vertical');
  h.setAttribute('tabindex', '0');
  h.title = 'Tarik untuk mengubah lebar panel (ketuk dua kali untuk reset)';
  area.parentNode.insertBefore(h, area);

  var startX = 0, startW = 0, dragging = false;
  h.addEventListener('pointerdown', function (e) {
    dragging = true; startX = e.clientX; startW = curW();
    h.classList.add('dragging');
    try { h.setPointerCapture(e.pointerId); } catch (err) {}
    e.preventDefault();
  });
  h.addEventListener('pointermove', function (e) {
    if (!dragging) return;
    setW(startW + (e.clientX - startX));
    resizeMap(true);
  });
  function end() {
    if (!dragging) return;
    dragging = false; h.classList.remove('dragging');
    save(curW()); resizeMap();
  }
  h.addEventListener('pointerup', end);
  h.addEventListener('pointercancel', end);
  h.addEventListener('dblclick', function () { setW(DEF); save(DEF); resizeMap(); });
  h.addEventListener('keydown', function (e) {
    var d = e.key === 'ArrowLeft' ? -16 : e.key === 'ArrowRight' ? 16 : 0;
    if (!d) return;
    setW(curW() + d); save(curW()); resizeMap(); e.preventDefault();
  });

  /* Semua pemicu perubahan ukuran */
  if (window.ResizeObserver) new ResizeObserver(function () { resizeMap(); }).observe(area);
  window.addEventListener('resize', function () {
    setW(parseInt(getComputedStyle(root).getPropertyValue('--side-w'), 10) || load());
    resizeMap();
  });
  window.addEventListener('orientationchange', function () { resizeMap(); });
  if (window.visualViewport) window.visualViewport.addEventListener('resize', function () { resizeMap(); });
  document.addEventListener('click', function () { resizeMap(); }, true);
  document.addEventListener('transitionend', function () { resizeMap(true); }, true);
  document.addEventListener('visibilitychange', function () { if (!document.hidden) resizeMap(); });

  /* Jaring pengaman: cek ringan tiap 0,5 detik saat halaman terlihat */
  setInterval(function () { if (!document.hidden) { lockScroll(); syncMap(); } }, 500);
})();
