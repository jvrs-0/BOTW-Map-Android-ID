/* help-apk.js - Bantuan khusus APK (menggantikan FAQ xnavi/PC dari upstream) */
(function () {
  'use strict';
  var T = {
    id: {
      title: 'Bantuan · Tanya Jawab',
      sections: [
        ['🔗 Menyambungkan ke Recomp', [
          'Di ikon Recomp: tekan lama → <b>Mapa no relógio</b> → centang berbagi → <b>Salvar</b> → salin kodenya.',
          'Tempel kode itu di BOTW Map.',
          'Posisi hanya terkirim saat Recomp tampil di depan. Untuk game 1.9.0 perlu Recomp dengan patch posisi.']],
        ['🫧 Overlay', [
          'Buka lewat tombol overlay di dalam Recomp. BOTW Map harus terpasang.',
          'Menu <b>⋮</b> berisi Minimap, Keyboard, FPS, dan Matikan overlay.']],
        ['📂 Save dan progres', [
          'Ketuk <b>Muat Save</b> lalu pilih <code>game_data.sav</code> (bukan <code>caption/option.sav</code>). File hanya dibaca di HP ini.',
          'Slot 0–5 untuk Normal, 6–7 untuk Master Mode. Simpan sekali di game dulu.']],
        ['❓ Kalau bermasalah', [
          '<b>Posisi tidak muncul:</b> pastikan Recomp di depan dan kodenya benar.',
          '<b>Overlay tidak muncul:</b> izinkan BOTW Map tampil di atas aplikasi lain.',
          '<b>Layar putih:</b> matikan server di Termux yang memakai port 8766.',
          '<b>Peta lama tergambar:</b> tunggu sampai selesai, setelah itu lancar.']]
      ]
    },
    en: {
      title: 'Help · FAQ',
      sections: [
        ['🔗 Connecting to Recomp', [
          'Long-press the Recomp icon → <b>Mapa no relógio</b> → enable sharing → <b>Salvar</b> → copy the code.',
          'Paste the code into BOTW Map.',
          'Position is only sent while Recomp is in front. Game 1.9.0 needs a Recomp build with the position patch.']],
        ['🫧 Overlay', [
          'Open it with the overlay button inside Recomp. BOTW Map must be installed.',
          'The <b>⋮</b> menu has Minimap, Keyboard, FPS and Turn off overlay.']],
        ['📂 Save and progress', [
          'Tap <b>Load Save</b> and pick <code>game_data.sav</code> (not <code>caption/option.sav</code>). The file is only read on this phone.',
          'Slots 0–5 are Normal, 6–7 are Master Mode. Save once in game first.']],
        ['❓ Troubleshooting', [
          '<b>No position:</b> keep Recomp in front and check the code.',
          '<b>No overlay:</b> allow BOTW Map to display over other apps.',
          '<b>White screen:</b> stop any Termux server using port 8766.',
          '<b>Map draws slowly:</b> wait until it finishes; it is smooth afterwards.']]
      ]
    }
  };
  function render() {
    var body = document.getElementById('helpBody');
    if (!body) return;
    var lang = (document.documentElement.getAttribute('lang') || 'id').slice(0, 2);
    var t = T[lang] || T.id;
    var h = document.getElementById('helpTitle');
    if (h) h.textContent = t.title;
    body.innerHTML = t.sections.map(function (s) {
      return '<h4>' + s[0] + '</h4><ul class="hq-list"><li>' + s[1].join('</li><li>') + '</li></ul>';
    }).join('<hr>');
  }
  render();
  new MutationObserver(render).observe(document.documentElement, { attributes: true, attributeFilter: ['lang'] });
})();
