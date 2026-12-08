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
  - Import custom rootfs archives from local storage (`.tar.gz`, `.tar.xz`, `.tar.bz2`, `.tar`) or a custom URL, including a pure-Java XZ streaming fallback piped into root `tar`.
  - Automatically configures DNS (`/etc/resolv.conf`), `/etc/hosts`, hostname, Android networking groups (`aid_inet`, `aid_net_raw`), and APT sandbox settings.

- **Required 6-Partition Mount Management**
  - Dedicated management and live `/proc/mounts` verification for all required chroot mounts:
    - `/dev` (bind)
    - `/dev/pts` (`devpts` / bind fallback)
    - `/proc` (`proc`)
    - `/sys` (`sysfs`)
    - `/system` (bind)
    - `/sdcard` (bind `/storage/emulated/0`)
  - Smart single **Mount / Unmount Partitions** toggle button plus individual per-partition switches.
  - Pre-launch mount verification before entering chroot, and safe unmount verification before deleting any distro so `/sdcard` and `/system` are never touched.
  - Real-time RootFS disk usage calculation (computed asynchronously without crossing mounted partitions), `/data` free space bar, DNS & default shell configuration, and active chroot PID monitoring.

- **Native PTY Multi-Tab Terminal**
  - Native C JNI PTY engine (`libchlinuxpty.so` using `/dev/ptmx`, `fork`, `setsid`, `TIOCSCTTY`, `TIOCSWINSZ`).
  - Run-batched VT100/ANSI/xterm-256color & truecolor Canvas renderer with alternate screen buffer (`nano`, `vim`, `htop`, `apt`) and scrollback history.
  - **Chrome-Android-style Multi-Session Tab Bar** with `+` new tab, inline close (`×`), and a `[ N ]` **Tab Switcher Grid** showing live previews of open sessions.
  - **Automatic tab close** when a shell exits (`exit` / `Ctrl+D` / notification `Exit`).
  - **Termux-style 7×2 Extra Keys bar** (swipeable 2nd page, long-press secondary keys, hold-to-repeat arrows & `PGUP`/`PGDN`).
  - **Interactive Text Selection** (long-press or menu `Select Text` with draggable teardrop handles and floating `Copy` / `Select All` / `Paste` action bar).
  - **Auto-saved pinch-to-zoom** font size persistence.

- **Per-Session Foreground Notifications**
  - Each active chroot session creates its own persistent notification with quick actions:
    - **Acquire / Release WakeLock** (`PARTIAL_WAKE_LOCK` tracked per session)
    - **Exit** (terminates that specific session and removes its notification)
  - Tapping a notification opens directly to that exact session tab.

- **AOSP Material 3 & Monet Adaptive Icon**
  - Follows system Light/Dark mode and Material You Dynamic Color automatically.
  - Minimalist `CH_` adaptive icon (white on black default) with `<monochrome>` support for Android 13+ Monet Themed Icons.

---

## Requirements

- **Architecture:** `arm64-v8a` (`aarch64`)
- **Android Version:** Android 8.0+ (API 26+; Dynamic Color / Monet on Android 12+ / API 31+)
- **Root Access:** Magisk, KernelSU, APatch, or SuperSU

---

## Project Structure

```text
ChLinux/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── cpp/chlinuxpty.c                 # Native Linux PTY JNI wrapper
│       ├── jniLibs/arm64-v8a/               # Compiled libchlinuxpty.so
│       ├── res/                             # AOSP themes & CH_ Monet adaptive icon
│       └── java/com/chlinux/app/
│           ├── MainActivity.kt              # Navigation, Splash & notification routing
│           ├── root/RootManager.kt          # Root verification & persistent su shell
│           ├── distro/
│           │   ├── DistroModels.kt          # Catalog, mount partitions & data models
│           │   └── ChrootManager.kt         # Installer, mount manager & inspection
│           ├── jni/NativePty.kt             # JNI bindings for libchlinuxpty.so
│           ├── terminal/
│           │   ├── TerminalColors.kt        # ANSI 16 / 256 / Truecolor palette
│           │   ├── TerminalBuffer.kt        # Scrollback, cursor-preserving resize & text extraction
│           │   ├── TerminalEmulator.kt      # VT100 / xterm escape sequence parser
│           │   ├── PtySession.kt            # Chroot PTY lifecycle & non-blocking exit handling
│           │   ├── ChrootSessionManager.kt  # Multi-session tab registry
│           │   ├── TerminalPrefs.kt         # Persistent terminal zoom preferences
│           │   └── TerminalCanvasView.kt    # Run-batched Canvas view, selection & gestures
│           ├── service/
│           │   └── ChrootTerminalService.kt # Per-session notifications & WakeLock service
│           └── ui/
│               ├── theme/Theme.kt           # AOSP Material 3 Day/Night + Dynamic Color
│               ├── components/
│               │   └── LoadingComponents.kt # SplashScreen & ProcessingOverlay
│               └── screens/
│                   ├── RootGateScreen.kt
│                   ├── HomeScreen.kt
│                   ├── SetupScreen.kt
│                   ├── DistroDetailScreen.kt
│                   └── TerminalScreen.kt
├── build_native.sh                          # Compiles libchlinuxpty.so with clang (Termux/NDK)
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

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
