[Bahasa Indonesia](README.md) | **English**

# BOTW Map · Android

An interactive map of *The Legend of Zelda: Breath of the Wild* as an APK, showing Link's live position from **BOTW Recomp Android** on the same phone.

Version **0.8.3** · map data 1.9.0 · based on [yalincc/BOTWmap](https://github.com/yalincc/BOTWmap) (MIT)

## Features

- Link's live position and heading, no root and no Termux
- Indonesian and English
- Split-screen with a draggable panel width, full screen, rotate button
- Floating overlay on top of the game (experimental)
- Marker layers, search, material, quest and equipment trackers
- Progress tracking, including from a `game_data.sav` file
- Map tiles are bundled in the APK

## Requirements

- Android 7.0 (API 24) or newer
- BOTW Recomp Android with position sharing

| Game version | Shown on the map |
| --- | --- |
| 1.0.0 | Link's position and heading |
| 1.9.0 | Link's position and heading, **only** with a [patched Recomp](#recomp-patch-for-game-190) |

On 1.9.0, player pins and in-game quest points are not available yet.

## Recomp patch for game 1.9.0

Game 1.0.0 does not need this. For 1.9.0, rebuild Recomp with [`watch_map_190.patch`](watch_map_190.patch). It only changes `runtime/watch_map.c` and applies cleanly to Recomp **0.9.2**.

1. Fork [mamcjr/BOTWRecompAndroid](https://github.com/mamcjr/BOTWRecompAndroid) (MIT).
2. Put `watch_map_190.patch` in the fork's root, then add the workflow below as `.github/workflows/build.yml`.
3. **Actions → Build Recomp → Run workflow**, then download the `apk` artifact.
4. **Export your save first** (Settings → Saves), uninstall the old Recomp, then install your build.

<details>
<summary>Recomp build workflow</summary>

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
      - name: 1.9.0 position patch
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

Replace `assembleStandardDebug` with `assembleAntutuDebug` for the `antutu` variant.

## How to use

1. Long-press the Recomp icon, pick **Mapa no relógio** (watch map), tick position sharing, tap **Salvar** (save), then copy the 32-character code.
2. Start the game and enter the world.
3. Open **BOTW Map** (split-screen) and paste the code when asked.
4. Recomp must stay in the foreground, otherwise no position is sent.

**Never share your connection code** (including in screenshots or issues).

### Floating overlay

Go to **Settings → Floating overlay → turn on**, allow "Display over other apps", then switch to the game.

| Minimap button | Action |
| --- | --- |
| ✥ | Drag; tap to collapse into an icon |
| ☰ | Open the full menu |
| ◎ | Follow Link |
| S / M / L | Minimap size |
| 🔒 | Touch lock (touches pass through to the game) |
| ◐ | Opacity |

## Troubleshooting

| Problem | Try |
| --- | --- |
| Map stays "Offline" | Check that sharing is on, Recomp is in front, and the code is correct |
| Wrong code | Clear BOTW Map's app data and enter it again (saved progress is deleted too) |
| "Port 8766 sedang dipakai" (port in use) | Close the other app using it (for example a server in Termux) |
| Overlay stops by itself | Exclude BOTW Map from battery saving |

## Build it yourself

The APK is built with GitHub Actions (`.github/workflows/build-apk.yml`).

1. Fork this repo.
2. Create your own keystore and add the Secrets `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
3. **Actions → Build APK → Run workflow**.
4. Download the `apk` artifact, extract, install.

If the APK refuses to install over an old version (different key), uninstall first. App data will be deleted.

## How it works

```
Recomp (127.0.0.1:18880) → server in the APK (127.0.0.1:8766) → map in a WebView
```

The servers only listen on the phone itself. Map coordinates: `mx = x*2 + 12000`, `my = z*2 + 10000`.

| Folder | Contents |
| --- | --- |
| `app/` | Web map (HTML, JS, CSS, data, tiles) |
| `apk/` | Android project (Kotlin) |
| `scripts/` | Tile packing tools |

## Credits and license

Original map, data and base code: © 2026 **yalincc**. Android port and Indonesian translation: **jvrs-0**. Code is MIT licensed, see [LICENSE](LICENSE).

Unofficial fan project, not affiliated with Nintendo. Game content and assets belong to Nintendo and are not covered by this project's MIT license.
