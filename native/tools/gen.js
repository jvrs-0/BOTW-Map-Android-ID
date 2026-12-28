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

const hardIds = new Set(data.markers.filter(m => m.hard).map(m => m.id));
const markers = data.markers.map(m => {
  const x = m.extra || {};
  let name = m.en;
  if (m.cat === 'seed') name = 'Korok Seed ' + ((m.name.match(/No\.\d+/i) || [m.id])[0]);
  const o = { id: m.id, c: m.cat, n: name || m.id, x: m.px[0], y: m.px[1], i: m.cat === 'shrine' && x.is_dlc ? ICON.shrine_dlc : ICON[m.cat] };
  if (REGION[m.region]) o.r = REGION[m.region];
  if (TOWER[m.tower]) o.t = TOWER[m.tower];
  if (TRIAL[x.type]) o.k = TRIAL[x.type];
  if (hardIds.has(m.id)) o.h = 1;
  const q = byName[x.quest_en || m.en];
  if (q && /quest|objective/.test(m.cat)) {
    o.q = q;
    if (qEn[q] && qEn[q].desc) o.de = [qEn[q].desc, qEn[q].note].filter(Boolean).join('\n\n');
    if (qId[q] && qId[q].desc) o.di = [qId[q].desc, qId[q].note].filter(Boolean).join('\n\n');
  }
  return o;
});

// gagalkan build kalau ada ikon yang tidak ketemu
const missing = [...new Set(markers.filter(m => !m.i || !fs.existsSync(path.join(root, 'app/assets/icons', m.i))).map(m => m.c))];
if (missing.length) throw new Error('Ikon tidak ada untuk: ' + missing.join(', '));

// ---------- quest, material, perlengkapan ----------
const questOut = quests.filter(q => q.pts && q.pts.length).map(q => ({
  k: q.key, c: q.cat, n: q.en, x: q.pts[0][0], y: q.pts[0][1],
  de: qEn[q.key] ? [qEn[q.key].desc, qEn[q.key].note].filter(Boolean).join('\n\n') : '',
  di: qId[q.key] ? [qId[q.key].desc, qId[q.key].note].filter(Boolean).join('\n\n') : ''
}));

const MAT = global_('app/js/materials.js', 'BOTW_MATERIALS');
const MAT_CAT = { '植物': 'plant', '蘑菇': 'mushroom', '水果': 'fruit', '昆虫': 'insect', '鱼': 'fish', '矿物': 'ore' };
const materials = MAT.materials.map(m => ({ id: String(m.id), n: m.en, c: MAT_CAT[m.cat], p: [] }));
const matById = Object.fromEntries(materials.map(m => [m.id, m]));
for (let i = 0; i < MAT.points.length; i += 3) matById[MAT.points[i]].p.push(MAT.points[i + 1], MAT.points[i + 2]);

const dex = global_('app/data/weapon_dex.js', 'WEAPON_DEX').items;
const chestWeapons = global_('app/data/weapons.js', 'BOTW_WEAPONS').items;
const armors = global_('app/data/armors.js', 'BOTW_ARMORS').items;
const TYPE = { '单手剑': 'sword', '双手剑': 'claymore', '枪': 'spear', '长枪': 'spear', '弓': 'bow', '盾': 'shield', '箭': 'arrow', '其他': 'other', '头': 'head', '衣': 'body', '裤': 'legs' };
const spots = it => (it && it.obtain || []).flatMap(o => (o.pts || []).map(p => [Math.round(p[0]), Math.round(p[1])]));
const equips = [
  ...Object.entries(dex).map(([k, w]) => ({ k, n: w.en || k.replace('Weapon_', '').replace('_', ' '), t: TYPE[w.type] || 'other',
    atk: w.atk || 0, dur: w.dur || w.durability || 0, def: 0, p: spots(chestWeapons[k]) })),
  ...Object.entries(armors).map(([k, a]) => ({ k, n: a.en || k, t: TYPE[a.part] || 'other', atk: 0, dur: 0, def: a.def || 0, p: spots(a) }))
];

// ---------- tabel save: crc32(flag) -> daftar kunci selesai ----------
const flags = {};
const add = (hash, key) => { const a = (flags[hash] ??= []); if (!a.includes(key)) a.push(key); };
for (const [h, v] of Object.entries(global_('app/data/save_flags.js', 'SAVE_FLAGS')))
  for (const ref of (Array.isArray(v[0]) ? v : [v])) add(h, ref[1]);

const questSave = global_('app/data/quest_save.js', 'QUEST_SAVE');
let questLinked = 0;
for (const q of quests) if (q.flag && questSave[q.flag]) { add(questSave[q.flag], 'q:' + q.key); questLinked++; }

const chests = Object.entries(global_('app/data/chest_save.js', 'CHEST_SAVE').hash2pt);
const treasure = data.markers.filter(m => m.cat === 'treasure');
let chestLinked = 0;
for (const [h, p] of chests) {
  let best = null, bd = 6 * 6;
  for (const m of treasure) { const d = (m.px[0] - p[0]) ** 2 + (m.px[1] - p[1]) ** 2; if (d < bd) { bd = d; best = m; } }
  if (best) { add(h, best.id); chestLinked++; }
}

// boss yang tidak muncul lagi: cocokkan satu lawan satu, pasangan terdekat dulu (sama seperti versi lama)
const bosses = data.markers.filter(m => /^(talus|hinox|molduga)$/.test(m.cat));
const enemy = Object.entries(global_('app/data/enemy_save.js', 'ENEMY_SAVE').hash2pt);
const cand = [];
for (const [h, p] of enemy) for (const m of bosses) {
  const d = (m.px[0] - p[0]) ** 2 + (m.px[1] - p[1]) ** 2;
  if (d < 300 * 300) cand.push({ d, h, id: m.id });
}
const usedH = new Set(), usedM = new Set();
for (const c of cand.sort((a, b) => a.d - b.d)) if (!usedH.has(c.h) && !usedM.has(c.id)) { usedH.add(c.h); usedM.add(c.id); add(c.h, c.id); }

const book = global_('app/data/weapon_collect_save.js', 'WEAPON_COLLECT_SAVE').pictureBook;
for (const [name, h] of Object.entries(book)) add(h, 'e:' + name.replace('IsRegisteredPictureBook_Weapon_', 'Weapon_'));

const ids = new Set(markers.map(m => m.id));
if (ids.size !== markers.length) throw new Error('ID penanda tidak unik: ' + (markers.length - ids.size));
console.log(`${questOut.length} quest (${questLinked} terhubung ke save), ${materials.length} material, ${equips.length} perlengkapan, ` +
  `peti ${chestLinked}/${chests.length}, boss ${usedH.size}/${enemy.length}, ${Object.keys(flags).length} flag`);

const out = path.join(root, 'native/app/src/main/assets/app');
fs.mkdirSync(out, { recursive: true });
fs.writeFileSync(path.join(out, 'native.json'), JSON.stringify({ markers, quests: questOut, materials, equips, flags }));
const count = f => markers.filter(f).length;
console.log(`${markers.length} penanda, ${count(m => m.di)} punya deskripsi quest, ${count(m => m.r)} punya wilayah, ${count(m => /[\u4e00-\u9fff]/.test(m.n))} nama masih Mandarin`);

const META = new Function('return ' + read('app/js/map.js').match(/const MAP = (\{\s*dinraal:[\s\S]*?\n    \});/)[1])();
const PART = { Horn: 'Tanduk', 'Mouth / Fang': 'Mulut / Taring', Fang: 'Taring', Claw: 'Cakar', Body: 'Badan', Scale: 'Badan' };
const TIP = { dinraal: 'Pakai Flamebreaker armor atau Fireproof Elixir.', farosh: 'Pakai Rubber armor, Thunder Helm, atau Electro Elixir.', naydra: 'Pakai pakaian hangat atau Spicy Elixir.' };
function info(d, t) {
  const m = META[d.color];
  const text = id => [
    `${t.en}`,
    `${id ? 'Elemen' : 'Element'}: ${m.elem.en}`,
    `${id ? 'Panjang' : 'Length'}: ${(t.lengthM / 1000).toFixed(1)} km · ${id ? 'Ketinggian' : 'Altitude'}: ${t.altRange.join(' ~ ')} m`,
    '',
    'Drop:\n' + m.drops.map(x => `• ${x.en} (${id ? PART[x.partEn] || x.partEn : x.partEn})`).join('\n'),
    '',
    `${id ? 'Syarat: Selesaikan' : 'Requires:'} "${m.prereq.questEn}"`,
    `${id ? 'Spot terbaik' : 'Best spots'}:\n• ${m.line1.en}\n• ${m.line2.en}`,
    '',
    `Tips: ${id ? TIP[d.color] : m.tip.en}`
  ].join('\n');
  return { n: d.color[0].toUpperCase() + d.color.slice(1), de: text(false), di: text(true) };
}
const dr = global_('app/js/dragon_paths.js', 'DRAGON_PATHS').items.map(d => ({ c: d.color, s: d.start,
  r: d.routes.map(t => ({ p: t.points.flat(), e: !t.closed && t.end ? t.end : null, ...info(d, t) })) }));
const KID = JSON.parse(read('native/tools/korok_id.json'));
const korok = Object.fromEntries(global_('app/js/koroks.js', 'BOTW_KOROKS').items.map(k => [k.id, [k.img, k.hint_en, KID[k.hint_en] || k.hint_en]]));
console.log('foto korok cocok:', markers.filter(m => m.c === 'seed' && korok[m.id]).length);
const rg = global_('app/js/regions.js', 'BOTW_REGIONS').filter(r => r.lv === 'r1').map(r => [r.en, ...r.px]);
fs.writeFileSync(path.join(out, 'extra.json'), JSON.stringify({ dragons: dr, regions: rg, korok,
  drops: global_('app/js/dragon_paths.js', 'DRAGON_PATHS').drops }));

// ---------- musuh dan tingkatannya (aturan sama dengan enemy-tiers.js) ----------
const W = {};
for (const f of ['scaling', 'tier-0', 'tier-1', 'tier-2', 'tier-3', 'quest', 'hardmode'])
  new Function('window', read(`app/data/enemy-tiers/${f}.js`))(W);
const SMALL = ['bokoblin', 'moblin', 'lizalfos', 'keese', 'chuchu', 'octorok', 'airoctarock', 'wizzrobe', 'yiga'];
const SPECIES = { Bokoblin: 'Bokoblin', Moriblin: 'Moblin', Lizalfos: 'Lizalfos', Chuchu: 'Chuchu', Keese: 'Keese',
  Octarock: 'Octorok', AirOctarock: 'Sky Octorok', Wizzrobe: 'Wizzrobe' };
const RANK = { Junior: 'Red', Middle: 'Blue', Senior: 'Black', Dark: 'Silver', Gold: 'Gold' };
function enemyName(actor) {
  const p = actor.replace(/^Enemy_/, '').split('_');
  if (p[0] === 'Assassin') return p.includes('Senior') ? 'Yiga Blademaster' : 'Yiga Footsoldier';
  const has = w => p.includes(w);
  const element = ['Fire', 'Ice', 'Electric'].find(has);
  const base = SPECIES[p[0]] || p[0];
  if (p[0] === 'Wizzrobe') return (element || '') + ' Wizzrobe' + (has('Senior') ? ' (kuat)' : '');
  if (has('Bone')) return 'Stal ' + base;
  const rank = ['Junior', 'Middle', 'Senior', 'Dark', 'Gold'].find(has);
  const colored = p[0] === 'Bokoblin' || p[0] === 'Moriblin' || p[0] === 'Lizalfos';
  return [element, colored && !element ? RANK[rank] : null, base,
    p[0] === 'Chuchu' && rank ? { Junior: '(kecil)', Middle: '(sedang)', Senior: '(besar)' }[rank] : null]
    .filter(Boolean).join(' ');
}
const weaponName = k => (dex[k] && dex[k].en) || null;
const variant = m => [enemyName(m.actor), (m.w || []).map(weaponName).filter(Boolean).join(', ')];
const small = m => SMALL.includes(m.cat);
const catOf = m => m.actor === 'Enemy_AirOctarock' ? 'airoctarock' : m.cat;
const entry = (m, variants) => {
  const o = { c: catOf(m), x: Math.round(m.px[0]), y: Math.round(m.px[1]), i: ICON[catOf(m)], v: variants };
  if (!o.i) throw new Error('Ikon musuh tidak ada: ' + o.c);
  return o;
};
const byChain = [0, 1, 2, 3].map(n => {
  const out = {};
  for (const m of W.BOTW_TIERS[n].markers) if (m.chain && small(m)) (out[m.chain] ||= []).push(m);
  return out;
});
const cursor = {};
const base = W.BOTW_TIERS[0].markers.filter(small).map(m => {
  if (!m.chain) return entry(m, [variant(m)]);
  const k = cursor[m.chain] = (cursor[m.chain] ?? -1) + 1;
  const picked = [0, 1, 2, 3].map(n => (byChain[n][m.chain] || [])[k] || m);
  const o = entry(m, picked.map(variant));
  o.s = m.chain;
  const gold = (W.BOTW_SCALING.hardModeGold || {})[picked[3].actor];
  if (gold) o.g = enemyName(gold);
  return o;
});
const extraList = key => W.BOTW_TIERS[key].markers.filter(small).map(m => entry(m, [variant(m)]));
function crc32(str) {
  let c = 0xFFFFFFFF;
  for (const b of Buffer.from(str)) {
    c ^= b;
    for (let i = 0; i < 8; i++) c = (c >>> 1) ^ (0xEDB88320 & -(c & 1));
  }
  return (c ^ 0xFFFFFFFF) >>> 0;
}
// bos cerita hanya dihitung sekali, musuh lain paling banyak 10 kali
const ONCE = /SiteBoss|Assassin_Senior|Priest_Boss|GanonBeast/;
const kills = Object.fromEntries(W.BOTW_SCALING.killScores.map(k => [crc32(k.flag), [k.point || 0, ONCE.test(k.flag) ? 1 : 10]]));
const chains = Object.fromEntries(W.BOTW_SCALING.chains.map(c => [c.species, c.actors.map(a => a.threshold || 0)]));
fs.writeFileSync(path.join(out, 'enemies.json'), JSON.stringify({ base, trial: extraList('quest'), master: extraList('hardmode'), kills, chains }));
console.log(`musuh: ${base.length} dasar, ${W.BOTW_TIERS.quest.markers.filter(small).length} trial, ${W.BOTW_TIERS.hardmode.markers.filter(small).length} master`);
