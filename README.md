# ChLinux

**ChLinux** is a lightweight, root-powered Linux `chroot` manager and native PTY terminal emulator for Android (ARM64), built with Jetpack Compose and AOSP Material 3 (Dynamic Color / Monet).

Created by **Dx4Grey**.

---

## Features

- **Root Verification Gate**
  - Requires root access (`uid=0`) and supports **Magisk**, **KernelSU**, **APatch**, and **SuperSU**.
  - Uses a persistent root shell session and batched commands for fast startup and responsive navigation.

- **Linux Distro Catalog & Custom RootFS Import**
  - Install ARM64 Linux rootfs distributions directly into `/data/local/chlinux/<id>`:
    - Alpine Linux (latest stable)
    - Ubuntu 24.04 LTS (Noble)
    - Debian 12 (Bookworm) & Debian 13 (Trixie)
    - Kali Linux (Minimal ARM64)
    - Arch Linux ARM
    - Void Linux
  - Import custom rootfs archives directly via the **Android Storage File Picker** (`Browse File from Storage`), a local path (`.tar.gz`, `.tar.xz`, `.tar.zst`, `.tar.bz2`, `.tar`), or a custom URL, with built-in native Zstandard (`zstd-jni`) and pure-Java XZ streaming piped into root `tar`.
  - Automatically configures DNS (`/etc/resolv.conf`), `/etc/hosts`, hostname, Android networking groups (`aid_inet`, `aid_net_raw`), and APT sandbox settings.

- **Required 7-Partition Mount & Distro Management**
  - Dedicated management and live `/proc/mounts` verification in the global mount namespace (`su --mount-master`) for all 7 required chroot mounts:
    - `/dev` (bind, `rslave`)
    - `/dev/pts` (`devpts` / bind fallback)
    - `/dev/shm` (`tmpfs`, POSIX shared memory)
    - `/proc` (`proc`)
    - `/sys` (`sysfs`)
    - `/system` (bind, `rslave`)
    - `/sdcard` (bind `/storage/emulated/0`, `rslave`)
  - **Custom Bind Mounts (with Read-Only `ro` option):** Add and toggle extra host-to-chroot bind mounts (e.g., USB OTG or `/data/local/tmp`), optionally mounted read-only.
  - **Rename, Clone & Backup Distro (`.tar.zst`):** Edit distro name & badge anytime, clone an existing rootfs safely, or export compressed `.tar.zst` backups to `/sdcard/Download/`.
  - **Custom Environment Variables:** Configure per-distro variables (e.g., `TZ`, `DISPLAY`, `PULSE_SERVER`, `HTTP_PROXY`) exported automatically on chroot login and startup scripts.
  - **Dedicated Home VNC Tab & Active VNC Sessions:**
    - Separate **Distros** & **VNC** bottom navigation tabs on Home with a live badge counter for running VNC servers.
    - **Active VNC Sessions List:** View all running VNC desktops (`LIVE :1`, resolution, port, address) with 1-tap **Open Desktop**, **Stop**, external `vnc://` launch, and **+ Custom VNC** connection to any remote host.
    - **Built-in Fullscreen RFB 3.8 VNC Viewer** (`ZRLE`, `Zlib`, `CopyRect`, `Raw`, `DesktopSize`, VNC DES Auth, bidirectional clipboard) with true immersive edge-to-edge fullscreen, **draggable floating control bubble**, **Trackpad & Direct Touch** modes, pinch-to-zoom, 2-finger scroll/right-click, Landscape/Portrait toggle, and floating Desktop Extra Keys (`ESC`, `TAB`, `CTRL`, `ALT`, `WIN`, `F1–F11`).
    - **Built-in Native VNC Audio (Zero Termux Needed):** Streams chroot PulseAudio (`module-simple-protocol-tcp`, 44.1 kHz stereo 16-bit PCM) directly into Android's low-latency `AudioTrack` inside the VNC viewer, with 1-tap **Mute/Unmute**, automatic PulseAudio lifecycle, and a 1-tap **Audio** installer button on existing distros.
    - **One-Tap Desktop & VNC Setup Wizard:** Installs TigerVNC + **XFCE4**, **LXQt**, or **Openbox** + **PulseAudio** live in a terminal tab and configures `~/.vnc/xstartup`, `~/.vnc/passwd`, and PulseAudio automatically.
    - **Per-Distro VNC Settings & Termux-X11 Bridge:** Configure resolution (`720p`, `900p`, `1080p`, `Auto Screen`), display number, password, and Localhost vs LAN access, plus **Termux-X11** bridge setup.
  - **Listening TCP Ports Viewer:** Live chroot listening TCP ports with tap-to-copy `IP:PORT`.
  - **Android Share Sheet -> Save to Chroot:** Share files or text from any Android app directly into a chosen distro folder.
  - **Custom Login User (Non-Root):** Choose any Linux user from `/etc/passwd` or create a new non-root user directly from Distro Detail.
  - **Startup Script & Local IP:** Configure custom startup commands (e.g., `sshd`, `cron`) with optional auto-run on mount, plus live local IP display for SSH access.
  - **Auto-Mount on Boot (Optional):** Per-distro toggle to automatically mount chroot partitions (and trigger startup scripts if enabled) when Android boots.
  - **Pin Distro to Home Screen:** Create native Android launcher shortcuts for any distro that automatically mount partitions and open straight into its terminal.
  - Smart single **Mount / Unmount Partitions** toggle button plus individual per-partition switches, pre-launch mount verification, and safe unmount verification before deleting any distro.

- **Native PTY Multi-Tab Terminal**
  - Native C JNI PTY engine (`libchlinuxpty.so` using `/dev/ptmx`, `fork`, `setsid`, `TIOCSCTTY`, `TIOCSWINSZ`).
  - Run-batched VT100/ANSI/xterm-256color & truecolor Canvas renderer with alternate screen buffer (`nano`, `vim`, `htop`, `apt`) and scrollback history.
  - **Chrome-Android-style Multi-Session Tab Bar** with `+` new tab, inline close (`×`), and a `[ N ]` **Tab Switcher Grid** showing live previews of open sessions.
  - **Automatic tab close** when a shell exits (`exit` / `Ctrl+D` / notification `Exit`).
  - **Termux-style 7×2 Extra Keys bar** (swipeable 2nd page, long-press secondary keys, hold-to-repeat arrows & `PGUP`/`PGDN`).
  - **Interactive Text Selection** (long-press or menu `Select Text` with draggable teardrop handles and floating `Copy` / `Select All` / `Paste` action bar).
  - **Command Snippets / Quick Macros:** One-tap reusable terminal commands with custom creation, deletion, and optional auto-Enter execution.
  - **Terminal Color Schemes, Scrollback Search & Log Export:** Choose from 7 color schemes (*ChLinux Dark*, *Tokyo Night*, *Catppuccin*, *Dracula*, *Gruvbox*, *Nord*, *One Dark*), search across scrollback output, export full terminal logs to `.txt`, and toggle extra-key & bell haptics.
  - **Auto-saved pinch-to-zoom** font size persistence with full soft-wrap text reflow.

- **Per-Session Foreground Notifications**
  - Each active chroot session creates its own persistent notification with quick actions:
    - **Acquire / Release WakeLock** (`PARTIAL_WAKE_LOCK` tracked per session)
    - **Exit** (terminates that specific session and removes its notification)
  - Tapping a notification opens directly to that exact session tab.

- **Home Dashboard & Global Settings**
  - **Quick Actions on Distro Cards:** One-tap **Mount / Unmount** toggle and direct **Open Terminal** launch (auto-mounts missing partitions first) right from the Home screen, with `PTY` session count and `BOOT` badges.
  - **Active Sessions Banner & Unmount All:** Live overview of running PTY sessions with **Resume** and **Close All**, plus one-tap **Unmount All** for mounted distros.
  - **Host System Resource Monitor:** Live RAM usage, `/data` free storage, and tap-to-copy Local IP address.
  - **Pull-to-Refresh, Quick Filter & Android Host Root Shell:** Pull down to refresh stats, filter distros instantly, or open a direct Android `su` root shell tab from the top bar.
  - **Dedicated Settings Page & Automatic Update Checker:** Full-page Material 3 Settings screen for live App Theme switching (**System / Light / Dark / AMOLED Black**), default terminal font size, 7 color schemes, cursor style (**Block / Underline / Bar**), **Keep Screen On**, Extra Keys & Bell haptics, and automatic GitHub Release update prompt on Home when a newer version is available.

- **AOSP Material 3 & Monet Adaptive Icon**
  - Follows system Light/Dark mode and Material You Dynamic Color automatically.
  - Minimalist `CH_` adaptive icon (white on black default) with `<monochrome>` support for Android 13+ Monet Themed Icons.

---

## Requirements

- **Architecture:** `arm64-v8a` (`aarch64`)
- **Android Version:** Android 8.0+ (API 26+; Dynamic Color / Monet on Android 12+ / API 31+)
- **Root Access:** Magisk, KernelSU, APatch, or SuperSU

---

## Building from Source

### Prerequisites
- JDK 17+
- Android SDK Platform 34 (`compileSdk = 34`, `targetSdk = 34`)
- Create `local.properties` in the project root pointing to your Android SDK:
  ```properties
  sdk.dir=/path/to/your/android-sdk
  ```

### Build Native PTY Library (Optional)
A prebuilt 16 KB page-aligned `arm64-v8a` binary is included at `app/src/main/jniLibs/arm64-v8a/libchlinuxpty.so`. To rebuild it from `app/src/main/cpp/chlinuxpty.c` (e.g., on-device in Termux with `clang` and OpenJDK):

```bash
bash build_native.sh
```

### Build APK
> **Note:** On non-Termux desktop environments, remove the `android.aapt2override` and `android.aapt2FromMavenOverride` lines in `gradle.properties`.

```bash
./gradlew assembleRelease
```

The compiled APK will be generated at:
```text
app/build/outputs/apk/release/app-release.apk
```

---

## Safety Notes

- Never manually delete a chroot directory under `/data/local/chlinux/` while `/sdcard`, `/system`, or `/dev` is still bind-mounted. Always unmount first via ChLinux.
- When using **KernelSU**, grant Superuser access to `com.chlinux.app` in KernelSU Manager before launching.

---

## Author

Created by **Dx4Grey**.
