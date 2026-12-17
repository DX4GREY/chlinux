package com.chlinux.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.chlinux.app.MainActivity
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.root.RootManager
import com.chlinux.app.service.ChrootTerminalService
import com.chlinux.app.terminal.ChrootSessionManager
import com.chlinux.app.terminal.CommandSnippet
import com.chlinux.app.terminal.ExtraKeysPreset
import com.chlinux.app.terminal.PtySession
import com.chlinux.app.terminal.TerminalCanvasView
import com.chlinux.app.terminal.TerminalColors
import com.chlinux.app.terminal.TerminalPrefs
import com.chlinux.app.terminal.VolumeKeyAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class TermuxExtraKey(
    val label: String,
    val secondaryLabel: String? = null,
    val isActive: Boolean = false,
    val repeatable: Boolean = false,
    val onTap: () -> Unit,
    val onLongPress: (() -> Unit)? = null
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TerminalScreen(
    distro: InstalledDistro,
    initialSessionId: String? = null,
    availableDistros: List<InstalledDistro> = emptyList(),
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    val sessions by ChrootSessionManager.sessions.collectAsState()
    val wakeLockHolders by ChrootSessionManager.wakeLockHolders.collectAsState()

    var activeSessionId by remember { mutableStateOf<String?>(initialSessionId) }
    var hasObservedNonEmptySessions by remember { mutableStateOf(sessions.isNotEmpty()) }
    var showTabGrid by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showNewTabPicker by remember { mutableStateOf(false) }
    var detectedLinks by remember { mutableStateOf<List<String>>(emptyList()) }
    var showLinksDialog by remember { mutableStateOf(false) }
    var isSelecting by remember { mutableStateOf(false) }

    var snippets by remember { mutableStateOf(TerminalPrefs.getSnippets(context)) }
    var showSnippetsDialog by remember { mutableStateOf(false) }
    var showAddSnippetDialog by remember { mutableStateOf(false) }
    var newSnippetTitle by remember { mutableStateOf("") }
    var newSnippetCommand by remember { mutableStateOf("") }
    var newSnippetRunImmediately by remember { mutableStateOf(true) }

    var ctrlSticky by remember { mutableStateOf(false) }
    var altSticky by remember { mutableStateOf(false) }
    var fontSizeSp by remember { mutableFloatStateOf(TerminalPrefs.getFontSizeSp(context)) }
    val cursorStyle = remember { TerminalPrefs.getCursorStyle(context) }
    val cursorBlink = remember { TerminalPrefs.getCursorBlink(context) }
    val lineSpacing = remember { TerminalPrefs.getLineSpacing(context) }
    val terminalPaddingDp = remember { TerminalPrefs.getTerminalPaddingDp(context) }
    val extraKeysPreset = remember { TerminalPrefs.getExtraKeysPreset(context) }
    val volumeKeyAction = remember { TerminalPrefs.getVolumeKeyAction(context) }
    val customTypeface = remember { TerminalPrefs.loadTerminalTypeface(context) }
    val wallpaperDim = remember { TerminalPrefs.getTerminalWallpaperDim(context) }
    val wallpaperBitmap = remember {
        val f = TerminalPrefs.getTerminalWallpaperFile(context)
        if (f.exists() && f.length() > 0L) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 2560) {
                    sample *= 2
                }
                BitmapFactory.decodeFile(
                    f.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                )?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }
    val keepScreenOn = remember { TerminalPrefs.getKeepScreenOn(context) }
    val colorScheme = remember { TerminalPrefs.getColorScheme(context) }
    val hapticEnabled = remember { TerminalPrefs.getHapticEnabled(context) }
    val showExtraKeys = remember { TerminalPrefs.getShowExtraKeys(context) }
    val autoShowKeyboard = remember { TerminalPrefs.getAutoShowKeyboard(context) }
    val confirmCloseTab = remember { TerminalPrefs.getConfirmCloseTab(context) }
    var pendingCloseSessionId by remember { mutableStateOf<String?>(null) }
    var terminalViewRef by remember { mutableStateOf<TerminalCanvasView?>(null) }

    val screenScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findCurrentMatch by remember { mutableStateOf(0) }
    var findTotalMatches by remember { mutableStateOf(0) }

    fun applyAndSaveZoom(newSp: Float) {
        val clamped = newSp.coerceIn(TerminalPrefs.MIN_FONT_SIZE_SP, TerminalPrefs.MAX_FONT_SIZE_SP)
        fontSizeSp = clamped
        TerminalPrefs.saveFontSizeSp(context, clamped)
        terminalViewRef?.setFontSizeSp(clamped, notifyListener = false)
    }

    // Intercept hardware Volume keys reliably at the Activity level when Volume Keys Action is enabled
    val hostActivity = remember(context) { context as? MainActivity }
    DisposableEffect(hostActivity, volumeKeyAction, hapticEnabled) {
        if (hostActivity != null && volumeKeyAction != VolumeKeyAction.SYSTEM) {
            hostActivity.volumeKeyInterceptor = { keyCode, isDown ->
                if (isDown) {
                    when (volumeKeyAction) {
                        VolumeKeyAction.ZOOM -> {
                            val step = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) 1f else -1f
                            applyAndSaveZoom(fontSizeSp + step)
                        }
                        VolumeKeyAction.MODIFIERS -> {
                            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                                ctrlSticky = !ctrlSticky
                            } else {
                                altSticky = !altSticky
                            }
                            if (hapticEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        VolumeKeyAction.SYSTEM -> Unit
                    }
                }
                true
            }
        }
        onDispose {
            hostActivity?.volumeKeyInterceptor = null
        }
    }

    // Ensure an active session exists when entering TerminalScreen
    LaunchedEffect(distro.id, initialSessionId) {
        val target = if (!initialSessionId.isNullOrBlank()) {
            ChrootSessionManager.findSessionById(initialSessionId)
        } else {
            null
        } ?: ChrootSessionManager.getOrCreateSessionForDistro(distro)

        activeSessionId = target.sessionId
        if (!target.isRunning.value && target.exitCode.value == null) {
            target.start()
        }
    }

    // Auto-exit terminal ONLY after sessions have actually been observed non-empty and then become empty
    LaunchedEffect(sessions) {
        if (sessions.isNotEmpty()) {
            hasObservedNonEmptySessions = true
            if (sessions.none { it.sessionId == activeSessionId }) {
                activeSessionId = sessions.last().sessionId
            }
        } else if (hasObservedNonEmptySessions) {
            onBack()
        }
    }

    val activeSession = sessions.firstOrNull { it.sessionId == activeSessionId } ?: sessions.lastOrNull()
    val activeDistro = activeSession?.distro ?: distro
    val hasWakeLock = activeSession != null && activeSession.sessionId in wakeLockHolders

    BackHandler(enabled = isSelecting || showTabGrid || showFindBar) {
        if (isSelecting) {
            terminalViewRef?.clearSelection()
            isSelecting = false
        } else if (showFindBar) {
            showFindBar = false
            findQuery = ""
            findCurrentMatch = 0
            findTotalMatches = 0
            terminalViewRef?.clearSearch()
        } else if (showTabGrid) {
            showTabGrid = false
        }
    }

    fun openNewTab(targetDistro: InstalledDistro = activeDistro) {
        if (targetDistro.isHostShell) {
            val created = ChrootSessionManager.createNewSession(targetDistro)
            created.start()
            activeSessionId = created.sessionId
            showTabGrid = false
            return
        }
        if (targetDistro.id == activeDistro.id) {
            val created = ChrootSessionManager.createNewSession(targetDistro)
            created.start()
            activeSessionId = created.sessionId
            showTabGrid = false
            return
        }
        screenScope.launch {
            val statuses = ChrootManager.getMountStatuses(targetDistro)
            if (statuses.any { !it.isMounted }) {
                Toast.makeText(context, "Mounting ${targetDistro.name}...", Toast.LENGTH_SHORT).show()
                val (ok, msg) = ChrootManager.mountAll(targetDistro)
                if (!ok) {
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    return@launch
                }
            }
            val created = ChrootSessionManager.createNewSession(targetDistro)
            created.start()
            activeSessionId = created.sessionId
            showTabGrid = false
        }
    }

    fun requestCloseSession(sid: String) {
        val target = ChrootSessionManager.findSessionById(sid)
        if (confirmCloseTab && target != null && target.isRunning.value) {
            pendingCloseSessionId = sid
        } else {
            ChrootSessionManager.closeSessionById(sid)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.surfaceContainer)
    ) {
        // Static full-screen wallpaper anchored to root window bounds so it never shifts or zooms when IME opens
        if (wallpaperBitmap != null && !showTabGrid && activeSession != null) {
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Keep status bar & navigation bar areas cleanly framed over the static wallpaper
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(cs.surfaceContainer)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsBottomHeight(WindowInsets.navigationBars)
                    .background(cs.surfaceContainer)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        ) {
            // Chrome-Android-style Tab Strip Top Bar
            Surface(
                color = cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Scrollable Chrome-style session tabs
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        sessions.forEach { sess ->
                            val isSelected = sess.sessionId == activeSession?.sessionId
                            val tabHasWakeLock = sess.sessionId in wakeLockHolders
                            ChromeSessionTab(
                                session = sess,
                                selected = isSelected,
                                hasWakeLock = tabHasWakeLock,
                                onSelect = {
                                    activeSessionId = sess.sessionId
                                    showTabGrid = false
                                },
                                onClose = {
                                    requestCloseSession(sess.sessionId)
                                }
                            )
                        }

                        // "+" New Tab button right beside tabs (long-press to pick another distro / Host Root Shell)
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .combinedClickable(
                                        onClick = { openNewTab(activeDistro) },
                                        onLongClick = {
                                            if (hapticEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            showNewTabPicker = true
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "New Tab (hold for distro picker)",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showNewTabPicker,
                                onDismissRequest = { showNewTabPicker = false }
                            ) {
                                val pickerList = availableDistros.ifEmpty {
                                    if (activeDistro.isHostShell) emptyList() else listOf(activeDistro)
                                }
                                pickerList.forEach { d ->
                                    DropdownMenuItem(
                                        text = { Text("${d.name} (${d.badgeText})") },
                                        leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                                        onClick = {
                                            showNewTabPicker = false
                                            openNewTab(d)
                                        }
                                    )
                                }
                                if (pickerList.isNotEmpty()) {
                                    HorizontalDivider()
                                }
                                DropdownMenuItem(
                                    text = { Text("Android Root Shell (SU)") },
                                    leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null, tint = cs.primary) },
                                    onClick = {
                                        showNewTabPicker = false
                                        openNewTab(InstalledDistro.androidHostShell())
                                    }
                                )
                            }
                        }
                    }

                    // Quick Command Snippets / Macros button
                    IconButton(
                        onClick = { showSnippetsDialog = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = "Command Snippets",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Classic Chrome Android numbered tab switcher square [ N ]
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(
                                width = 1.8.dp,
                                color = if (showTabGrid) cs.primary else cs.onSurfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { showTabGrid = !showTabGrid },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${sessions.size.coerceAtLeast(1)}",
                            color = if (showTabGrid) cs.primary else cs.onSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    // Compact overflow actions menu
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            if (activeSession != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(if (hasWakeLock) "Release WakeLock" else "Acquire WakeLock")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Bolt,
                                            contentDescription = null,
                                            tint = if (hasWakeLock) cs.primary else cs.onSurfaceVariant
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        ChrootTerminalService.toggleWakeLock(context, activeSession.sessionId)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Command Snippets") },
                                leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showSnippetsDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Find in Output") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showTabGrid = false
                                    showFindBar = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Open Links") },
                                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    val fullText = terminalViewRef?.dumpFullOutputText().orEmpty()
                                    val urlRegex = Regex("""https?://[^\s<>'"`)\]}]+""")
                                    val urls = urlRegex.findAll(fullText)
                                        .map { it.value.trimEnd('.', ',', ';', ':', '!', '?') }
                                        .filter { it.length > 10 }
                                        .toList()
                                        .asReversed()
                                        .distinct()
                                        .take(25)
                                    if (urls.isEmpty()) {
                                        Toast.makeText(context, "No URLs found in terminal output", Toast.LENGTH_SHORT).show()
                                    } else {
                                        detectedLinks = urls
                                        showLinksDialog = true
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save Output (.txt)") },
                                leadingIcon = { Icon(Icons.Rounded.SaveAlt, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    val output = terminalViewRef?.dumpFullOutputText().orEmpty()
                                    if (output.isBlank()) {
                                        Toast.makeText(context, "Terminal output is empty", Toast.LENGTH_SHORT).show()
                                    } else {
                                        screenScope.launch {
                                            val savedPath = withContext(Dispatchers.IO) {
                                                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                                                val safeName = activeDistro.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                                val fileName = "chlinux-log-$safeName-$stamp.txt"
                                                val cacheTmp = File(context.cacheDir, fileName)
                                                cacheTmp.writeText(output)
                                                val dest = "/storage/emulated/0/Download/$fileName"
                                                val res = RootManager.exec(
                                                    "mkdir -p /storage/emulated/0/Download && cp '${cacheTmp.absolutePath}' '$dest' && chmod 644 '$dest'"
                                                )
                                                cacheTmp.delete()
                                                if (res.isSuccess) "/sdcard/Download/$fileName" else null
                                            }
                                            Toast.makeText(
                                                context,
                                                if (savedPath != null) "Saved log to $savedPath" else "Failed to save terminal log",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Select Text") },
                                leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showTabGrid = false
                                    terminalViewRef?.startSelectionFromMenu()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Copy Screen") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    val text = terminalViewRef?.dumpVisibleScreenText().orEmpty()
                                    if (text.isNotBlank()) {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("ChLinux Terminal", text))
                                        Toast.makeText(context, "Terminal screen copied", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Paste") },
                                leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                    if (clip.isNotEmpty()) {
                                        activeSession?.paste(clip)
                                    }
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Zoom In (${String.format(java.util.Locale.US, "%.1f", fontSizeSp)})") },
                                leadingIcon = { Icon(Icons.Rounded.ZoomIn, contentDescription = null) },
                                onClick = {
                                    val step = if (fontSizeSp < 8f) 1f else 1.5f
                                    applyAndSaveZoom(fontSizeSp + step)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Zoom Out (${String.format(java.util.Locale.US, "%.1f", fontSizeSp)})") },
                                leadingIcon = { Icon(Icons.Rounded.ZoomOut, contentDescription = null) },
                                onClick = {
                                    val step = if (fontSizeSp <= 8f) 1f else 1.5f
                                    applyAndSaveZoom(fontSizeSp - step)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Reset Zoom") },
                                onClick = {
                                    showOverflowMenu = false
                                    applyAndSaveZoom(TerminalPrefs.DEFAULT_FONT_SIZE_SP)
                                }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = cs.outlineVariant)

            // Find in Scrollback inline bar
            if (showFindBar && !showTabGrid) {
                Surface(
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { q ->
                                findQuery = q
                                val (cur, tot) = terminalViewRef?.updateSearch(q) ?: (0 to 0)
                                findCurrentMatch = cur
                                findTotalMatches = tot
                            },
                            placeholder = { Text("Find in scrollback...", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$findCurrentMatch/$findTotalMatches",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = {
                                val (cur, tot) = terminalViewRef?.stepSearchMatch(-1) ?: (0 to 0)
                                findCurrentMatch = cur
                                findTotalMatches = tot
                            },
                            enabled = findTotalMatches > 0,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match", modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = {
                                val (cur, tot) = terminalViewRef?.stepSearchMatch(1) ?: (0 to 0)
                                findCurrentMatch = cur
                                findTotalMatches = tot
                            },
                            enabled = findTotalMatches > 0,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match", modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = {
                                showFindBar = false
                                findQuery = ""
                                findCurrentMatch = 0
                                findTotalMatches = 0
                                terminalViewRef?.clearSearch()
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close find", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                HorizontalDivider(color = cs.outlineVariant)
            }

            if (showTabGrid) {
                // Chrome Android Tab Switcher Grid View
                ChromeTabGridOverview(
                    sessions = sessions,
                    activeSessionId = activeSession?.sessionId,
                    wakeLockHolders = wakeLockHolders,
                    onSelectSession = { sid ->
                        activeSessionId = sid
                        showTabGrid = false
                    },
                    onCloseSession = { sid ->
                        requestCloseSession(sid)
                    },
                    onNewTab = { openNewTab() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else if (activeSession != null) {
                // Native PTY Terminal Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clipToBounds()
                        .background(if (wallpaperBitmap != null) Color.Transparent else Color(colorScheme.bg))
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val padPx = (terminalPaddingDp * ctx.resources.displayMetrics.density).roundToInt()
                            TerminalCanvasView(ctx).apply {
                                setPadding(padPx, (padPx / 2).coerceAtLeast(2), padPx, (padPx / 2).coerceAtLeast(2))
                                setFontSizeSp(fontSizeSp, notifyListener = false)
                                this.customTypeface = customTypeface
                                this.lineSpacingMultiplier = lineSpacing
                                this.cursorStyle = cursorStyle
                                this.cursorBlinkEnabled = cursorBlink
                                this.colorScheme = colorScheme
                                this.backgroundAlpha = if (wallpaperBitmap != null) {
                                    (wallpaperDim * 255f).roundToInt().coerceIn(40, 255)
                                } else {
                                    255
                                }
                                this.volumeKeyAction = volumeKeyAction
                                this.onVolumeModifierToggle = { isCtrl ->
                                    if (isCtrl) ctrlSticky = !ctrlSticky else altSticky = !altSticky
                                    if (hapticEnabled) {
                                        post { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                    }
                                }
                                this.keepScreenOn = keepScreenOn
                                this.session = activeSession
                                activeSession.onBellEvent = {
                                    if (hapticEnabled) {
                                        post { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                                    }
                                }
                                this.onModifierConsumed = {
                                    ctrlSticky = false
                                    altSticky = false
                                }
                                this.onFontSizeChanged = { savedSp ->
                                    fontSizeSp = savedSp
                                    TerminalPrefs.saveFontSizeSp(ctx, savedSp)
                                }
                                this.onSelectionModeChanged = { active ->
                                    isSelecting = active
                                }
                                terminalViewRef = this
                                post {
                                    syncTerminalSize()
                                    requestFocus()
                                    if (autoShowKeyboard) {
                                        showKeyboard()
                                    }
                                }
                            }
                        },
                        update = { view ->
                            if (view.session !== activeSession) {
                                view.session = activeSession
                            }
                            activeSession.onBellEvent = {
                                if (hapticEnabled) {
                                    view.post { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                                }
                            }
                            view.customTypeface = customTypeface
                            view.lineSpacingMultiplier = lineSpacing
                            view.cursorStyle = cursorStyle
                            view.cursorBlinkEnabled = cursorBlink
                            view.colorScheme = colorScheme
                            view.backgroundAlpha = if (wallpaperBitmap != null) {
                                (wallpaperDim * 255f).roundToInt().coerceIn(40, 255)
                            } else {
                                255
                            }
                            view.volumeKeyAction = volumeKeyAction
                            view.keepScreenOn = keepScreenOn
                            view.ctrlStickyActive = ctrlSticky
                            view.altStickyActive = altSticky
                        }
                    )

                    // Floating Selection Action Bar (Copy / Select All / Paste / Cancel)
                    if (isSelecting) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = cs.surfaceContainerHighest,
                            shadowElevation = 6.dp,
                            border = BorderStroke(1.dp, cs.outlineVariant),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                SelectionBarAction(
                                    label = "Copy",
                                    accent = true,
                                    onClick = {
                                        val selected = terminalViewRef?.getSelectedText().orEmpty()
                                        if (selected.isNotEmpty()) {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("ChLinux", selected))
                                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                                        }
                                        terminalViewRef?.clearSelection()
                                    }
                                )
                                SelectionBarAction(
                                    label = "Select All",
                                    onClick = {
                                        terminalViewRef?.selectAllVisible()
                                    }
                                )
                                SelectionBarAction(
                                    label = "Paste",
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        if (clip.isNotEmpty()) {
                                            activeSession.paste(clip)
                                        }
                                        terminalViewRef?.clearSelection()
                                    }
                                )
                                IconButton(
                                    onClick = { terminalViewRef?.clearSelection() },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Cancel selection",
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Authentic Termux Extra Keys Bar (supports Full 2-Row, Compact 1-Row, and Coding/Vim)
                if (showExtraKeys) {
                    TermuxExtraKeysBar(
                        session = activeSession,
                        preset = extraKeysPreset,
                        ctrlActive = ctrlSticky,
                        altActive = altSticky,
                        hapticEnabled = hapticEnabled,
                        onToggleCtrl = { ctrlSticky = !ctrlSticky },
                        onToggleAlt = { altSticky = !altSticky }
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color(TerminalColors.DEFAULT_BG)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.8.dp
                        )
                        Text(
                            text = "Starting chroot session...",
                            color = Color(TerminalColors.DEFAULT_FG).copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }

    // Command Snippets / Quick Macros Dialog
    if (showSnippetsDialog) {
        AlertDialog(
            onDismissRequest = { showSnippetsDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Command Snippets")
                    TextButton(
                        onClick = {
                            newSnippetTitle = ""
                            newSnippetCommand = ""
                            newSnippetRunImmediately = true
                            showAddSnippetDialog = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New")
                    }
                }
            },
            text = {
                if (snippets.isEmpty()) {
                    Text(
                        text = "No command snippets saved yet. Tap \"New\" to save a reusable command.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        snippets.forEach { snippet ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val payload = if (snippet.runImmediately) {
                                            "${snippet.command}\r"
                                        } else {
                                            snippet.command
                                        }
                                        activeSession?.writeText(payload)
                                        showSnippetsDialog = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = snippet.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (snippet.runImmediately) {
                                                    cs.primaryContainer
                                                } else {
                                                    cs.secondaryContainer
                                                }
                                            ) {
                                                Text(
                                                    text = if (snippet.runImmediately) "RUN" else "TYPE",
                                                    color = if (snippet.runImmediately) {
                                                        cs.onPrimaryContainer
                                                    } else {
                                                        cs.onSecondaryContainer
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 9.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = snippet.command,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = snippets.filterNot { it.id == snippet.id }
                                            snippets = updated
                                            TerminalPrefs.saveSnippets(context, updated)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete snippet",
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSnippetsDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Add Command Snippet Dialog
    if (showAddSnippetDialog) {
        AlertDialog(
            onDismissRequest = { showAddSnippetDialog = false },
            title = { Text("New Command Snippet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newSnippetTitle,
                        onValueChange = { newSnippetTitle = it },
                        label = { Text("Title (e.g. Start SSH)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newSnippetCommand,
                        onValueChange = { newSnippetCommand = it },
                        label = { Text("Command") },
                        placeholder = { Text("service ssh start") },
                        minLines = 2,
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Run immediately",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Append Enter automatically when tapped",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = newSnippetRunImmediately,
                            onCheckedChange = { newSnippetRunImmediately = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val title = newSnippetTitle.trim()
                        val cmd = newSnippetCommand.trim()
                        if (title.isNotEmpty() && cmd.isNotEmpty()) {
                            val updated = snippets + CommandSnippet(
                                id = UUID.randomUUID().toString(),
                                title = title,
                                command = cmd,
                                runImmediately = newSnippetRunImmediately
                            )
                            snippets = updated
                            TerminalPrefs.saveSnippets(context, updated)
                            showAddSnippetDialog = false
                        }
                    },
                    enabled = newSnippetTitle.isNotBlank() && newSnippetCommand.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSnippetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Confirm Close Running Tab Dialog
    val closeSid = pendingCloseSessionId
    if (closeSid != null) {
        val targetSess = sessions.firstOrNull { it.sessionId == closeSid }
        AlertDialog(
            onDismissRequest = { pendingCloseSessionId = null },
            title = { Text("Close Active Tab?") },
            text = {
                Text(
                    "Terminate running session ${targetSess?.distro?.name ?: ""} #${targetSess?.sessionIndex ?: ""}?",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCloseSessionId = null
                        ChrootSessionManager.closeSessionById(closeSid)
                    }
                ) {
                    Text("Close Tab")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCloseSessionId = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Detected Terminal URLs Dialog
    if (showLinksDialog) {
        AlertDialog(
            onDismissRequest = { showLinksDialog = false },
            title = { Text("Detected Links (${detectedLinks.size})") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    detectedLinks.forEach { url ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = cs.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    showLinksDialog = false
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    } catch (_: Throwable) {
                                        Toast.makeText(context, "Unable to open URL", Toast.LENGTH_SHORT).show()
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = cs.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("ChLinux URL", url))
                                        Toast.makeText(context, "Copied URL", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy URL",
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLinksDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun SelectionBarAction(
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (accent) cs.primaryContainer else Color.Transparent,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (accent) cs.onPrimaryContainer else cs.onSurface,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ChromeSessionTab(
    session: PtySession,
    selected: Boolean,
    hasWakeLock: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bgColor = if (selected) cs.primaryContainer else cs.surfaceContainerHigh
    val fgColor = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
        color = bgColor,
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 84.dp, max = 148.dp)
            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
            .clickable(onClick = onSelect)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasWakeLock) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "WakeLock active",
                    tint = cs.primary,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
            }

            Text(
                text = "${session.distro.badgeText} #${session.sessionIndex}",
                color = fgColor,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close tab",
                    tint = fgColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun ChromeTabGridOverview(
    sessions: List<PtySession>,
    activeSessionId: String?,
    wakeLockHolders: Set<String>,
    onSelectSession: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .background(cs.background)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Open Sessions (${sessions.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onBackground
            )

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = cs.primaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onNewTab)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "New Tab",
                        color = cs.onPrimaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(sessions, key = { it.sessionId }) { sess ->
                val isSelected = sess.sessionId == activeSessionId
                val hasWl = sess.sessionId in wakeLockHolders
                val preview = remember(sess.sessionId) {
                    sess.previewLines(5).ifBlank { "root@${sess.distro.id}:~#" }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) cs.primary else cs.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectSession(sess.sessionId) }
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Card top tab header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) cs.primaryContainer else cs.surfaceContainerHigh)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasWl) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "${sess.distro.name} #${sess.sessionIndex}",
                                color = if (isSelected) cs.onPrimaryContainer else cs.onSurface,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close session",
                                tint = if (isSelected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { onCloseSession(sess.sessionId) }
                            )
                        }

                        // Mini dark terminal output preview
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(TerminalColors.DEFAULT_BG))
                                .padding(8.dp)
                        ) {
                            Text(
                                text = preview,
                                color = Color(TerminalColors.DEFAULT_FG),
                                fontSize = 9.sp,
                                lineHeight = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 7,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TermuxExtraKeysBar(
    session: PtySession,
    preset: ExtraKeysPreset,
    ctrlActive: Boolean,
    altActive: Boolean,
    hapticEnabled: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val pagerState = rememberPagerState(pageCount = { 2 })

    val (page1Row1, page1Row2, page2Row1, page2Row2) = when (preset) {
        ExtraKeysPreset.COMPACT_1ROW -> {
            val r1 = listOf(
                TermuxExtraKey("ESC", "~", onTap = { session.writeBytes(byteArrayOf(0x1B)) }, onLongPress = { session.writeText("~") }),
                TermuxExtraKey("TAB", onTap = { session.writeBytes(byteArrayOf(0x09)) }, onLongPress = { session.writeText("\u001B[Z") }),
                TermuxExtraKey("CTRL", isActive = ctrlActive, onTap = onToggleCtrl),
                TermuxExtraKey("ALT", isActive = altActive, onTap = onToggleAlt),
                TermuxExtraKey("←", repeatable = true, onTap = { session.sendArrowLeft() }),
                TermuxExtraKey("↑", "↓", repeatable = true, onTap = { session.sendArrowUp() }, onLongPress = { session.sendArrowDown() }),
                TermuxExtraKey("→", repeatable = true, onTap = { session.sendArrowRight() })
            )
            val r2 = listOf(
                TermuxExtraKey("↓", repeatable = true, onTap = { session.sendArrowDown() }),
                TermuxExtraKey("/", "\\", onTap = { session.writeText("/") }, onLongPress = { session.writeText("\\") }),
                TermuxExtraKey("-", "|", onTap = { session.writeText("-") }, onLongPress = { session.writeText("|") }),
                TermuxExtraKey("HOME", onTap = { session.sendHome() }),
                TermuxExtraKey("END", onTap = { session.sendEnd() }),
                TermuxExtraKey("^C", onTap = { session.sendCtrlChar('C') }),
                TermuxExtraKey("^D", onTap = { session.sendCtrlChar('D') })
            )
            arrayOf(r1, emptyList(), r2, emptyList())
        }

        ExtraKeysPreset.CODING_VIM -> {
            val p1r1 = listOf(
                TermuxExtraKey("ESC", onTap = { session.writeBytes(byteArrayOf(0x1B)) }),
                TermuxExtraKey(":", ";", onTap = { session.writeText(":") }, onLongPress = { session.writeText(";") }),
                TermuxExtraKey("/", "\\", onTap = { session.writeText("/") }, onLongPress = { session.writeText("\\") }),
                TermuxExtraKey("-", "_", onTap = { session.writeText("-") }, onLongPress = { session.writeText("_") }),
                TermuxExtraKey("{", "[", onTap = { session.writeText("{") }, onLongPress = { session.writeText("[") }),
                TermuxExtraKey("}", "]", onTap = { session.writeText("}") }, onLongPress = { session.writeText("]") }),
                TermuxExtraKey("^C", "^Z", onTap = { session.sendCtrlChar('C') }, onLongPress = { session.sendCtrlChar('Z') })
            )
            val p1r2 = listOf(
                TermuxExtraKey("TAB", onTap = { session.writeBytes(byteArrayOf(0x09)) }, onLongPress = { session.writeText("\u001B[Z") }),
                TermuxExtraKey("CTRL", isActive = ctrlActive, onTap = onToggleCtrl),
                TermuxExtraKey("ALT", isActive = altActive, onTap = onToggleAlt),
                TermuxExtraKey("←", repeatable = true, onTap = { session.sendArrowLeft() }),
                TermuxExtraKey("↓", repeatable = true, onTap = { session.sendArrowDown() }),
                TermuxExtraKey("↑", repeatable = true, onTap = { session.sendArrowUp() }),
                TermuxExtraKey("→", repeatable = true, onTap = { session.sendArrowRight() })
            )
            val p2r1 = listOf(
                TermuxExtraKey("~", "`", onTap = { session.writeText("~") }, onLongPress = { session.writeText("`") }),
                TermuxExtraKey("|", "&", onTap = { session.writeText("|") }, onLongPress = { session.writeText("&") }),
                TermuxExtraKey("(", "<", onTap = { session.writeText("(") }, onLongPress = { session.writeText("<") }),
                TermuxExtraKey(")", ">", onTap = { session.writeText(")") }, onLongPress = { session.writeText(">") }),
                TermuxExtraKey("$", "%", onTap = { session.writeText("$") }, onLongPress = { session.writeText("%") }),
                TermuxExtraKey("HOME", onTap = { session.sendHome() }),
                TermuxExtraKey("END", onTap = { session.sendEnd() })
            )
            val p2r2 = listOf(
                TermuxExtraKey("[", onTap = { session.writeText("[") }),
                TermuxExtraKey("]", onTap = { session.writeText("]") }),
                TermuxExtraKey("\"", "'", onTap = { session.writeText("\"") }, onLongPress = { session.writeText("'") }),
                TermuxExtraKey("=", "+", onTap = { session.writeText("=") }, onLongPress = { session.writeText("+") }),
                TermuxExtraKey("PGUP", repeatable = true, onTap = { session.sendPageUp() }),
                TermuxExtraKey("PGDN", repeatable = true, onTap = { session.sendPageDown() }),
                TermuxExtraKey("^D", onTap = { session.sendCtrlChar('D') })
            )
            arrayOf(p1r1, p1r2, p2r1, p2r2)
        }

        ExtraKeysPreset.FULL_2ROW -> {
            val p1r1 = listOf(
                TermuxExtraKey("ESC", "~", onTap = { session.writeBytes(byteArrayOf(0x1B)) }, onLongPress = { session.writeText("~") }),
                TermuxExtraKey("/", "\\", onTap = { session.writeText("/") }, onLongPress = { session.writeText("\\") }),
                TermuxExtraKey("-", "|", onTap = { session.writeText("-") }, onLongPress = { session.writeText("|") }),
                TermuxExtraKey("HOME", onTap = { session.sendHome() }),
                TermuxExtraKey("↑", repeatable = true, onTap = { session.sendArrowUp() }),
                TermuxExtraKey("END", onTap = { session.sendEnd() }),
                TermuxExtraKey("PGUP", repeatable = true, onTap = { session.sendPageUp() })
            )
            val p1r2 = listOf(
                TermuxExtraKey("TAB", onTap = { session.writeBytes(byteArrayOf(0x09)) }, onLongPress = { session.writeText("\u001B[Z") }),
                TermuxExtraKey("CTRL", isActive = ctrlActive, onTap = onToggleCtrl),
                TermuxExtraKey("ALT", isActive = altActive, onTap = onToggleAlt),
                TermuxExtraKey("←", repeatable = true, onTap = { session.sendArrowLeft() }),
                TermuxExtraKey("↓", repeatable = true, onTap = { session.sendArrowDown() }),
                TermuxExtraKey("→", repeatable = true, onTap = { session.sendArrowRight() }),
                TermuxExtraKey("PGDN", repeatable = true, onTap = { session.sendPageDown() })
            )
            val p2r1 = listOf(
                TermuxExtraKey("~", onTap = { session.writeText("~") }),
                TermuxExtraKey("|", onTap = { session.writeText("|") }),
                TermuxExtraKey("\\", onTap = { session.writeText("\\") }),
                TermuxExtraKey("$", onTap = { session.writeText("$") }),
                TermuxExtraKey("&", onTap = { session.writeText("&") }),
                TermuxExtraKey(";", onTap = { session.writeText(";") }),
                TermuxExtraKey("^C", onTap = { session.sendCtrlChar('C') })
            )
            val p2r2 = listOf(
                TermuxExtraKey("(", onTap = { session.writeText("(") }),
                TermuxExtraKey(")", onTap = { session.writeText(")") }),
                TermuxExtraKey("[", onTap = { session.writeText("[") }),
                TermuxExtraKey("]", onTap = { session.writeText("]") }),
                TermuxExtraKey("{", onTap = { session.writeText("{") }),
                TermuxExtraKey("}", onTap = { session.writeText("}") }),
                TermuxExtraKey("^D", onTap = { session.sendCtrlChar('D') })
            )
            arrayOf(p1r1, p1r2, p2r1, p2r2)
        }
    }

    val isSingleRow = preset == ExtraKeysPreset.COMPACT_1ROW

    Surface(
        color = Color(0xFF141416),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF2A2A2E))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isSingleRow) 38.dp else 74.dp)
            ) { page ->
                val row1 = if (page == 0) page1Row1 else page2Row1
                val row2 = if (page == 0) page1Row2 else page2Row2

                Column(modifier = Modifier.fillMaxSize()) {
                    TermuxKeyRow(
                        keys = row1,
                        activeColor = cs.primary,
                        hapticEnabled = hapticEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    if (!isSingleRow && row2.isNotEmpty()) {
                        HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF222226))
                        TermuxKeyRow(
                            keys = row2,
                            activeColor = cs.primary,
                            hapticEnabled = hapticEnabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TermuxKeyRow(
    keys: List<TermuxExtraKey>,
    activeColor: Color,
    hapticEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        keys.forEachIndexed { index, key ->
            var isPressed by remember(key.label) { mutableStateOf(false) }

            val keyModifier = if (key.repeatable) {
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(
                        when {
                            isPressed -> activeColor.copy(alpha = 0.28f)
                            key.isActive -> activeColor.copy(alpha = 0.22f)
                            else -> Color.Transparent
                        }
                    )
                    .pointerInput(key) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            isPressed = true
                            if (hapticEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            key.onTap()
                            val repeatJob: Job = scope.launch {
                                delay(320L)
                                while (isActive) {
                                    key.onTap()
                                    delay(55L)
                                }
                            }
                            try {
                                waitForUpOrCancellation()
                            } finally {
                                repeatJob.cancel()
                                isPressed = false
                            }
                        }
                    }
            } else {
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(
                        if (key.isActive) activeColor.copy(alpha = 0.22f) else Color.Transparent
                    )
                    .combinedClickable(
                        onClick = {
                            if (hapticEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            key.onTap()
                        },
                        onLongClick = key.onLongPress?.let { longAction ->
                            {
                                if (hapticEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                longAction()
                            }
                        }
                    )
            }

            Box(
                modifier = keyModifier,
                contentAlignment = Alignment.Center
            ) {
                if (key.secondaryLabel != null) {
                    Text(
                        text = key.secondaryLabel,
                        color = Color(0xFF7A7A82),
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 4.dp)
                    )
                }

                Text(
                    text = key.label,
                    color = if (key.isActive) activeColor else Color(0xFFE5E5EA),
                    fontSize = if (key.label.length >= 4) 11.sp else 13.sp,
                    fontWeight = if (key.isActive) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = FontFamily.SansSerif,
                    maxLines = 1
                )

                if (key.isActive) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(0.55f)
                            .height(2.dp)
                            .background(activeColor)
                    )
                }
            }

            if (index < keys.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .fillMaxHeight(0.6f)
                        .background(Color(0xFF26262A))
                )
            }
        }
    }
}
