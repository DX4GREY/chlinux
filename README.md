<div align="center">

<img src="docs/assets/icon.svg" alt="ChLinux Icon" width="88" height="88" />

# ChLinux

Root-powered Linux `chroot` manager, multi-tab native PTY terminal, and built-in fullscreen VNC desktop + audio viewer for Android (`arm64-v8a`).

[![Release](https://img.shields.io/github/v/release/DX4GREY/chlinux?style=for-the-badge&logo=github&color=111111&labelColor=262626)](https://github.com/DX4GREY/chlinux/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/DX4GREY/chlinux/total?style=for-the-badge&color=2563EB&labelColor=262626)](https://github.com/DX4GREY/chlinux/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=262626)](#requirements)
[![ABI](https://img.shields.io/badge/ABI-arm64--v8a-0EA5E9?style=for-the-badge&labelColor=262626)](#requirements)
[![Root](https://img.shields.io/badge/Root-Magisk%20%7C%20KernelSU%20%7C%20APatch-EF4444?style=for-the-badge&labelColor=262626)](#requirements)
[![License](https://img.shields.io/badge/License-MIT-F59E0B?style=for-the-badge&labelColor=262626)](LICENSE)

[Download](https://github.com/DX4GREY/chlinux/releases/latest) · [Screenshots](#screenshots) · [Features](#features) · [Requirements](#requirements) · [Build](#build)

</div>

---

## Screenshots

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="180" alt="Home" /><br /><sub><b>Home</b></sub></td>
    <td align="center"><img src="docs/screenshots/detail.png" width="180" alt="Distro Detail" /><br /><sub><b>Distro &amp; Mounts</b></sub></td>
    <td align="center"><img src="docs/screenshots/terminal.png" width="180" alt="Terminal" /><br /><sub><b>PTY Terminal</b></sub></td>
    <td align="center"><img src="docs/screenshots/vnc.png" width="180" alt="VNC Tab" /><br /><sub><b>VNC Tab</b></sub></td>
    <td align="center"><img src="docs/screenshots/settings.png" width="180" alt="Settings" /><br /><sub><b>Settings</b></sub></td>
  </tr>
</table>
</div>

---

## Features

- **Distro Management:** Built-in ARM64 catalog (Alpine, Ubuntu 24.04, Debian 12/13, Kali Minimal, Arch, Void), File Picker / URL rootfs import (`.tar.gz`, `.tar.xz`, `.tar.zst`, `.tar.bz2`, `.tar`), auto package-manager detection, SSH Server quick manager, 1-tap package cache cleaner, clone, `.tar.zst` backup, non-root users, custom env vars, startup scripts, Home Screen shortcuts, and Android Share-to-Chroot.
- **Root & Mount Engine:** Persistent root shell (`su --mount-master`) supporting Magisk, KernelSU, APatch, and SuperSU; manages `/dev`, `/dev/pts`, `/dev/shm` (`tmpfs`), `/proc`, `/sys`, `/system`, `/sdcard`, automatic `/etc/resolv.conf` repair, custom RW/RO bind mounts, and optional Auto-Mount on Boot.
- **Native Multi-Tab Terminal:** C JNI PTY (`libchlinuxpty.so`), Chrome-style tabs + multi-distro tab picker (long-press `+`) + grid switcher, Android Host Root Shell, 7 color schemes, custom `.ttf`/`.otf` fonts, terminal wallpaper + dimming, line spacing, padding, cursor blink, URL detector ("Open Links"), scrollback search, log export (`.txt`), command snippets, interactive text selection, extra keys presets (Full / Compact / Vim), volume key actions, and per-session WakeLock notifications.
- **Built-in VNC Desktop & Native Audio:** Dedicated Home VNC tab with live Active VNC Sessions list, fullscreen RFB 3.8 viewer (`ZRLE`, `Zlib`, `CopyRect`, `Raw`, DES Auth) with draggable floating menu (adjustable opacity), Trackpad double-tap-hold drag & Drag Lock, Direct Touch, 1-tap XFCE4/LXQt/Openbox setup wizard, zero-Termux PulseAudio-to-`AudioTrack` sound bridge, and Termux-X11 helper.
- **Deep Material 3 Customization & In-App Updates:** Live theme switcher (System / Light / Dark / AMOLED), Dynamic Color (Monet) or 8 custom accent palettes, Card Style, Corner Roundness, UI Text Scale, configurable Home dashboard & navigation bar, Live Terminal Preview, JSON settings backup/restore, Reset to Defaults, and in-app APK auto-updater with SHA-256 verification.

---

## Requirements

| | |
| :--- | :--- |
| **OS** | Android 8.0+ (API 26) |
| **Architecture** | `arm64-v8a` |
| **Root** | Magisk, KernelSU, APatch, or SuperSU |

> On **KernelSU**, grant Superuser access to `com.chlinux.app` before launching. Always unmount partitions before manually deleting any directory under `/data/local/chlinux/`.

---

## Download & Signing Key

Get the latest signed APK from [**GitHub Releases**](https://github.com/DX4GREY/chlinux/releases/latest).

**Release Signing Certificate (SHA-256):**
```text
8D:3F:C6:DC:FB:C2:09:78:9A:F5:4B:95:71:5A:42:5F:4C:CA:73:F2:4B:78:3D:BE:C2:F1:91:F2:AD:9A:53:28
```

---

## Build

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
sed -i '/aapt2override/d;/aapt2FromMavenOverride/d' gradle.properties
./gradlew assembleRelease
```

---

Created by **[Dx4Grey](https://github.com/DX4GREY)** · Licensed under the [MIT License](LICENSE).
