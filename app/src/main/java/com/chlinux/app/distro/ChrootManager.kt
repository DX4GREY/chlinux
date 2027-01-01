package com.chlinux.app.distro

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.chlinux.app.root.RootManager
import com.chlinux.app.terminal.TerminalPrefs
import com.github.luben.zstd.ZstdInputStream
import com.github.luben.zstd.ZstdOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object ChrootManager {
    const val BASE_DIR = "/data/local/chlinux"
    private const val METADATA_FILE = "$BASE_DIR/distros.json"

    private val sizeCacheBytes = ConcurrentHashMap<String, Long>()

    private fun sq(path: String): String = RootManager.shellQuote(path)

    suspend fun ensureBaseDir() {
        RootManager.execFast("mkdir -p ${sq(BASE_DIR)} && chmod 755 ${sq(BASE_DIR)}")
    }

    private fun parseDistrosJson(raw: String): List<InstalledDistro> {
        val list = mutableListOf<InstalledDistro>()
        try {
            val arr = JSONArray(raw.trim().ifBlank { "[]" })
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val rootfsPath = obj.optString("rootfsPath").trim()
                if (id.isBlank() || rootfsPath.isBlank()) continue

                val customMounts = mutableListOf<CustomMount>()
                val cmArr = obj.optJSONArray("customMounts")
                if (cmArr != null) {
                    for (j in 0 until cmArr.length()) {
                        val cmObj = cmArr.optJSONObject(j) ?: continue
                        val src = cmObj.optString("hostSource").trim()
                        val tgt = cmObj.optString("chrootTarget").trim().trimStart('/')
                        if (src.isNotBlank() && tgt.isNotBlank()) {
                            customMounts.add(
                                CustomMount(
                                    id = cmObj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                    hostSource = src,
                                    chrootTarget = tgt,
                                    readOnly = cmObj.optBoolean("readOnly", false)
                                )
                            )
                        }
                    }
                }

                val customEnvVars = linkedMapOf<String, String>()
                val envObj = obj.optJSONObject("customEnvVars")
                if (envObj != null) {
                    val keys = envObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next().trim()
                        if (k.isNotEmpty()) {
                            customEnvVars[k] = envObj.optString(k, "")
                        }
                    }
                }

                val vncObj = obj.optJSONObject("vncConfig")
                val vncConfig = if (vncObj != null) {
                    VncConfig(
                        displayNumber = vncObj.optInt("displayNumber", 1).coerceIn(1, 99),
                        resolution = vncObj.optString("resolution", "1280x720").ifBlank { "1280x720" },
                        depth = vncObj.optInt("depth", 24),
                        localhostOnly = vncObj.optBoolean("localhostOnly", true),
                        desktopEnv = vncObj.optString("desktopEnv", "xfce4").ifBlank { "xfce4" },
                        password = vncObj.optString("password", ""),
                        audioEnabled = vncObj.optBoolean("audioEnabled", true)
                    )
                } else {
                    VncConfig()
                }

                list.add(
                    InstalledDistro(
                        id = id,
                        name = obj.optString("name", id),
                        distroType = obj.optString("distroType", "custom"),
                        version = obj.optString("version", "ARM64"),
                        rootfsPath = rootfsPath,
                        arch = obj.optString("arch", "aarch64"),
                        defaultShell = obj.optString("defaultShell", "/bin/sh"),
                        defaultUser = obj.optString("defaultUser", "root").ifBlank { "root" },
                        packageManager = obj.optString("packageManager", "unknown"),
                        badgeText = obj.optString("badgeText", "LNX"),
                        accentColorHex = obj.optLong("accentColorHex", 0xFF38BDF8),
                        installedAt = obj.optLong("installedAt", System.currentTimeMillis()),
                        customMounts = customMounts,
                        customEnvVars = customEnvVars,
                        startupScript = obj.optString("startupScript", ""),
                        autoRunStartupOnMount = obj.optBoolean("autoRunStartupOnMount", false),
                        autoMountOnBoot = obj.optBoolean("autoMountOnBoot", false),
                        vncConfig = vncConfig,
                        sshPort = obj.optInt("sshPort", 2222).coerceIn(1, 65535)
                    )
                )
            }
        } catch (_: Throwable) {
        }
        return list
    }

    suspend fun loadInstalledDistros(): List<InstalledDistro> = withContext(Dispatchers.IO) {
        val res = RootManager.execFast(
            "mkdir -p ${sq(BASE_DIR)} && cat ${sq(METADATA_FILE)} 2>/dev/null || echo '[]'"
        )
        parseDistrosJson(res.stdout)
    }

    suspend fun saveInstalledDistros(distros: List<InstalledDistro>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        for (d in distros) {
            val cmArr = JSONArray()
            for (cm in d.customMounts) {
                cmArr.put(
                    JSONObject().apply {
                        put("id", cm.id)
                        put("hostSource", cm.hostSource)
                        put("chrootTarget", cm.chrootTarget)
                        put("readOnly", cm.readOnly)
                    }
                )
            }
            val envObj = JSONObject()
            for ((k, v) in d.customEnvVars) {
                envObj.put(k, v)
            }
            val vncObj = JSONObject().apply {
                put("displayNumber", d.vncConfig.displayNumber)
                put("resolution", d.vncConfig.resolution)
                put("depth", d.vncConfig.depth)
                put("localhostOnly", d.vncConfig.localhostOnly)
                put("desktopEnv", d.vncConfig.desktopEnv)
                put("password", d.vncConfig.password)
                put("audioEnabled", d.vncConfig.audioEnabled)
            }
            val obj = JSONObject().apply {
                put("id", d.id)
                put("name", d.name)
                put("distroType", d.distroType)
                put("version", d.version)
                put("rootfsPath", d.rootfsPath)
                put("arch", d.arch)
                put("defaultShell", d.defaultShell)
                put("defaultUser", d.defaultUser)
                put("packageManager", d.packageManager)
                put("badgeText", d.badgeText)
                put("accentColorHex", d.accentColorHex)
                put("installedAt", d.installedAt)
                put("customMounts", cmArr)
                put("customEnvVars", envObj)
                put("startupScript", d.startupScript)
                put("autoRunStartupOnMount", d.autoRunStartupOnMount)
                put("autoMountOnBoot", d.autoMountOnBoot)
                put("vncConfig", vncObj)
                put("sshPort", d.sshPort)
            }
            arr.put(obj)
        }
        val json = arr.toString(2)
        val tmpScript = """
            mkdir -p ${sq(BASE_DIR)}
            cat <<'CHLINUX_META_EOF' > ${sq(METADATA_FILE)}
$json
CHLINUX_META_EOF
            chmod 644 ${sq(METADATA_FILE)}
        """.trimIndent()
        RootManager.execFast(tmpScript)
    }

    private suspend fun updateDistroRecord(updated: InstalledDistro): InstalledDistro {
        val all = loadInstalledDistros()
        saveInstalledDistros(all.map { if (it.id == updated.id) updated else it })
        return updated
    }

    fun generateUniqueId(baseName: String, existing: List<InstalledDistro>): String {
        val slug = baseName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "linux" }
        val used = existing.map { it.id }.toSet()
        if (slug !in used) return slug
        var n = 2
        while ("$slug-$n" in used) n++
        return "$slug-$n"
    }

    private fun parseListeningTcpPortsFromProc(raw: String): Set<Int> {
        val ports = mutableSetOf<Int>()
        raw.lineSequence().forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            // Format: sl local_address rem_address st ...
            if (parts.size >= 4 && parts[3].equals("0A", ignoreCase = true)) {
                val portHex = parts[1].substringAfter(':', "")
                val port = portHex.toIntOrNull(16)
                if (port != null && port > 0) ports.add(port)
            }
        }
        return ports
    }

    suspend fun loadDistroOverviewsFast(
        activeSessionDistroIds: Set<String>
    ): List<DistroOverviewItem> = withContext(Dispatchers.IO) {
        val script = """
            mkdir -p ${sq(BASE_DIR)}
            echo "__META_START__"
            cat ${sq(METADATA_FILE)} 2>/dev/null || echo '[]'
            echo "__META_END__"
            echo "__MOUNTS_START__"
            cat /proc/mounts 2>/dev/null
            echo "__MOUNTS_END__"
            echo "__TCP_START__"
            cat /proc/net/tcp /proc/net/tcp6 2>/dev/null
            echo "__TCP_END__"
            echo "__VNC_START__"
            for d in ${sq(BASE_DIR)}/*; do
                [ -d "${'$'}d" ] || continue
                for vb in /usr/bin/Xtigervnc /usr/bin/Xvnc /usr/bin/vncserver /usr/bin/tigervncserver /usr/local/bin/vncserver; do
                    if [ -x "${'$'}d${'$'}vb" ]; then
                        echo "BIN:${'$'}d"
                        break
                    fi
                done
                for pb in /usr/bin/pulseaudio /usr/local/bin/pulseaudio; do
                    if [ -x "${'$'}d${'$'}pb" ]; then
                        echo "PULSE:${'$'}d"
                        break
                    fi
                done
                for lf in "${'$'}d"/tmp/.X*-lock; do
                    if [ -f "${'$'}lf" ]; then
                        echo "LOCK:${'$'}d:${'$'}(basename "${'$'}lf")"
                    fi
                done
            done
            echo "__VNC_END__"
        """.trimIndent()

        val res = RootManager.execFast(script)
        val metaJson = extractSection(res.stdout, "__META_START__", "__META_END__")
        val mountsRaw = extractSection(res.stdout, "__MOUNTS_START__", "__MOUNTS_END__")
        val tcpRaw = extractSection(res.stdout, "__TCP_START__", "__TCP_END__")
        val vncRaw = extractSection(res.stdout, "__VNC_START__", "__VNC_END__")

        val distros = parseDistrosJson(metaJson)
        if (distros.isEmpty()) return@withContext emptyList()
        val mountedMap = parseProcMounts(mountsRaw)
        val listeningPorts = parseListeningTcpPortsFromProc(tcpRaw)

        val vncInstalledPaths = mutableSetOf<String>()
        val pulseInstalledPaths = mutableSetOf<String>()
        val vncLocksByPath = mutableMapOf<String, MutableSet<String>>()
        vncRaw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("BIN:") -> {
                    vncInstalledPaths.add(trimmed.removePrefix("BIN:").trimEnd('/'))
                }
                trimmed.startsWith("PULSE:") -> {
                    pulseInstalledPaths.add(trimmed.removePrefix("PULSE:").trimEnd('/'))
                }
                trimmed.startsWith("LOCK:") -> {
                    val rest = trimmed.removePrefix("LOCK:")
                    val idx = rest.lastIndexOf(':')
                    if (idx > 0) {
                        val path = rest.substring(0, idx).trimEnd('/')
                        val lockName = rest.substring(idx + 1)
                        vncLocksByPath.getOrPut(path) { mutableSetOf() }.add(lockName)
                    }
                }
            }
        }

        distros.map { distro ->
            val statuses = buildMountStatuses(distro, mountedMap)
            val cachedSize = sizeCacheBytes[distro.rootfsPath]
            val cleanRoot = distro.rootfsPath.trimEnd('/')
            val expectedLock = ".X${distro.vncConfig.displayNumber}-lock"
            val portOpen = distro.vncConfig.port in listeningPorts
            val hasLock = vncLocksByPath[cleanRoot]?.contains(expectedLock) == true
            val vncRunning = portOpen && (hasLock || distros.size == 1)

            DistroOverviewItem(
                distro = distro,
                mountedCount = statuses.count { it.isMounted },
                totalMounts = MountPartition.mountOrder.size,
                sizeFormatted = if (cachedSize != null) formatBytes(cachedSize) else "...",
                activeSession = distro.id in activeSessionDistroIds,
                vncRunning = vncRunning,
                vncInstalled = cleanRoot in vncInstalledPaths,
                pulseInstalled = cleanRoot in pulseInstalledPaths
            )
        }
    }

    suspend fun computeDistroSizeBytes(rootfsPath: String, forceRefresh: Boolean = false): Long =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                sizeCacheBytes[rootfsPath]?.let { return@withContext it }
            }
            val root = rootfsPath.trimEnd('/')
            val cmd = """
                if [ ! -d ${sq(root)} ]; then echo 0; exit 0; fi
                TOTAL=0
                for entry in ${sq(root)}/* ${sq(root)}/.[!.]*; do
                    [ -e "${'$'}entry" ] || continue
                    name="$(basename "${'$'}entry")"
                    case "${'$'}name" in
                        dev|proc|sys|system|sdcard) continue ;;
                    esac
                    kb="$(du -skx "${'$'}entry" 2>/dev/null | awk '{print $1}')"
                    if [ -z "${'$'}kb" ]; then
                        kb="$(du -sk "${'$'}entry" 2>/dev/null | awk '{print $1}')"
                    fi
                    if [ -n "${'$'}kb" ]; then
                        TOTAL=$((TOTAL + kb))
                    fi
                done
                echo "${'$'}TOTAL"
            """.trimIndent()
            val res = RootManager.exec(cmd, timeoutMs = 25_000L)
            val kb = res.stdout.trim().lineSequence().lastOrNull()?.trim()?.toLongOrNull() ?: 0L
            val bytes = kb * 1024L
            sizeCacheBytes[rootfsPath] = bytes
            bytes
        }

    fun getCachedSizeBytes(rootfsPath: String): Long? = sizeCacheBytes[rootfsPath]

    suspend fun getMountStatuses(distro: InstalledDistro): List<MountStatusItem> =
        withContext(Dispatchers.IO) {
            val mountsRes = RootManager.execFast("cat /proc/mounts 2>/dev/null")
            val mountedMap = parseProcMounts(mountsRes.stdout)
            buildMountStatuses(distro, mountedMap)
        }

    private fun extractSection(text: String, startMarker: String, endMarker: String): String {
        val start = text.indexOf(startMarker)
        if (start < 0) return ""
        val contentStart = start + startMarker.length
        val end = text.indexOf(endMarker, contentStart)
        if (end < 0) return text.substring(contentStart)
        return text.substring(contentStart, end).trim()
    }

    private fun parseProcMounts(procMountsText: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        procMountsText.lineSequence().forEach { line ->
            val parts = line.trim().split(' ')
            if (parts.size >= 3) {
                val src = parts[0]
                val target = parts[1].replace("\\040", " ").trimEnd('/').ifEmpty { "/" }
                val fsType = parts[2]
                map[target] = "$src ($fsType)"
            }
        }
        return map
    }

    private fun buildMountStatuses(
        distro: InstalledDistro,
        mountedMap: Map<String, String>
    ): List<MountStatusItem> {
        val root = distro.rootfsPath.trimEnd('/')
        return MountPartition.mountOrder.map { part ->
            val target = "$root/${part.mountPointRelative}"
            val detail = mountedMap[target]
            MountStatusItem(
                partition = part,
                targetPath = target,
                isMounted = detail != null,
                mountDetail = detail ?: "Not mounted"
            )
        }
    }

    private fun buildCustomMountStatuses(
        distro: InstalledDistro,
        mountedMap: Map<String, String>
    ): List<CustomMountStatusItem> {
        val root = distro.rootfsPath.trimEnd('/')
        return distro.customMounts.map { cm ->
            val rel = cm.chrootTarget.trimStart('/').trimEnd('/')
            val target = "$root/$rel"
            val detail = mountedMap[target]
            CustomMountStatusItem(
                mount = cm,
                fullTargetPath = target,
                isMounted = detail != null,
                mountDetail = detail ?: "Not mounted"
            )
        }
    }

    private fun pacmanHardeningSnippet(root: String): String {
        val tab = "\t"
        val etcDir = sq("$root/etc")
        val mtabPath = sq("$root/etc/mtab")
        val pacConfPath = sq("$root/etc/pacman.conf")
        return """
            if [ -d $etcDir ] && [ ! -e $mtabPath ] && [ ! -L $mtabPath ]; then
                ln -sf /proc/mounts $mtabPath 2>/dev/null || true
            fi
            PAC_CONF=$pacConfPath
            if [ -f "${'$'}PAC_CONF" ]; then
                NEED_PAC_FIX=0
                HAS_DISABLE=0
                if grep -Eq '^[[:space:]]*DisableSandbox([[:space:]]|#|${'$'})' "${'$'}PAC_CONF" 2>/dev/null; then
                    HAS_DISABLE=1
                else
                    NEED_PAC_FIX=1
                fi
                if grep -Eq '^[[:space:]]*DownloadUser[[:space:]]*=' "${'$'}PAC_CONF" 2>/dev/null; then
                    NEED_PAC_FIX=1
                fi
                if grep -Eq '^[[:space:]]*CheckSpace([[:space:]]|#|${'$'})' "${'$'}PAC_CONF" 2>/dev/null; then
                    NEED_PAC_FIX=1
                fi
                if [ "${'$'}NEED_PAC_FIX" -eq 1 ]; then
                    TMP_PAC="${'$'}PAC_CONF.chlinux.tmp"
                    IN_OPTS=0
                    INSERTED_DISABLE="${'$'}HAS_DISABLE"
                    while IFS= read -r LINE || [ -n "${'$'}LINE" ]; do
                        TRIM="${'$'}LINE"
                        while :; do
                            case "${'$'}TRIM" in
                                " "*) TRIM="${'$'}{TRIM# }" ;;
                                "$tab"*) TRIM="${'$'}{TRIM#$tab}" ;;
                                *) break ;;
                            esac
                        done
                        case "${'$'}TRIM" in
                            "[options]"*)
                                IN_OPTS=1
                                printf '%s\n' "${'$'}LINE"
                                if [ "${'$'}INSERTED_DISABLE" -eq 0 ]; then
                                    printf 'DisableSandbox\n'
                                    INSERTED_DISABLE=1
                                fi
                                ;;
                            "["*)
                                IN_OPTS=0
                                printf '%s\n' "${'$'}LINE"
                                ;;
                            "DownloadUser="*|"DownloadUser "*|"DownloadUser$tab"*)
                                if [ "${'$'}IN_OPTS" -eq 1 ]; then
                                    printf '#%s\n' "${'$'}LINE"
                                else
                                    printf '%s\n' "${'$'}LINE"
                                fi
                                ;;
                            "CheckSpace"|"CheckSpace "*|"CheckSpace$tab"*|"CheckSpace#"*)
                                if [ "${'$'}IN_OPTS" -eq 1 ]; then
                                    printf '#%s\n' "${'$'}LINE"
                                else
                                    printf '%s\n' "${'$'}LINE"
                                fi
                                ;;
                            *)
                                printf '%s\n' "${'$'}LINE"
                                ;;
                        esac
                    done < "${'$'}PAC_CONF" > "${'$'}TMP_PAC"
                    if [ "${'$'}INSERTED_DISABLE" -eq 0 ]; then
                        printf '\n[options]\nDisableSandbox\n' >> "${'$'}TMP_PAC"
                    fi
                    if [ -s "${'$'}TMP_PAC" ]; then
                        mv -f "${'$'}TMP_PAC" "${'$'}PAC_CONF" && chmod 644 "${'$'}PAC_CONF" 2>/dev/null || rm -f "${'$'}TMP_PAC"
                    else
                        rm -f "${'$'}TMP_PAC"
                    fi
                fi
            fi
        """.trimIndent()
    }

    private fun mountSnippetFor(root: String, partition: MountPartition): String {
        val target = "$root/${partition.mountPointRelative}"
        return when (partition) {
            MountPartition.DEV -> """
                mkdir -p ${sq(target)}
                if ! grep -Fq " $target " /proc/mounts; then
                    mount --bind /dev ${sq(target)} || mount -o bind /dev ${sq(target)}
                    mount --make-rslave ${sq(target)} 2>/dev/null || mount --make-private ${sq(target)} 2>/dev/null || true
                fi
            """.trimIndent()

            MountPartition.DEV_PTS -> """
                mkdir -p ${sq(target)}
                if ! grep -Fq " $target " /proc/mounts; then
                    if mount --bind /dev/pts ${sq(target)} || mount -o bind /dev/pts ${sq(target)}; then
                        mount --make-rslave ${sq(target)} 2>/dev/null || mount --make-private ${sq(target)} 2>/dev/null || true
                    else
                        mount -t devpts -o rw,nosuid,noexec,gid=5,mode=620 devpts ${sq(target)} \
                            || mount -t devpts devpts ${sq(target)}
                    fi
                fi
            """.trimIndent()

            MountPartition.DEV_SHM -> """
                mkdir -p ${sq(target)}
                if ! grep -Fq " $target " /proc/mounts; then
                    mount -t tmpfs -o rw,nosuid,nodev,mode=1777 tmpfs ${sq(target)} \
                        || mount -t tmpfs tmpfs ${sq(target)}
                fi
                chmod 1777 ${sq(target)} 2>/dev/null || true
            """.trimIndent()

            MountPartition.PROC -> """
                mkdir -p ${sq(target)}
                if ! grep -Fq " $target " /proc/mounts; then
                    mount -t proc proc ${sq(target)}
                fi
            """.trimIndent()

            MountPartition.SYS -> """
                mkdir -p ${sq(target)}
                if ! grep -Fq " $target " /proc/mounts; then
                    mount -t sysfs sysfs ${sq(target)}
                fi
            """.trimIndent()

            MountPartition.SYSTEM -> """
                mkdir -p ${sq(target)}
                if ! grep -Fq " $target " /proc/mounts; then
                    mount --bind /system ${sq(target)} || mount -o bind /system ${sq(target)}
                    mount --make-rslave ${sq(target)} 2>/dev/null || mount --make-private ${sq(target)} 2>/dev/null || true
                fi
            """.trimIndent()

            MountPartition.SDCARD -> """
                mkdir -p ${sq(target)}
                if ! grep -Fq " $target " /proc/mounts; then
                    SD_SRC="/storage/emulated/0"
                    if [ ! -d "${'$'}SD_SRC" ]; then SD_SRC="/sdcard"; fi
                    mount --bind "${'$'}SD_SRC" ${sq(target)} \
                        || mount -o bind "${'$'}SD_SRC" ${sq(target)} \
                        || mount --bind /sdcard ${sq(target)} \
                        || mount -o bind /sdcard ${sq(target)}
                    mount --make-rslave ${sq(target)} 2>/dev/null || mount --make-private ${sq(target)} 2>/dev/null || true
                fi
            """.trimIndent()
        }
    }

    private fun customMountSnippet(root: String, cm: CustomMount): String {
        val rel = cm.chrootTarget.trimStart('/').trimEnd('/')
        val target = "$root/$rel"
        val src = cm.hostSource.trim()
        val roLine = if (cm.readOnly) {
            "mount -o remount,ro,bind ${sq(target)} 2>/dev/null || mount -o remount,ro ${sq(target)} 2>/dev/null || true"
        } else {
            ""
        }
        return """
            if [ -e ${sq(src)} ]; then
                mkdir -p ${sq(target)}
                if ! grep -Fq " $target " /proc/mounts; then
                    mount --bind ${sq(src)} ${sq(target)} || mount -o bind ${sq(src)} ${sq(target)}
                    $roLine
                    mount --make-rslave ${sq(target)} 2>/dev/null || mount --make-private ${sq(target)} 2>/dev/null || true
                fi
            fi
        """.trimIndent()
    }

    suspend fun mountPartition(distro: InstalledDistro, partition: MountPartition): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val root = distro.rootfsPath.trimEnd('/')
            val cmd = buildString {
                if (partition == MountPartition.DEV_PTS || partition == MountPartition.DEV_SHM) {
                    appendLine(mountSnippetFor(root, MountPartition.DEV))
                }
                appendLine(mountSnippetFor(root, partition))
                appendLine("echo '__MOUNTS_START__'")
                appendLine("cat /proc/mounts 2>/dev/null")
                appendLine("echo '__MOUNTS_END__'")
            }

            val res = RootManager.execFast(cmd)
            val mountedMap = parseProcMounts(extractSection(res.stdout, "__MOUNTS_START__", "__MOUNTS_END__"))
            val after = buildMountStatuses(distro, mountedMap).firstOrNull { it.partition == partition }
            if (after?.isMounted == true) {
                true to "Mounted ${partition.displayLabel}"
            } else {
                false to "Failed to mount ${partition.displayLabel}"
            }
        }

    suspend fun mountCustomMount(distro: InstalledDistro, cm: CustomMount): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val root = distro.rootfsPath.trimEnd('/')
            val rel = cm.chrootTarget.trimStart('/').trimEnd('/')
            val target = "$root/$rel"
            val cmd = buildString {
                appendLine(customMountSnippet(root, cm))
                appendLine("echo '__MOUNTS_START__'")
                appendLine("cat /proc/mounts 2>/dev/null")
                appendLine("echo '__MOUNTS_END__'")
            }
            val res = RootManager.execFast(cmd)
            val mountedMap = parseProcMounts(extractSection(res.stdout, "__MOUNTS_START__", "__MOUNTS_END__"))
            if (mountedMap.containsKey(target)) {
                true to "Mounted ${cm.displayTarget}"
            } else {
                false to "Failed to mount ${cm.hostSource} -> ${cm.displayTarget} (verify host path exists)"
            }
        }

    suspend fun unmountCustomMount(distro: InstalledDistro, cm: CustomMount): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val root = distro.rootfsPath.trimEnd('/')
            val rel = cm.chrootTarget.trimStart('/').trimEnd('/')
            val target = "$root/$rel"
            val cmd = """
                if grep -Fq " $target " /proc/mounts; then
                    umount ${sq(target)} 2>/dev/null || umount -l ${sq(target)} 2>/dev/null
                fi
                echo '__MOUNTS_START__'
                cat /proc/mounts 2>/dev/null
                echo '__MOUNTS_END__'
            """.trimIndent()
            val res = RootManager.execFast(cmd)
            val mountedMap = parseProcMounts(extractSection(res.stdout, "__MOUNTS_START__", "__MOUNTS_END__"))
            if (!mountedMap.containsKey(target)) {
                true to "Unmounted ${cm.displayTarget}"
            } else {
                false to "Failed to unmount ${cm.displayTarget}"
            }
        }

    suspend fun addCustomMount(
        distro: InstalledDistro,
        hostSource: String,
        chrootTarget: String,
        readOnly: Boolean = false
    ): Pair<InstalledDistro, Pair<Boolean, String>> {
        val cleanSrc = hostSource.trim().trimEnd('/').ifEmpty { "/" }
        val cleanTgt = chrootTarget.trim().trimStart('/').trimEnd('/')
        if (cleanSrc.isBlank() || cleanTgt.isBlank()) {
            return distro to (false to "Host path and target path cannot be empty")
        }
        val reserved = setOf("dev", "dev/pts", "dev/shm", "proc", "sys", "system", "sdcard")
        if (cleanTgt in reserved) {
            return distro to (false to "/$cleanTgt is already managed as a required partition")
        }
        val newMount = CustomMount(
            id = UUID.randomUUID().toString().take(8),
            hostSource = cleanSrc,
            chrootTarget = cleanTgt,
            readOnly = readOnly
        )
        val updated = updateDistroRecord(distro.copy(customMounts = distro.customMounts + newMount))
        val modeTag = if (readOnly) " (read-only)" else ""
        return updated to (true to "Added custom mount $cleanSrc -> /$cleanTgt$modeTag")
    }

    suspend fun removeCustomMount(
        distro: InstalledDistro,
        cm: CustomMount
    ): Pair<InstalledDistro, Pair<Boolean, String>> {
        unmountCustomMount(distro, cm)
        val updated = updateDistroRecord(
            distro.copy(customMounts = distro.customMounts.filterNot { it.id == cm.id })
        )
        return updated to (true to "Removed custom mount ${cm.displayTarget}")
    }

    /**
     * Mounts ALL 7 required partitions + custom bind mounts in ONE fast batched root command,
     * then optionally runs the distro's startup script if autoRunStartupOnMount is enabled.
     */
    suspend fun mountAll(distro: InstalledDistro): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val root = distro.rootfsPath.trimEnd('/')
        val defaultDnsLines = TerminalPrefs.cachedDefaultDns
            .split(',', ' ', '\n')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n") { "nameserver $it" }
            .ifBlank { "nameserver 8.8.8.8\nnameserver 1.1.1.1" }

        val script = buildString {
            for (part in MountPartition.mountOrder) {
                appendLine(mountSnippetFor(root, part))
            }
            for (cm in distro.customMounts) {
                appendLine(customMountSnippet(root, cm))
            }
            // Repair broken or empty /etc/resolv.conf and systemd-resolved nsswitch blocker
            appendLine(
                """
                if [ -d ${sq("$root/etc")} ]; then
                    if [ ! -e ${sq("$root/etc/resolv.conf")} ] || [ ! -s ${sq("$root/etc/resolv.conf")} ]; then
                        rm -f ${sq("$root/etc/resolv.conf")}
                        cat <<'CHLINUX_DNS_EOF' > ${sq("$root/etc/resolv.conf")}
$defaultDnsLines
CHLINUX_DNS_EOF
                        chmod 644 ${sq("$root/etc/resolv.conf")}
                    fi
                    if [ -f ${sq("$root/etc/nsswitch.conf")} ] && grep -q 'resolve \[!UNAVAIL=return\]' ${sq("$root/etc/nsswitch.conf")} 2>/dev/null; then
                        sed -i 's/resolve \[!UNAVAIL=return\]//g' ${sq("$root/etc/nsswitch.conf")} 2>/dev/null || true
                    fi
                fi
                """.trimIndent()
            )
            appendLine(pacmanHardeningSnippet(root))
            appendLine("echo '__MOUNTS_START__'")
            appendLine("cat /proc/mounts 2>/dev/null")
            appendLine("echo '__MOUNTS_END__'")
        }
        val res = RootManager.execFast(script)
        val mountedMap = parseProcMounts(extractSection(res.stdout, "__MOUNTS_START__", "__MOUNTS_END__"))
        val statuses = buildMountStatuses(distro, mountedMap)
        val missing = statuses.filterNot { it.isMounted }
        if (missing.isNotEmpty()) {
            return@withContext false to "Failed to mount: ${missing.joinToString(", ") { it.partition.displayLabel }}"
        }

        val customMounted = distro.customMounts.count { cm ->
            mountedMap.containsKey("$root/${cm.chrootTarget.trimStart('/').trimEnd('/')}")
        }
        var msg = if (distro.customMounts.isEmpty()) {
            "All ${MountPartition.mountOrder.size} partitions mounted"
        } else {
            "Mounted ${MountPartition.mountOrder.size}/${MountPartition.mountOrder.size} required + $customMounted/${distro.customMounts.size} custom"
        }

        if (distro.autoRunStartupOnMount && distro.startupScript.isNotBlank()) {
            val (okStart, _) = runStartupScript(distro)
            msg += if (okStart) " • Startup script ran" else " • Startup script finished with error"
        }
        true to msg
    }

    suspend fun unmountPartition(distro: InstalledDistro, partition: MountPartition): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val root = distro.rootfsPath.trimEnd('/')
            val target = "$root/${partition.mountPointRelative}"
            val cmd = buildString {
                if (partition == MountPartition.DEV) {
                    val shmTarget = "$root/${MountPartition.DEV_SHM.mountPointRelative}"
                    val ptsTarget = "$root/${MountPartition.DEV_PTS.mountPointRelative}"
                    appendLine("if grep -Fq \" $shmTarget \" /proc/mounts; then umount ${sq(shmTarget)} 2>/dev/null || umount -l ${sq(shmTarget)} 2>/dev/null; fi")
                    appendLine("if grep -Fq \" $ptsTarget \" /proc/mounts; then umount ${sq(ptsTarget)} 2>/dev/null || umount -l ${sq(ptsTarget)} 2>/dev/null; fi")
                }
                appendLine("if grep -Fq \" $target \" /proc/mounts; then umount ${sq(target)} 2>/dev/null || umount -l ${sq(target)} 2>/dev/null; fi")
                appendLine("echo '__MOUNTS_START__'")
                appendLine("cat /proc/mounts 2>/dev/null")
                appendLine("echo '__MOUNTS_END__'")
            }

            val res = RootManager.execFast(cmd)
            val mountedMap = parseProcMounts(extractSection(res.stdout, "__MOUNTS_START__", "__MOUNTS_END__"))
            val after = buildMountStatuses(distro, mountedMap).firstOrNull { it.partition == partition }
            if (after?.isMounted != true) {
                true to "Unmounted ${partition.displayLabel}"
            } else {
                false to "Failed to unmount ${partition.displayLabel}"
            }
        }

    suspend fun unmountAll(
        distro: InstalledDistro,
        killProcessesFirst: Boolean = false
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (killProcessesFirst) {
            killChrootProcesses(distro)
        }
        val root = distro.rootfsPath.trimEnd('/')
        val script = buildString {
            for (cm in distro.customMounts.reversed()) {
                val target = "$root/${cm.chrootTarget.trimStart('/').trimEnd('/')}"
                appendLine("if grep -Fq \" $target \" /proc/mounts; then umount ${sq(target)} 2>/dev/null || umount -l ${sq(target)} 2>/dev/null; fi")
            }
            for (part in MountPartition.unmountOrder) {
                val target = "$root/${part.mountPointRelative}"
                appendLine("if grep -Fq \" $target \" /proc/mounts; then umount ${sq(target)} 2>/dev/null || umount -l ${sq(target)} 2>/dev/null; fi")
            }
            appendLine("echo '__MOUNTS_START__'")
            appendLine("cat /proc/mounts 2>/dev/null")
            appendLine("echo '__MOUNTS_END__'")
        }
        val res = RootManager.execFast(script)
        val mountedMap = parseProcMounts(extractSection(res.stdout, "__MOUNTS_START__", "__MOUNTS_END__"))
        val stillMounted = buildMountStatuses(distro, mountedMap).filter { it.isMounted }
        if (stillMounted.isEmpty()) {
            true to "All partitions unmounted"
        } else {
            false to "Still mounted: ${stillMounted.joinToString(", ") { it.partition.displayLabel }}"
        }
    }

    suspend fun killChrootProcesses(distro: InstalledDistro): Int = withContext(Dispatchers.IO) {
        val pids = findChrootPids(distro)
        if (pids.isEmpty()) return@withContext 0
        val pidStr = pids.joinToString(" ")
        RootManager.execFast("kill -TERM $pidStr 2>/dev/null; sleep 0.2; kill -KILL $pidStr 2>/dev/null")
        pids.size
    }

    // Fast PID lookup using a single ls -l on /proc/<pid>/root (~10ms instead of 400+ readlink forks).
    suspend fun findChrootPids(distro: InstalledDistro): List<Int> = withContext(Dispatchers.IO) {
        val root = distro.rootfsPath.trimEnd('/')
        val res = RootManager.execFast("ls -l /proc/[0-9]*/root 2>/dev/null")
        parseChrootPids(res.stdout, root)
    }

    private fun parseChrootPids(lsOutput: String, rootPath: String): List<Int> {
        val suffix = "-> $rootPath"
        val pidRegex = Regex("""/proc/(\d+)/root""")
        val pids = mutableListOf<Int>()
        lsOutput.lineSequence().forEach { line ->
            if (line.endsWith(suffix) || line.contains("$suffix ")) {
                val m = pidRegex.find(line)
                val pid = m?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (pid != null) pids.add(pid)
            }
        }
        return pids.distinct()
    }

    suspend fun inspectDistroFast(distro: InstalledDistro): DistroDetails = withContext(Dispatchers.IO) {
        val root = distro.rootfsPath.trimEnd('/')
        val script = """
            if [ -d ${sq(root)} ]; then echo "EXISTS=1"; else echo "EXISTS=0"; fi
            PRETTY=""
            if [ -f ${sq("$root/etc/os-release")} ]; then
                PRETTY="$(grep -E '^PRETTY_NAME=' ${sq("$root/etc/os-release")} | head -n 1 | cut -d= -f2- | tr -d '"')"
            fi
            echo "OS_PRETTY=${'$'}PRETTY"
            SHELL_FOUND=""
            for s in ${distro.defaultShell} /bin/bash /usr/bin/bash /bin/zsh /bin/ash /bin/sh; do
                if [ -x ${sq(root)}"${'$'}s" ]; then
                    SHELL_FOUND="${'$'}s"
                    break
                fi
            done
            echo "SHELL=${'$'}SHELL_FOUND"
            USERS="root"
            if [ -f ${sq("$root/etc/passwd")} ]; then
                EXTRA_U="$(awk -F: '$3 >= 1000 && $3 < 65000 {print $1}' ${sq("$root/etc/passwd")} 2>/dev/null | tr '\n' ',' | sed 's/,$//')"
                if [ -n "${'$'}EXTRA_U" ]; then USERS="root,${'$'}EXTRA_U"; fi
            fi
            echo "USERS=${'$'}USERS"
            LOCAL_IP="$(ip -4 addr show wlan0 2>/dev/null | awk '/inet / {print $2}' | cut -d/ -f1 | head -n 1)"
            if [ -z "${'$'}LOCAL_IP" ]; then
                LOCAL_IP="$(ip -4 addr show scope global 2>/dev/null | awk '/inet / {print $2}' | cut -d/ -f1 | head -n 1)"
            fi
            echo "LOCAL_IP=${'$'}LOCAL_IP"
            DF_LINE="$(df -k /data 2>/dev/null | tail -n 1)"
            echo "DF=${'$'}DF_LINE"
            VNC_BIN=0
            for vb in /usr/bin/vncserver /usr/bin/tigervncserver /usr/bin/Xtigervnc /usr/bin/Xvnc /usr/local/bin/vncserver; do
                if [ -x ${sq(root)}"${'$'}vb" ]; then VNC_BIN=1; break; fi
            done
            echo "VNC_BIN=${'$'}VNC_BIN"
            VNC_LOCK=0
            if [ -f ${sq("$root/tmp/.X${distro.vncConfig.displayNumber}-lock")} ]; then VNC_LOCK=1; fi
            echo "VNC_LOCK=${'$'}VNC_LOCK"
            VNC_PORT_HEX="$(printf '%04X' ${distro.vncConfig.port})"
            VNC_LISTENING=0
            if grep -qiE "^[[:space:]]*[0-9]+:[[:space:]]+[0-9A-F]+:${'$'}VNC_PORT_HEX[[:space:]]+[0-9A-F]+:[0-9A-F]+[[:space:]]+0A[[:space:]]" /proc/net/tcp /proc/net/tcp6 2>/dev/null; then
                VNC_LISTENING=1
            fi
            echo "VNC_LISTENING=${'$'}VNC_LISTENING"
            SSH_BIN=0
            for sb in /usr/sbin/sshd /usr/bin/sshd /sbin/sshd /usr/local/sbin/sshd; do
                if [ -x ${sq(root)}"${'$'}sb" ]; then SSH_BIN=1; break; fi
            done
            echo "SSH_BIN=${'$'}SSH_BIN"
            SSH_PORT_HEX="$(printf '%04X' ${distro.sshPort})"
            SSH_LISTENING=0
            if grep -qiE "^[[:space:]]*[0-9]+:[[:space:]]+[0-9A-F]+:${'$'}SSH_PORT_HEX[[:space:]]+[0-9A-F]+:[0-9A-F]+[[:space:]]+0A[[:space:]]" /proc/net/tcp /proc/net/tcp6 2>/dev/null; then
                SSH_LISTENING=1
            fi
            echo "SSH_LISTENING=${'$'}SSH_LISTENING"
            PKG_MGR="unknown"
            if [ -x ${sq("$root/usr/bin/apt-get")} ]; then PKG_MGR="apt"
            elif [ -x ${sq("$root/sbin/apk")} ] || [ -x ${sq("$root/usr/bin/apk")} ]; then PKG_MGR="apk"
            elif [ -x ${sq("$root/usr/bin/pacman")} ]; then PKG_MGR="pacman"
            elif [ -x ${sq("$root/usr/bin/xbps-install")} ]; then PKG_MGR="xbps"
            elif [ -x ${sq("$root/usr/bin/dnf")} ]; then PKG_MGR="dnf"
            elif [ -x ${sq("$root/usr/bin/zypper")} ]; then PKG_MGR="zypper"
            fi
            echo "PKG_MGR=${'$'}PKG_MGR"
            echo "__MOUNTS_START__"
            cat /proc/mounts 2>/dev/null
            echo "__MOUNTS_END__"
            echo "__PIDS_START__"
            ls -l /proc/[0-9]*/root 2>/dev/null
            echo "__PIDS_END__"
            echo "__PORTS_START__"
            ss -tlnp 2>/dev/null || netstat -tlnp 2>/dev/null || true
            echo "__PORTS_END__"
            echo "__RESOLV_START__"
            cat ${sq("$root/etc/resolv.conf")} 2>/dev/null || true
            echo "__RESOLV_END__"
        """.trimIndent()

        val res = RootManager.execFast(script)
        val out = res.stdout

        val mountsRaw = extractSection(out, "__MOUNTS_START__", "__MOUNTS_END__")
        val pidsRaw = extractSection(out, "__PIDS_START__", "__PIDS_END__")
        val portsRaw = extractSection(out, "__PORTS_START__", "__PORTS_END__")
        val resolvRaw = extractSection(out, "__RESOLV_START__", "__RESOLV_END__")
        val headerPart = out.substringBefore("__MOUNTS_START__")

        val map = mutableMapOf<String, String>()
        headerPart.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }

        val mountedMap = parseProcMounts(mountsRaw)
        val mounts = buildMountStatuses(distro, mountedMap)
        val customMountStatuses = buildCustomMountStatuses(distro, mountedMap)
        val pids = parseChrootPids(pidsRaw, root)
        val listeningPorts = parseListeningPorts(portsRaw, pids.toSet())

        val exists = map["EXISTS"] == "1"
        val osPretty = map["OS_PRETTY"].orEmpty().ifBlank { "${distro.name} (${distro.version})" }
        val detectedShell = map["SHELL"].orEmpty().ifBlank { distro.defaultShell }
        val dnsList = resolvRaw.lineSequence()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 2 && parts[0].equals("nameserver", ignoreCase = true)) {
                    parts[1].trim().takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
            .distinct()
            .toList()
        val usersList = map["USERS"].orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("root") }
        val localIp = map["LOCAL_IP"].orEmpty().ifBlank { "Offline" }

        var totalBytes = 0L
        var usedBytes = 0L
        var freeBytes = 0L
        val dfParts = map["DF"].orEmpty().trim().split(Regex("\\s+"))
        if (dfParts.size >= 4) {
            totalBytes = (dfParts[1].toLongOrNull() ?: 0L) * 1024L
            usedBytes = (dfParts[2].toLongOrNull() ?: 0L) * 1024L
            freeBytes = (dfParts[3].toLongOrNull() ?: 0L) * 1024L
        }
        val fraction = if (totalBytes > 0L) {
            (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val vncInstalled = map["VNC_BIN"] == "1"
        val vncPort = distro.vncConfig.port
        val vncRunning = map["VNC_LISTENING"] == "1" ||
            listeningPorts.any { it.port == vncPort } ||
            (map["VNC_LOCK"] == "1" && pids.isNotEmpty() && listeningPorts.any { it.port in 5900..5999 })

        val sshInstalled = map["SSH_BIN"] == "1"
        val sshRunning = map["SSH_LISTENING"] == "1" || listeningPorts.any { it.port == distro.sshPort }
        val detectedPm = map["PKG_MGR"].orEmpty().ifBlank { distro.packageManager }
        val effectiveDistro = if (
            distro.packageManager.equals("unknown", ignoreCase = true) &&
            detectedPm != "unknown"
        ) {
            updateDistroRecord(distro.copy(packageManager = detectedPm))
        } else {
            distro
        }

        val cachedBytes = sizeCacheBytes[root]
        DistroDetails(
            distro = effectiveDistro,
            mounts = mounts,
            customMounts = customMountStatuses,
            rootfsSizeBytes = cachedBytes ?: 0L,
            rootfsSizeFormatted = if (cachedBytes != null) formatBytes(cachedBytes) else "Calculating...",
            dataPartitionUsed = formatBytes(usedBytes),
            dataPartitionFree = formatBytes(freeBytes),
            dataPartitionTotal = formatBytes(totalBytes),
            dataPartitionUsageFraction = fraction,
            osReleasePretty = osPretty,
            detectedShell = detectedShell,
            availableUsers = usersList,
            localIpAddress = localIp,
            dnsServers = dnsList,
            runningPids = pids,
            listeningPorts = listeningPorts,
            vncRunning = vncRunning,
            vncInstalled = vncInstalled,
            sshRunning = sshRunning,
            sshInstalled = sshInstalled,
            detectedPackageManager = detectedPm,
            rootfsExists = exists
        )
    }

    private fun parseListeningPorts(raw: String, chrootPids: Set<Int>): List<ListeningPort> {
        if (raw.isBlank() || chrootPids.isEmpty()) return emptyList()
        val results = mutableListOf<ListeningPort>()
        val seenPorts = mutableSetOf<Int>()
        val ssPidRegex = Regex("""users:\(\("([^"]+)",pid=(\d+)""")
        val netstatPidRegex = Regex("""(\d+)/([^\s]+)""")

        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (!trimmed.contains("LISTEN")) return@forEach

            var procName = ""
            var pid: Int? = null
            val ssMatch = ssPidRegex.find(trimmed)
            if (ssMatch != null) {
                procName = ssMatch.groupValues[1]
                pid = ssMatch.groupValues[2].toIntOrNull()
            } else {
                val nsMatch = netstatPidRegex.find(trimmed)
                if (nsMatch != null) {
                    pid = nsMatch.groupValues[1].toIntOrNull()
                    procName = nsMatch.groupValues[2]
                }
            }

            if (pid == null || pid !in chrootPids) return@forEach

            val tokens = trimmed.split(Regex("\\s+"))
            val addrToken = tokens.firstOrNull { tok ->
                tok.contains(':') && !tok.startsWith("users:") && tok != "LISTEN"
            } ?: return@forEach

            val portStr = addrToken.substringAfterLast(':')
            val port = portStr.toIntOrNull() ?: return@forEach
            if (port <= 0 || port in seenPorts) return@forEach

            seenPorts.add(port)
            val bindAddr = addrToken.substringBeforeLast(':').ifBlank { "*" }
            results.add(
                ListeningPort(
                    port = port,
                    address = bindAddr,
                    processName = procName.ifBlank { "pid $pid" }
                )
            )
        }
        return results.sortedBy { it.port }
    }

    suspend fun updateDns(distro: InstalledDistro, nameservers: List<String>): Boolean =
        withContext(Dispatchers.IO) {
            val root = distro.rootfsPath.trimEnd('/')
            val resolv = "$root/etc/resolv.conf"
            val cleaned = nameservers
                .flatMap { it.split(',', ' ', '\n', '\t') }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val content = cleaned
                .joinToString("\n") { "nameserver $it" }
                .ifBlank { "nameserver 8.8.8.8\nnameserver 1.1.1.1" }

            val cmd = """
                mkdir -p ${sq("$root/etc")}
                if [ -L ${sq(resolv)} ] || [ -e ${sq(resolv)} ]; then
                    rm -f ${sq(resolv)}
                fi
                cat <<'CHLINUX_DNS_EOF' > ${sq(resolv)}
$content
CHLINUX_DNS_EOF
                chmod 644 ${sq(resolv)}
                if [ -f ${sq("$root/etc/nsswitch.conf")} ] && grep -q 'resolve \[!UNAVAIL=return\]' ${sq("$root/etc/nsswitch.conf")} 2>/dev/null; then
                    sed -i 's/resolve \[!UNAVAIL=return\]//g' ${sq("$root/etc/nsswitch.conf")} 2>/dev/null || true
                fi
                if [ -f ${sq("$root/etc/group")} ]; then
                    grep -q '^aid_inet:' ${sq("$root/etc/group")} || echo 'aid_inet:x:3003:root' >> ${sq("$root/etc/group")}
                    grep -q '^aid_net_raw:' ${sq("$root/etc/group")} || echo 'aid_net_raw:x:3004:root' >> ${sq("$root/etc/group")}
                fi
                if [ -d ${sq("$root/etc/apt/apt.conf.d")} ]; then
                    echo 'APT::Sandbox::User "root";' > ${sq("$root/etc/apt/apt.conf.d/99chlinux")}
                fi
${pacmanHardeningSnippet(root)}
                test -s ${sq(resolv)}
            """.trimIndent()
            RootManager.execFast(cmd).isSuccess
        }

    suspend fun updateDistroShell(distro: InstalledDistro, newShell: String): InstalledDistro {
        return updateDistroRecord(distro.copy(defaultShell = newShell.trim().ifBlank { "/bin/sh" }))
    }

    suspend fun updateDistroUser(distro: InstalledDistro, newUser: String): InstalledDistro {
        val cleaned = newUser.trim().ifBlank { "root" }
        return updateDistroRecord(distro.copy(defaultUser = cleaned))
    }

    suspend fun createLinuxUser(
        distro: InstalledDistro,
        username: String,
        password: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanUser = username.trim()
        if (!Regex("^[a-z_][a-z0-9_-]{0,31}$").matches(cleanUser)) {
            return@withContext false to "Invalid username (use lowercase letters, digits, _ or -)"
        }
        val root = distro.rootfsPath.trimEnd('/')
        val chrootBin = RootManager.cachedChrootBinary
        val shell = distro.defaultShell.ifBlank { "/bin/sh" }
        val passLine = if (password.isNotBlank()) {
            "echo ${sq("$cleanUser:$password")} | chpasswd 2>/dev/null || true"
        } else {
            ""
        }
        val innerScript = """
            export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
            if id ${sq(cleanUser)} >/dev/null 2>&1; then
                echo "User already exists"
                exit 0
            fi
            if command -v useradd >/dev/null 2>&1; then
                useradd -m -s ${sq(shell)} ${sq(cleanUser)} || useradd -m ${sq(cleanUser)}
            elif command -v adduser >/dev/null 2>&1; then
                adduser -D -s ${sq(shell)} ${sq(cleanUser)} || adduser --disabled-password --gecos "" ${sq(cleanUser)}
            else
                echo "Neither useradd nor adduser found"
                exit 1
            fi
            $passLine
            if [ -f /etc/group ]; then
                for grp in aid_inet aid_net_raw sudo wheel; do
                    if grep -q "^${'$'}grp:" /etc/group; then
                        grep -q "^${'$'}grp:.*${cleanUser}" /etc/group || sed -i "s/^${'$'}grp:\([^:]*:[^:]*:\)\(.*\)/${'$'}grp:\1\2,${cleanUser}/; s/:,/:/" /etc/group
                    fi
                done
            fi
        """.trimIndent()
        val res = RootManager.exec("$chrootBin ${sq(root)} /bin/sh -c ${sq(innerScript)}")
        if (res.isSuccess) {
            true to "User '$cleanUser' created"
        } else {
            false to (res.combinedOutput.ifBlank { "Failed to create user '$cleanUser'" })
        }
    }

    suspend fun updateStartupConfig(
        distro: InstalledDistro,
        script: String,
        autoRunOnMount: Boolean
    ): InstalledDistro {
        return updateDistroRecord(
            distro.copy(
                startupScript = script.trim(),
                autoRunStartupOnMount = autoRunOnMount
            )
        )
    }

    suspend fun updateAutoMountOnBoot(
        distro: InstalledDistro,
        enabled: Boolean
    ): InstalledDistro {
        return updateDistroRecord(distro.copy(autoMountOnBoot = enabled))
    }

    suspend fun updateSshPort(
        distro: InstalledDistro,
        port: Int
    ): InstalledDistro {
        return updateDistroRecord(distro.copy(sshPort = port.coerceIn(1, 65535)))
    }

    suspend fun prepareSshInstallScript(distro: InstalledDistro): String = withContext(Dispatchers.IO) {
        val root = distro.rootfsPath.trimEnd('/')
        val scriptPath = "$root/tmp/chlinux-ssh-setup.sh"
        val port = distro.sshPort.coerceIn(1, 65535)
        val script = """
            #!/bin/sh
            set -e
            export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
            export DEBIAN_FRONTEND=noninteractive
            echo "================================================"
            echo "  ChLinux OpenSSH Server Setup (Port $port)"
            echo "================================================"
            if command -v apt-get >/dev/null 2>&1; then
                apt-get update
                apt-get install -y --no-install-recommends openssh-server || apt-get install -y openssh-server
            elif command -v apk >/dev/null 2>&1; then
                apk update
                apk add --no-cache openssh
            elif command -v pacman >/dev/null 2>&1; then
                pacman -Sy --noconfirm openssh
            elif command -v xbps-install >/dev/null 2>&1; then
                xbps-install -Syu openssh
            else
                echo "Unsupported package manager. Install openssh-server manually."
                exit 1
            fi
            mkdir -p /run/sshd /etc/ssh
            ssh-keygen -A 2>/dev/null || true
            echo ""
            echo "================================================"
            echo "  OpenSSH installed! Set a password ('passwd'),"
            echo "  then return to Distro Detail and tap Start SSH."
            echo "================================================"
        """.trimIndent() + "\n"
        RootManager.execFast(
            """
            mkdir -p ${sq("$root/tmp")}
            cat <<'CHLINUX_SSH_SETUP_EOF' > ${sq(scriptPath)}
$script
CHLINUX_SSH_SETUP_EOF
            chmod 755 ${sq(scriptPath)}
            """.trimIndent()
        )
        "/bin/sh /tmp/chlinux-ssh-setup.sh"
    }

    suspend fun controlSshServer(
        distro: InstalledDistro,
        start: Boolean
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val root = distro.rootfsPath.trimEnd('/')
        val chrootBin = RootManager.cachedChrootBinary
        val port = distro.sshPort.coerceIn(1, 65535)
        val portHex = String.format(Locale.US, "%04X", port)

        val inner = if (start) {
            """
            export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
            export HOME="/root"
            export USER="root"
            export TMPDIR="/tmp"

            is_ssh_open() {
                grep -qiE "^[[:space:]]*[0-9]+:[[:space:]]+[0-9A-F]+:$portHex[[:space:]]+[0-9A-F]+:[0-9A-F]+[[:space:]]+0A[[:space:]]" /proc/net/tcp /proc/net/tcp6 2>/dev/null
            }

            if is_ssh_open; then
                echo "SSH is already listening on port $port"
                exit 0
            fi

            SSHD_BIN=""
            for b in /usr/sbin/sshd /usr/bin/sshd /sbin/sshd /usr/local/sbin/sshd; do
                if [ -x "${'$'}b" ]; then SSHD_BIN="${'$'}b"; break; fi
            done
            if [ -z "${'$'}SSHD_BIN" ]; then
                echo "OpenSSH server not installed. Tap 'Install SSH' first."
                exit 127
            fi

            mkdir -p /run/sshd /var/run/sshd /etc/ssh
            chmod 755 /run/sshd 2>/dev/null || true
            ssh-keygen -A >/dev/null 2>&1 || true

            if [ -d /etc/ssh/sshd_config.d ]; then
                cat <<'CHLINUX_SSHD_EOF' > /etc/ssh/sshd_config.d/99-chlinux.conf
Port $port
PermitRootLogin yes
PasswordAuthentication yes
UsePAM no
CHLINUX_SSHD_EOF
            fi

            if command -v setsid >/dev/null 2>&1; then
                setsid "${'$'}SSHD_BIN" -p $port -o PermitRootLogin=yes -o PasswordAuthentication=yes -o UsePAM=no >/tmp/chlinux-sshd.log 2>&1 </dev/null &
            else
                nohup "${'$'}SSHD_BIN" -p $port -o PermitRootLogin=yes -o PasswordAuthentication=yes -o UsePAM=no >/tmp/chlinux-sshd.log 2>&1 </dev/null &
            fi

            STARTED=0
            for i in 1 2 3 4 5 6; do
                if is_ssh_open; then STARTED=1; break; fi
                sleep 0.4
            done

            if [ "${'$'}STARTED" -ne 1 ]; then
                echo "SSH server failed to start on port $port:"
                tail -n 8 /tmp/chlinux-sshd.log 2>/dev/null || true
                exit 1
            fi
            echo "SSH listening on port $port"
            """.trimIndent()
        } else {
            """
            export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
            pkill -f "[s]shd.*-p $port" 2>/dev/null || pkill -x sshd 2>/dev/null || true
            echo "SSH server stopped"
            """.trimIndent()
        }

        val res = RootManager.exec(
            "$chrootBin ${sq(root)} /bin/sh -c ${sq(inner)}",
            timeoutMs = 15_000L
        )
        val out = res.combinedOutput.take(240)
        if (res.isSuccess) {
            true to (if (start) "SSH server started on port $port" else "SSH server stopped")
        } else {
            false to out.ifBlank { "SSH command failed (exit ${res.exitCode})" }
        }
    }

    suspend fun cleanDistroCache(distro: InstalledDistro): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val root = distro.rootfsPath.trimEnd('/')
            val beforeBytes = computeDistroSizeBytes(root, forceRefresh = true)
            val chrootBin = RootManager.cachedChrootBinary

            val innerClean = """
                export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
                if command -v apt-get >/dev/null 2>&1; then
                    apt-get clean 2>/dev/null || true
                    rm -rf /var/cache/apt/archives/*.deb /var/cache/apt/archives/partial/* /var/lib/apt/lists/* 2>/dev/null || true
                fi
                if command -v apk >/dev/null 2>&1; then
                    apk cache clean 2>/dev/null || true
                    rm -rf /var/cache/apk/* 2>/dev/null || true
                fi
                if command -v pacman >/dev/null 2>&1; then
                    rm -rf /var/cache/pacman/pkg/* 2>/dev/null || true
                fi
                if command -v xbps-remove >/dev/null 2>&1; then
                    xbps-remove -O 2>/dev/null || true
                    rm -rf /var/cache/xbps/* 2>/dev/null || true
                fi
                if command -v dnf >/dev/null 2>&1; then
                    dnf clean all 2>/dev/null || true
                fi
                rm -rf /var/log/*.gz /var/log/*.old /root/.cache/* 2>/dev/null || true
            """.trimIndent()

            RootManager.exec("$chrootBin ${sq(root)} /bin/sh -c ${sq(innerClean)}", timeoutMs = 45_000L)
            sizeCacheBytes.remove(root)
            val afterBytes = computeDistroSizeBytes(root, forceRefresh = true)
            val freed = (beforeBytes - afterBytes).coerceAtLeast(0L)
            if (freed > 0L) {
                true to "Cleaned package cache • Freed ${formatBytes(freed)} (now ${formatBytes(afterBytes)})"
            } else {
                true to "Package cache cleaned (already clean • ${formatBytes(afterBytes)})"
            }
        }

    suspend fun updateDistroIdentity(
        distro: InstalledDistro,
        newName: String,
        newBadge: String
    ): InstalledDistro {
        val cleanName = newName.trim().ifBlank { distro.name }
        val cleanBadge = newBadge.trim()
            .uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9]"), "")
            .take(4)
            .ifBlank { distro.badgeText }
        return updateDistroRecord(distro.copy(name = cleanName, badgeText = cleanBadge))
    }

    suspend fun updateCustomEnvVars(
        distro: InstalledDistro,
        envVars: Map<String, String>
    ): InstalledDistro {
        val sanitized = linkedMapOf<String, String>()
        val keyRegex = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
        for ((k, v) in envVars) {
            val cleanKey = k.trim()
            if (keyRegex.matches(cleanKey)) {
                sanitized[cleanKey] = v
            }
        }
        return updateDistroRecord(distro.copy(customEnvVars = sanitized))
    }

    suspend fun enableTermuxX11Bridge(
        distro: InstalledDistro
    ): Pair<InstalledDistro, Pair<Boolean, String>> = withContext(Dispatchers.IO) {
        val x11Host = "/data/data/com.termux/files/usr/tmp/.X11-unix"
        val x11Target = "tmp/.X11-unix"
        var updated = distro

        val hasMount = updated.customMounts.any {
            it.chrootTarget.trimStart('/').trimEnd('/') == x11Target
        }
        if (!hasMount) {
            val newMount = CustomMount(
                id = UUID.randomUUID().toString().take(8),
                hostSource = x11Host,
                chrootTarget = x11Target,
                readOnly = false
            )
            updated = updated.copy(customMounts = updated.customMounts + newMount)
        }

        val mergedEnv = linkedMapOf<String, String>().apply {
            putAll(updated.customEnvVars)
            put("DISPLAY", ":0")
            put("PULSE_SERVER", "127.0.0.1")
        }
        updated = updateDistroRecord(updated.copy(customEnvVars = mergedEnv))

        val root = updated.rootfsPath.trimEnd('/')
        val cmd = """
            mkdir -p ${sq(x11Host)} 2>/dev/null || true
            chmod 1777 ${sq(x11Host)} 2>/dev/null || true
            mkdir -p ${sq("$root/tmp/.X11-unix")} 2>/dev/null || true
            chmod 1777 ${sq("$root/tmp")} ${sq("$root/tmp/.X11-unix")} 2>/dev/null || true
            if grep -Fq " $root/proc " /proc/mounts; then
                if [ -d ${sq(x11Host)} ] && ! grep -Fq " $root/$x11Target " /proc/mounts; then
                    mount --bind ${sq(x11Host)} ${sq("$root/$x11Target")} 2>/dev/null || true
                    mount --make-rslave ${sq("$root/$x11Target")} 2>/dev/null || true
                fi
            fi
        """.trimIndent()
        RootManager.execFast(cmd)
        updated to (true to "Termux-X11 bridge configured (DISPLAY=:0, /tmp/.X11-unix)")
    }

    suspend fun updateVncConfig(
        distro: InstalledDistro,
        config: VncConfig,
        applyFilesNow: Boolean = true
    ): InstalledDistro {
        val updated = updateDistroRecord(distro.copy(vncConfig = config))
        if (applyFilesNow) {
            writeVncFiles(updated, config)
        }
        return updated
    }

    private fun buildXstartupScript(desktopEnv: String): String {
        val launchCmd = when (desktopEnv.lowercase(Locale.US)) {
            "lxqt" -> """
                if command -v startlxqt >/dev/null 2>&1; then
                    exec dbus-run-session startlxqt 2>/dev/null || exec dbus-launch --exit-with-session startlxqt || exec startlxqt
                fi
            """.trimIndent()
            "openbox" -> """
                if command -v openbox-session >/dev/null 2>&1; then
                    exec dbus-run-session openbox-session 2>/dev/null || exec dbus-launch --exit-with-session openbox-session || exec openbox-session
                fi
            """.trimIndent()
            else -> """
                if command -v startxfce4 >/dev/null 2>&1; then
                    exec dbus-run-session startxfce4 2>/dev/null || exec dbus-launch --exit-with-session startxfce4 || exec startxfce4
                elif command -v xfce4-session >/dev/null 2>&1; then
                    exec dbus-run-session xfce4-session 2>/dev/null || exec dbus-launch --exit-with-session xfce4-session || exec xfce4-session
                fi
            """.trimIndent()
        }
        return """
            #!/bin/sh
            export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
            export HOME="/root"
            export USER="root"
            export TMPDIR="/tmp"
            export PULSE_SERVER="unix:/tmp/chlinux-pulse.sock"
            unset SESSION_MANAGER
            unset DBUS_SESSION_BUS_ADDRESS
            export XDG_RUNTIME_DIR=/tmp/runtime-root
            mkdir -p "${'$'}XDG_RUNTIME_DIR" && chmod 700 "${'$'}XDG_RUNTIME_DIR"
            [ -r "${'$'}HOME/.Xresources" ] && xrdb "${'$'}HOME/.Xresources"
            $launchCmd
            if command -v startxfce4 >/dev/null 2>&1; then
                exec dbus-run-session startxfce4 2>/dev/null || exec dbus-launch --exit-with-session startxfce4 || exec startxfce4
            elif command -v startlxqt >/dev/null 2>&1; then
                exec dbus-run-session startlxqt 2>/dev/null || exec dbus-launch --exit-with-session startlxqt || exec startlxqt
            elif command -v openbox-session >/dev/null 2>&1; then
                exec dbus-run-session openbox-session 2>/dev/null || exec dbus-launch --exit-with-session openbox-session || exec openbox-session
            elif command -v fluxbox >/dev/null 2>&1; then
                exec fluxbox
            elif command -v xterm >/dev/null 2>&1; then
                exec xterm
            else
                exec /bin/sh
            fi
        """.trimIndent() + "\n"
    }

    // Standard RFB/VNC DES-encrypted 8-byte password blob (fixed VNC key: 23,82,107,6,35,78,88,7)
    private fun encryptVncPasswordBytes(password: String): ByteArray {
        val fixedKey = byteArrayOf(23, 82, 107, 6, 35, 78, 88, 7)
        val reversedKey = ByteArray(8) { idx ->
            var v = fixedKey[idx].toInt() and 0xFF
            var r = 0
            for (b in 0 until 8) {
                r = (r shl 1) or (v and 1)
                v = v ushr 1
            }
            r.toByte()
        }
        val plain = ByteArray(8)
        val raw = password.toByteArray(Charsets.ISO_8859_1)
        System.arraycopy(raw, 0, plain, 0, minOf(raw.size, 8))
        val cipher = Cipher.getInstance("DES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(reversedKey, "DES"))
        return cipher.doFinal(plain)
    }

    suspend fun writeVncFiles(distro: InstalledDistro, config: VncConfig) = withContext(Dispatchers.IO) {
        val root = distro.rootfsPath.trimEnd('/')
        val vncDir = "$root/root/.vnc"
        val xstartupPath = "$vncDir/xstartup"
        val passwdPath = "$vncDir/passwd"
        val pulsePaPath = "$vncDir/chlinux-pulse.pa"
        val xstartup = buildXstartupScript(config.desktopEnv)
        val audioPort = config.audioPort

        val pulsePa = """
            load-module module-native-protocol-unix auth-anonymous=1 socket=/tmp/chlinux-pulse.sock
            load-module module-null-sink sink_name=chlinux_out sink_properties=device.description=ChLinux_Audio rate=44100 channels=2
            set-default-sink chlinux_out
            load-module module-simple-protocol-tcp rate=44100 format=s16le channels=2 source=chlinux_out.monitor record=true port=$audioPort listen=127.0.0.1
        """.trimIndent() + "\n"

        val passwdCmd = if (config.password.isNotEmpty()) {
            val enc = encryptVncPasswordBytes(config.password)
            val hexEscaped = enc.joinToString("") { String.format(Locale.US, "\\x%02x", it.toInt() and 0xFF) }
            "printf '$hexEscaped' > ${sq(passwdPath)} && chmod 600 ${sq(passwdPath)}"
        } else {
            ""
        }

        val cmd = """
            mkdir -p ${sq(vncDir)} ${sq("$root/etc/profile.d")}
            cat <<'CHLINUX_XSTARTUP_EOF' > ${sq(xstartupPath)}
$xstartup
CHLINUX_XSTARTUP_EOF
            chmod 755 ${sq(xstartupPath)}
            cat <<'CHLINUX_PULSE_PA_EOF' > ${sq(pulsePaPath)}
$pulsePa
CHLINUX_PULSE_PA_EOF
            chmod 644 ${sq(pulsePaPath)}
            echo 'export PULSE_SERVER="unix:/tmp/chlinux-pulse.sock"' > ${sq("$root/etc/profile.d/chlinux-audio.sh")}
            chmod 644 ${sq("$root/etc/profile.d/chlinux-audio.sh")}
            if find ${sq("$root/usr/lib")} -name 'libasound_module_pcm_pulse.so' 2>/dev/null | grep -q .; then
                cat <<'CHLINUX_ASOUND_EOF' > ${sq("$root/etc/asound.conf")}
pcm.!default {
    type pulse
}
ctl.!default {
    type pulse
}
CHLINUX_ASOUND_EOF
                chmod 644 ${sq("$root/etc/asound.conf")}
            fi
            $passwdCmd
        """.trimIndent()
        RootManager.execFast(cmd)
    }

    suspend fun prepareAudioInstallScript(distro: InstalledDistro): String = withContext(Dispatchers.IO) {
        writeVncFiles(distro, distro.vncConfig)
        val root = distro.rootfsPath.trimEnd('/')
        val scriptPath = "$root/tmp/chlinux-audio-setup.sh"
        val script = """
            #!/bin/sh
            set -e
            export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
            export DEBIAN_FRONTEND=noninteractive
            echo "================================================"
            echo "  ChLinux Built-in VNC Audio Setup (PulseAudio)"
            echo "================================================"
            if command -v apt-get >/dev/null 2>&1; then
                apt-get update
                apt-get install -y --no-install-recommends pulseaudio pulseaudio-utils libasound2-plugins || apt-get install -y pulseaudio
            elif command -v apk >/dev/null 2>&1; then
                apk update
                apk add --no-cache pulseaudio pulseaudio-utils alsa-plugins-pulse || apk add --no-cache pulseaudio
            elif command -v pacman >/dev/null 2>&1; then
                pacman -Sy --noconfirm pulseaudio pulseaudio-alsa || pacman -Sy --noconfirm pulseaudio
            elif command -v xbps-install >/dev/null 2>&1; then
                xbps-install -Syu pulseaudio alsa-plugins-pulseaudio || xbps-install -Syu pulseaudio
            else
                echo "Unsupported package manager. Please install pulseaudio manually."
                exit 1
            fi
            echo ""
            echo "================================================"
            echo "  Audio installed! Restart VNC in the VNC tab"
            echo "  (Stop -> Start & Open) to activate sound."
            echo "================================================"
        """.trimIndent() + "\n"
        RootManager.execFast(
            """
            mkdir -p ${sq("$root/tmp")}
            cat <<'CHLINUX_AUDIO_SETUP_EOF' > ${sq(scriptPath)}
$script
CHLINUX_AUDIO_SETUP_EOF
            chmod 755 ${sq(scriptPath)}
            """.trimIndent()
        )
        "/bin/sh /tmp/chlinux-audio-setup.sh"
    }

    suspend fun prepareVncDesktopSetupScript(
        distro: InstalledDistro,
        desktopEnv: String,
        password: String
    ): Pair<InstalledDistro, String> = withContext(Dispatchers.IO) {
        val newConfig = distro.vncConfig.copy(
            desktopEnv = desktopEnv,
            password = password
        )
        val updated = updateVncConfig(distro, newConfig, applyFilesNow = true)
        val root = updated.rootfsPath.trimEnd('/')
        val scriptPath = "$root/tmp/chlinux-vnc-setup.sh"

        val (aptPkgs, apkPkgs, pacmanPkgs, xbpsPkgs) = when (desktopEnv.lowercase(Locale.US)) {
            "lxqt" -> listOf(
                "lxqt-core openbox dbus-x11 xterm fonts-dejavu-core tigervnc-standalone-server tigervnc-common pulseaudio pulseaudio-utils libasound2-plugins",
                "lxqt-session openbox dbus-x11 xterm font-dejavu tigervnc pulseaudio pulseaudio-utils alsa-plugins-pulse",
                "lxqt openbox xorg-xauth xterm ttf-dejavu tigervnc pulseaudio pulseaudio-alsa",
                "lxqt openbox dbus-x11 xterm dejavu-fonts-ttf tigervnc pulseaudio alsa-plugins-pulseaudio"
            )
            "openbox" -> listOf(
                "openbox obconf tint2 dbus-x11 xterm pcmanfm fonts-dejavu-core tigervnc-standalone-server tigervnc-common pulseaudio pulseaudio-utils libasound2-plugins",
                "openbox tint2 dbus-x11 xterm pcmanfm font-dejavu tigervnc pulseaudio pulseaudio-utils alsa-plugins-pulse",
                "openbox tint2 xorg-xauth xterm pcmanfm ttf-dejavu tigervnc pulseaudio pulseaudio-alsa",
                "openbox tint2 dbus-x11 xterm pcmanfm dejavu-fonts-ttf tigervnc pulseaudio alsa-plugins-pulseaudio"
            )
            else -> listOf(
                "xfce4 xfce4-terminal dbus-x11 fonts-dejavu-core tigervnc-standalone-server tigervnc-common pulseaudio pulseaudio-utils libasound2-plugins",
                "xfce4 xfce4-terminal dbus-x11 font-dejavu tigervnc pulseaudio pulseaudio-utils alsa-plugins-pulse",
                "xfce4 xfce4-terminal xorg-xauth ttf-dejavu tigervnc pulseaudio pulseaudio-alsa",
                "xfce4 xfce4-terminal dbus-x11 dejavu-fonts-ttf tigervnc pulseaudio alsa-plugins-pulseaudio"
            )
        }

        val setupScript = """
            #!/bin/sh
            set -e
            export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
            export DEBIAN_FRONTEND=noninteractive
            echo "================================================"
            echo "  ChLinux VNC + Desktop Setup (${desktopEnv.uppercase(Locale.US)})"
            echo "================================================"
            if command -v apt-get >/dev/null 2>&1; then
                apt-get update
                apt-get install -y --no-install-recommends $aptPkgs || apt-get install -y $aptPkgs
            elif command -v apk >/dev/null 2>&1; then
                apk update
                apk add --no-cache $apkPkgs
            elif command -v pacman >/dev/null 2>&1; then
                pacman -Sy --noconfirm $pacmanPkgs
            elif command -v xbps-install >/dev/null 2>&1; then
                xbps-install -Syu $xbpsPkgs
            else
                echo "Unsupported package manager. Please install TigerVNC and a desktop manually."
                exit 1
            fi
            chmod 755 /root/.vnc/xstartup 2>/dev/null || true
            echo ""
            echo "================================================"
            echo "  Setup complete! Return to Distro Detail and"
            echo "  tap 'Start & Open VNC' to launch your desktop."
            echo "================================================"
        """.trimIndent() + "\n"

        val writeCmd = """
            mkdir -p ${sq("$root/tmp")}
            cat <<'CHLINUX_VNC_SETUP_EOF' > ${sq(scriptPath)}
$setupScript
CHLINUX_VNC_SETUP_EOF
            chmod 755 ${sq(scriptPath)}
        """.trimIndent()
        RootManager.execFast(writeCmd)
        updated to "/bin/sh /tmp/chlinux-vnc-setup.sh"
    }

    suspend fun controlVncServer(
        distro: InstalledDistro,
        start: Boolean,
        screenWidthPx: Int = 1280,
        screenHeightPx: Int = 720
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cfg = distro.vncConfig
        val disp = cfg.displayNumber.coerceIn(1, 99)
        val port = cfg.port
        val root = distro.rootfsPath.trimEnd('/')
        val chrootBin = RootManager.cachedChrootBinary
        val envExports = buildEnvExportLines(distro)

        val geometry = if (cfg.resolution.equals("auto", ignoreCase = true)) {
            val w = maxOf(screenWidthPx, screenHeightPx).coerceIn(800, 1920)
            val h = minOf(screenWidthPx, screenHeightPx).coerceIn(480, 1080)
            "${w}x${h}"
        } else {
            cfg.resolution.ifBlank { "1280x720" }
        }

        if (start) {
            writeVncFiles(distro, cfg)
            // Ensure current Android kernel hostname resolves inside chroot /etc/hosts
            RootManager.execFast(
                """
                KH="$(cat /proc/sys/kernel/hostname 2>/dev/null | tr -d '\r\n')"
                if [ -n "${'$'}KH" ] && [ -d ${sq("$root/etc")} ]; then
                    grep -Fq "${'$'}KH" ${sq("$root/etc/hosts")} 2>/dev/null || echo "127.0.0.1 ${'$'}KH" >> ${sq("$root/etc/hosts")}
                fi
                """.trimIndent()
            )
        }

        val portHex = String.format(Locale.US, "%04X", port)
        val audioPort = cfg.audioPort
        val audioPortHex = String.format(Locale.US, "%04X", audioPort)
        val localhostArg = if (cfg.localhostOnly) "-localhost" else ""
        val secArgs = if (cfg.password.isEmpty()) {
            "-SecurityTypes None"
        } else {
            "-SecurityTypes VncAuth -rfbauth /root/.vnc/passwd"
        }

        val pulseStartSnippet = if (cfg.audioEnabled) {
            """
            # Start built-in PulseAudio Simple-TCP bridge on 127.0.0.1:$audioPort
            if command -v pulseaudio >/dev/null 2>&1 && [ -f /root/.vnc/chlinux-pulse.pa ]; then
                if ! grep -qiE "^[[:space:]]*[0-9]+:[[:space:]]+[0-9A-F]+:$audioPortHex[[:space:]]+[0-9A-F]+:[0-9A-F]+[[:space:]]+0A[[:space:]]" /proc/net/tcp /proc/net/tcp6 2>/dev/null; then
                    rm -f /tmp/chlinux-pulse.sock 2>/dev/null || true
                    mkdir -p /tmp/runtime-root && chmod 700 /tmp/runtime-root
                    if command -v setsid >/dev/null 2>&1; then
                        XDG_RUNTIME_DIR=/tmp/runtime-root setsid pulseaudio --exit-idle-time=-1 --disallow-exit -n -F /root/.vnc/chlinux-pulse.pa >/root/.vnc/pulseaudio.log 2>&1 </dev/null &
                    else
                        XDG_RUNTIME_DIR=/tmp/runtime-root nohup pulseaudio --exit-idle-time=-1 --disallow-exit -n -F /root/.vnc/chlinux-pulse.pa >/root/.vnc/pulseaudio.log 2>&1 </dev/null &
                    fi
                    for pi in 1 2 3 4; do
                        [ -S /tmp/chlinux-pulse.sock ] && break
                        sleep 0.25
                    done
                fi
            fi
            """.trimIndent()
        } else {
            ""
        }

        val inner = if (start) {
            """
            export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
            export HOME="/root"
            export USER="root"
            export TMPDIR="/tmp"
            export LANG="C.UTF-8"
            export PULSE_SERVER="unix:/tmp/chlinux-pulse.sock"
            $envExports
            mkdir -p /tmp/.X11-unix /root/.vnc
            chmod 1777 /tmp /tmp/.X11-unix 2>/dev/null || true

            $pulseStartSnippet

            is_port_open() {
                grep -qiE "^[[:space:]]*[0-9]+:[[:space:]]+[0-9A-F]+:$portHex[[:space:]]+[0-9A-F]+:[0-9A-F]+[[:space:]]+0A[[:space:]]" /proc/net/tcp /proc/net/tcp6 2>/dev/null
            }

            if is_port_open; then
                echo "VNC :$disp is already running on port $port"
                exit 0
            fi

            rm -f /tmp/.X$disp-lock /tmp/.X11-unix/X$disp 2>/dev/null || true

            XVNC_BIN=""
            for b in /usr/bin/Xtigervnc /usr/bin/Xvnc /usr/local/bin/Xtigervnc /usr/local/bin/Xvnc; do
                if [ -x "${'$'}b" ]; then XVNC_BIN="${'$'}b"; break; fi
            done
            if [ -z "${'$'}XVNC_BIN" ]; then
                XVNC_BIN="$(command -v Xtigervnc || command -v Xvnc || true)"
            fi

            if [ -n "${'$'}XVNC_BIN" ]; then
                if command -v setsid >/dev/null 2>&1; then
                    setsid "${'$'}XVNC_BIN" :$disp -geometry $geometry -depth ${cfg.depth} -rfbport $port $localhostArg $secArgs -AlwaysShared -ac >/root/.vnc/xvnc.log 2>&1 </dev/null &
                else
                    nohup "${'$'}XVNC_BIN" :$disp -geometry $geometry -depth ${cfg.depth} -rfbport $port $localhostArg $secArgs -AlwaysShared -ac >/root/.vnc/xvnc.log 2>&1 </dev/null &
                fi
            elif command -v tigervncserver >/dev/null 2>&1 || command -v vncserver >/dev/null 2>&1; then
                VNC_BIN="$(command -v tigervncserver || command -v vncserver)"
                "${'$'}VNC_BIN" :$disp -geometry $geometry -depth ${cfg.depth} $localhostArg $secArgs >/root/.vnc/xvnc.log 2>&1 </dev/null \
                    || "${'$'}VNC_BIN" :$disp -geometry $geometry >/root/.vnc/xvnc.log 2>&1 </dev/null
            else
                echo "No VNC server installed. Tap 'Setup Desktop' first."
                exit 127
            fi

            STARTED=0
            for i in 1 2 3 4 5 6 7 8; do
                if is_port_open; then
                    STARTED=1
                    break
                fi
                sleep 0.5
            done

            if [ "${'$'}STARTED" -ne 1 ]; then
                echo "VNC server failed to bind port $port:"
                tail -n 12 /root/.vnc/xvnc.log 2>/dev/null || true
                exit 1
            fi

            if [ -n "${'$'}XVNC_BIN" ] && [ -x /root/.vnc/xstartup ]; then
                if command -v setsid >/dev/null 2>&1; then
                    DISPLAY=:$disp setsid /bin/sh /root/.vnc/xstartup >/root/.vnc/xstartup.log 2>&1 </dev/null &
                else
                    DISPLAY=:$disp nohup /bin/sh /root/.vnc/xstartup >/root/.vnc/xstartup.log 2>&1 </dev/null &
                fi
            fi
            echo "VNC :$disp listening on port $port"
            """.trimIndent()
        } else {
            """
            export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
            export HOME="/root"
            export USER="root"
            pkill -f "[X]tigervnc.*:$disp|[X]vnc.*:$disp|[X]tightvnc.*:$disp" 2>/dev/null || true
            pkill -f "[p]ulseaudio.*chlinux-pulse.pa" 2>/dev/null || true
            tigervncserver -kill :$disp >/dev/null 2>&1 || vncserver -kill :$disp >/dev/null 2>&1 || true
            rm -f /tmp/.X$disp-lock /tmp/.X11-unix/X$disp /tmp/chlinux-pulse.sock 2>/dev/null || true
            echo "VNC server :$disp stopped"
            """.trimIndent()
        }
        val res = RootManager.exec(
            "$chrootBin ${sq(root)} /bin/sh -c ${sq(inner)}",
            timeoutMs = 25_000L
        )
        val out = res.combinedOutput.take(280)
        if (res.isSuccess) {
            true to (if (start) "VNC :$disp running ($geometry, port $port)" else "VNC :$disp stopped")
        } else {
            false to out.ifBlank { "VNC command failed (exit ${res.exitCode})" }
        }
    }

    suspend fun cloneDistro(
        source: InstalledDistro,
        newName: String,
        onProgress: (String) -> Unit
    ): Pair<InstalledDistro?, Pair<Boolean, String>> = withContext(Dispatchers.IO) {
        val cleanName = newName.trim().ifBlank { "${source.name} Copy" }
        val existing = loadInstalledDistros()
        val newId = generateUniqueId(cleanName, existing)
        val srcRoot = source.rootfsPath.trimEnd('/')
        val dstRoot = "$BASE_DIR/$newId"

        val bb = RootManager.cachedBusyBox
        val tarBin = if (bb != null) "$bb tar" else "tar"

        val excludes = mutableListOf(
            "./dev", "./dev/*", "./proc", "./proc/*", "./sys", "./sys/*",
            "./system", "./system/*", "./sdcard", "./sdcard/*"
        )
        for (cm in source.customMounts) {
            val rel = cm.chrootTarget.trimStart('/').trimEnd('/')
            if (rel.isNotBlank()) {
                excludes.add("./$rel")
                excludes.add("./$rel/*")
            }
        }
        val excludeArgs = excludes.joinToString(" ") { "--exclude=${sq(it)}" }

        onProgress("Cloning ${source.name} to $cleanName...")
        val cmd = """
            mkdir -p ${sq(dstRoot)}
            ($tarBin -cf - $excludeArgs -C ${sq(srcRoot)} . | $tarBin -xf - -C ${sq(dstRoot)})
            rc=${'$'}?
            if [ "${'$'}rc" -ne 0 ]; then
                rm -rf ${sq(dstRoot)}
                exit "${'$'}rc"
            fi
            mkdir -p ${sq("$dstRoot/dev")} ${sq("$dstRoot/dev/pts")} ${sq("$dstRoot/dev/shm")} \
                ${sq("$dstRoot/proc")} ${sq("$dstRoot/sys")} ${sq("$dstRoot/system")} \
                ${sq("$dstRoot/sdcard")} ${sq("$dstRoot/tmp")}
            chmod 1777 ${sq("$dstRoot/tmp")} ${sq("$dstRoot/dev/shm")} 2>/dev/null || true
        """.trimIndent()

        val res = RootManager.exec(cmd, timeoutMs = 600_000L)
        if (!res.isSuccess) {
            return@withContext null to (false to "Clone failed: ${res.combinedOutput.take(200)}")
        }

        val cloned = source.copy(
            id = newId,
            name = cleanName,
            rootfsPath = dstRoot,
            installedAt = System.currentTimeMillis(),
            autoMountOnBoot = false
        )
        saveInstalledDistros(existing + cloned)
        cloned to (true to "Cloned to $cleanName ($dstRoot)")
    }

    suspend fun saveSharedUriToDistro(
        context: Context,
        uri: Uri,
        displayName: String,
        distro: InstalledDistro,
        targetDirInsideChroot: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val safeName = displayName.substringAfterLast('/')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "shared_${System.currentTimeMillis()}" }
        val cacheFile = File(context.cacheDir, "share_${System.currentTimeMillis()}_$safeName")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return@withContext false to "Unable to read shared file"
            input.use { inp ->
                FileOutputStream(cacheFile).use { out ->
                    inp.copyTo(out, bufferSize = 32768)
                }
            }
            val relDir = targetDirInsideChroot.trim().trimStart('/').trimEnd('/').ifBlank { "root" }
            val dstDir = "${distro.rootfsPath.trimEnd('/')}/$relDir"
            val dstFile = "$dstDir/$safeName"
            val res = RootManager.exec(
                "mkdir -p ${sq(dstDir)} && cp ${sq(cacheFile.absolutePath)} ${sq(dstFile)} && chmod 644 ${sq(dstFile)}"
            )
            if (res.isSuccess) {
                true to "Saved to ${distro.name}: /$relDir/$safeName"
            } else {
                false to "Copy failed: ${res.combinedOutput.take(160)}"
            }
        } catch (t: Throwable) {
            false to "Share failed: ${t.message ?: t::class.java.simpleName}"
        } finally {
            cacheFile.delete()
        }
    }

    suspend fun saveSharedTextToDistro(
        context: Context,
        text: String,
        distro: InstalledDistro,
        targetDirInsideChroot: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val fileName = "shared-$stamp.txt"
        val cacheFile = File(context.cacheDir, fileName)
        try {
            cacheFile.writeText(text)
            val relDir = targetDirInsideChroot.trim().trimStart('/').trimEnd('/').ifBlank { "root" }
            val dstDir = "${distro.rootfsPath.trimEnd('/')}/$relDir"
            val dstFile = "$dstDir/$fileName"
            val res = RootManager.exec(
                "mkdir -p ${sq(dstDir)} && cp ${sq(cacheFile.absolutePath)} ${sq(dstFile)} && chmod 644 ${sq(dstFile)}"
            )
            if (res.isSuccess) {
                true to "Saved text to ${distro.name}: /$relDir/$fileName"
            } else {
                false to "Save failed: ${res.combinedOutput.take(160)}"
            }
        } catch (t: Throwable) {
            false to "Share failed: ${t.message ?: t::class.java.simpleName}"
        } finally {
            cacheFile.delete()
        }
    }

    private fun buildEnvExportLines(distro: InstalledDistro): String {
        if (distro.customEnvVars.isEmpty()) return ""
        val keyRegex = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
        return distro.customEnvVars.entries
            .filter { keyRegex.matches(it.key) }
            .joinToString("\n") { (k, v) -> "export $k=${sq(v)}" }
    }

    suspend fun runStartupScript(distro: InstalledDistro): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            if (distro.startupScript.isBlank()) {
                return@withContext false to "Startup script is empty"
            }
            val root = distro.rootfsPath.trimEnd('/')
            val chrootBin = RootManager.cachedChrootBinary
            val envExports = buildEnvExportLines(distro)
            val fullInner = """
                export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
                export HOME="/root"
                export USER="root"
                export LANG="C.UTF-8"
                $envExports
                ${distro.startupScript}
            """.trimIndent()
            val res = RootManager.exec(
                "$chrootBin ${sq(root)} /bin/sh -c ${sq(fullInner)}",
                timeoutMs = 20_000L
            )
            val output = res.combinedOutput.take(300)
            if (res.isSuccess) {
                true to (if (output.isNotBlank()) "Startup script ran:\n$output" else "Startup script executed successfully")
            } else {
                false to (if (output.isNotBlank()) "Startup script error (exit ${res.exitCode}):\n$output" else "Startup script failed (exit ${res.exitCode})")
            }
        }

    /**
     * Exports the distro rootfs to a compressed .tar.zst backup in /sdcard/Download/
     * while safely excluding virtual/bind mount points (/dev, /proc, /sys, /system, /sdcard, custom mounts).
     */
    suspend fun backupDistroToZst(
        distro: InstalledDistro,
        onProgress: (String) -> Unit
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val root = distro.rootfsPath.trimEnd('/')
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val fileName = "chlinux-${distro.id}-$stamp.tar.zst"
        val destDir = "/storage/emulated/0/Download"
        val destPath = "$destDir/$fileName"

        val bb = RootManager.cachedBusyBox
        val tarBin = if (bb != null) "$bb tar" else "tar"

        val excludes = mutableListOf(
            "./dev",
            "./dev/*",
            "./proc",
            "./proc/*",
            "./sys",
            "./sys/*",
            "./system",
            "./system/*",
            "./sdcard",
            "./sdcard/*",
            "./tmp/*"
        )
        for (cm in distro.customMounts) {
            val rel = cm.chrootTarget.trimStart('/').trimEnd('/')
            if (rel.isNotBlank()) {
                excludes.add("./$rel")
                excludes.add("./$rel/*")
            }
        }
        val excludeArgs = excludes.joinToString(" ") { "--exclude=${sq(it)}" }

        RootManager.execFast("mkdir -p ${sq(destDir)}")
        onProgress("Starting backup of ${distro.name}...")

        val tarProc = ProcessBuilder(
            *RootManager.buildSuCommandArgs("$tarBin -cpf - $excludeArgs -C ${sq(root)} .")
        ).start()

        val tarErr = StringBuilder()
        val errThread = Thread {
            try {
                tarProc.errorStream.bufferedReader().use { br ->
                    var line: String?
                    while (br.readLine().also { line = it } != null) {
                        if (tarErr.length < 600) tarErr.append(line).append('\n')
                    }
                }
            } catch (_: Throwable) {
            }
        }
        errThread.start()

        val writeProc = ProcessBuilder(
            *RootManager.buildSuCommandArgs("cat > ${sq(destPath)}")
        ).start()

        var compressedBytes = 0L
        var lastEmit = 0L

        try {
            val countingOut = object : java.io.FilterOutputStream(BufferedOutputStream(writeProc.outputStream, 65536)) {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                    compressedBytes += len
                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= 250L) {
                        lastEmit = now
                        onProgress("Compressing (.tar.zst): ${formatBytes(compressedBytes)} written...")
                    }
                }

                override fun write(b: Int) {
                    out.write(b)
                    compressedBytes++
                }
            }

            BufferedInputStream(tarProc.inputStream, 65536).use { tarIn ->
                ZstdOutputStream(countingOut, 3).use { zstOut ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = tarIn.read(buf)
                        if (n < 0) break
                        zstOut.write(buf, 0, n)
                    }
                    zstOut.flush()
                }
            }

            val tarCode = tarProc.waitFor()
            val writeCode = writeProc.waitFor()
            errThread.join(2000)

            if (writeCode != 0) {
                RootManager.execFast("rm -f ${sq(destPath)}")
                return@withContext false to "Failed to write backup file (exit $writeCode)"
            }
            if (tarCode != 0 && compressedBytes < 1024L) {
                RootManager.execFast("rm -f ${sq(destPath)}")
                return@withContext false to "Backup tar failed (exit $tarCode): ${tarErr.toString().trim()}"
            }

            true to "Backup saved to /sdcard/Download/$fileName (${formatBytes(compressedBytes)})"
        } catch (t: Throwable) {
            tarProc.destroy()
            writeProc.destroy()
            RootManager.execFast("rm -f ${sq(destPath)}")
            false to "Backup failed: ${t.message ?: t::class.java.simpleName}"
        }
    }

    fun buildChrootEntryCommand(distro: InstalledDistro): String {
        val root = distro.rootfsPath.trimEnd('/')
        val chrootBin = RootManager.cachedChrootBinary
        val preferredShell = distro.defaultShell.ifBlank { "/bin/bash" }
        val loginUser = distro.defaultUser.trim().ifBlank { "root" }

        val execLine = if (loginUser == "root") {
            """exec $chrootBin "${'$'}ROOTFS" "${'$'}SHELL_BIN" -l"""
        } else {
            """
            if grep -q "^${loginUser}:" "${'$'}ROOTFS/etc/passwd" 2>/dev/null; then
                exec $chrootBin "${'$'}ROOTFS" /bin/sh -c "exec su - ${sq(loginUser)} -s \"${'$'}SHELL_BIN\" || exec su - ${sq(loginUser)}"
            else
                exec $chrootBin "${'$'}ROOTFS" "${'$'}SHELL_BIN" -l
            fi
            """.trimIndent()
        }

        val customExports = buildEnvExportLines(distro)
        val pacmanFix = pacmanHardeningSnippet(root)

        return """
            ROOTFS=${sq(root)}
            SHELL_BIN=""
            for s in ${sq(preferredShell)} /bin/bash /usr/bin/bash /bin/zsh /bin/ash /bin/sh; do
                if [ -x "${'$'}ROOTFS${'$'}s" ]; then
                    SHELL_BIN="${'$'}s"
                    break
                fi
            done
            if [ -z "${'$'}SHELL_BIN" ]; then
                SHELL_BIN="/bin/sh"
            fi
            unset LD_PRELOAD LD_LIBRARY_PATH ANDROID_ROOT ANDROID_DATA ANDROID_ASSETS ANDROID_BOOTLOGO BOOTCLASSPATH DEX2OATBOOTCLASSPATH
            export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
            export HOME="/root"
            export USER=${sq(loginUser)}
            export LOGNAME=${sq(loginUser)}
            export TERM="xterm-256color"
            export COLORTERM="truecolor"
            export LANG="C.UTF-8"
            export TMPDIR="/tmp"
            export PULSE_SERVER="unix:/tmp/chlinux-pulse.sock"
            $customExports
        """.trimIndent() + "\n" + pacmanFix + "\n" + execLine
    }

    suspend fun deleteDistro(distro: InstalledDistro): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val root = distro.rootfsPath.trimEnd('/')
            if (!root.startsWith("$BASE_DIR/") || root == BASE_DIR) {
                return@withContext false to "Refusing unsafe path: $root"
            }

            unmountAll(distro, killProcessesFirst = true)

            val procMounts = RootManager.execFast("cat /proc/mounts 2>/dev/null").stdout
            val remaining = procMounts.lineSequence().filter { line ->
                val target = line.split(' ').getOrNull(1).orEmpty()
                target == root || target.startsWith("$root/")
            }.toList()

            if (remaining.isNotEmpty()) {
                return@withContext false to "Safety abort: ${remaining.size} active mount(s) remain under $root. Unmount or reboot first."
            }

            val rmRes = RootManager.exec("rm -rf ${sq(root)}", timeoutMs = 60_000L)
            if (!rmRes.isSuccess) {
                return@withContext false to "Failed to delete rootfs: ${rmRes.combinedOutput}"
            }

            sizeCacheBytes.remove(root)
            val current = loadInstalledDistros().filterNot { it.id == distro.id }
            saveInstalledDistros(current)
            true to "${distro.name} deleted"
        }

    private class HttpStatusException(val code: Int, message: String) : IOException(message)

    private suspend fun execCancellable(
        command: String,
        timeoutMs: Long = 30_000L,
        cancelToken: InstallCancelToken
    ): com.chlinux.app.root.RootResult {
        cancelToken.throwIfCancelled()
        var unregister: () -> Unit = {}
        return try {
            val res = RootManager.exec(
                command = command,
                timeoutMs = timeoutMs,
                onProcessCreated = { proc ->
                    unregister = cancelToken.registerAbort {
                        runCatching { proc.destroyForcibly() }
                    }
                }
            )
            cancelToken.throwIfCancelled()
            res
        } finally {
            unregister()
        }
    }

    private fun formatDownloadDetail(downloaded: Long, total: Long, bytesPerSec: Long): String {
        val base = if (total > 0L) {
            val pct = ((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) * 100f).toInt()
            "${formatBytes(downloaded)} / ${formatBytes(total)} ($pct%)"
        } else {
            "${formatBytes(downloaded)} downloaded"
        }
        return if (bytesPerSec > 0L) "$base • ${formatBytes(bytesPerSec)}/s" else base
    }

    suspend fun installFromCatalog(
        context: Context,
        item: DistroCatalogItem,
        customName: String,
        onProgress: (InstallProgress) -> Unit,
        cancelToken: InstallCancelToken = InstallCancelToken()
    ): InstalledDistro? = withContext(Dispatchers.IO) {
        val logs = mutableListOf<String>()
        var logsSnapshot: List<String> = emptyList()
        var targetName = customName.trim().ifBlank { item.name }
        fun emit(
            stage: String,
            detail: String,
            progress: Float?,
            log: String? = null,
            complete: Boolean = false,
            error: Boolean = false,
            cancelled: Boolean = false,
            distro: InstalledDistro? = null
        ) {
            if (log != null) {
                logs.add(log)
                logsSnapshot = logs.toList()
            }
            onProgress(
                InstallProgress(
                    stage = stage,
                    detail = detail,
                    progress = progress,
                    logLines = logsSnapshot,
                    isComplete = complete,
                    isError = error,
                    installedDistro = distro,
                    targetName = targetName,
                    isCancelled = cancelled
                )
            )
        }

        var archiveFile: File? = null
        try {
            cancelToken.throwIfCancelled()
            ensureBaseDir()
            val existing = loadInstalledDistros()
            val displayName = customName.trim().ifBlank { item.name }
            targetName = displayName
            val id = generateUniqueId(displayName, existing)
            val rootfsPath = "$BASE_DIR/$id"

            emit("Resolving Mirror", "Looking up latest ARM64 rootfs for ${item.name}...", null, "-> Resolving latest ARM64 rootfs URL for ${item.name}")
            val resolvedUrl = resolveDownloadUrl(item.downloadSource, cancelToken)
            cancelToken.throwIfCancelled()
            emit("Downloading RootFS", resolvedUrl.substringAfterLast('/'), 0f, "-> URL: $resolvedUrl")

            val rawFileName = resolvedUrl.substringAfterLast('/').substringBefore('?').ifBlank { "$id-rootfs.tar.gz" }
            val cacheDir = File(context.cacheDir, "chlinux_dl").apply { mkdirs() }
            val tempFile = File(cacheDir, "${id}_$rawFileName")
            archiveFile = tempFile

            downloadFileWithProgress(
                urlStr = resolvedUrl,
                destFile = tempFile,
                cancelToken = cancelToken,
                onRetryNotice = { notice ->
                    emit("Reconnecting", notice, null, "-> $notice")
                },
                onProgress = { downloaded, total, bytesPerSec ->
                    val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                    val detail = formatDownloadDetail(downloaded, total, bytesPerSec)
                    emit("Downloading RootFS", detail, frac)
                }
            )
            emit("Downloading RootFS", "Download complete (${formatBytes(tempFile.length())})", 1f, "-> Downloaded ${formatBytes(tempFile.length())}")

            extractAndBootstrap(
                archiveFile = tempFile,
                id = id,
                displayName = displayName,
                distroType = item.id,
                version = item.version,
                rootfsPath = rootfsPath,
                defaultShell = item.defaultShell,
                packageManager = item.packageManager,
                badgeText = item.badgeText,
                accentColorHex = item.accentColorHex,
                cancelToken = cancelToken,
                emit = { stage, detail, prog, log, complete, error, distro ->
                    emit(stage, detail, prog, log, complete, error, false, distro)
                }
            )
        } catch (_: CancellationException) {
            emit(
                "Installation Cancelled",
                "Cancelled by user",
                null,
                "-> Installation cancelled by user",
                cancelled = true
            )
            null
        } catch (t: Throwable) {
            if (cancelToken.isCancelled) {
                emit(
                    "Installation Cancelled",
                    "Cancelled by user",
                    null,
                    "-> Installation cancelled by user",
                    cancelled = true
                )
            } else {
                emit(
                    "Installation Failed",
                    t.message ?: t::class.java.simpleName,
                    null,
                    "!! ERROR: ${t.message ?: t::class.java.simpleName}",
                    error = true
                )
            }
            null
        } finally {
            runCatching { archiveFile?.delete() }
        }
    }

    fun resolveDisplayNameFromUri(context: Context, uri: Uri): String {
        var name: String? = null
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx)
                }
            }
        } catch (_: Throwable) {
        }
        return name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "rootfs.tar.gz"
    }

    suspend fun installFromContentUri(
        context: Context,
        uri: Uri,
        fileNameHint: String,
        customName: String,
        onProgress: (InstallProgress) -> Unit,
        cancelToken: InstallCancelToken = InstallCancelToken()
    ): InstalledDistro? = withContext(Dispatchers.IO) {
        val logs = mutableListOf<String>()
        var logsSnapshot: List<String> = emptyList()
        var targetName = customName.trim().ifBlank {
            RootfsInstallRequest.stripArchiveSuffix(fileNameHint).ifBlank { "Custom Linux" }
        }
        fun emit(
            stage: String,
            detail: String,
            progress: Float?,
            log: String? = null,
            complete: Boolean = false,
            error: Boolean = false,
            cancelled: Boolean = false,
            distro: InstalledDistro? = null
        ) {
            if (log != null) {
                logs.add(log)
                logsSnapshot = logs.toList()
            }
            onProgress(
                InstallProgress(
                    stage = stage,
                    detail = detail,
                    progress = progress,
                    logLines = logsSnapshot,
                    isComplete = complete,
                    isError = error,
                    installedDistro = distro,
                    targetName = targetName,
                    isCancelled = cancelled
                )
            )
        }

        var tempArchive: File? = null
        try {
            cancelToken.throwIfCancelled()
            ensureBaseDir()
            val fileName = fileNameHint.trim().ifBlank { resolveDisplayNameFromUri(context, uri) }
            val existing = loadInstalledDistros()
            val displayName = customName.trim().ifBlank {
                RootfsInstallRequest.stripArchiveSuffix(fileName).ifBlank { "Custom Linux" }
            }
            targetName = displayName
            val id = generateUniqueId(displayName, existing)
            val rootfsPath = "$BASE_DIR/$id"

            var totalBytes = -1L
            try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !c.isNull(idx)) totalBytes = c.getLong(idx)
                    }
                }
            } catch (_: Throwable) {
            }

            val cacheDir = File(context.cacheDir, "chlinux_dl").apply { mkdirs() }
            val destFile = File(cacheDir, "${id}_$fileName")
            tempArchive = destFile

            emit("Reading Selected Archive", fileName, 0f, "-> Copying picked archive: $fileName")
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open selected file")

            val unregisterClose = cancelToken.registerAbort {
                runCatching { inputStream.close() }
            }

            var copied = 0L
            var lastEmit = 0L
            try {
                BufferedInputStream(inputStream, 131072).use { input ->
                    BufferedOutputStream(FileOutputStream(destFile), 262144).use { output ->
                        val buf = ByteArray(65536)
                        while (true) {
                            cancelToken.throwIfCancelled()
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            copied += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 350L) {
                                lastEmit = now
                                val frac = if (totalBytes > 0L) (copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
                                val detail = if (totalBytes > 0L) {
                                    "${formatBytes(copied)} / ${formatBytes(totalBytes)}"
                                } else {
                                    "${formatBytes(copied)} copied"
                                }
                                emit("Reading Selected Archive", detail, frac)
                            }
                        }
                        output.flush()
                    }
                }
            } finally {
                unregisterClose()
            }
            cancelToken.throwIfCancelled()
            emit("Reading Selected Archive", "Ready (${formatBytes(destFile.length())})", 1f, "-> Copied ${formatBytes(destFile.length())}")

            extractAndBootstrap(
                archiveFile = destFile,
                id = id,
                displayName = displayName,
                distroType = "custom",
                version = "Custom ARM64",
                rootfsPath = rootfsPath,
                defaultShell = "/bin/bash",
                packageManager = "unknown",
                badgeText = "CUS",
                accentColorHex = 0xFF10B981,
                cancelToken = cancelToken,
                emit = { stage, detail, prog, log, complete, error, distro ->
                    emit(stage, detail, prog, log, complete, error, false, distro)
                }
            )
        } catch (_: CancellationException) {
            emit(
                "Installation Cancelled",
                "Cancelled by user",
                null,
                "-> Installation cancelled by user",
                cancelled = true
            )
            null
        } catch (t: Throwable) {
            if (cancelToken.isCancelled) {
                emit(
                    "Installation Cancelled",
                    "Cancelled by user",
                    null,
                    "-> Installation cancelled by user",
                    cancelled = true
                )
            } else {
                emit(
                    "Installation Failed",
                    t.message ?: t::class.java.simpleName,
                    null,
                    "!! ERROR: ${t.message ?: t::class.java.simpleName}",
                    error = true
                )
            }
            null
        } finally {
            runCatching { tempArchive?.delete() }
        }
    }

    suspend fun installFromLocalOrCustomUrl(
        context: Context,
        sourcePathOrUrl: String,
        customName: String,
        onProgress: (InstallProgress) -> Unit,
        cancelToken: InstallCancelToken = InstallCancelToken()
    ): InstalledDistro? = withContext(Dispatchers.IO) {
        val logs = mutableListOf<String>()
        var logsSnapshot: List<String> = emptyList()
        var targetName = customName.trim().ifBlank { "Custom Linux" }
        fun emit(
            stage: String,
            detail: String,
            progress: Float?,
            log: String? = null,
            complete: Boolean = false,
            error: Boolean = false,
            cancelled: Boolean = false,
            distro: InstalledDistro? = null
        ) {
            if (log != null) {
                logs.add(log)
                logsSnapshot = logs.toList()
            }
            onProgress(
                InstallProgress(
                    stage = stage,
                    detail = detail,
                    progress = progress,
                    logLines = logsSnapshot,
                    isComplete = complete,
                    isError = error,
                    installedDistro = distro,
                    targetName = targetName,
                    isCancelled = cancelled
                )
            )
        }

        var archiveFile: File? = null
        var deleteAfter = false
        try {
            cancelToken.throwIfCancelled()
            ensureBaseDir()
            val trimmed = sourcePathOrUrl.trim()
            if (trimmed.isBlank()) throw IllegalArgumentException("Local file path or URL cannot be empty")

            val existing = loadInstalledDistros()
            val displayName = customName.trim().ifBlank { "Custom Linux" }
            targetName = displayName
            val id = generateUniqueId(displayName, existing)
            val rootfsPath = "$BASE_DIR/$id"

            val resolvedArchive: File
            if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                emit("Downloading RootFS", trimmed, 0f, "-> Downloading custom URL: $trimmed")
                val rawFileName = trimmed.substringAfterLast('/').substringBefore('?').ifBlank { "$id-rootfs.tar.gz" }
                val cacheDir = File(context.cacheDir, "chlinux_dl").apply { mkdirs() }
                resolvedArchive = File(cacheDir, "${id}_$rawFileName")
                archiveFile = resolvedArchive
                deleteAfter = true
                downloadFileWithProgress(
                    urlStr = trimmed,
                    destFile = resolvedArchive,
                    cancelToken = cancelToken,
                    onRetryNotice = { notice ->
                        emit("Reconnecting", notice, null, "-> $notice")
                    },
                    onProgress = { downloaded, total, bytesPerSec ->
                        val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                        val detail = formatDownloadDetail(downloaded, total, bytesPerSec)
                        emit("Downloading RootFS", detail, frac)
                    }
                )
                emit("Downloading RootFS", "Download complete (${formatBytes(resolvedArchive.length())})", 1f, "-> Download complete")
            } else {
                emit("Checking Local Archive", trimmed, null, "-> Checking local rootfs file: $trimmed")
                val checkRes = RootManager.execFast("test -f ${sq(trimmed)} && echo OK || echo MISSING")
                if (!checkRes.stdout.contains("OK")) {
                    throw IllegalArgumentException("RootFS archive not found: $trimmed")
                }
                resolvedArchive = File(trimmed)
                archiveFile = resolvedArchive
            }

            extractAndBootstrap(
                archiveFile = resolvedArchive,
                id = id,
                displayName = displayName,
                distroType = "custom",
                version = "Custom ARM64",
                rootfsPath = rootfsPath,
                defaultShell = "/bin/bash",
                packageManager = "unknown",
                badgeText = "CUS",
                accentColorHex = 0xFF10B981,
                cancelToken = cancelToken,
                emit = { stage, detail, prog, log, complete, error, distro ->
                    emit(stage, detail, prog, log, complete, error, false, distro)
                }
            )
        } catch (_: CancellationException) {
            emit(
                "Installation Cancelled",
                "Cancelled by user",
                null,
                "-> Installation cancelled by user",
                cancelled = true
            )
            null
        } catch (t: Throwable) {
            if (cancelToken.isCancelled) {
                emit(
                    "Installation Cancelled",
                    "Cancelled by user",
                    null,
                    "-> Installation cancelled by user",
                    cancelled = true
                )
            } else {
                emit(
                    "Installation Failed",
                    t.message ?: t::class.java.simpleName,
                    null,
                    "!! ERROR: ${t.message ?: t::class.java.simpleName}",
                    error = true
                )
            }
            null
        } finally {
            if (deleteAfter) {
                runCatching { archiveFile?.delete() }
            }
        }
    }

    private suspend fun extractAndBootstrap(
        archiveFile: File,
        id: String,
        displayName: String,
        distroType: String,
        version: String,
        rootfsPath: String,
        defaultShell: String,
        packageManager: String,
        badgeText: String,
        accentColorHex: Long,
        cancelToken: InstallCancelToken,
        emit: (String, String, Float?, String?, Boolean, Boolean, InstalledDistro?) -> Unit
    ): InstalledDistro {
        var rootfsDirCreated = false
        var rootfsRegistered = false
        try {
            cancelToken.throwIfCancelled()
            emit("Preparing Directory", rootfsPath, null, "-> Creating rootfs directory: $rootfsPath", false, false, null)
            rootfsDirCreated = true
            val mkRes = execCancellable(
                command = "rm -rf ${sq(rootfsPath)} && mkdir -p ${sq(rootfsPath)} && chmod 755 ${sq(rootfsPath)}",
                timeoutMs = 30_000L,
                cancelToken = cancelToken
            )
            if (!mkRes.isSuccess) {
                throw RuntimeException("Failed to create rootfs directory: ${mkRes.combinedOutput}")
            }

            cancelToken.throwIfCancelled()
            emit("Extracting RootFS", "Extracting Linux archive with root permissions...", null, "-> Extracting ${archiveFile.name} into $rootfsPath", false, false, null)
            extractArchiveAsRoot(archiveFile, rootfsPath, cancelToken) { line ->
                emit("Extracting RootFS", line, null, "   $line", false, false, null)
            }

            cancelToken.throwIfCancelled()
            val flattenScript = """
                if [ ! -d ${sq("$rootfsPath/bin")} ] && [ ! -d ${sq("$rootfsPath/usr")} ] && [ ! -d ${sq("$rootfsPath/etc")} ]; then
                    SUB=""
                    COUNT=0
                    for d in ${sq(rootfsPath)}/*; do
                        [ -d "${'$'}d" ] || continue
                        COUNT=$((COUNT + 1))
                        SUB="${'$'}d"
                    done
                    if [ "${'$'}COUNT" -eq 1 ] && [ -n "${'$'}SUB" ]; then
                        if [ -d "${'$'}SUB/etc" ] || [ -d "${'$'}SUB/usr" ] || [ -d "${'$'}SUB/bin" ]; then
                            mv "${'$'}SUB"/* "${'$'}SUB"/.[!.]* ${sq(rootfsPath)}/ 2>/dev/null || true
                            rmdir "${'$'}SUB" 2>/dev/null || true
                            echo "FLATTENED:${'$'}SUB"
                        fi
                    fi
                fi
            """.trimIndent()
            val flatRes = RootManager.execFast(flattenScript)
            if (flatRes.stdout.contains("FLATTENED:")) {
                emit("Preparing RootFS", "Normalized nested rootfs layout...", null, "-> Flattened nested rootfs directory", false, false, null)
            }

            cancelToken.throwIfCancelled()
            val defaultDnsContent = TerminalPrefs.cachedDefaultDns
                .split(',', ' ', '\n')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString("\n") { "nameserver $it" }
                .ifBlank { "nameserver 8.8.8.8\nnameserver 1.1.1.1" }

            emit("Configuring System", "Setting up mountpoints (including /dev/shm tmpfs), DNS, hosts, and Android network groups...", null, "-> Configuring mountpoints (dev, dev/pts, dev/shm, proc, sys, system, sdcard) & DNS", false, false, null)
            val bootstrapScript = """
                ROOT=${sq(rootfsPath)}
                mkdir -p "${'$'}ROOT/dev" "${'$'}ROOT/dev/pts" "${'$'}ROOT/dev/shm" "${'$'}ROOT/proc" "${'$'}ROOT/sys" "${'$'}ROOT/system" "${'$'}ROOT/sdcard" "${'$'}ROOT/tmp" "${'$'}ROOT/root" "${'$'}ROOT/etc"
                chmod 1777 "${'$'}ROOT/tmp" "${'$'}ROOT/dev/shm"

                rm -f "${'$'}ROOT/etc/resolv.conf"
                cat <<'EOF' > "${'$'}ROOT/etc/resolv.conf"
$defaultDnsContent
EOF
                chmod 644 "${'$'}ROOT/etc/resolv.conf"

                if ! grep -q "127.0.0.1" "${'$'}ROOT/etc/hosts" 2>/dev/null; then
                    cat <<'EOF' > "${'$'}ROOT/etc/hosts"
127.0.0.1 localhost $id
::1 localhost ip6-localhost ip6-loopback
EOF
                fi

                echo ${sq(id)} > "${'$'}ROOT/etc/hostname"

                if [ -f "${'$'}ROOT/etc/group" ]; then
                    grep -q '^aid_inet:' "${'$'}ROOT/etc/group" || echo 'aid_inet:x:3003:root' >> "${'$'}ROOT/etc/group"
                    grep -q '^aid_net_raw:' "${'$'}ROOT/etc/group" || echo 'aid_net_raw:x:3004:root' >> "${'$'}ROOT/etc/group"
                    grep -q '^aid_net_admin:' "${'$'}ROOT/etc/group" || echo 'aid_net_admin:x:3005:root' >> "${'$'}ROOT/etc/group"
                fi

                if [ -d "${'$'}ROOT/etc/apt/apt.conf.d" ]; then
                    echo 'APT::Sandbox::User "root";' > "${'$'}ROOT/etc/apt/apt.conf.d/99chlinux"
                fi

                SHELL_FOUND=""
                for s in ${sq(defaultShell)} /bin/bash /usr/bin/bash /bin/zsh /bin/ash /bin/sh; do
                    if [ -x "${'$'}ROOT${'$'}s" ]; then
                        SHELL_FOUND="${'$'}s"
                        break
                    fi
                done
                echo "DETECTED_SHELL=${'$'}SHELL_FOUND"
                PM_FOUND=""
                if [ -x "${'$'}ROOT/usr/bin/apt-get" ]; then PM_FOUND="apt"
                elif [ -x "${'$'}ROOT/sbin/apk" ] || [ -x "${'$'}ROOT/usr/bin/apk" ]; then PM_FOUND="apk"
                elif [ -x "${'$'}ROOT/usr/bin/pacman" ]; then PM_FOUND="pacman"
                elif [ -x "${'$'}ROOT/usr/bin/xbps-install" ]; then PM_FOUND="xbps"
                elif [ -x "${'$'}ROOT/usr/bin/dnf" ]; then PM_FOUND="dnf"
                elif [ -x "${'$'}ROOT/usr/bin/zypper" ]; then PM_FOUND="zypper"
                fi
                echo "DETECTED_PM=${'$'}PM_FOUND"
            """.trimIndent() + "\n" + pacmanHardeningSnippet(rootfsPath)
            val bootRes = RootManager.execFast(bootstrapScript)
            cancelToken.throwIfCancelled()
            val detectedShell = bootRes.stdout.lineSequence()
                .firstOrNull { it.startsWith("DETECTED_SHELL=") }
                ?.substringAfter("DETECTED_SHELL=")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: defaultShell
            val detectedPm = bootRes.stdout.lineSequence()
                .firstOrNull { it.startsWith("DETECTED_PM=") }
                ?.substringAfter("DETECTED_PM=")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: packageManager

            val installed = InstalledDistro(
                id = id,
                name = displayName,
                distroType = distroType,
                version = version,
                rootfsPath = rootfsPath,
                arch = "aarch64",
                defaultShell = detectedShell,
                defaultUser = "root",
                packageManager = if (packageManager.equals("unknown", ignoreCase = true)) detectedPm else packageManager,
                badgeText = badgeText,
                accentColorHex = accentColorHex,
                installedAt = System.currentTimeMillis(),
                vncConfig = VncConfig(resolution = TerminalPrefs.cachedVncDefaultResolution)
            )

            val updatedList = loadInstalledDistros() + installed
            saveInstalledDistros(updatedList)
            rootfsRegistered = true

            emit("Mounting Partitions", "Mounting dev, dev/pts, dev/shm, proc, sys, system, sdcard...", null, "-> Mounting all 7 required chroot partitions...", false, false, null)
            val (mountOk, mountMsg) = mountAll(installed)
            if (mountOk && installed.packageManager.equals("pacman", ignoreCase = true)) {
                val keyCheck = RootManager.execFast(
                    "if [ -x ${sq("$rootfsPath/usr/bin/pacman-key")} ] && [ ! -f ${sq("$rootfsPath/etc/pacman.d/gnupg/trustdb.gpg")} ]; then echo INIT; else echo SKIP; fi"
                )
                if (keyCheck.stdout.contains("INIT")) {
                    cancelToken.throwIfCancelled()
                    emit("Initializing Keyring", "Setting up Arch Linux pacman keyring...", null, "-> Initializing pacman keyring (pacman-key --init & --populate)...", false, false, null)
                    val chrootBin = RootManager.cachedChrootBinary
                    val keyringScript = """
                        unset LD_PRELOAD LD_LIBRARY_PATH ANDROID_ROOT ANDROID_DATA ANDROID_ASSETS ANDROID_BOOTLOGO BOOTCLASSPATH DEX2OATBOOTCLASSPATH
                        export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
                        export HOME="/root"
                        export LANG="C.UTF-8"
                        export TMPDIR="/tmp"
                        $chrootBin ${sq(rootfsPath)} /bin/sh -c '
                            pacman-key --init && \
                            if [ -f /usr/share/pacman/keyrings/archlinuxarm.gpg ]; then
                                pacman-key --populate archlinuxarm
                            elif [ -f /usr/share/pacman/keyrings/archlinux.gpg ]; then
                                pacman-key --populate archlinux
                            else
                                pacman-key --populate
                            fi
                            RC=${'$'}?
                            gpgconf --homedir /etc/pacman.d/gnupg --kill all 2>/dev/null || true
                            exit ${'$'}RC
                        ' </dev/null
                    """.trimIndent()
                    val keyRes = try {
                        execCancellable(
                            command = keyringScript,
                            timeoutMs = 90_000L,
                            cancelToken = cancelToken
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        com.chlinux.app.root.RootResult(-1, "", t.message ?: t::class.java.simpleName)
                    }
                    if (keyRes.isSuccess) {
                        emit("Initializing Keyring", "Pacman keyring ready", null, "-> Pacman keyring initialized successfully", false, false, null)
                    } else {
                        val note = keyRes.combinedOutput.lineSequence().lastOrNull { it.isNotBlank() }?.take(140)
                            ?: "exit ${keyRes.exitCode}"
                        emit("Initializing Keyring", "Keyring notice: $note", null, "-> Pacman keyring init skipped/notice: $note", false, false, null)
                    }
                }
            }
            emit(
                "Installation Complete",
                if (mountOk) "$displayName is ready!" else "Installed (mount notice: $mountMsg)",
                1f,
                if (mountOk) "-> All 7 partitions mounted successfully!" else "-> Installed with mount notice: $mountMsg",
                true,
                false,
                installed
            )
            return installed
        } catch (t: Throwable) {
            if (rootfsDirCreated && !rootfsRegistered) {
                withContext(NonCancellable) {
                    runCatching { RootManager.exec("rm -rf ${sq(rootfsPath)}", timeoutMs = 30_000L) }
                }
            }
            throw t
        }
    }

    private suspend fun extractArchiveAsRoot(
        archiveFile: File,
        rootfsPath: String,
        cancelToken: InstallCancelToken,
        onStatus: (String) -> Unit
    ) {
        val lower = archiveFile.name.lowercase(Locale.US)
        val bb = RootManager.cachedBusyBox
        val tarBin = if (bb != null) "$bb tar" else "tar"
        val archivePath = archiveFile.absolutePath

        if (lower.endsWith(".tar.zst") || lower.endsWith(".tzst")) {
            val nativeZstd = RootManager.execFast(
                """
                if command -v zstd >/dev/null 2>&1; then
                    echo "SYS_ZSTD"
                elif command -v zstdcat >/dev/null 2>&1; then
                    echo "SYS_ZSTDCAT"
                else
                    echo "JNI_ZSTD"
                fi
                """.trimIndent()
            ).stdout.trim()

            when {
                nativeZstd.contains("SYS_ZSTD") -> {
                    onStatus("Extracting .tar.zst via system zstd + tar...")
                    val res = execCancellable(
                        command = "zstd -dc ${sq(archivePath)} | $tarBin -xpf - -C ${sq(rootfsPath)}",
                        timeoutMs = 300_000L,
                        cancelToken = cancelToken
                    )
                    if (res.isSuccess) return
                    onStatus("System zstd failed (${res.exitCode}), falling back to built-in Zstd...")
                }

                nativeZstd.contains("SYS_ZSTDCAT") -> {
                    onStatus("Extracting .tar.zst via zstdcat + tar...")
                    val res = execCancellable(
                        command = "zstdcat ${sq(archivePath)} | $tarBin -xpf - -C ${sq(rootfsPath)}",
                        timeoutMs = 300_000L,
                        cancelToken = cancelToken
                    )
                    if (res.isSuccess) return
                    onStatus("zstdcat failed (${res.exitCode}), falling back to built-in Zstd...")
                }
            }

            onStatus("Decompressing Zstandard (.tar.zst) -> root tar...")
            pipeStreamToRootTar(
                archiveFile = archiveFile,
                decompressWrapper = { raw -> ZstdInputStream(raw) },
                tarBin = tarBin,
                rootfsPath = rootfsPath,
                cancelToken = cancelToken
            )
            return
        }

        if (lower.endsWith(".tar.xz") || lower.endsWith(".txz")) {
            val nativeTest = RootManager.execFast(
                """
                if [ -n "${bb.orEmpty()}" ] && ${bb.orEmpty()} xzcat --help >/dev/null 2>&1; then
                    echo "BB_XZ"
                elif command -v xz >/dev/null 2>&1; then
                    echo "SYS_XZ"
                else
                    echo "JAVA_XZ"
                fi
                """.trimIndent()
            ).stdout.trim()

            when {
                nativeTest.contains("BB_XZ") && bb != null -> {
                    onStatus("Extracting .tar.xz via BusyBox xzcat + tar...")
                    val res = execCancellable(
                        command = "$bb xzcat ${sq(archivePath)} | $tarBin -xpf - -C ${sq(rootfsPath)}",
                        timeoutMs = 300_000L,
                        cancelToken = cancelToken
                    )
                    if (res.isSuccess) return
                    onStatus("BusyBox xzcat failed (${res.exitCode}), falling back to pure-Java XZ...")
                }

                nativeTest.contains("SYS_XZ") -> {
                    onStatus("Extracting .tar.xz via xz + tar...")
                    val res = execCancellable(
                        command = "xz -dc ${sq(archivePath)} | $tarBin -xpf - -C ${sq(rootfsPath)}",
                        timeoutMs = 300_000L,
                        cancelToken = cancelToken
                    )
                    if (res.isSuccess) return
                    onStatus("System xz failed (${res.exitCode}), falling back to pure-Java XZ...")
                }
            }

            onStatus("Decompressing XZ stream -> root tar...")
            pipeStreamToRootTar(
                archiveFile = archiveFile,
                decompressWrapper = { raw -> XZInputStream(raw) },
                tarBin = tarBin,
                rootfsPath = rootfsPath,
                cancelToken = cancelToken
            )
            return
        }

        if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) {
            onStatus("Extracting .tar.gz with root tar...")
            val res = execCancellable(
                command = "$tarBin -xzpf ${sq(archivePath)} -C ${sq(rootfsPath)}",
                timeoutMs = 300_000L,
                cancelToken = cancelToken
            )
            if (res.isSuccess) return
            onStatus("Direct tar -xzpf failed (${res.exitCode}), piping GZIP -> root tar...")
            pipeStreamToRootTar(
                archiveFile = archiveFile,
                decompressWrapper = { raw -> GZIPInputStream(raw) },
                tarBin = tarBin,
                rootfsPath = rootfsPath,
                cancelToken = cancelToken
            )
            return
        }

        if (lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2")) {
            onStatus("Extracting .tar.bz2 with root tar...")
            val res = execCancellable(
                command = "$tarBin -xjpf ${sq(archivePath)} -C ${sq(rootfsPath)}",
                timeoutMs = 300_000L,
                cancelToken = cancelToken
            )
            if (!res.isSuccess) {
                throw RuntimeException("Failed to extract .tar.bz2: ${res.combinedOutput}")
            }
            return
        }

        onStatus("Extracting archive with root tar...")
        val res = execCancellable(
            command = "$tarBin -xpf ${sq(archivePath)} -C ${sq(rootfsPath)}",
            timeoutMs = 300_000L,
            cancelToken = cancelToken
        )
        if (!res.isSuccess) {
            throw RuntimeException("Failed to extract archive: ${res.combinedOutput}")
        }
    }

    private fun pipeStreamToRootTar(
        archiveFile: File,
        decompressWrapper: (InputStream) -> InputStream,
        tarBin: String,
        rootfsPath: String,
        cancelToken: InstallCancelToken
    ) {
        cancelToken.throwIfCancelled()
        val tarProcess = ProcessBuilder(
            *RootManager.buildSuCommandArgs("$tarBin -xpf - -C ${sq(rootfsPath)}")
        ).redirectErrorStream(true).start()

        val errOutput = StringBuilder()
        val readerThread = Thread {
            try {
                tarProcess.inputStream.bufferedReader().use { br ->
                    var line: String?
                    while (br.readLine().also { line = it } != null) {
                        errOutput.append(line).append('\n')
                    }
                }
            } catch (_: Throwable) {
            }
        }
        readerThread.start()

        var catProcess: Process? = null
        val unregisterAbort = cancelToken.registerAbort {
            runCatching { tarProcess.destroyForcibly() }
            runCatching { catProcess?.destroyForcibly() }
        }

        try {
            val rawStream: InputStream = if (archiveFile.canRead()) {
                BufferedInputStream(FileInputStream(archiveFile), 65536)
            } else {
                val cp = ProcessBuilder(
                    *RootManager.buildSuCommandArgs("cat ${sq(archiveFile.absolutePath)}")
                ).start()
                catProcess = cp
                if (cancelToken.isCancelled) {
                    runCatching { cp.destroyForcibly() }
                    cancelToken.throwIfCancelled()
                }
                BufferedInputStream(cp.inputStream, 65536)
            }

            decompressWrapper(rawStream).use { input ->
                BufferedOutputStream(tarProcess.outputStream, 65536).use { out ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        cancelToken.throwIfCancelled()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                    out.flush()
                }
            }
        } finally {
            unregisterAbort()
            catProcess?.destroy()
            readerThread.join(5000)
        }

        cancelToken.throwIfCancelled()
        val exitCode = tarProcess.waitFor()
        cancelToken.throwIfCancelled()
        if (exitCode != 0) {
            throw RuntimeException("Root tar extraction failed (exit $exitCode): ${errOutput.toString().take(400)}")
        }
    }

    private fun resolveDownloadUrl(
        source: DownloadSource,
        cancelToken: InstallCancelToken = InstallCancelToken()
    ): String {
        return when (source) {
            is DownloadSource.DirectUrl -> source.url

            is DownloadSource.AlpineLatest -> {
                try {
                    val yaml = fetchText("https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/aarch64/latest-releases.yaml", cancelToken)
                    val match = Regex("""file:\s*(alpine-minirootfs-[0-9.]+-aarch64\.tar\.gz)""").find(yaml)
                    val file = match?.groupValues?.getOrNull(1)
                    if (!file.isNullOrBlank()) {
                        "https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/aarch64/$file"
                    } else {
                        source.fallbackUrl
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    source.fallbackUrl
                }
            }

            is DownloadSource.UbuntuBaseLatest -> {
                try {
                    val html = fetchText(source.releaseDirUrl, cancelToken)
                    val files = Regex("""ubuntu-base-[0-9.]+-base-arm64\.tar\.gz""")
                        .findAll(html)
                        .map { it.value }
                        .distinct()
                        .sorted()
                        .toList()
                    val latest = files.lastOrNull()
                    if (!latest.isNullOrBlank()) {
                        source.releaseDirUrl.trimEnd('/') + "/" + latest
                    } else {
                        source.fallbackUrl
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    source.fallbackUrl
                }
            }

            is DownloadSource.LxcLatest -> {
                val html = fetchText(source.baseDirUrl, cancelToken)
                val dirs = Regex("""([0-9]{8}_[0-9]{2}:[0-9]{2})""")
                    .findAll(html)
                    .map { it.groupValues[1] }
                    .distinct()
                    .sorted()
                    .toList()
                val latestDir = dirs.lastOrNull()
                    ?: throw RuntimeException("No latest build found at ${source.baseDirUrl}")
                source.baseDirUrl.trimEnd('/') + "/" + latestDir + "/rootfs.tar.xz"
            }

            is DownloadSource.VoidLatest -> {
                try {
                    val html = fetchText(source.baseDirUrl, cancelToken)
                    val files = Regex("""void-aarch64-ROOTFS-[0-9]+\.tar\.xz""")
                        .findAll(html)
                        .map { it.value }
                        .distinct()
                        .sorted()
                        .toList()
                    val latest = files.lastOrNull()
                    if (!latest.isNullOrBlank()) {
                        source.baseDirUrl.trimEnd('/') + "/" + latest
                    } else {
                        source.fallbackUrl
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    source.fallbackUrl
                }
            }
        }
    }

    private fun openConnectionFollowingRedirects(
        urlStr: String,
        maxRedirects: Int = 6,
        rangeStart: Long = 0L,
        cancelToken: InstallCancelToken = InstallCancelToken()
    ): HttpURLConnection {
        var currentUrl = urlStr
        repeat(maxRedirects) {
            cancelToken.throwIfCancelled()
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 25_000
                readTimeout = 45_000
                setRequestProperty("User-Agent", "ChLinux/2.4 (Android; ARM64)")
                setRequestProperty("Accept-Encoding", "identity")
                if (rangeStart > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStart-")
                }
            }
            val unregister = cancelToken.registerAbort {
                runCatching { conn.disconnect() }
            }
            val code = try {
                conn.responseCode
            } catch (t: Throwable) {
                unregister()
                runCatching { conn.disconnect() }
                cancelToken.throwIfCancelled()
                throw t
            }
            unregister()
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) {
                    throw RuntimeException("HTTP redirect $code missing Location header")
                }
                currentUrl = URL(URL(currentUrl), loc).toString()
            } else {
                if (code in 200..299 || (code == 416 && rangeStart > 0L)) {
                    return conn
                }
                conn.disconnect()
                throw HttpStatusException(code, "HTTP $code while accessing $currentUrl")
            }
        }
        throw RuntimeException("Too many redirects while downloading $urlStr")
    }

    private fun fetchText(
        urlStr: String,
        cancelToken: InstallCancelToken = InstallCancelToken()
    ): String {
        val conn = openConnectionFollowingRedirects(urlStr, cancelToken = cancelToken)
        val unregister = cancelToken.registerAbort {
            runCatching { conn.disconnect() }
        }
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (t: Throwable) {
            cancelToken.throwIfCancelled()
            throw t
        } finally {
            unregister()
            conn.disconnect()
        }
    }

    private suspend fun downloadFileWithProgress(
        urlStr: String,
        destFile: File,
        cancelToken: InstallCancelToken = InstallCancelToken(),
        onRetryNotice: (String) -> Unit = {},
        onProgress: (downloaded: Long, total: Long, bytesPerSec: Long) -> Unit
    ) {
        if (destFile.exists()) {
            destFile.delete()
        }

        val backoffMs = listOf(1500L, 3000L, 5000L, 8000L)
        val contentRangeRegex = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)
        val totalRangeRegex = Regex("""bytes\s+\*/(\d+)""", RegexOption.IGNORE_CASE)

        var knownTotal = -1L
        var attempt = 0
        while (true) {
            cancelToken.throwIfCancelled()
            val reqRangeStart = if (destFile.exists()) destFile.length() else 0L
            var downloaded = reqRangeStart
            var conn: HttpURLConnection? = null
            var unregisterAbort: () -> Unit = {}

            try {
                conn = openConnectionFollowingRedirects(
                    urlStr = urlStr,
                    rangeStart = reqRangeStart,
                    cancelToken = cancelToken
                )
                val activeConn = conn
                unregisterAbort = cancelToken.registerAbort {
                    runCatching { activeConn.disconnect() }
                }

                val code = activeConn.responseCode
                val contentRange = activeConn.getHeaderField("Content-Range")
                val append: Boolean

                if (code == 416) {
                    val totalFrom416 = contentRange?.let { totalRangeRegex.find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }
                    if (totalFrom416 != null && downloaded >= totalFrom416 && downloaded > 0L) {
                        onProgress(downloaded, totalFrom416, 0L)
                        return
                    }
                    destFile.delete()
                    knownTotal = -1L
                    throw IOException("Server returned HTTP 416 for offset $reqRangeStart; restarting download")
                } else if (code == 206 && reqRangeStart > 0L) {
                    val match = contentRange?.let { contentRangeRegex.find(it) }
                    val startByte = match?.groupValues?.getOrNull(1)?.toLongOrNull()
                    val totalHeader = match?.groupValues?.getOrNull(3)?.takeIf { it != "*" }?.toLongOrNull()
                    if (startByte != reqRangeStart) {
                        destFile.delete()
                        knownTotal = -1L
                        throw IOException("Invalid Content-Range ($contentRange); restarting download")
                    }
                    if (totalHeader != null && totalHeader > 0L) {
                        knownTotal = totalHeader
                    }
                    append = true
                } else {
                    downloaded = 0L
                    val cl = activeConn.contentLengthLong
                    knownTotal = if (cl > 0L) cl else -1L
                    append = false
                }

                var lastEmitTime = System.currentTimeMillis()
                var bytesSinceLastEmit = 0L
                var smoothedSpeed = 0L
                onProgress(downloaded, knownTotal, 0L)

                BufferedInputStream(activeConn.inputStream, 131072).use { input ->
                    BufferedOutputStream(FileOutputStream(destFile, append), 262144).use { output ->
                        val buf = ByteArray(65536)
                        while (true) {
                            cancelToken.throwIfCancelled()
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            downloaded += n
                            bytesSinceLastEmit += n
                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastEmitTime
                            if (elapsedMs >= 400L) {
                                val instantSpeed = (bytesSinceLastEmit * 1000L) / elapsedMs.coerceAtLeast(1L)
                                smoothedSpeed = if (smoothedSpeed == 0L) {
                                    instantSpeed
                                } else {
                                    ((smoothedSpeed * 7L) + (instantSpeed * 3L)) / 10L
                                }
                                lastEmitTime = now
                                bytesSinceLastEmit = 0L
                                onProgress(downloaded, knownTotal, smoothedSpeed)
                            }
                        }
                        output.flush()
                    }
                }

                cancelToken.throwIfCancelled()
                if (downloaded <= 0L) {
                    throw IOException("Downloaded file is empty")
                }
                if (knownTotal > 0L && downloaded < knownTotal) {
                    throw IOException("Incomplete download (${formatBytes(downloaded)} / ${formatBytes(knownTotal)})")
                }
                onProgress(downloaded, knownTotal, 0L)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                cancelToken.throwIfCancelled()
                if (t is HttpStatusException && t.code in 400..499 && t.code != 408 && t.code != 429 && t.code != 416) {
                    throw t
                }
                if (attempt >= backoffMs.size) {
                    throw t
                }
                val partialSize = if (destFile.exists()) destFile.length() else 0L
                val waitMs = backoffMs[attempt]
                val waitSec = (waitMs / 1000L).coerceAtLeast(1L)
                val reason = t.message ?: t::class.java.simpleName
                val resumeLabel = if (partialSize > 0L) {
                    "Resuming from ${formatBytes(partialSize)}"
                } else {
                    "Retrying download"
                }
                onRetryNotice("Connection interrupted ($reason). $resumeLabel in ${waitSec}s (retry ${attempt + 1}/${backoffMs.size})...")
                attempt++
                delay(waitMs)
            } finally {
                unregisterAbort()
                runCatching { conn?.disconnect() }
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}
