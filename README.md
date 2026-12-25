**Bahasa Indonesia** | [English](README_EN.md)

# BOTW Map · Android

Peta interaktif *The Legend of Zelda: Breath of the Wild* dalam bentuk APK, yang menampilkan posisi Link secara langsung dari **BOTW Recomp Android** di HP yang sama.

Versi **0.8.3** · data peta 1.9.0 · berbasis [yalincc/BOTWmap](https://github.com/yalincc/BOTWmap) (MIT)

## Fitur

- Posisi dan arah Link secara langsung, tanpa root dan tanpa Termux
- Bahasa Indonesia dan Inggris
- Split-screen dengan lebar panel yang bisa ditarik, layar penuh, tombol putar layar
- Overlay mengambang di atas game (uji coba)
- Layer penanda, pencarian, pelacak material, quest, dan perlengkapan
- Pelacak progres, termasuk dari file `game_data.sav`
- Tile peta disimpan di dalam APK

## Kebutuhan

- Android 7.0 (API 24) atau lebih baru
- BOTW Recomp Android dengan fitur berbagi posisi

| Versi game | Yang tampil di peta |
| --- | --- |
| 1.0.0 | Posisi dan arah Link |
| 1.9.0 | Posisi dan arah Link, **hanya** dengan [Recomp yang sudah dipatch](#patch-recomp-untuk-game-190) |

Di 1.9.0, pin buatan pemain dan titik quest dari game belum tersedia.

## Patch Recomp untuk game 1.9.0

Game 1.0.0 tidak perlu langkah ini. Untuk 1.9.0, Recomp harus dibuild ulang dengan [`watch_map_190.patch`](watch_map_190.patch). Patch ini hanya mengubah `runtime/watch_map.c`, dan bisa diterapkan bersih pada Recomp **0.9.2**.

1. Fork [mamcjr/BOTWRecompAndroid](https://github.com/mamcjr/BOTWRecompAndroid) (MIT).
2. Taruh `watch_map_190.patch` di root fork, lalu tambahkan workflow di bawah sebagai `.github/workflows/build.yml`.
3. **Actions → Build Recomp → Run workflow**, lalu unduh artifact `apk`.
4. **Ekspor save dulu** (Settings → Saves), uninstall Recomp lama, lalu pasang hasil build.

<details>
<summary>Workflow build Recomp</summary>

```yaml
name: Build Recomp
on: workflow_dispatch
jobs:
  build:
    runs-on: ubuntu-latest
    timeout-minutes: 180
    steps:
      - uses: actions/checkout@v4
        with: { submodules: recursive }
      - name: Patch posisi 1.9.0
        run: git apply watch_map_190.patch
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 17 }
      - name: Install NDK and CMake
        run: |
          SM=$(ls -d "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager | head -1)
          yes | "$SM" --licenses > /dev/null || true
          "$SM" "ndk;30.0.16248370" "cmake;3.30.4" "platforms;android-36" "build-tools;36.0.0"
      - name: Build dependencies
        run: |
          export ANDROID_NDK="$ANDROID_HOME/ndk/30.0.16248370"
          bash android/deps/build_deps.sh
      - name: Build APK
        working-directory: android/botwrecompandroid
        run: |
          chmod +x gradlew
          ./gradlew assembleStandardDebug --no-daemon
      - uses: actions/upload-artifact@v4
        with:
          name: apk
          path: android/botwrecompandroid/app/build/outputs/apk/**/*.apk
```

</details>

Ganti `assembleStandardDebug` dengan `assembleAntutuDebug` kalau ingin varian `antutu`.

## Cara pakai

1. Di HP, tekan lama ikon Recomp, pilih **Mapa no relógio**, centang berbagi posisi, **Salvar**, lalu salin kodenya (32 karakter).
2. Buka game dan masuk ke dunia permainan.
3. Buka **BOTW Map** (split-screen), tempel kode saat diminta.
4. Recomp harus tetap di layar depan. Kalau di belakang, posisi tidak terkirim.

**Jangan bagikan kode koneksimu** (termasuk lewat screenshot atau issue).

### Overlay mengambang

Buka **Pengaturan → Overlay mengambang → Nyalakan**, izinkan "Tampil di atas aplikasi lain", lalu pindah ke game.

| Tombol di minimap | Fungsi |
| --- | --- |
| ✥ | Geser; ketuk untuk menciutkan jadi ikon |
| ☰ | Buka menu lengkap |
| ◎ | Ikuti posisi Link |
| S / M / L | Ukuran minimap |
| 🔒 | Kunci sentuhan (sentuhan diteruskan ke game) |
| ◐ | Opasitas |

## Kalau ada masalah

| Gejala | Coba |
| --- | --- |
| Peta tetap "Offline" | Pastikan berbagi posisi aktif, Recomp di depan, dan kodenya benar |
| Kode salah | Hapus data aplikasi BOTW Map, lalu isi ulang (progres tersimpan ikut terhapus) |
| "Port 8766 sedang dipakai" | Tutup aplikasi lain yang memakai port itu (misalnya server di Termux) |
| Overlay mati sendiri | Kecualikan BOTW Map dari penghemat baterai |

## Build sendiri

APK dibuild lewat GitHub Actions (`.github/workflows/build-apk.yml`).

1. Fork repo ini.
2. Buat keystore sendiri, lalu isi Secrets: `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
3. **Actions → Build APK → Run workflow**.
4. Unduh artifact `apk`, ekstrak, pasang.

Kalau APK menolak menimpa versi lama (kunci berbeda), uninstall dulu. Data aplikasi akan terhapus.

## Cara kerja

```
Recomp (127.0.0.1:18880) → server di APK (127.0.0.1:8766) → peta di WebView
```

Server hanya mendengarkan di HP itu sendiri. Koordinat peta: `mx = x*2 + 12000`, `my = z*2 + 10000`.

| Folder | Isi |
| --- | --- |
| `app/` | Peta web (HTML, JS, CSS, data, tile) |
| `apk/` | Proyek Android (Kotlin) |
| `scripts/` | Alat untuk mengemas tile |

## Kredit dan lisensi

Peta asli, data, dan kode dasar: © 2026 **yalincc**. Port Android dan terjemahan Indonesia: **jvrs-0**. Kode berlisensi MIT, lihat [LICENSE](LICENSE).

Proyek penggemar, tidak resmi, dan tidak berafiliasi dengan Nintendo. Hak cipta konten dan aset game milik Nintendo, dan tidak tercakup lisensi MIT proyek ini.
