/* ui-split.js — sidebar yang bisa ditarik (UI-03) + canvas ikut menyesuaikan (UI-04).
   Tidak mengubah mesin peta: hanya memanggil map._resize() yang sudah ada,
   yang menjaga zoom, posisi, dan marker (anchor di pusat tampilan). */
(function () {
  'use strict';
  var KEY = 'botw.sideW', MIN = 240, DEF = 320;
  var root = document.documentElement;
  var side = document.getElementById('sidebar');
  var area = document.getElementById('mapArea');
  if (!side || !area) return;

  function maxW() { return Math.max(MIN, Math.min(560, Math.round(window.innerWidth * 0.6))); }
  function clamp(w) { return Math.max(MIN, Math.min(maxW(), w)); }
  function setW(w) { root.style.setProperty('--side-w', clamp(w) + 'px'); }
  function curW() { return side.getBoundingClientRect().width || DEF; }
  function load() {
    try { var v = parseInt(localStorage.getItem(KEY), 10); return isNaN(v) ? DEF : v; }
    catch (e) { return DEF; }
  }
  function save(w) { try { localStorage.setItem(KEY, String(Math.round(clamp(w)))); } catch (e) {} }

  /* UI-04: resize canvas, dibatasi satu kali per frame */
  var pending = false;
  function resizeMap() {
    if (pending) return;
    pending = true;
    requestAnimationFrame(function () {
      pending = false;
      try {
        var m = (typeof map !== 'undefined') ? map : window.map;
        if (m && typeof m._resize === 'function' && m.canvas) m._resize();
      } catch (e) {}
    });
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
    resizeMap();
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

  /* Semua perubahan ukuran area peta (drag, tutup/buka panel, split-screen Android,
     rotasi) lewat satu pengamat. */
  if (window.ResizeObserver) new ResizeObserver(resizeMap).observe(area);
  else window.addEventListener('resize', resizeMap);

  /* Jendela menyempit: jaga batas lebar panel */
  window.addEventListener('resize', function () { setW(parseInt(getComputedStyle(root).getPropertyValue('--side-w'), 10) || load()); });
})();
