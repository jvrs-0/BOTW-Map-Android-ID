/* ui-topbar.js v2 — UI-05 (v2: tab Progres tidak lagi menggeser dokumen): label bar atas (id/en), pil Online/Offline, tombol filter.
   Tidak menyentuh mesin peta; hanya meneruskan klik ke tombol yang sudah ada. */
(function () {
  'use strict';
  function $(id) { return document.getElementById(id); }
  var T = {
    id: { map: 'Peta', prog: 'Progres', set: 'Pengaturan', cat: 'Kategori', on: 'Online', off: 'Offline', filter: 'Filter penanda' },
    en: { map: 'Map', prog: 'Progress', set: 'Settings', cat: 'Categories', on: 'Online', off: 'Offline', filter: 'Marker filter' }
  };
  function dict() {
    var l = (document.documentElement.getAttribute('lang') || 'id').toLowerCase();
    return l.indexOf('en') === 0 ? T.en : T.id;
  }

  var pill = $('onlinePill'), live = $('liveStatus');
  function updatePill() {
    if (!pill) return;
    var on = !!(live && live.classList.contains('on'));
    var t = dict();
    pill.classList.toggle('off', !on);
    var b = pill.querySelector('b');
    if (b) b.textContent = on ? t.on : t.off;
  }
  function applyLabels() {
    var t = dict();
    var els = document.querySelectorAll('[data-lbl]');
    for (var i = 0; i < els.length; i++) {
      var k = els[i].getAttribute('data-lbl');
      if (t[k]) els[i].textContent = t[k];
    }
    var f = $('btnSearchFilter');
    if (f) { f.title = t.filter; f.setAttribute('aria-label', t.filter); }
    updatePill();
  }
  applyLabels();

  if (window.MutationObserver) {
    if (live) new MutationObserver(updatePill).observe(live, { attributes: true, attributeFilter: ['class'] });
    new MutationObserver(applyLabels).observe(document.documentElement, { attributes: true, attributeFilter: ['lang'] });
  }

  /* Tombol filter di kotak pencarian = pengaturan tanda (sembunyikan tanda selesai) */
  var filt = $('btnSearchFilter');
  if (filt) filt.addEventListener('click', function () { var b = $('btnHideMark'); if (b) b.click(); });

  /* Bar atas */
  var tabs = document.querySelectorAll('.tb-tab');
  function flash(btn) {
    btn.classList.add('press');
    setTimeout(function () { btn.classList.remove('press'); }, 350);
  }
  function openProgress() {
    var side = $('sidebar');
    if (side && (side.classList.contains('collapsed') || document.body.classList.contains('sidebar-collapsed'))) {
      var c = $('sideCollapse'); if (c) c.click();
    }
    var tab = document.querySelector('.side-tab[data-tab="explore"]');
    if (tab && side && side.getAttribute('data-tab') !== 'explore') tab.click();
    var p = $('statsPanel'), tg = $('statsToggle');
    if (p && tg && p.classList.contains('hidden')) tg.click();
    /* Jangan pakai scrollIntoView: menggeser dokumen (body overflow:hidden tetap bisa
       digulir lewat skrip) sehingga seluruh layout naik. Geser hanya kontainer sidebar. */
    var sc = $('statsCollapse');
    if (sc && side) {
      try { side.scrollTop = Math.max(0, sc.offsetTop - 8); } catch (e) {}
    }
    if (window.__botwLockScroll) window.__botwLockScroll();
  }
  for (var i = 0; i < tabs.length; i++) {
    tabs[i].addEventListener('click', function () {
      var k = this.getAttribute('data-act');
      if (k === 'prog') { openProgress(); flash(this); }
      else if (k === 'set') { var s = $('btnSettings'); if (s) s.click(); flash(this); }
    });
  }
})();
