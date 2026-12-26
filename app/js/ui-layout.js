/* ui-layout.js (v0.10.0): susunan desain baru di aplikasi utama. Tidak untuk overlay (?ov=1) atau jendela mini.
   Hanya memindahkan elemen yang sudah ada (ID tetap) dan menambah pegangan lipat. */
(function () {
  'use strict';
  var sp = new URLSearchParams(location.search);
  if (sp.get('ov') === '1' || sp.get('mini') === '1') return;
  function $(id) { return document.getElementById(id); }
  var body = document.body, bar = $('topBar'), side = $('sidebar'), area = $('mapArea');
  if (!bar || !side || !area) return;
  body.classList.add('app-ui');

  var rot = $('btnRotate');
  if (rot) bar.appendChild(rot);                       // putar layar menempati ujung bar
  var bottom = $('bottomBar'), prog = $('progPill');
  if (bottom && prog) bottom.appendChild(prog);        // pil "Suara | Progres"
  var head = $('catHead'), acts = side.querySelector('.layer-actions');
  if (head && acts) head.appendChild(acts);            // Pilih/Hapus Semua sebaris dengan "Kategori"

  var handle = document.createElement('button');
  handle.type = 'button';
  handle.id = 'layoutHandle';
  body.appendChild(handle);
  var narrow = window.matchMedia('(max-width: 760px)');
  function isOpen() { return narrow.matches ? side.classList.contains('open') : !side.classList.contains('collapsed'); }
  function place() {
    var open = isOpen();
    var left = open ? side.offsetLeft + side.offsetWidth - 1 : 0;
    handle.style.left = Math.max(0, left) + 'px';
    handle.textContent = open ? '\u2039' : '\u203A';
    handle.setAttribute('aria-label', open ? 'Tutup panel' : 'Buka panel');
  }
  function toggle() { var c = $('sideCollapse'); if (c) c.click(); }
  handle.addEventListener('click', toggle);
  if (window.MutationObserver) new MutationObserver(place).observe(side, { attributes: true, attributeFilter: ['class', 'style'] });
  if (window.ResizeObserver) { var ro = new ResizeObserver(place); ro.observe(side); ro.observe(area); }
  window.addEventListener('resize', place);
  side.addEventListener('transitionend', place);
  place();

  /* Portrait: tab Progres juga harus membuka laci */
  var tab = bar.querySelector('.tb-tab[data-act="prog"]');
  if (tab) tab.addEventListener('click', function () {
    setTimeout(function () { if (narrow.matches && !isOpen()) toggle(); }, 0);
  });

  var pill = $('onlinePill2');
  if (pill) pill.addEventListener('click', function () { var s = $('liveStatus'); if (s) s.click(); });
  var pct = $('zoomPct');
  if (pct) pct.addEventListener('click', function () { var f = $('zoomFit'); if (f) f.click(); });
})();
