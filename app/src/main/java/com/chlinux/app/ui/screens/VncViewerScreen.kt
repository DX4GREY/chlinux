package com.chlinux.app.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.terminal.TerminalPrefs
import com.chlinux.app.vnc.VncAudioPlayer
import com.chlinux.app.vnc.VncCanvasView
import com.chlinux.app.vnc.VncClient
import com.chlinux.app.vnc.VncConnectionState
import com.chlinux.app.vnc.VncInputMode
import com.chlinux.app.vnc.VncKeySyms
import kotlin.math.roundToInt

@Composable
fun VncViewerScreen(
    distro: InstalledDistro,
    host: String = "127.0.0.1",
    port: Int = distro.vncConfig.port,
    password: String = distro.vncConfig.password,
    audioEnabled: Boolean = distro.vncConfig.audioEnabled,
    audioPort: Int = distro.vncConfig.audioPort,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context as? Activity }
    val cs = MaterialTheme.colorScheme
    val keepScreenOn = remember { TerminalPrefs.getKeepScreenOn(context) }

    var connState by remember { mutableStateOf<VncConnectionState>(VncConnectionState.Connecting("Connecting...")) }
    var reconnectNonce by remember { mutableIntStateOf(0) }
    var inputMode by remember { mutableStateOf(TerminalPrefs.getVncDefaultInputMode(context)) }
    val trackpadSensitivity = remember { TerminalPrefs.getVncTrackpadSensitivity(context) }
    val autoLandscape = remember { TerminalPrefs.getVncAutoLandscape(context) }
    val bubbleOpacity = remember { TerminalPrefs.getVncBubbleOpacity(context) }
    val startMuted = remember { TerminalPrefs.getVncStartMuted(context) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showExtraKeys by remember { mutableStateOf(false) }
    var isLandscapeLocked by remember { mutableStateOf(autoLandscape) }
    var audioMuted by remember { mutableStateOf(!audioEnabled || startMuted) }
    var audioConnected by remember { mutableStateOf(false) }

    var ctrlSticky by remember { mutableStateOf(false) }
    var altSticky by remember { mutableStateOf(false) }
    var superSticky by remember { mutableStateOf(false) }
    var dragLockActive by remember { mutableStateOf(false) }

    var canvasRef by remember { mutableStateOf<VncCanvasView?>(null) }

    // Draggable floating bubble coordinates
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var bubbleOffsetX by remember { mutableFloatStateOf(24f) }
    var bubbleOffsetY by remember { mutableFloatStateOf(48f) }

    // Enter true immersive fullscreen (hide status + navigation bars & extend into cutout)
    DisposableEffect(activity, view) {
        val window = activity?.window
        val prevCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && window != null) {
            window.attributes.layoutInDisplayCutoutMode
        } else {
            0
        }
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        if (autoLandscape) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }

        if (window != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode = prevCutoutMode
                    }
                }
            }
            activity?.requestedOrientation = prevOrientation
        }
    }

    val vncClient = remember(host, port, password, reconnectNonce) {
        VncClient(
            host = host,
            port = port,
            password = password,
            onStateChanged = { st -> connState = st },
            onFrameUpdated = { canvasRef?.requestRender() },
            onServerClipboard = { text ->
                canvasRef?.post {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("ChLinux VNC", text))
                }
            }
        )
    }

    DisposableEffect(vncClient) {
        vncClient.connect()
        onDispose {
            vncClient.disconnect()
        }
    }

    val audioPlayer = remember(host, audioPort, audioEnabled) {
        if (audioEnabled && audioPort > 0) {
            VncAudioPlayer(
                host = host,
                port = audioPort,
                onAudioStateChanged = { connected -> audioConnected = connected }
            )
        } else {
            null
        }
    }

    DisposableEffect(audioPlayer) {
        if (audioPlayer != null) {
            audioPlayer.setMuted(audioMuted)
            audioPlayer.start()
        }
        onDispose {
            audioPlayer?.stop()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
            .onSizeChanged { sz ->
                containerSize = sz
                if (sz.width > 0 && sz.height > 0) {
                    bubbleOffsetX = bubbleOffsetX.coerceIn(12f, (sz.width - 140).coerceAtLeast(12).toFloat())
                    bubbleOffsetY = bubbleOffsetY.coerceIn(12f, (sz.height - 140).coerceAtLeast(12).toFloat())
                }
            }
    ) {
        // 100% Edge-to-Edge Native RFB Framebuffer Canvas
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VncCanvasView(ctx).apply {
                    this.client = vncClient
                    this.inputMode = inputMode
                    this.trackpadSensitivity = trackpadSensitivity
                    this.dragLockActive = dragLockActive
                    this.onDragLockChanged = { locked -> dragLockActive = locked }
                    this.keepScreenOn = keepScreenOn
                    this.onModifierConsumed = {
                        ctrlSticky = false
                        altSticky = false
                        superSticky = false
                    }
                    canvasRef = this
                }
            },
            update = { v ->
                v.client = vncClient
                v.inputMode = inputMode
                v.trackpadSensitivity = trackpadSensitivity
                v.dragLockActive = dragLockActive
                v.keepScreenOn = keepScreenOn
                v.ctrlSticky = ctrlSticky
                v.altSticky = altSticky
                v.superSticky = superSticky
            }
        )

        // Connecting / Error Overlay
        when (val st = connState) {
            is VncConnectionState.Connecting -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainerHigh.copy(alpha = 0.94f),
                    tonalElevation = 6.dp,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(30.dp),
                            strokeWidth = 3.dp
                        )
                        Text(
                            text = st.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurface
                        )
                    }
                }
            }

            is VncConnectionState.Error -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainerHigh.copy(alpha = 0.96f),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "VNC Connection Failed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.error
                        )
                        Text(
                            text = st.message,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { reconnectNonce++ }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry")
                            }
                            Button(onClick = onBack) {
                                Text("Back")
                            }
                        }
                    }
                }
            }

            else -> Unit
        }

        // Draggable Collapsed Floating Bubble (never blocks desktop!)
        AnimatedVisibility(
            visible = !menuExpanded,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .offset { IntOffset(bubbleOffsetX.roundToInt(), bubbleOffsetY.roundToInt()) }
                .pointerInput(containerSize) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val maxX = (containerSize.width - 130).coerceAtLeast(16).toFloat()
                        val maxY = (containerSize.height - 130).coerceAtLeast(16).toFloat()
                        bubbleOffsetX = (bubbleOffsetX + dragAmount.x).coerceIn(12f, maxX)
                        bubbleOffsetY = (bubbleOffsetY + dragAmount.y).coerceIn(12f, maxY)
                    }
                }
        ) {
            Surface(
                shape = CircleShape,
                color = cs.surfaceContainerHighest.copy(alpha = bubbleOpacity),
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = (bubbleOpacity * 0.9f).coerceIn(0.25f, 0.95f))),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .clickable { menuExpanded = true }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Open VNC Menu",
                        tint = cs.onSurface.copy(alpha = bubbleOpacity.coerceAtLeast(0.55f)),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Expanded Floating VNC Control Pill (Top Center)
        AnimatedVisibility(
            visible = menuExpanded,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp, start = 12.dp, end = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = cs.surfaceContainerHighest.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, cs.outlineVariant),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Disconnect",
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            inputMode = if (inputMode == VncInputMode.TRACKPAD) {
                                VncInputMode.DIRECT_TOUCH
                            } else {
                                VncInputMode.TRACKPAD
                            }
                            Toast.makeText(context, "Input: ${inputMode.label}", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (inputMode == VncInputMode.TRACKPAD) Icons.Rounded.Mouse else Icons.Rounded.TouchApp,
                            contentDescription = "Switch Trackpad / Touch",
                            tint = cs.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = { canvasRef?.showKeyboard() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Keyboard,
                            contentDescription = "Keyboard",
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = { showExtraKeys = !showExtraKeys },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Desktop Extra Keys",
                            tint = if (showExtraKeys) cs.primary else cs.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            audioMuted = !audioMuted
                            audioPlayer?.setMuted(audioMuted)
                            val statusText = when {
                                audioPlayer == null -> "Audio disabled in VNC settings"
                                audioMuted -> "Audio muted"
                                audioConnected -> "Audio unmuted"
                                else -> "Audio unmuted (waiting for PulseAudio)"
                            }
                            Toast.makeText(context, statusText, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (audioMuted || audioPlayer == null) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = if (audioMuted) "Unmute Audio" else "Mute Audio",
                            tint = if (!audioMuted && audioConnected) cs.primary else cs.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = { canvasRef?.fitToScreen() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FitScreen,
                            contentDescription = "Fit Screen",
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            isLandscapeLocked = !isLandscapeLocked
                            activity?.requestedOrientation = if (isLandscapeLocked) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = "Toggle Landscape",
                            tint = if (isLandscapeLocked) cs.primary else cs.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = { menuExpanded = false },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Collapse Menu",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Floating Bottom Desktop Extra Keys Pill (rises above soft keyboard automatically)
        AnimatedVisibility(
            visible = showExtraKeys,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.ime)
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainerHighest.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, cs.outlineVariant),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VncKeyChip("ESC") { vncClient.sendKeyPress(VncKeySyms.ESCAPE) }
                    VncKeyChip("TAB") { vncClient.sendKeyPress(VncKeySyms.TAB) }
                    VncKeyChip("CTRL", active = ctrlSticky) { ctrlSticky = !ctrlSticky }
                    VncKeyChip("ALT", active = altSticky) { altSticky = !altSticky }
                    VncKeyChip("WIN", active = superSticky) { superSticky = !superSticky }
                    VncKeyChip("R-CLICK") { canvasRef?.sendRightClick() }
                    VncKeyChip("DRAG", active = dragLockActive) {
                        dragLockActive = !dragLockActive
                        Toast.makeText(
                            context,
                            if (dragLockActive) "Drag Lock ON (move cursor to drag)" else "Drag Lock OFF",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    VncKeyChip("PASTE") {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (clip.isNotEmpty()) {
                            vncClient.sendClientCutText(clip)
                            Toast.makeText(context, "Sent clipboard to VNC", Toast.LENGTH_SHORT).show()
                        }
                    }
                    VncKeyChip("DEL") { vncClient.sendKeyPress(VncKeySyms.DELETE) }
                    VncKeyChip("F1") { vncClient.sendKeyPress(VncKeySyms.F1) }
                    VncKeyChip("F2") { vncClient.sendKeyPress(VncKeySyms.F2) }
                    VncKeyChip("F4") { vncClient.sendKeyPress(VncKeySyms.F4) }
                    VncKeyChip("F11") { vncClient.sendKeyPress(VncKeySyms.F11) }
                    IconButton(
                        onClick = { canvasRef?.hideKeyboard() },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardHide,
                            contentDescription = "Hide Keyboard",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VncKeyChip(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) cs.primaryContainer else cs.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (active) cs.onPrimaryContainer else cs.onSurface,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
