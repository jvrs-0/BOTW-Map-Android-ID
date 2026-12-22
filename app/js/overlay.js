/* overlay.js: mode tampilan untuk overlay Android (?ov=1). API: window.BOTW_OV */
(function () {
  'use strict';
  var sp = new URLSearchParams(location.search);
  if (sp.get('ov') !== '1') return;
  var root = document.documentElement;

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
