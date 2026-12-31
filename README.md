# Modern Termux Advanced

[![Release](https://img.shields.io/github/v/release/Furkan00487/modern-termux-advanced?label=release&color=00E5FF)](https://github.com/Furkan00487/modern-termux-advanced/releases/latest)
[![Release Build](https://github.com/Furkan00487/modern-termux-advanced/actions/workflows/release_build.yml/badge.svg)](https://github.com/Furkan00487/modern-termux-advanced/actions/workflows/release_build.yml)
[![Unit tests](https://github.com/Furkan00487/modern-termux-advanced/actions/workflows/run_tests.yml/badge.svg)](https://github.com/Furkan00487/modern-termux-advanced/actions/workflows/run_tests.yml)
[![License: GPL-3.0-only](https://img.shields.io/badge/license-GPL--3.0--only-blue.svg)](LICENSE)

🌐 **[English](README.md)** | **[Türkçe](README.tr.md)**

---

**Modern Termux** is a fork of the [Termux](https://github.com/termux/termux-app) Android terminal emulator and Linux environment. It ships with integrated X11 graphical support, event-driven lifecycle management, drawer navigation shortcuts, audio and microphone support, and signed release builds.

> This project is a fork of [termux/termux-app](https://github.com/termux/termux-app). The terminal emulation engine, Linux shell environment, and package repository ecosystem originate from the upstream Termux project and its contributors.

---

## Contents

- [Why Modern Termux?](#why-modern-termux)
- [Key Features](#key-features)
- [Quickstart: Graphical Desktop (X11)](#quickstart-graphical-desktop-x11)
- [Audio & Microphone Setup](#audio--microphone-setup)
- [UI & Navigation Drawer Shortcuts](#ui--navigation-drawer-shortcuts)
- [Built-in CLI Utilities](#built-in-cli-utilities)
- [Installation](#installation)
- [Verifying a Download](#verifying-a-download)
- [Upgrading and Uninstalling](#upgrading-and-uninstalling)
- [Building from Source](#building-from-source)
- [Debugging](#debugging)
- [Contributing](#contributing)
- [Upstream Resources](#upstream-resources)
- [License](#license)

---

## Why Modern Termux?

| Capability / Feature | Upstream Termux | Modern Termux |
| :--- | :--- | :--- |
| **X11 Graphical Support** | Requires installing a separate third-party Termux:X11 APK | Integrated `:x11` engine inside the same app |
| **Status Bar Icon** | Static terminal icon (`>_`) | Dynamic status icon: switches to `X_` in graphical mode and returns to `>_` |
| **Battery & CPU Efficiency** | Wakes CPU every 200 ms via `serverWatchdog` loop | Event-driven: polling loop removed; updates follow activity resume/pause |
| **X11 Navigation & Config** | Manual switching, separate app preference menu | Drawer quick-switch button + long-press for settings |
| **X11 Virtual Keyboard** | Extra-keys bar is only On/Off | 3-mode control (`On` / `Floating keyboard button only` / `Off`) with a draggable position-saving button |
| **Keyboard Layouts (XKB)** | Requires external repository setup or manual packaging | Bundled XKB archive (`xkb.zip`) auto-extracted on launch |
| **Microphone & Audio** | Manual permission debugging, external script hunting | `RECORD_AUDIO` permission + `termux-setup-microphone` |
| **UI Theme & Accent** | Default dark grey/black scheme | Neon Cyan (`#00E5FF`) accent theme and custom icons |
| **Release Signing** | GitHub releases use a public test key; F-Droid uses its own key | Signed in GitHub Actions with a private release key (v2, v3 & v3.2) |
| **Welcome Banner (MOTD)** | English default | Turkish and English MOTD |

---

## Key Features

- **Integrated X11 display server:** The Termux:X11 display server (`xserver 26.1.0`) is built into the application package, with no separate companion APK required.
- **GPU hardware acceleration:** Built-in hardware acceleration preference enabled by default, supporting X11 DRI3/Present `AHardwareBuffer` zero-copy buffer import (`ABGR8888`/`ARGB8888`, modifiers `1255` and `1257`) for direct Mali/Adreno Vulkan clients, vendor-aware Mesa Zink OpenGL bridging, opt-in `-glamor` or experimental `-glamor-extra` mode (both disabled by default; mutually exclusive), and `TX11_RGBA_BACKING=1` for RGBA backing pixmaps (`0` or empty disables it).
- **D-Bus ScreenSaver inhibit bridge:** When `DBUS_SESSION_BUS_ADDRESS` is set on the server process, `org.freedesktop.ScreenSaver` (`Inhibit`, `UnInhibit`, `SimulateUserActivity`) keeps the screen awake. Passing `-enable-gnome-inhibit` (disabled by default) also handles `org.gnome.SessionManager` (`Inhibit`, `Uninhibit`, `IsInhibited`) for suspend (`4`) and idle (`8`) flags without replacing an existing session manager.
- **X11 bell preference (`bellBehaviour`):** Disabled by default (`off`). Set it under **X11 Preferences -> Other -> X11 bell** to `vibrate` (falls back to beep if vibration is unavailable) or `beep`.
- **Dynamic status bar icon:** The persistent foreground notification icon dynamically reflects current activity: Neon Cyan `X_` while the X11 screen is active, and `>_` when in terminal sessions.
- **Draggable X11 floating keyboard button & IME-linked bar:** Under **Additional key bar** (`additionalKbdMode`), selecting **Floating keyboard button only** replaces the extra-keys bar with a circular button that toggles the soft keyboard on tap and saves its dragged position proportionally across orientation and resolution changes. On Android 11+, the extra-keys bar can also hide automatically when the soft keyboard is closed.
- **Terminal `scroll-lock-default` property:** Set `scroll-lock-default=true` in `~/.termux/termux.properties` (default: `false`) to start new terminal sessions with `SCROLL` lock enabled.
- **Event-driven lifecycle:** The 200 ms `serverWatchdog` polling thread has been removed. State updates hook into `onActivityResumed` and `onActivityPaused`.
- **Audio and microphone ready:** Includes the Android `RECORD_AUDIO` permission out of the box and bundles `termux-setup-microphone` to request runtime audio permissions.
- **Pre-bundled XKB configuration:** Keyboard layouts are packed directly in the app assets and auto-installed into `$PREFIX/share/`, preventing `xkbcomp` missing errors.
- **Signed single-asset releases:** Release workflows produce a signed APK (`arm64-v8a`) verified with APK Signature Scheme v2, v3, and v3.2.

---

## Quickstart: Graphical Desktop (X11)

Modern Termux lets you launch full desktop environments (such as XFCE4) directly.

### 1. Install a Desktop Environment

Open Modern Termux and run:

```bash
pkg update
pkg install xfce4 xfce4-terminal
```

### 2. Start the Integrated X11 Server

Launch the display server in the background:

```bash
termux-x11 :0 &
```

### 3. Launch the Desktop Session

Export the display variable and start XFCE:

```bash
export DISPLAY=:0
startxfce4 &
```

### 4. Switch to the Graphical Screen

- Swipe from the left edge of the screen to open the **Navigation Drawer**.
- Tap the **X11 icon** (`X_`) to switch directly to your desktop workspace.

---

## Audio & Microphone Setup

Modern Termux includes native Android microphone support (`RECORD_AUDIO`). You can configure full duplex audio (playback and recording) using PulseAudio and ALSA.

### 1. Grant Microphone Permission

Run the bundled microphone helper script:

```bash
termux-setup-microphone
```

A system dialog will prompt you to grant microphone access to Modern Termux. Tap **Allow** (While using the app).

### 2. Install Audio Packages

```bash
pkg install pulseaudio alsa-utils
```

### 3. Start PulseAudio with OpenSL ES Support

To enable audio playback and recording for both terminal CLI and graphical X11 apps, start PulseAudio with OpenSL ES sink and source modules:

```bash
pulseaudio --start \
    --load="module-native-protocol-tcp auth-ip-acl=127.0.0.1 auth-anonymous=1" \
    --load="module-sles-sink" \
    --load="module-sles-source" \
    --exit-idle-time=-1
```

> [!TIP]
> You can add this command to your `~/.bashrc` or X11 startup script (`startxfce4`) to initialize sound automatically whenever you work.

### 4. Test Playback and Recording

- **Test Microphone Recording (ALSA):**
  Record 5 seconds of audio to `test.wav`:
  ```bash
  arecord -D pulse -f cd -d 5 test.wav
  ```
- **Test Audio Playback (ALSA):**
  Play back the recorded audio:
  ```bash
  aplay -D pulse test.wav
  ```
- **PulseAudio Native Tools:**
  You can also record and play using `parec` and `paplay`:
  ```bash
  parec --format=s16le --rate=44100 --channels=2 > mic_sample.raw
  paplay --format=s16le --rate=44100 --channels=2 mic_sample.raw
  ```

---

## UI & Navigation Drawer Shortcuts

The terminal navigation drawer includes dedicated controls for the graphical environment:

- **Open Drawer:** Swipe from the left edge of the terminal or tap the left drawer indicator.
- **X11 Button Tap:** Tapping the Neon Cyan `X_` button immediately brings the X11 desktop activity into the foreground.
- **X11 Button Long-Press:** Long-pressing the `X_` button opens **X11 Preferences** (`LoriePreferences`), allowing you to configure:
  - Display resolution, scaling mode, and DPI.
  - Touch input modes (Trackpad mode, Simulated Touchscreen, or Direct Mouse).
  - Software vs Hardware rendering options.
  - Soft keyboard behaviors, Android 11+ keyboard-linked hiding, and extra key bindings (with a scrollable JSON editor that fits short screens and does not wrap long lines).
  - Tapping a disabled dependent switch scrolls to and highlights the prerequisite setting.
  - Under **Other**, configure **X11 bell** (`bellBehaviour`: `Off`, `Vibrate`, or `Beep`; default `Off`).

---

## Built-in CLI Utilities

Modern Termux installs helper commands directly into `$PREFIX/bin`:

### `termux-x11`
Starts the native Termux:X11 display server daemon using the embedded APK and libraries:
```bash
termux-x11 :0 [options]

# Optional Glamor mode (disabled by default):
termux-x11 :0 -glamor

# Experimental Glamor triple-buffer root ring, flip guard, and shadow refresh
# (cannot be combined with -glamor):
TX11_RGBA_BACKING=1 termux-x11 :0 -glamor-extra

# D-Bus ScreenSaver bridge (wrap with dbus-run-session so
# DBUS_SESSION_BUS_ADDRESS reaches the server process):
dbus-run-session -- termux-x11 :1 -xstartup xfce4-session

# Opt-in org.gnome.SessionManager inhibit bridge (disabled by default):
dbus-run-session -- termux-x11 :1 -enable-gnome-inhibit -xstartup xfce4-session
```

Using `-xstartup "dbus-launch ..."` starts D-Bus in a child process, so its address does not reach the X11 server; wrap `termux-x11` with `dbus-run-session` instead.

### `termux-x11-preference`
Inspect and change X11 settings directly from your terminal or shell scripts:
```bash
# List all configurable preference keys and current values:
termux-x11-preference list

# Change preferences (e.g. resolution scale, fullscreen mode):
termux-x11-preference displayScale:100 fullscreen:true

# Enable X11 bell vibration (off, vibrate, or beep):
termux-x11-preference bellBehaviour:vibrate
```

### `termux-x11-env`
Launch X11 apps with GPU hardware acceleration (Vulkan/Zink bridge):
```bash
# Launch hardware-accelerated Firefox:
termux-x11-env firefox

# Run general 3D/X11 applications on GPU:
termux-x11-env glxgears
```

### `termux-setup-microphone`
Broadcasts the intent request to prompt the Android system for runtime audio recording permission (`android.permission.RECORD_AUDIO`).

### `termux-motd-refresh`
Refreshes and displays the dynamic MOTD banner with live Battery, RAM, and Storage stats if the **Modern Termux:MOTD** companion app is installed. If it is not installed, it prints a colored error explaining how to install it.

---

## Installation

Modern Termux requires **Android 7.0 or later** and currently targets **`arm64-v8a`** architecture.

1. Navigate to the [latest release](https://github.com/Furkan00487/modern-termux-advanced/releases/latest).
2. Download `termux-app-advanced_v<version>-apt-android-7-github-release_arm64-v8a.apk` and its corresponding `termux-app-advanced_v<version>-apt-android-7-github-release_sha256sums.txt` file.
3. [Verify the download integrity](#verifying-a-download), then install the APK on your device.

### Compatibility with Other Termux Builds

Modern Termux is signed with its own dedicated private release key. Android package management prevents installing this build over existing Termux installations signed by F-Droid, upstream GitHub releases, or Google Play (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).

To switch to Modern Termux:
1. [Back up your existing Termux data](https://wiki.termux.com/wiki/Backing_up_Termux) if necessary (save outside `/data/data/com.termux` so uninstalling does not wipe it):
   ```bash
   termux-setup-storage
   tar -zcf /sdcard/termux-backup.tar.gz -C /data/data/com.termux/files ./home ./usr
   ```
2. Uninstall your current Termux app and any installed Termux plugins.
3. Install Modern Termux APK (and optionally restore via `tar -zxf /sdcard/termux-backup.tar.gz -C /data/data/com.termux/files --recursive-unlink --preserve-permissions`).

---

## Verifying a Download

Check the SHA-256 checksum from the directory containing both files:

```bash
sha256sum -c termux-app-advanced_v<version>-apt-android-7-github-release_sha256sums.txt
```

Verify the APK signature with `apksigner` (from the Android SDK build tools or the Termux `apksigner` package):

```bash
apksigner verify --verbose termux-app-advanced_v<version>-apt-android-7-github-release_arm64-v8a.apk
```

The output will confirm validity under **Scheme v2**, **Scheme v3**, and **Scheme v3.2** (hybrid PQC):
```
Verified using v2 scheme (APK Signature Scheme v2): true
Verified using v3 scheme (APK Signature Scheme v3): true
Verified using v3.2 scheme (APK Signature Scheme v3.2): true
```

---

## Upgrading and Uninstalling

- **Upgrading:** Installing a newer release over an existing Modern Termux installation upgrades the app in place and preserves all user files and packages. When `versionCode` increases, Modern Termux displays the "Updating bootstrap packages…" dialog, refreshes helper scripts (`termux-x11`, `termux-setup-microphone`), and updates the MOTD banner.
- **Uninstalling:** Remove Modern Termux from **Android Settings** -> **Apps** -> **Modern Termux** -> **Uninstall**. On Android 10+, system Settings offers to **keep app data** (`android:hasFragileUserData="true"`). Only check this if you plan to reinstall the same signed Modern Termux APK. Leave it unchecked when switching to differently signed Termux builds (e.g., Upstream Termux/F-Droid) or freeing storage, otherwise installation fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. To clear kept data later, either reinstall the same signed Modern Termux APK and uninstall it without checking the box, or run `adb uninstall com.termux`.

---

## Building from Source

You do not need the CI signing secrets to build locally.

### Prerequisites

- **Git**
- **JDK 17** (CI uses Temurin 17; the v3.2 signing step separately uses JDK 25 and `build-tools;37.*`)
- **Android SDK** with `compileSdk` `37` (minor `2`), **NDK `29.0.14206865`**, and **CMake `3.22+`**
- Set `ANDROID_HOME` (or `ANDROID_SDK_ROOT`) in your environment, or add `sdk.dir=/path/to/Android/Sdk` to `local.properties` in the repository root

### Steps

```bash
# Clone the repository with its native X11 submodules
git clone --recurse-submodules https://github.com/Furkan00487/modern-termux-advanced.git
cd modern-termux-advanced

# If you cloned without --recurse-submodules, fetch them now:
git submodule update --init --recursive

# Run unit tests
./gradlew testDebugUnitTest

# Build a debug APK (signed automatically with your local debug key)
./gradlew downloadBootstraps assembleDebug

# Build a release APK
./gradlew downloadBootstraps assembleRelease
```

### Build Outputs and Signing

- **Debug APK:** `app/build/outputs/apk/debug/` (installable directly for testing)
- **Release APK:** `app/build/outputs/apk/release/`
- Release signing in CI uses `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEYSTORE_ALIAS`, `V32_KEYSTORE_BASE64`, `V32_KEYSTORE_PASSWORD`, `LINEAGE_CLASSICAL_BASE64`, and `LINEAGE_PQC_BASE64` secrets (for v2, v3, and v3.2 hybrid PQC signing).
- Without those variables locally, `assembleRelease` produces an unsigned APK. Sign it with your own keystore before installing:
  ```bash
  apksigner sign --ks /path/to/your.jks --out app-signed.apk app/build/outputs/apk/release/<unsigned>.apk
  ```
- A locally signed APK cannot upgrade an official release in place because the signing key differs.

---

## Debugging

Modern Termux follows your device language by default (System default, Turkish, or English can be chosen in Settings). To capture diagnostic logs for troubleshooting:

1. **Open Settings:**
   - Swipe from the left edge of the terminal and tap the gear icon (**Ayarlar** / **Settings**), or
   - Long-press anywhere on the terminal window and choose **Ayarlar** (**Settings**).
2. **Access Log Level:**
   - Tap **Modern Termux**.
   - Tap **Hata Ayıklama** (**Debugging**).
   - Under **Günlük Kaydı (Logging)**, tap **Günlük Düzeyi** (**Log Level**).
3. **Select Verbosity:**
   - Select **Ayrıntılı (Verbose)** or **Hata Ayıklama (Debug)**.
   - Revert back to **Normal** after testing to avoid excessive logging and battery overhead.

View logs from within Termux:
```bash
logcat -d | grep -i "com.termux"
```

Or from a connected PC via ADB:
```bash
adb logcat -s "termux:*"
```

---

## Contributing

- Keep pull requests focused and run `./gradlew testDebugUnitTest` prior to opening a PR.
- Follow [Conventional Commits](https://www.conventionalcommits.org) (e.g. `feat: add dynamic notification icon`, `fix: handle null service instance`).
- When releasing a new version, bump `appVersionCode` (+1 integer) and `appVersionName` (SemVer `major.minor.patch`) in `gradle.properties` (`app/build.gradle.kts` and library modules read these values from there).
- Place shared utilities in `termux-shared` to maintain modular separation.

---

## Upstream Resources

- [Termux Docs](https://termux.dev/docs)
- [Termux Wiki (Deprecated)](https://wiki.termux.com/wiki/)
- [Termux Packages Repository](https://github.com/termux/termux-packages)
- [Termux File System Layout](https://github.com/termux/termux-packages/wiki/Termux-file-system-layout)
- [Running Commands via RUN_COMMAND Intent](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent)

---

## License

Copyright (c) 2026 Furkan00487 (modifications and original contributions). Upstream work is copyright the [Termux](https://github.com/termux/termux-app) contributors.

Modern Termux is licensed under the [GNU General Public License v3.0 only (`GPL-3.0-only`)](LICENSE).
- Modification history, upstream provenance, and Corresponding Source notices (GPLv3 §5(a) & §6) are documented in [`NOTICE`](NOTICE).
- Integrated X11 display server in [`x11/`](x11/NOTICE) is derived from [termux/termux-x11](https://github.com/termux/termux-x11) (`GPL-3.0-only`); see [`x11/NOTICE`](x11/NOTICE) for upstream attribution, modification history, and third-party component notices (including `lorie/shm`).
- Corresponding Source for the GPL-licensed packages inside the bundled Termux bootstrap archives (and `mksh` where bundled) is available from [termux/termux-packages](https://github.com/termux/termux-packages) for the bootstrap release version used at build time (see [`NOTICE`](NOTICE)).
- Upstream terminal emulation libraries from [Terminal Emulator for Android](https://github.com/jackpal/Android-Terminal-Emulator) are licensed under Apache 2.0. See `terminal-view` and `terminal-emulator`.
- Additional notices can be found in `termux-shared/LICENSE.md`.
