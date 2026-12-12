<div align="center">

<img src="docs/assets/icon.svg" alt="ChLinux Icon" width="96" height="96" />

# ChLinux

**Root-powered Linux `chroot` manager, native multi-tab PTY terminal, and built-in fullscreen VNC desktop + audio viewer for Android (ARM64).**

[![Latest Release](https://img.shields.io/github/v/release/DX4GREY/chlinux?style=for-the-badge&logo=github&color=111111&labelColor=262626)](https://github.com/DX4GREY/chlinux/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/DX4GREY/chlinux/total?style=for-the-badge&color=2563EB&labelColor=262626)](https://github.com/DX4GREY/chlinux/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=262626)](#requirements)
[![Architecture](https://img.shields.io/badge/ABI-arm64--v8a-0EA5E9?style=for-the-badge&labelColor=262626)](#requirements)
[![Root](https://img.shields.io/badge/Root-Magisk%20%7C%20KernelSU%20%7C%20APatch-EF4444?style=for-the-badge&labelColor=262626)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose%20M3-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=262626)](#build-from-source)

[Download APK](https://github.com/DX4GREY/chlinux/releases/latest) • [Screenshots](#screenshots) • [Features](#features) • [Requirements](#requirements) • [Build](#build-from-source)

</div>

---

## Screenshots

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="185" alt="Home Dashboard" /><br /><sub><b>Home Dashboard</b></sub></td>
    <td align="center"><img src="docs/screenshots/detail.png" width="185" alt="Distro Detail" /><br /><sub><b>Distro & Mounts</b></sub></td>
    <td align="center"><img src="docs/screenshots/terminal.png" width="185" alt="PTY Terminal" /><br /><sub><b>Native PTY Terminal</b></sub></td>
    <td align="center"><img src="docs/screenshots/vnc.png" width="185" alt="VNC Tab" /><br /><sub><b>VNC Desktop Tab</b></sub></td>
    <td align="center"><img src="docs/screenshots/settings.png" width="185" alt="Settings" /><br /><sub><b>Settings</b></sub></td>
  </tr>
</table>
</div>

---

## Features

### 🐧 Distro Catalog & RootFS Management
- **Built-in ARM64 Catalog:** Alpine, Ubuntu 24.04 LTS, Debian 12/13, Kali Minimal, Arch Linux ARM, and Void Linux.
- **Flexible Import:** Import local archives via **Android File Picker**, direct path, or URL (`.tar.gz`, `.tar.xz`, `.tar.zst`, `.tar.bz2`, `.tar`).
- **Full Lifecycle:** Rename & edit badge, clone rootfs, `.tar.zst` backup exporter, non-root user login/creator, custom environment variables, startup scripts, and **Android Share Sheet → Save to Chroot**.
- **Home Screen Shortcuts:** Pin any distro to your Android launcher with automatic mount & direct terminal launch.

### 💽 7-Partition Mount & Root Engine
- **Global Mount Namespace (`su --mount-master`):** Supports **Magisk**, **KernelSU**, **APatch**, and **SuperSU** via a persistent root shell.
- **Required 7 Mounts:** `/dev`, `/dev/pts`, `/dev/shm` (`tmpfs`), `/proc`, `/sys`, `/system`, and `/sdcard` with `--make-rslave` propagation and safe delete protection.
- **Custom Bind Mounts & Boot Mount:** Add extra host folders (with **Read-Only `ro`** option) and toggle per-distro **Auto-Mount on Boot**.

### ⌨️ Native Multi-Tab PTY Terminal
- **C JNI PTY Engine (`libchlinuxpty.so`):** Hardware-accelerated VT100/ANSI/truecolor renderer with alternate screen buffer (`vim`, `htop`, `nano`) and soft-wrap reflow on zoom/resize.
- **Chrome-Style Multi-Tabs:** Inline close, Tab Switcher Grid `[N]`, quick **Android Host Root Shell**, and per-session **WakeLock** notifications.
- **Productivity Tools:** 7 terminal color schemes (*ChLinux Dark, Tokyo Night, Catppuccin, Dracula, Gruvbox, Nord, One Dark*), **Find in Scrollback**, **Save Output (`.txt`)**, **Command Snippets**, interactive text selection, and Termux-style 7×2 extra keys.

### 🖥️ Built-in Fullscreen VNC Desktop & Native Audio
- **Dedicated VNC Tab:** Live **Active VNC Sessions** list with 1-tap open/stop, per-distro VNC controls, and **Custom VNC** connections.
- **Immersive RFB 3.8 Viewer:** Edge-to-edge fullscreen (`ZRLE`, `Zlib`, `CopyRect`, `Raw`, DES Auth, clipboard sync), draggable floating menu bubble, **Trackpad & Direct Touch** modes, Landscape/Portrait toggle, and floating desktop keys.
- **Zero-Termux Built-in Audio:** Streams chroot PulseAudio (`module-simple-protocol-tcp`, 44.1 kHz stereo PCM) straight to Android `AudioTrack` with instant Mute/Unmute.
- **1-Tap Desktop Setup Wizard:** Installs TigerVNC + **XFCE4 / LXQt / Openbox** + **PulseAudio** and configures `~/.vnc/xstartup`, plus **Termux-X11** bridge & external `vnc://` launcher.

### 🎨 Material You & Updates
- **AOSP Material 3:** Live theme switcher (**System / Light / Dark / AMOLED Black**), Dynamic Color (Monet), and `CH_` monochrome adaptive icon.
- **Live Host Monitor & Auto-Update:** Real-time RAM, `/data` free storage, tap-to-copy Local IP, listening TCP ports viewer, and automatic GitHub Release update dialog on Home.

---

## Requirements

| Component | Requirement |
| :--- | :--- |
| **Android** | Android 8.0+ (API 26) — Material You Dynamic Color on Android 12+ |
| **Architecture** | `arm64-v8a` (`aarch64`) |
| **Root Access** | Magisk, KernelSU, APatch, or SuperSU |

> **KernelSU note:** Grant Superuser access to `com.chlinux.app` in KernelSU Manager before launching.

---

## Download & Verification

Download the latest signed APK from [**GitHub Releases**](https://github.com/DX4GREY/chlinux/releases/latest).

**Official Release Signing Certificate (SHA-256):**
```text
8D:3F:C6:DC:FB:C2:09:78:9A:F5:4B:95:71:5A:42:5F:4C:CA:73:F2:4B:78:3D:BE:C2:F1:91:F2:AD:9A:53:28
```

---

## Build from Source

```bash
# 1. Point local.properties to Android SDK 34
echo "sdk.dir=/path/to/android-sdk" > local.properties

# 2. (Desktop Linux/macOS) Remove Termux aapt2 override lines from gradle.properties
sed -i '/aapt2override/d;/aapt2FromMavenOverride/d' gradle.properties

# 3. Build Release APK (prebuilt 16KB-aligned libchlinuxpty.so is included)
./gradlew assembleRelease
```

Optional: rebuild `libchlinuxpty.so` from `app/src/main/cpp/chlinuxpty.c` using `bash build_native.sh`.

---

## Safety & Author

- Always unmount partitions inside ChLinux before manually removing any folder under `/data/local/chlinux/`.
- Created by **[Dx4Grey](https://github.com/DX4GREY)**.
