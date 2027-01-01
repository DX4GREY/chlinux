package com.chlinux.app.distro

sealed class DownloadSource {
    data class DirectUrl(val url: String) : DownloadSource()
    data class AlpineLatest(val fallbackUrl: String) : DownloadSource()
    data class UbuntuBaseLatest(val releaseDirUrl: String, val fallbackUrl: String) : DownloadSource()
    data class LxcLatest(val baseDirUrl: String) : DownloadSource()
    data class VoidLatest(val baseDirUrl: String, val fallbackUrl: String) : DownloadSource()
}

data class DistroCatalogItem(
    val id: String,
    val name: String,
    val version: String,
    val tagline: String,
    val description: String,
    val approxDownloadSize: String,
    val packageManager: String,
    val defaultShell: String,
    val badgeText: String,
    val accentColorHex: Long,
    val downloadSource: DownloadSource,
    val recommended: Boolean = false
)

data class CustomMount(
    val id: String,
    val hostSource: String,
    val chrootTarget: String, // Relative to rootfs, e.g. "mnt/usb" (displayed as "/mnt/usb")
    val readOnly: Boolean = false
) {
    val displayTarget: String
        get() = "/" + chrootTarget.trimStart('/')
}

data class ListeningPort(
    val port: Int,
    val address: String,
    val processName: String
)

data class VncConfig(
    val displayNumber: Int = 1,
    val resolution: String = "1280x720", // or "auto"
    val depth: Int = 24,
    val localhostOnly: Boolean = true,
    val desktopEnv: String = "xfce4",
    val password: String = "",
    val audioEnabled: Boolean = true
) {
    val port: Int get() = 5900 + displayNumber.coerceIn(1, 99)
    val audioPort: Int get() = 4711 + displayNumber.coerceIn(1, 99)
}

data class CustomMountStatusItem(
    val mount: CustomMount,
    val fullTargetPath: String,
    val isMounted: Boolean,
    val mountDetail: String = ""
)

data class InstalledDistro(
    val id: String,
    val name: String,
    val distroType: String,
    val version: String,
    val rootfsPath: String,
    val arch: String = "aarch64",
    val defaultShell: String = "/bin/bash",
    val defaultUser: String = "root",
    val packageManager: String = "apt",
    val badgeText: String = "LNX",
    val accentColorHex: Long = 0xFF38BDF8,
    val installedAt: Long = System.currentTimeMillis(),
    val customMounts: List<CustomMount> = emptyList(),
    val customEnvVars: Map<String, String> = emptyMap(),
    val startupScript: String = "",
    val autoRunStartupOnMount: Boolean = false,
    val autoMountOnBoot: Boolean = false,
    val vncConfig: VncConfig = VncConfig(),
    val sshPort: Int = 2222,
    val isHostShell: Boolean = false
) {
    companion object {
        const val HOST_SHELL_ID = "__android_host_root__"

        fun androidHostShell(): InstalledDistro = InstalledDistro(
            id = HOST_SHELL_ID,
            name = "Android Root",
            distroType = "android-host",
            version = "Host",
            rootfsPath = "/",
            arch = "aarch64",
            defaultShell = "/system/bin/sh",
            defaultUser = "root",
            packageManager = "android",
            badgeText = "SU",
            isHostShell = true
        )
    }
}

data class HostSystemStats(
    val ramUsedFormatted: String,
    val ramTotalFormatted: String,
    val ramFraction: Float,
    val storageFreeFormatted: String,
    val storageTotalFormatted: String,
    val storageFraction: Float,
    val localIp: String
)

enum class MountPartition(
    val key: String,
    val displayLabel: String,
    val mountPointRelative: String,
    val fsType: String,
    val sourceLabel: String,
    val description: String
) {
    DEV(
        key = "dev",
        displayLabel = "/dev",
        mountPointRelative = "dev",
        fsType = "bind",
        sourceLabel = "/dev",
        description = "Device nodes & hardware interfaces"
    ),
    DEV_PTS(
        key = "dev/pts",
        displayLabel = "/dev/pts",
        mountPointRelative = "dev/pts",
        fsType = "devpts",
        sourceLabel = "devpts",
        description = "Pseudo-terminal slaves (PTY)"
    ),
    DEV_SHM(
        key = "dev/shm",
        displayLabel = "/dev/shm",
        mountPointRelative = "dev/shm",
        fsType = "tmpfs",
        sourceLabel = "tmpfs",
        description = "POSIX shared memory (tmpfs)"
    ),
    PROC(
        key = "proc",
        displayLabel = "/proc",
        mountPointRelative = "proc",
        fsType = "proc",
        sourceLabel = "proc",
        description = "Kernel & process virtual filesystem"
    ),
    SYS(
        key = "sys",
        displayLabel = "/sys",
        mountPointRelative = "sys",
        fsType = "sysfs",
        sourceLabel = "sysfs",
        description = "Kernel sysfs hardware & driver tree"
    ),
    SYSTEM(
        key = "system",
        displayLabel = "/system",
        mountPointRelative = "system",
        fsType = "bind",
        sourceLabel = "/system",
        description = "Android /system partition (bind)"
    ),
    SDCARD(
        key = "sdcard",
        displayLabel = "/sdcard",
        mountPointRelative = "sdcard",
        fsType = "bind",
        sourceLabel = "/storage/emulated/0",
        description = "Android shared internal storage"
    );

    companion object {
        val mountOrder: List<MountPartition> = listOf(DEV, DEV_PTS, DEV_SHM, PROC, SYS, SYSTEM, SDCARD)
        val unmountOrder: List<MountPartition> = listOf(SDCARD, SYSTEM, SYS, PROC, DEV_SHM, DEV_PTS, DEV)
    }
}

data class MountStatusItem(
    val partition: MountPartition,
    val targetPath: String,
    val isMounted: Boolean,
    val mountDetail: String = ""
)

data class DistroOverviewItem(
    val distro: InstalledDistro,
    val mountedCount: Int,
    val totalMounts: Int = MountPartition.mountOrder.size,
    val sizeFormatted: String = "—",
    val activeSession: Boolean = false,
    val vncRunning: Boolean = false,
    val vncInstalled: Boolean = false,
    val pulseInstalled: Boolean = false
) {
    val isFullyMounted: Boolean get() = mountedCount == totalMounts
}

data class DistroDetails(
    val distro: InstalledDistro,
    val mounts: List<MountStatusItem>,
    val customMounts: List<CustomMountStatusItem>,
    val rootfsSizeBytes: Long,
    val rootfsSizeFormatted: String,
    val dataPartitionUsed: String,
    val dataPartitionFree: String,
    val dataPartitionTotal: String,
    val dataPartitionUsageFraction: Float,
    val osReleasePretty: String,
    val detectedShell: String,
    val availableUsers: List<String>,
    val localIpAddress: String,
    val dnsServers: List<String>,
    val runningPids: List<Int>,
    val listeningPorts: List<ListeningPort> = emptyList(),
    val vncRunning: Boolean = false,
    val vncInstalled: Boolean = false,
    val sshRunning: Boolean = false,
    val sshInstalled: Boolean = false,
    val detectedPackageManager: String = "unknown",
    val rootfsExists: Boolean
) {
    val mountedCount: Int get() = mounts.count { it.isMounted }
    val totalMounts: Int get() = mounts.size
    val isFullyMounted: Boolean get() = mounts.isNotEmpty() && mounts.all { it.isMounted }
}

data class InstallProgress(
    val stage: String,
    val detail: String,
    val progress: Float?,
    val logLines: List<String> = emptyList(),
    val isComplete: Boolean = false,
    val isError: Boolean = false,
    val installedDistro: InstalledDistro? = null,
    val targetName: String = "",
    val isCancelled: Boolean = false
) {
    val isRunning: Boolean get() = !isComplete && !isError && !isCancelled
}

object DistroCatalog {
    val items: List<DistroCatalogItem> = listOf(
        DistroCatalogItem(
            id = "alpine",
            name = "Alpine Linux",
            version = "Latest Stable (ARM64)",
            tagline = "Ultra-lightweight & fast",
            description = "Minimalist Linux built on musl and BusyBox. Tiny ~3.5 MB download, ideal for fast setup and lightweight containers.",
            approxDownloadSize = "~3.5 MB",
            packageManager = "apk",
            defaultShell = "/bin/ash",
            badgeText = "ALP",
            accentColorHex = 0xFF38BDF8,
            downloadSource = DownloadSource.AlpineLatest(
                fallbackUrl = "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/aarch64/alpine-minirootfs-3.21.3-aarch64.tar.gz"
            ),
            recommended = true
        ),
        DistroCatalogItem(
            id = "ubuntu",
            name = "Ubuntu 24.04 LTS",
            version = "24.04 Noble (ARM64)",
            tagline = "Popular, stable & full APT ecosystem",
            description = "Official Ubuntu Base 24.04 LTS for ARM64 with full APT repositories. Great for Python, Node.js, development, and server tools.",
            approxDownloadSize = "~29 MB",
            packageManager = "apt",
            defaultShell = "/bin/bash",
            badgeText = "UBU",
            accentColorHex = 0xFFF97316,
            downloadSource = DownloadSource.UbuntuBaseLatest(
                releaseDirUrl = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/",
                fallbackUrl = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz"
            ),
            recommended = true
        ),
        DistroCatalogItem(
            id = "debian-bookworm",
            name = "Debian 12 Bookworm",
            version = "12 Stable (ARM64)",
            tagline = "Rock-solid universal OS",
            description = "Official Debian 12 Bookworm ARM64 rootfs from LinuxContainers. Clean, stable, and compatible with thousands of APT packages.",
            approxDownloadSize = "~70 MB",
            packageManager = "apt",
            defaultShell = "/bin/bash",
            badgeText = "DEB",
            accentColorHex = 0xFFEC4899,
            downloadSource = DownloadSource.LxcLatest(
                baseDirUrl = "https://images.linuxcontainers.org/images/debian/bookworm/arm64/default/"
            )
        ),
        DistroCatalogItem(
            id = "debian-trixie",
            name = "Debian 13 Trixie",
            version = "13 Testing (ARM64)",
            tagline = "Newer Debian toolchains & packages",
            description = "Debian 13 Trixie ARM64 rootfs featuring up-to-date compilers, libraries, and modern utilities.",
            approxDownloadSize = "~75 MB",
            packageManager = "apt",
            defaultShell = "/bin/bash",
            badgeText = "D13",
            accentColorHex = 0xFFF43F5E,
            downloadSource = DownloadSource.LxcLatest(
                baseDirUrl = "https://images.linuxcontainers.org/images/debian/trixie/arm64/default/"
            )
        ),
        DistroCatalogItem(
            id = "kali",
            name = "Kali Linux",
            version = "Minimal ARM64",
            tagline = "Security & penetration testing",
            description = "Official Kali Linux Minimal ARM64 rootfs. Ready to install Kali metapackages via APT for security auditing and networking.",
            approxDownloadSize = "~120 MB",
            packageManager = "apt",
            defaultShell = "/bin/bash",
            badgeText = "KALI",
            accentColorHex = 0xFF6366F1,
            downloadSource = DownloadSource.DirectUrl(
                url = "https://kali.download/nethunter-images/current/rootfs/kali-nethunter-rootfs-minimal-arm64.tar.xz"
            )
        ),
        DistroCatalogItem(
            id = "arch",
            name = "Arch Linux ARM",
            version = "Rolling (AArch64)",
            tagline = "Rolling release with Pacman",
            description = "Arch Linux ARM (AArch64) with Pacman package manager and bleeding-edge rolling packages.",
            approxDownloadSize = "~450 MB",
            packageManager = "pacman",
            defaultShell = "/bin/bash",
            badgeText = "ARCH",
            accentColorHex = 0xFF06B6D4,
            downloadSource = DownloadSource.DirectUrl(
                url = "http://os.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz"
            )
        ),
        DistroCatalogItem(
            id = "void",
            name = "Void Linux",
            version = "Rolling (AArch64)",
            tagline = "Independent, fast & XBPS",
            description = "Void Linux AArch64 rootfs with the fast XBPS package manager and clean system layout.",
            approxDownloadSize = "~65 MB",
            packageManager = "xbps",
            defaultShell = "/bin/sh",
            badgeText = "VOID",
            accentColorHex = 0xFF22C55E,
            downloadSource = DownloadSource.VoidLatest(
                baseDirUrl = "https://repo-default.voidlinux.org/live/current/",
                fallbackUrl = "https://repo-default.voidlinux.org/live/current/void-aarch64-ROOTFS-20250202.tar.xz"
            )
        )
    )
}
