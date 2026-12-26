/* ui-sync-fix.js v1 - label "Mode Game" (hardcode Mandarin dari upstream) */
(function () {
  'use strict';
  var T = {
    id: { lbl: 'Mode Game', normal: 'Normal', master: 'Master Mode' },
    en: { lbl: 'Game Mode', normal: 'Normal', master: 'Master Mode' }
  };
  function apply() {
    var g = document.getElementById('stGameMode');
    if (!g) return;
    var lang = (document.documentElement.getAttribute('lang') || 'id').slice(0, 2);
    var t = T[lang] || T.id;
    var grp = g.closest ? g.closest('.st-group') : null;
    var lb = grp && grp.querySelector('.st-label');
    if (lb && lb.textContent !== t.lbl) lb.textContent = t.lbl;
    var opts = g.querySelectorAll('.st-opt');
    for (var i = 0; i < opts.length; i++) {
      var s = opts[i].getAttribute('data-v') === 'master' ? t.master : t.normal;
      if (opts[i].textContent !== s) opts[i].textContent = s;
    }
  }
  apply();
  window.addEventListener('load', apply);
  try {
    new MutationObserver(apply).observe(document.documentElement,
      { attributes: true, attributeFilter: ['lang'] });
  } catch (e) {}
})();

/* Terjemahan kartu naga + catatan perubahan baru (hanya saat bahasa Indonesia) */
(function () {
  'use strict';
  var D = {
    'Dragon Path · Official Rail': 'Jalur Naga · Rute Resmi',
    'Next ›': 'Lanjut ›', 'Next dragon': 'Naga berikutnya',
    'Fire': 'Api', 'Electric': 'Listrik', 'Ice': 'Es',
    'Length': 'Panjang', 'Altitude': 'Ketinggian', 'Type': 'Bentuk',
    'Open path': 'Jalur terbuka', 'Closed loop': 'Melingkar',
    'Outbound (South)': 'Pergi (ke selatan)', 'Return (North)': 'Kembali (ke utara)',
    'Start': 'Awal', 'Drops': 'Drop', 'Prereq': 'Syarat', 'Best': 'Spot', 'Spots': 'Terbaik',
    'Tip': 'Tips', 'Note': 'Catatan', 'Coord': 'Koordinat', 'Copy': 'Salin', 'Copied': 'Tersalin',
    'Horn': 'Tanduk', 'Mouth / Fang': 'Mulut / Taring', 'Claw': 'Cakar', 'Body': 'Badan',
    'Complete "': 'Selesaikan "',
    'Free Naydra at Spring of Wisdom (': 'Bebaskan Naydra di Spring of Wisdom (',
    'Tabantha Bridge, 6:00–7:00 AM': 'Tabantha Bridge, 06.00–07.00',
    'Eldin Great Skeleton, AM / PM': 'Eldin Great Skeleton, pagi / malam',
    'Riola Spring, 5:00 AM': 'Riola Spring, 05.00',
    'Lake Hylia, 6:00–7:00 AM': 'Lake Hylia, 06.00–07.00',
    'Lanayru East Gate, 6:00–7:00 AM': 'Lanayru East Gate, 06.00–07.00',
    'Daily spawn resets at midnight': 'Muncul ulang tiap lewat tengah malam',
    'Equip Flamebreaker armor or Fireproof Elixir (Flame Guard Lv2).': 'Pakai armor Flamebreaker atau Fireproof Elixir (Flame Guard Lv2).',
    'Equip Rubber armor, Thunder Helm, or Electro Elixir.': 'Pakai Rubber armor, Thunder Helm, atau Electro Elixir.',
    'Equip cold-resistant armor or Spicy Elixir (Cold Resistance Lv2).': 'Pakai armor tahan dingin atau Spicy Elixir (Cold Resistance Lv2).',
    'If not spawning after resting, look away for a few seconds; if stuck, reload or warp far away to reset.': 'Jika tidak muncul setelah istirahat, alihkan pandangan beberapa detik; jika macet, muat ulang save atau teleport jauh.',
    'Click to locate': 'Ketuk untuk menuju lokasi', 'Click to view quest': 'Ketuk untuk melihat quest'
  };
  var LOG = {
    "Added custom voice pack (.zip) import with offline local storage and delete": "Impor paket suara sendiri (.zip), disimpan offline dan bisa dihapus",
    "Switch between any character voice pack with automatic fallback for missing clips": "Bisa ganti paket suara karakter; klip yang kosong pakai suara bawaan",
    "Fixed all 4 Champion's Ballad DLC quests pointing to Great Fairy Tera": "Memperbaiki 4 quest DLC Champions' Ballad yang salah menunjuk Great Fairy Tera",
    "Added 4 Hero reliefs, 16 DLC shrines, and key trial coordinates": "Menambah 4 relief Champion, 16 Shrine DLC, dan koordinat trial penting",
    "Completed EX The Champions' Ballad flow guide and blight battle locations": "Melengkapi panduan EX Champions' Ballad dan lokasi pertarungan Blight",
    "Upgraded all 3 dragon routes to official RomFS flight rails": "Rute 3 naga memakai jalur terbang resmi dari RomFS",
    "Added toggle for 488 dragon material drop target points": "Menambah tombol untuk 488 titik jatuhan material naga",
    "Added dragon detail card with prerequisites and recommended farming spots": "Menambah kartu detail naga berisi syarat dan spot farming"
  };
  if (window.BOTW_INL_ID) Object.assign(window.BOTW_INL_ID, LOG);
  function isId() { return (document.documentElement.getAttribute('lang') || 'id').slice(0, 2) === 'id'; }
  function tr(root) {
    var w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT), n;
    while ((n = w.nextNode())) {
      var k = n.nodeValue.trim();
      if (Object.prototype.hasOwnProperty.call(D, k)) n.nodeValue = n.nodeValue.replace(k, D[k]);
      else if (k.indexOf('Dragon Drop · ') === 0) n.nodeValue = n.nodeValue.replace('Dragon Drop', 'Drop Naga');
    }
    var els = root.querySelectorAll('[title]');
    for (var i = 0; i < els.length; i++) {
      var t = els[i].getAttribute('title');
      if (D[t]) els[i].setAttribute('title', D[t]);
    }
  }
  function all() {
    if (!isId()) return;
    var c = document.querySelectorAll('.dlg-popup');
    for (var i = 0; i < c.length; i++) tr(c[i]);
  }
  try { new MutationObserver(all).observe(document.body, { childList: true, subtree: true, characterData: true }); } catch (e) {}
  all();
})();
