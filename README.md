**Bahasa Indonesia** | [English](README_EN.md)

# Breath of the Wild · Peta Interaktif

Peta interaktif multi-layer *The Legend of Zelda: Breath of the Wild* · pelacak progres koleksi · navigasi posisi karakter secara real-time

[![Versi terbaru](https://img.shields.io/github/v/release/yalincc/BOTWmap?style=flat-square)](https://github.com/yalincc/BOTWmap/releases)　[![Versi online (asli)](https://img.shields.io/badge/Versi_online_asli-botw.yalin.site-9a7b4f?style=flat-square)](https://botw.yalin.site/)

![Tampilan peta](https://botw.yalin.site/media/readme-hero-v2.jpg)

> Ini adalah fork berbahasa Indonesia dari [yalincc/BOTWmap](https://github.com/yalincc/BOTWmap). Proyek asli dibuat oleh **yalincc** dan berlisensi MIT. Lisensi dan hak ciptanya dipertahankan di file `LICENSE`.

## Apa ini?

Peta interaktif lengkap: semua titik penanda memakai nama resmi, bisa menampilkan banyak layer sekaligus, punya pelacak progres koleksi, dan mendukung penanda kustom. Secara opsional, **xnavi** bisa menampilkan posisi karakter di peta secara real-time saat kamu bermain. Berupa halaman statis murni: buka langsung dan pakai, tanpa server dan tanpa instalasi.

## Yang ditambahkan di fork ini

- **Bahasa Indonesia** sebagai pilihan ketiga di *Pengaturan → Bahasa* (selain 简体中文 dan English).
- Seluruh menu, tombol, kartu, dan panduan diterjemahkan, termasuk ±150 deskripsi dan catatan quest.
- **Nama tempat, item, musuh, dan istilah game tetap bahasa Inggris** (Shrine, Korok, Divine Beast, Magnesis, dll.), karena BOTW tidak punya lokalisasi Indonesia resmi dan nama Inggris cocok dengan wiki dan panduan.
- Nama wilayah di hasil pencarian ikut diterjemahkan (sebelumnya masih huruf China di mode Inggris).
- Pesan awal dan status "Offline" tidak lagi hardcode bahasa China.

## Cara pakai

| Cara | Langkah | Bahasa Indonesia |
| --- | --- | --- |
| **Lokal (fork ini)** | Unduh repo ini, lalu buka `app/index.html` di browser. Ubin peta, ikon, dan data semuanya lokal, jadi bisa dipakai offline | Ada |
| Versi online asli | Buka [https://botw.yalin.site/](https://botw.yalin.site/) | Tidak ada (build milik pembuat asli) |

Untuk memakai bahasa Indonesia, buka versi lokal lalu pilih **Bahasa Indonesia** di *Pengaturan → Bahasa*. Pilihan bahasa, progres, layer yang dipilih, dan penanda kustom tersimpan otomatis di browser dan tidak hilang saat halaman ditutup.

## Navigasi karakter real-time (opsional)

Ingin melihat posisimu di peta saat bermain? Pakai bersama **xnavi** (satu program untuk empat platform: mendukung Cemu / Ryujinx / Eden / Savage Wind versi PC):

| Mengikuti posisi real-time (mode normal) | Ringkasan progres semua elemen (pengaturan lanjutan) |
| --- | --- |
| ![xnavi mode normal](https://botw.yalin.site/media/xnavi-v4-screen1.png) | ![xnavi progres lanjutan](https://botw.yalin.site/media/xnavi-v4-screen2.png) |

1. Jalankan emulator atau game versi PC dan masuk ke save.
2. Jalankan `xnavi.exe`, lalu klik tombol mulai pelacakan lokasi.
3. Klik "Buka peta" atau "Jendela kecil" di kanan bawah. Posisi akan diikuti real-time di browser atau di mini-map melayang bawaan game.
4. Mirroring ke HP/tablet (opsional): unduh paket `xnavi-vX.Y.Z-BOTWmap-package.zip` (sudah berisi peta offline lengkap), lalu scan kode QR di GUI. Detailnya ada di README di dalam paket.

- Empat platform dikenali otomatis, tanpa perlu memilih manual. xnavi hanya membaca memori, tidak menyuntik atau mengubah game.
- Sinkron dengan save: setelah game menyimpan, progres di peta diperbarui otomatis dalam ≤2 detik. Pembaruan inkremental untuk navigasi dan peta offline bisa dilakukan sekali klik dari dalam aplikasi.
- Tingkat lanjut untuk Eden (opsional): pasang [beacon mod](https://github.com/ZoruaFox/Xnavi-Beacon) agar koordinat dilaporkan langsung lewat plugin dalam game, sehingga posisi di Shrine, teleportasi, dan situasi serupa lebih stabil (kode sumber, dokumentasi, dan unduhan ada di repositori yang sama).
- Unduhan dan petunjuk pemakaian ada di [Releases repo asli](https://github.com/yalincc/BOTWmap/releases) (prefiks `xnavi-vX.Y.Z`).

## Fitur utama

| Fitur | Keterangan |
| --- | --- |
| Multi-layer | Ganti bahasa, layer penanda bebas dikombinasikan, pilih semua / kosongkan sekali klik. Warna bertingkat: normal (kuning) → DLC (oranye) → Master Mode (merah). Shrine DLC punya saklar sendiri |
| Ubin HD | 7 level ubin dimuat sesuai kebutuhan, tetap tajam sampai piksel 1:1, geser dan zoom lancar |
| Navigasi suara | Paket suara HD offline untuk panduan real-time, dengan pengumuman beda ketinggian 3D dan navigasi estafet dua tahap untuk 97 Korok bunga/tunggul |
| Mini-map melayang | Bersama xnavi, mendukung mini-map bawaan game yang selalu di atas (persegi/bulat, hotkey tembus klik, semua kategori tersinkron) |
| Detail titik | Klik penanda mana pun untuk melihat nama / kategori / wilayah / menara / koordinat game / petunjuk lokasi |
| Pencarian | Cari berdasarkan wilayah atau nama menara. Tekan Enter untuk langsung ke titik dan memperbesarnya di tengah layar |
| Pelacak koleksi | Tandai selesai dan persentase otomatis dihitung (Shrine / Tower / Divine Beast / Korok / Memory / peti / quest). Bisa unggah save untuk sinkronisasi otomatis |
| Pelacak material | 74 jenis material / 13.524 titik pengumpulan, dengan tab sendiri dan pencarian khusus |
| Kamp farming | 555 kamp kemunculan Blood Moon dengan drop senjata, menjawab pertanyaan "ke mana untuk dapat senjata apa" |
| Pelacak quest | 152 quest resmi dalam empat kategori (utama / sampingan / tantangan Shrine / DLC). Status selesai dari sinkron save dan tanda manual |
| Katalog perlengkapan | 90 senjata + 31 armor, lengkap dengan sumber dan lokasi perolehan, bisa dilokalisasi satu per satu |
| Save editor | Ubah save di browser: rupee / heart / stamina / Korok, durabilitas dan atribut segel perlengkapan, jumlah material dan masakan. Ada juga konversi save Switch ↔ Wii U (masih tahap uji). Sepenuhnya offline, tidak mengunggah dan tidak menulis ke disk |
| Alat bantu | Pengukur jarak / penanda kustom / tautan berbagi / pembacaan koordinat / lintasan terbang naga |

## Isi data

3000+ titik dalam 28 kategori: Shrine 137 (termasuk 16 Shrine DLC), Sheikah Tower 15, Divine Beast 4, Korok Seed 900, peti 1312 (biasa 1167 / DLC 27 / Master Mode 118), musuh 3000+ (termasuk tingkatan Master Mode), quest 152 (termasuk DLC), perlengkapan 121, material 74 jenis dengan 13.524 titik, kamp 555, dan 3 lintasan terbang naga.

## Struktur terjemahan

| File | Isi |
| --- | --- |
| `app/data/i18n/id.js` | Kamus UI (menu, tombol, kartu, panduan) |
| `app/data/i18n/quests_id.js` | Deskripsi dan catatan quest |
| `app/data/i18n/inline_id.js` | Teks Inggris yang tertanam di kode (dibungkus `__L()`) |
| `app/js/i18n.js` | Mesin bahasa; fallback `id → en → zh` |

Untuk menambah atau memperbaiki terjemahan, edit file di atas. Teks yang tidak ada di `inline_id.js` otomatis tampil dalam bahasa Inggris.

## Keterbatasan

- Informasi ujian sebagian Shrine hilang (Shrine tipe blessing, dll.).
- Wilayah ditentukan perkiraan dari titik pusat wilayah resmi, jadi beberapa titik di perbatasan bisa meleset.
- Sedikit item langka tetap berbahasa Inggris (misalnya varian khusus Master Mode).
- Audio Voice Memories diambil dari server proyek asli (`botw.yalin.site`), jadi butuh internet.
- Beberapa teks status xnavi (mis. "Locating…") masih berbahasa China seperti di proyek asli.

## Versi

Versi web **v1.9.0**. Versi program navigasi xnavi independen (terbaru: `xnavi-v4.1.0`, lihat [Releases](https://github.com/yalincc/BOTWmap/releases)). Rincian pembaruan ada di [CHANGELOG.md](CHANGELOG.md).

## Kredit

Peta, data, kode, dan xnavi: © 2026 **yalincc** (MIT). Terjemahan Indonesia: fork ini.

## Disclaimer

Data peta dan aset berasal dari game itu sendiri (romfs) dan sumber komunitas yang terbuka untuk umum. Hak cipta konten game dimiliki Nintendo. Proyek ini untuk tujuan belajar dan berbagi, tidak resmi, dan tidak berafiliasi dengan Nintendo. Bagian kode dirilis dengan lisensi MIT, lihat [LICENSE](LICENSE).
