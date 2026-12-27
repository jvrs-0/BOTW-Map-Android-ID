// Membuat assets/app/native.json dari data peta versi lama. Dijalankan saat build.
const fs = require('fs'), path = require('path');
const root = path.resolve(__dirname, '../..');
const read = f => fs.readFileSync(path.join(root, f), 'utf8');
const global_ = (file, name) => new Function('window', read(file) + `;return typeof ${name}!=='undefined'?${name}:window.${name};`)({});

const data = global_('app/js/data.js', 'BOTW_DATA');
const quests = global_('app/data/quests.js', 'BOTW_QUESTS').quests;
const qEn = global_('app/data/i18n/quests_en.js', 'BOTW_QUESTS_EN');
const qId = global_('app/data/i18n/quests_id.js', 'BOTW_QUESTS_ID');

const i18n = read('app/js/i18n.js');
function table(name) {
  const m = i18n.match(new RegExp(`const ${name} = (\\{[\\s\\S]*?\\n  \\});`));
  if (!m) throw new Error('Tabel tidak ditemukan: ' + name);
  return new Function('return ' + m[1])();
}
const REGION = table('REGION_EN'), TOWER = table('TOWER_EN'), TRIAL = table('TRIAL_EN');

const byName = {};
for (const q of quests) byName[q.en] = q.key;

// ikon per kategori diambil dari CAT_CFG versi lama (extra.icon di data.js menunjuk file yang tidak ada)
const ICON = {};
for (const m of read('app/js/map.js').matchAll(/^\s+(\w+):\s*\{[^}\n]*icon:'([\w.-]+\.png)'/gm)) ICON[m[1]] ??= m[2];

const markers = data.markers.map(m => {
  const x = m.extra || {};
  let name = m.en;
  if (m.cat === 'seed') name = 'Korok Seed ' + ((m.name.match(/No\.\d+/i) || [m.id])[0]);
  const o = { c: m.cat, n: name || m.id, x: m.px[0], y: m.px[1], i: m.cat === 'shrine' && x.is_dlc ? ICON.shrine_dlc : ICON[m.cat] };
  if (REGION[m.region]) o.r = REGION[m.region];
  if (TOWER[m.tower]) o.t = TOWER[m.tower];
  if (TRIAL[x.type]) o.k = TRIAL[x.type];
  const q = byName[x.quest_en || m.en];
  if (q && /quest|objective/.test(m.cat)) {
    if (qEn[q] && qEn[q].desc) o.de = [qEn[q].desc, qEn[q].note].filter(Boolean).join('\n\n');
    if (qId[q] && qId[q].desc) o.di = [qId[q].desc, qId[q].note].filter(Boolean).join('\n\n');
  }
  return o;
});

// gagalkan build kalau ada ikon yang tidak ketemu
const missing = [...new Set(markers.filter(m => !m.i || !fs.existsSync(path.join(root, 'app/assets/icons', m.i))).map(m => m.c))];
if (missing.length) throw new Error('Ikon tidak ada untuk: ' + missing.join(', '));

const out = path.join(root, 'native/app/src/main/assets/app');
fs.mkdirSync(out, { recursive: true });
fs.writeFileSync(path.join(out, 'native.json'), JSON.stringify({ markers }));
const count = f => markers.filter(f).length;
console.log(`${markers.length} penanda, ${count(m => m.di)} punya deskripsi quest, ${count(m => m.r)} punya wilayah, ${count(m => /[\u4e00-\u9fff]/.test(m.n))} nama masih Mandarin`);
