package com.chlinux.app.vnc

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.text.InputType
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

enum class VncInputMode(val label: String) {
    TRACKPAD("Trackpad"),
    DIRECT_TOUCH("Touch")
}

class VncCanvasView(context: Context) : View(context) {

    @Volatile
    var client: VncClient? = null

    var inputMode: VncInputMode = VncInputMode.TRACKPAD
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var trackpadSensitivity: Float = 1.35f

    var dragLockActive: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                client?.sendPointerEvent(cursorX.toInt(), cursorY.toInt(), if (value) 1 else 0)
                invalidate()
            }
        }
    var onDragLockChanged: ((Boolean) -> Unit)? = null

    var ctrlSticky: Boolean = false
    var altSticky: Boolean = false
    var superSticky: Boolean = false
    var onModifierConsumed: (() -> Unit)? = null

    private val invalidationScheduled = AtomicBoolean(false)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bgPaint = Paint().apply {
        style = Paint.Style.FILL
        color = 0xFF0A0E14.toInt()
    }
    private val cursorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
    }
    private val cursorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = 0xFF000000.toInt()
    }
    private val dragRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0xFF38BDF8.toInt()
    }
    private val cursorPath = Path()
    private val drawMatrix = Matrix()

    // Viewport transform: screenX = fbX * scale + offsetX
    private var scale: Float = 1f
    private var fitScale: Float = 1f
    private var offsetX: Float = 0f
    private var offsetY: Float = 0f
    private var hasInitializedViewport: Boolean = false

    // Virtual mouse cursor position in framebuffer coordinates
    private var cursorX: Float = 120f
    private var cursorY: Float = 120f

    // Touch gesture tracking
    private var lastTouchX: Float = 0f
    private var lastTouchY: Float = 0f
    private var downTouchX: Float = 0f
    private var downTouchY: Float = 0f
    private var downTouchTime: Long = 0L
    private var lastTapUpTime: Long = 0L
    private var lastTapUpX: Float = 0f
    private var lastTapUpY: Float = 0f
    private var isDoubleTapDragPending: Boolean = false
    private var isTrackpadDragging: Boolean = false
    private var activePointerCount: Int = 0
    private var isDraggingDirect: Boolean = false
    private var isTwoFingerGesture: Boolean = false
    private var twoFingerStartTime: Long = 0L
    private var twoFingerMovedDist: Float = 0f
    private var twoFingerScrollAccum: Float = 0f
    private var lastMidX: Float = 0f
    private var lastMidY: Float = 0f

    private val density = resources.displayMetrics.density

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val c = client ?: return false
                if (c.fbWidth <= 0 || c.fbHeight <= 0) return false
                val prevScale = scale
                val nextScale = (scale * detector.scaleFactor).coerceIn(fitScale * 0.85f, maxOf(fitScale * 4.5f, 4f))
                if (abs(nextScale - prevScale) > 0.0001f) {
                    val focusX = detector.focusX
                    val focusY = detector.focusY
                    val ratio = nextScale / prevScale
                    offsetX = focusX - (focusX - offsetX) * ratio
                    offsetY = focusY - (focusY - offsetY) * ratio
                    scale = nextScale
                    clampOffsets(c.fbWidth, c.fbHeight)
                    invalidate()
                }
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val c = client ?: return false
                if (dragLockActive) {
                    dragLockActive = false
                    onDragLockChanged?.invoke(false)
                    return true
                }
                if (inputMode == VncInputMode.DIRECT_TOUCH) {
                    val (fx, fy) = screenToFb(e.x, e.y)
                    cursorX = fx
                    cursorY = fy
                }
                performClickAt(c, cursorX.toInt(), cursorY.toInt(), buttonMask = 1)
                invalidate()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (isTrackpadDragging) return true
                val c = client ?: return false
                if (inputMode == VncInputMode.DIRECT_TOUCH) {
                    val (fx, fy) = screenToFb(e.x, e.y)
                    cursorX = fx
                    cursorY = fy
                }
                val cx = cursorX.toInt()
                val cy = cursorY.toInt()
                performClickAt(c, cx, cy, buttonMask = 1)
                postDelayed({ performClickAt(c, cx, cy, buttonMask = 1) }, 55L)
                invalidate()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (isTwoFingerGesture) return
                val c = client ?: return
                if (inputMode == VncInputMode.DIRECT_TOUCH) {
                    val (fx, fy) = screenToFb(e.x, e.y)
                    cursorX = fx
                    cursorY = fy
                }
                performClickAt(c, cursorX.toInt(), cursorY.toInt(), buttonMask = 4) // Right-click
                invalidate()
            }
        }
    )

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    fun requestRender() {
        if (invalidationScheduled.compareAndSet(false, true)) {
            postInvalidateOnAnimation()
        }
    }

    fun fitToScreen() {
        val c = client ?: return
        if (width <= 0 || height <= 0 || c.fbWidth <= 0 || c.fbHeight <= 0) return
        val sx = width.toFloat() / c.fbWidth.toFloat()
        val sy = height.toFloat() / c.fbHeight.toFloat()
        fitScale = minOf(sx, sy)
        scale = fitScale
        offsetX = (width - c.fbWidth * scale) / 2f
        offsetY = (height - c.fbHeight * scale) / 2f
        hasInitializedViewport = true
        cursorX = cursorX.coerceIn(0f, (c.fbWidth - 1).toFloat())
        cursorY = cursorY.coerceIn(0f, (c.fbHeight - 1).toFloat())
        invalidate()
    }

    fun sendRightClick() {
        val c = client ?: return
        performClickAt(c, cursorX.toInt(), cursorY.toInt(), buttonMask = 4)
    }

    fun showKeyboard() {
        requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    fun hideKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(windowToken, 0)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        hasInitializedViewport = false
        fitToScreen()
    }

    private fun screenToFb(sx: Float, sy: Float): Pair<Float, Float> {
        val c = client ?: return 0f to 0f
        val fx = ((sx - offsetX) / scale).coerceIn(0f, (c.fbWidth - 1).coerceAtLeast(0).toFloat())
        val fy = ((sy - offsetY) / scale).coerceIn(0f, (c.fbHeight - 1).coerceAtLeast(0).toFloat())
        return fx to fy
    }

    private fun clampOffsets(fbW: Int, fbH: Int) {
        val scaledW = fbW * scale
        val scaledH = fbH * scale
        offsetX = if (scaledW <= width) {
            (width - scaledW) / 2f
        } else {
            offsetX.coerceIn(width - scaledW, 0f)
        }
        offsetY = if (scaledH <= height) {
            (height - scaledH) / 2f
        } else {
            offsetY.coerceIn(height - scaledH, 0f)
        }
    }

    private fun performClickAt(c: VncClient, x: Int, y: Int, buttonMask: Int) {
        c.sendPointerEvent(x, y, 0)
        c.sendPointerEvent(x, y, buttonMask)
        c.sendPointerEvent(x, y, 0)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val c = client ?: return false
        if (c.fbWidth <= 0 || c.fbHeight <= 0) return false

        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerCount = 1
                isTwoFingerGesture = false
                lastTouchX = event.x
                lastTouchY = event.y
                downTouchX = event.x
                downTouchY = event.y
                downTouchTime = System.currentTimeMillis()
                isDraggingDirect = false
                isTrackpadDragging = false
                isDoubleTapDragPending = inputMode == VncInputMode.TRACKPAD &&
                    (downTouchTime - lastTapUpTime) < 300L &&
                    abs(event.x - lastTapUpX) < 48f * density &&
                    abs(event.y - lastTapUpY) < 48f * density
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                activePointerCount = event.pointerCount
                if (event.pointerCount == 2) {
                    isTwoFingerGesture = true
                    twoFingerStartTime = System.currentTimeMillis()
                    twoFingerMovedDist = 0f
                    twoFingerScrollAccum = 0f
                    lastMidX = (event.getX(0) + event.getX(1)) / 2f
                    lastMidY = (event.getY(0) + event.getY(1)) / 2f
                    if (isDraggingDirect) {
                        isDraggingDirect = false
                        c.sendPointerEvent(cursorX.toInt(), cursorY.toInt(), 0)
                    }
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2 && isTwoFingerGesture) {
                    val midX = (event.getX(0) + event.getX(1)) / 2f
                    val midY = (event.getY(0) + event.getY(1)) / 2f
                    val dx = midX - lastMidX
                    val dy = midY - lastMidY
                    lastMidX = midX
                    lastMidY = midY
                    twoFingerMovedDist += abs(dx) + abs(dy)

                    if (!scaleDetector.isInProgress) {
                        if (scale > fitScale * 1.05f) {
                            // Pan zoomed desktop
                            offsetX += dx
                            offsetY += dy
                            clampOffsets(c.fbWidth, c.fbHeight)
                            invalidate()
                        } else {
                            // 2-finger vertical scroll wheel
                            twoFingerScrollAccum += dy
                            val step = 22f * density
                            while (twoFingerScrollAccum >= step) {
                                twoFingerScrollAccum -= step
                                performClickAt(c, cursorX.toInt(), cursorY.toInt(), buttonMask = 8) // Scroll Up
                            }
                            while (twoFingerScrollAccum <= -step) {
                                twoFingerScrollAccum += step
                                performClickAt(c, cursorX.toInt(), cursorY.toInt(), buttonMask = 16) // Scroll Down
                            }
                        }
                    }
                } else if (event.pointerCount == 1 && !isTwoFingerGesture && !scaleDetector.isInProgress) {
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    lastTouchX = event.x
                    lastTouchY = event.y

                    if (inputMode == VncInputMode.TRACKPAD) {
                        if (isDoubleTapDragPending && !isTrackpadDragging) {
                            if (abs(event.x - downTouchX) > 6f * density || abs(event.y - downTouchY) > 6f * density) {
                                isTrackpadDragging = true
                                c.sendPointerEvent(cursorX.toInt(), cursorY.toInt(), 1)
                            }
                        }
                        val sens = (trackpadSensitivity / scale).coerceIn(0.35f, 4.0f)
                        cursorX = (cursorX + dx * sens).coerceIn(0f, (c.fbWidth - 1).toFloat())
                        cursorY = (cursorY + dy * sens).coerceIn(0f, (c.fbHeight - 1).toFloat())
                        val mask = if (isTrackpadDragging || dragLockActive) 1 else 0
                        c.sendPointerEvent(cursorX.toInt(), cursorY.toInt(), mask)
                        invalidate()
                    } else {
                        val (fx, fy) = screenToFb(event.x, event.y)
                        cursorX = fx
                        cursorY = fy
                        if (!isDraggingDirect && (abs(dx) > 4f || abs(dy) > 4f)) {
                            isDraggingDirect = true
                        }
                        if (isDraggingDirect) {
                            c.sendPointerEvent(cursorX.toInt(), cursorY.toInt(), 1)
                            invalidate()
                        }
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (isTwoFingerGesture && event.pointerCount == 2) {
                    val elapsed = System.currentTimeMillis() - twoFingerStartTime
                    if (elapsed < 260L && twoFingerMovedDist < 24f * density) {
                        // Quick 2-finger tap = right-click!
                        performClickAt(c, cursorX.toInt(), cursorY.toInt(), buttonMask = 4)
                    }
                }
                activePointerCount = (event.pointerCount - 1).coerceAtLeast(0)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDraggingDirect) {
                    isDraggingDirect = false
                    c.sendPointerEvent(cursorX.toInt(), cursorY.toInt(), 0)
                }
                if (isTrackpadDragging) {
                    isTrackpadDragging = false
                    c.sendPointerEvent(cursorX.toInt(), cursorY.toInt(), 0)
                    invalidate()
                } else if (
                    event.actionMasked == MotionEvent.ACTION_UP &&
                    !isTwoFingerGesture &&
                    inputMode == VncInputMode.TRACKPAD &&
                    (System.currentTimeMillis() - downTouchTime) < 250L &&
                    abs(event.x - downTouchX) < 14f * density &&
                    abs(event.y - downTouchY) < 14f * density
                ) {
                    lastTapUpTime = System.currentTimeMillis()
                    lastTapUpX = event.x
                    lastTapUpY = event.y
                }
                isDoubleTapDragPending = false
                isTwoFingerGesture = false
                activePointerCount = 0
            }
        }

        return true
    }

    override fun onDraw(canvas: Canvas) {
        invalidationScheduled.set(false)
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val c = client ?: return
        synchronized(c.framebufferLock) {
            val bmp = c.framebuffer ?: return
            if (bmp.isRecycled) return

            if (!hasInitializedViewport && width > 0 && height > 0) {
                val sx = width.toFloat() / bmp.width.toFloat()
                val sy = height.toFloat() / bmp.height.toFloat()
                fitScale = minOf(sx, sy)
                scale = fitScale
                offsetX = (width - bmp.width * scale) / 2f
                offsetY = (height - bmp.height * scale) / 2f
                hasInitializedViewport = true
                cursorX = (bmp.width / 2f)
                cursorY = (bmp.height / 2f)
            }

            drawMatrix.reset()
            drawMatrix.postScale(scale, scale)
            drawMatrix.postTranslate(offsetX, offsetY)
            canvas.drawBitmap(bmp, drawMatrix, bmpPaint)

            // Draw crisp virtual mouse cursor in Trackpad mode
            if (inputMode == VncInputMode.TRACKPAD) {
                val sx = cursorX * scale + offsetX
                val sy = cursorY * scale + offsetY
                if (isTrackpadDragging || dragLockActive) {
                    canvas.drawCircle(sx, sy, 10f * density, dragRingPaint)
                }
                val sz = 16f * density
                cursorPath.reset()
                cursorPath.moveTo(sx, sy)
                cursorPath.lineTo(sx, sy + sz)
                cursorPath.lineTo(sx + sz * 0.34f, sy + sz * 0.72f)
                cursorPath.lineTo(sx + sz * 0.72f, sy + sz * 0.72f)
                cursorPath.close()
                canvas.drawPath(cursorPath, cursorFillPaint)
                canvas.drawPath(cursorPath, cursorStrokePaint)
            }
        }
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_ACTION_NONE
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                val str = text?.toString().orEmpty()
                if (str.isNotEmpty()) {
                    sendCommittedString(str)
                }
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                val c = client ?: return true
                repeat(beforeLength.coerceAtLeast(1)) {
                    c.sendKeyPress(VncKeySyms.BACKSPACE)
                }
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                return handleKeyEvent(event)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (handleKeyEvent(event)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (handleKeyEvent(event)) return true
        return super.onKeyUp(keyCode, event)
    }

    private fun handleKeyEvent(event: KeyEvent): Boolean {
        val c = client ?: return false
        if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }
        val sym = VncKeySyms.fromAndroidKeyEvent(event)
        if (sym == 0) return false

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                sendWithStickyModifiers(c, sym, pressAndRelease = false)
                return true
            }
            KeyEvent.ACTION_UP -> {
                c.sendKeyEvent(sym, down = false)
                releaseStickyModifiersIfAny(c)
                return true
            }
        }
        return false
    }

    private fun sendCommittedString(str: String) {
        val c = client ?: return
        var i = 0
        while (i < str.length) {
            val cp = str.codePointAt(i)
            val sym = VncKeySyms.fromUnicodeChar(cp)
            if (sym != 0) {
                sendWithStickyModifiers(c, sym, pressAndRelease = true)
            }
            i += Character.charCount(cp)
        }
    }

    private fun sendWithStickyModifiers(c: VncClient, sym: Int, pressAndRelease: Boolean) {
        val useCtrl = ctrlSticky
        val useAlt = altSticky
        val useSuper = superSticky

        if (useCtrl) c.sendKeyEvent(VncKeySyms.CONTROL_L, true)
        if (useAlt) c.sendKeyEvent(VncKeySyms.ALT_L, true)
        if (useSuper) c.sendKeyEvent(VncKeySyms.SUPER_L, true)

        if (pressAndRelease) {
            c.sendKeyPress(sym)
            if (useSuper) c.sendKeyEvent(VncKeySyms.SUPER_L, false)
            if (useAlt) c.sendKeyEvent(VncKeySyms.ALT_L, false)
            if (useCtrl) c.sendKeyEvent(VncKeySyms.CONTROL_L, false)
            if (useCtrl || useAlt || useSuper) {
                ctrlSticky = false
                altSticky = false
                superSticky = false
                onModifierConsumed?.invoke()
            }
        } else {
            c.sendKeyEvent(sym, true)
        }
    }

    private fun releaseStickyModifiersIfAny(c: VncClient) {
        if (ctrlSticky || altSticky || superSticky) {
            if (superSticky) c.sendKeyEvent(VncKeySyms.SUPER_L, false)
            if (altSticky) c.sendKeyEvent(VncKeySyms.ALT_L, false)
            if (ctrlSticky) c.sendKeyEvent(VncKeySyms.CONTROL_L, false)
            ctrlSticky = false
            altSticky = false
            superSticky = false
            onModifierConsumed?.invoke()
        }
    }
}
