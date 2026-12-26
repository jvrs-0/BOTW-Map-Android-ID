/* ui-extra.js (v0.8.4): tab Pengaturan, tutup dengan ketuk di luar, konfirmasi reset,
   dan (hanya overlay ?ov=1) kartu yang bisa diubah ukuran dengan posisi/ukuran yang diingat. */
(function () {
  'use strict';
  if (window.__uiExtra) return;
  window.__uiExtra = true;

  var $ = function (id) { return document.getElementById(id); };
  function lsGet(k) { try { return JSON.parse(localStorage.getItem(k) || 'null'); } catch (e) { return null; } }
  function lsSet(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} }
  function lsDel(k) { try { localStorage.removeItem(k); } catch (e) {} }
  function isEn() { return document.documentElement.lang === 'en'; }
  function onLang(fn) {
    try { new MutationObserver(fn).observe(document.documentElement, { attributes: true, attributeFilter: ['lang'] }); } catch (e) {}
  }

  /* ---------- 1. Pengaturan dibagi tiga tab ---------- */
  function settingsTabs() {
    var box = $('settingsBox');
    if (!box || box.dataset.tabs === '1') return;
    var head = box.querySelector('.sb-head');
    if (!head) return;
    box.dataset.tabs = '1';
    function grp(id) { var e = $(id); return e ? e.closest('.st-group') : null; }
    var map = {
      umum: [$('stOverlayGroup'), grp('stLang'), grp('stDoneMode')],
      tampil: [grp('stMapDisplay'), grp('stExtraDisplay')],
      data: [$('stManualProfileGroup')]
    };
    var NAMES = {
      id: { umum: 'Umum', tampil: 'Tampilan', data: 'Data' },
      en: { umum: 'General', tampil: 'Display', data: 'Data' }
    };
    var bar = document.createElement('div');
    bar.className = 'st-tabs';
    bar.setAttribute('role', 'tablist');
    var panes = {}, btns = {};
    var foot = box.querySelector('.st-foot');
    Object.keys(map).forEach(function (k) {
      var pane = document.createElement('div');
      pane.className = 'st-pane';
      map[k].forEach(function (g) { if (g) pane.appendChild(g); });
      box.insertBefore(pane, foot);
      panes[k] = pane;
      var b = document.createElement('button');
      b.type = 'button';
      b.className = 'st-tab';
      b.setAttribute('role', 'tab');
      b.addEventListener('click', function () { show(k); });
      bar.appendChild(b);
      btns[k] = b;
    });
    head.parentNode.insertBefore(bar, head.nextSibling);
    function labels() {
      var n = NAMES[isEn() ? 'en' : 'id'];
      Object.keys(btns).forEach(function (k) { btns[k].textContent = n[k]; });
    }
    function show(k) {
      Object.keys(panes).forEach(function (p) {
        panes[p].style.display = (p === k) ? '' : 'none';
        btns[p].classList.toggle('on', p === k);
        btns[p].setAttribute('aria-selected', p === k ? 'true' : 'false');
      });
      lsSet('botw.stTab', k);
    }
    labels();
    onLang(labels);
    var saved = lsGet('botw.stTab');
    show(panes[saved] ? saved : 'umum');
  }

  /* ---------- 2. Ketuk di luar kartu Pengaturan = tutup ---------- */
  function settingsOutside() {
    document.addEventListener('click', function (e) {
      var box = $('settingsBox');
      if (!box || box.classList.contains('hidden')) return;
      var t = e.target;
      if (!t || !t.closest) return;
      if (t.closest('#settingsBox, #advModal, .adv-overlay, #topBar, .bottom-bar, #helpBox, #imgLightbox')) return;
      var c = $('stClose');
      if (!c) return;
      e.stopPropagation();
      e.preventDefault();
      c.click();
    }, true);
  }

  /* ---------- 3. Kembalikan ke Default butuh ketukan kedua ----------
     (confirm() bawaan tidak tampil di WebView APK, jadi konfirmasi dibuat di halaman) */
  function resetConfirm() {
    var r = $('stReset');
    if (!r) return;
    var armed = false, txt = '', timer = 0;
    function disarm() { armed = false; r.classList.remove('armed'); if (txt) r.textContent = txt; clearTimeout(timer); }
    r.addEventListener('click', function (e) {
      if (armed) { disarm(); return; }          // ketukan kedua: biarkan lanjut ke handler asli
      e.stopImmediatePropagation();
      e.preventDefault();
      armed = true;
      txt = r.textContent;
      r.classList.add('armed');
      r.textContent = isEn() ? 'Tap again to reset' : 'Ketuk lagi untuk reset';
      timer = setTimeout(disarm, 3500);
    }, true);
  }

  /* ---------- 4. Kartu di overlay: ubah ukuran + ingat posisi/ukuran ---------- */
  function overlayCards() {
    var IDS = ['infoCard', 'questCard', 'equipCard', 'chestCard', 'campCard'];
    var KS = 'botw.ov.cardSize.', KP = 'botw.ov.cardPos.';
    function host() { return $('mapArea'); }
    function visible(c) { return c && !c.classList.contains('hidden'); }
    function setVar(c, k, v) {
      if (v == null) { if (c.style.getPropertyValue(k)) c.style.removeProperty(k); }
      else if (c.style.getPropertyValue(k) !== v) c.style.setProperty(k, v);
    }
    function sync(c) {
      if (!visible(c) || c._dragged || c._cfBusy) return;
      var s = lsGet(KS + c.id);
      setVar(c, '--cf-w', s && s.w ? s.w + 'px' : null);
      setVar(c, '--cf-h', s && s.h ? s.h + 'px' : null);
      var p = lsGet(KP + c.id), h = host();
      if (!p || typeof p.l !== 'number' || !h) return;
      var hr = h.getBoundingClientRect();
      var l = Math.round(Math.max(6, Math.min(p.l, hr.width - c.offsetWidth - 6)));
      var tb = $('topBar'), minT = (tb ? tb.offsetHeight : 0) + 6;
      var t = Math.round(Math.max(minT, Math.min(p.t, hr.height - c.offsetHeight - 6)));
      if (c.style.left !== l + 'px' || c.style.top !== t + 'px' || c.dataset.manual !== '1') {
        c.style.left = l + 'px'; c.style.top = t + 'px';
        c.style.right = 'auto'; c.style.bottom = 'auto';
        c.classList.add('mob-dragged');
        c.dataset.manual = '1';
      }
    }
    function savePos(c) {
      var l = parseFloat(c.style.left), t = parseFloat(c.style.top);
      if (isFinite(l) && isFinite(t)) lsSet(KP + c.id, { l: Math.round(l), t: Math.round(t) });
    }
    function reset(c) {
      lsDel(KS + c.id); lsDel(KP + c.id);
      setVar(c, '--cf-w', null); setVar(c, '--cf-h', null);
      c.style.left = ''; c.style.top = ''; c.style.right = ''; c.style.bottom = '';
      c.classList.remove('mob-dragged');
      c.dataset.manual = '';
      try { window.dispatchEvent(new Event('resize')); } catch (e) {}
    }
    function addHandle(c) {
      var h = document.createElement('div');
      h.className = 'cf-rs';
      h.setAttribute('aria-hidden', 'true');
      c.appendChild(h);
      h.addEventListener('pointerdown', function (e) {
        var hostEl = host();
        if (!hostEl) return;
        e.preventDefault();
        e.stopPropagation();
        var r = c.getBoundingClientRect(), hr = hostEl.getBoundingClientRect();
        var sx = e.clientX, sy = e.clientY, pid = e.pointerId;
        var left = Math.round(r.left - hr.left), top = Math.round(r.top - hr.top);
        try { h.setPointerCapture(pid); } catch (x) {}
        c._dragged = true; c._cfBusy = true;
        /* bekukan posisi dulu: mode ponsel memusatkan kartu dengan transform */
        c.style.left = left + 'px'; c.style.top = top + 'px';
        c.style.right = 'auto'; c.style.bottom = 'auto';
        c.classList.add('mob-dragged');
        c.dataset.manual = '1';
        var maxW = Math.max(150, hr.width - left - 6), maxH = Math.max(90, hr.height - top - 6);
        function move(ev) {
          var w = Math.round(Math.max(150, Math.min(maxW, r.width + (ev.clientX - sx))));
          var hh = Math.round(Math.max(90, Math.min(maxH, r.height + (ev.clientY - sy))));
          c.style.setProperty('--cf-w', w + 'px');
          c.style.setProperty('--cf-h', hh + 'px');
        }
        function up() {
          h.removeEventListener('pointermove', move);
          h.removeEventListener('pointerup', up);
          h.removeEventListener('pointercancel', up);
          try { h.releasePointerCapture(pid); } catch (x) {}
          var w = parseFloat(c.style.getPropertyValue('--cf-w')), hh = parseFloat(c.style.getPropertyValue('--cf-h'));
          if (isFinite(w) && isFinite(hh)) lsSet(KS + c.id, { w: Math.round(w), h: Math.round(hh) });
          savePos(c);
          c._cfBusy = false;
          setTimeout(function () { c._dragged = false; }, 0);
        }
        h.addEventListener('pointermove', move);
        h.addEventListener('pointerup', up);
        h.addEventListener('pointercancel', up);
      });
    }
    IDS.forEach(function (id) {
      var c = $(id);
      if (!c || c._cfInit) return;
      c._cfInit = true;
      addHandle(c);
      /* simpan posisi setelah kartu digeser (geser sendiri ditangani initCardDrag di ui.js) */
      c.addEventListener('pointerup', function () {
        if (c._dragged && !c._cfBusy) setTimeout(function () { savePos(c); }, 0);
      });
      /* ketuk dua kali kepala kartu = kembali ke ukuran dan posisi bawaan */
      c.addEventListener('dblclick', function (e) {
        if (e.target.closest && e.target.closest('.card-head, .tk-grip')) reset(c);
      });
      try {
        new MutationObserver(function () { sync(c); }).observe(c, { attributes: true, attributeFilter: ['class', 'style'] });
      } catch (e) {}
      sync(c);
    });
    var rt = 0;
    window.addEventListener('resize', function () {
      clearTimeout(rt);
      rt = setTimeout(function () { IDS.forEach(function (id) { sync($(id)); }); }, 160);
    });
  }

  function init() {
    settingsTabs();
    settingsOutside();
    resetConfirm();
    if (new URLSearchParams(location.search).get('ov') === '1') overlayCards();
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init); else init();
})();
