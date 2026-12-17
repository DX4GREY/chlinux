package com.chlinux.app.terminal

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

class TerminalCanvasView(context: Context) : View(context) {

    private val invalidationScheduled = AtomicBoolean(false)

    var session: PtySession? = null
        set(value) {
            field?.onVisualDirty = null
            field = value
            value?.onVisualDirty = { scheduleVsyncRedraw() }
            scrollOffsetLines = 0
            clearSelection()
            syncTerminalSize()
            invalidate()
        }

    var ctrlStickyActive: Boolean = false
    var altStickyActive: Boolean = false
    var onModifierConsumed: (() -> Unit)? = null
    var onFontSizeChanged: ((Float) -> Unit)? = null
    var onSelectionModeChanged: ((Boolean) -> Unit)? = null
    var onVolumeModifierToggle: ((isCtrl: Boolean) -> Unit)? = null

    private var fontSizeSp: Float = TerminalPrefs.DEFAULT_FONT_SIZE_SP
    private var scrollOffsetLines: Int = 0
    private var accumulatedScrollY: Float = 0f

    var lineSpacingMultiplier: Float = TerminalPrefs.DEFAULT_LINE_SPACING
        set(value) {
            val clamped = value.coerceIn(TerminalPrefs.MIN_LINE_SPACING, TerminalPrefs.MAX_LINE_SPACING)
            if (field != clamped) {
                field = clamped
                updateMetrics()
                syncTerminalSize()
                invalidate()
            }
        }

    var customTypeface: Typeface = Typeface.MONOSPACE
        set(value) {
            if (field != value) {
                field = value
                textPaint.typeface = value
                updateMetrics()
                syncTerminalSize()
                invalidate()
            }
        }

    var backgroundAlpha: Int = 255
        set(value) {
            val clamped = value.coerceIn(30, 255)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }

    var volumeKeyAction: VolumeKeyAction = VolumeKeyAction.SYSTEM

    private var cursorBlinkVisible: Boolean = true
    private val cursorBlinkRunnable = object : Runnable {
        override fun run() {
            if (!cursorBlinkEnabled || !isAttachedToWindow) return
            cursorBlinkVisible = !cursorBlinkVisible
            invalidate()
            postDelayed(this, 530L)
        }
    }

    var cursorBlinkEnabled: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                cursorBlinkVisible = true
                removeCallbacks(cursorBlinkRunnable)
                if (value && isAttachedToWindow) {
                    postDelayed(cursorBlinkRunnable, 530L)
                }
                invalidate()
            }
        }

    // Interactive text selection state (in absolute buffer row coordinates)
    private var selecting: Boolean = false
    private var selStartAbsRow: Int = 0
    private var selStartCol: Int = 0
    private var selEndAbsRow: Int = 0
    private var selEndCol: Int = 0

    private enum class DragHandle { NONE, START, END }
    private var activeDragHandle: DragHandle = DragHandle.NONE

    var cursorStyle: CursorStyle = CursorStyle.BLOCK
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var colorScheme: TerminalColorScheme = TerminalColorScheme.DEFAULT
        set(value) {
            if (field != value) {
                field = value
                cursorPaint.color = value.cursor
                cursorPaint.alpha = 180
                invalidate()
            }
        }

    private var searchMatches: List<TerminalSearchMatch> = emptyList()
    private var activeSearchMatchIndex: Int = -1
    private val searchHighlightPaint = Paint().apply {
        style = Paint.Style.FILL
        color = 0x55FACC15
    }
    private val activeSearchHighlightPaint = Paint().apply {
        style = Paint.Style.FILL
        color = 0xBBF59E0B.toInt()
    }

    private val bgPaint = Paint().apply { style = Paint.Style.FILL }
    private val cursorPaint = Paint().apply {
        style = Paint.Style.FILL
        color = TerminalColors.CURSOR_COLOR
        alpha = 180
    }
    private val selectionPaint = Paint().apply {
        style = Paint.Style.FILL
        color = 0x6638BDF8
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF38BDF8.toInt()
    }
    private val handlePath = Path()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        isSubpixelText = true
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2f
    }

    private var runChars = CharArray(512)

    private var cellWidth: Float = 18f
    private var cellHeight: Float = 36f
    private var textBaselineOffset: Float = 28f

    private val density: Float = resources.displayMetrics.density
    private val handleRadiusPx: Float = 11f * density
    private val handleHitRadiusPx: Float = 38f * density

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (selecting) {
                    clearSelection()
                    return true
                }
                requestFocus()
                showKeyboard()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                startSelectionAtPoint(e.x, e.y)
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                val emu = session?.emulator ?: return false
                if (emu.usingAltScreen) return false
                accumulatedScrollY += distanceY
                val linesDelta = (accumulatedScrollY / cellHeight).toInt()
                if (linesDelta != 0) {
                    accumulatedScrollY -= linesDelta * cellHeight
                    synchronized(emu.lock) {
                        val maxScroll = emu.activeBuffer.scrollbackSize
                        scrollOffsetLines = (scrollOffsetLines - linesDelta).coerceIn(0, maxScroll)
                    }
                    postInvalidateOnAnimation()
                }
                return true
            }
        }
    )

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val updated = (fontSizeSp * detector.scaleFactor)
                    .coerceIn(TerminalPrefs.MIN_FONT_SIZE_SP, TerminalPrefs.MAX_FONT_SIZE_SP)
                setFontSizeSp(updated, notifyListener = false)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                onFontSizeChanged?.invoke(fontSizeSp)
            }
        }
    )

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        updateMetrics()
    }

    private fun scheduleVsyncRedraw() {
        if (invalidationScheduled.compareAndSet(false, true)) {
            postInvalidateOnAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(cursorBlinkRunnable)
        session?.onVisualDirty = null
        super.onDetachedFromWindow()
    }

    fun setFontSizeSp(sp: Float, notifyListener: Boolean = false) {
        val clamped = sp.coerceIn(TerminalPrefs.MIN_FONT_SIZE_SP, TerminalPrefs.MAX_FONT_SIZE_SP)
        if (clamped == fontSizeSp) return
        fontSizeSp = clamped
        updateMetrics()
        syncTerminalSize()
        invalidate()
        if (notifyListener) {
            onFontSizeChanged?.invoke(clamped)
        }
    }

    fun scrollToBottom() {
        if (scrollOffsetLines != 0) {
            scrollOffsetLines = 0
            invalidate()
        }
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

    fun isSelectionActive(): Boolean = selecting

    fun clearSelection() {
        if (!selecting) return
        selecting = false
        activeDragHandle = DragHandle.NONE
        onSelectionModeChanged?.invoke(false)
        invalidate()
    }

    fun selectAllVisible() {
        val emu = session?.emulator ?: return
        synchronized(emu.lock) {
            val buf = emu.activeBuffer
            val clampedOffset = if (emu.usingAltScreen) 0 else scrollOffsetLines.coerceIn(0, buf.scrollbackSize)
            val topAbs = buf.scrollbackSize - clampedOffset
            val bottomAbs = (topAbs + emu.rows - 1).coerceAtMost(buf.totalLines - 1)
            selStartAbsRow = topAbs.coerceAtLeast(0)
            selStartCol = 0
            selEndAbsRow = bottomAbs.coerceAtLeast(selStartAbsRow)
            selEndCol = (emu.cols - 1).coerceAtLeast(0)
        }
        selecting = true
        hideKeyboard()
        onSelectionModeChanged?.invoke(true)
        invalidate()
    }

    fun startSelectionFromMenu() {
        val emu = session?.emulator ?: return
        synchronized(emu.lock) {
            val buf = emu.activeBuffer
            val clampedOffset = if (emu.usingAltScreen) 0 else scrollOffsetLines.coerceIn(0, buf.scrollbackSize)
            val topAbs = buf.scrollbackSize - clampedOffset
            val bottomAbs = (topAbs + emu.rows - 1).coerceAtMost(buf.totalLines - 1)
            // Find the last non-blank visible row so selection starts on real text
            var chosenRow = bottomAbs
            for (r in bottomAbs downTo topAbs) {
                val row = buf.getAbsoluteRow(r)
                if (row != null && row.toPlainString().isNotBlank()) {
                    chosenRow = r
                    break
                }
            }
            val rowText = buf.getAbsoluteRow(chosenRow)?.toPlainString().orEmpty()
            selStartAbsRow = chosenRow.coerceAtLeast(0)
            selStartCol = 0
            selEndAbsRow = selStartAbsRow
            selEndCol = (rowText.length - 1).coerceIn(0, (emu.cols - 1).coerceAtLeast(0))
        }
        selecting = true
        hideKeyboard()
        onSelectionModeChanged?.invoke(true)
        invalidate()
    }

    fun getSelectedText(): String {
        if (!selecting) return ""
        val emu = session?.emulator ?: return ""
        return synchronized(emu.lock) {
            emu.activeBuffer.extractText(selStartAbsRow, selStartCol, selEndAbsRow, selEndCol)
        }
    }

    fun dumpVisibleScreenText(): String {
        val emu = session?.emulator ?: return ""
        return synchronized(emu.lock) {
            emu.activeBuffer.dumpVisibleText(scrollOffsetLines)
        }
    }

    fun dumpFullOutputText(): String {
        val emu = session?.emulator ?: return ""
        return synchronized(emu.lock) {
            emu.activeBuffer.dumpFullOutputText()
        }
    }

    fun updateSearch(query: String): Pair<Int, Int> {
        val emu = session?.emulator ?: return 0 to 0
        synchronized(emu.lock) {
            if (query.isBlank()) {
                searchMatches = emptyList()
                activeSearchMatchIndex = -1
                invalidate()
                return 0 to 0
            }
            val found = emu.activeBuffer.findMatches(query)
            searchMatches = found
            activeSearchMatchIndex = if (found.isNotEmpty()) found.lastIndex else -1
            if (activeSearchMatchIndex >= 0) {
                scrollToAbsRowLocked(emu, found[activeSearchMatchIndex].absRow)
            }
            invalidate()
            return (if (activeSearchMatchIndex >= 0) activeSearchMatchIndex + 1 else 0) to found.size
        }
    }

    fun stepSearchMatch(delta: Int): Pair<Int, Int> {
        val emu = session?.emulator ?: return 0 to 0
        synchronized(emu.lock) {
            if (searchMatches.isEmpty()) return 0 to 0
            val size = searchMatches.size
            activeSearchMatchIndex = ((activeSearchMatchIndex + delta) % size + size) % size
            scrollToAbsRowLocked(emu, searchMatches[activeSearchMatchIndex].absRow)
            invalidate()
            return (activeSearchMatchIndex + 1) to size
        }
    }

    fun clearSearch() {
        if (searchMatches.isNotEmpty() || activeSearchMatchIndex != -1) {
            searchMatches = emptyList()
            activeSearchMatchIndex = -1
            invalidate()
        }
    }

    private fun scrollToAbsRowLocked(emu: TerminalEmulator, absRow: Int) {
        if (emu.usingAltScreen) return
        val buf = emu.activeBuffer
        val desiredTop = (absRow - emu.rows / 2).coerceIn(0, buf.scrollbackSize)
        scrollOffsetLines = (buf.scrollbackSize - desiredTop).coerceIn(0, buf.scrollbackSize)
    }

    private fun screenPointToBufferCell(x: Float, y: Float): Pair<Int, Int>? {
        val emu = session?.emulator ?: return null
        return synchronized(emu.lock) {
            val buf = emu.activeBuffer
            val clampedOffset = if (emu.usingAltScreen) 0 else scrollOffsetLines.coerceIn(0, buf.scrollbackSize)
            val visualRow = floor((y - paddingTop) / cellHeight).toInt().coerceIn(0, emu.rows - 1)
            val col = floor((x - paddingLeft) / cellWidth).toInt().coerceIn(0, emu.cols - 1)
            val absRow = (buf.scrollbackSize - clampedOffset + visualRow).coerceIn(0, (buf.totalLines - 1).coerceAtLeast(0))
            absRow to col
        }
    }

    private fun startSelectionAtPoint(x: Float, y: Float) {
        val emu = session?.emulator ?: return
        val cell = screenPointToBufferCell(x, y) ?: return
        val (absRow, col) = cell

        synchronized(emu.lock) {
            val row = emu.activeBuffer.getAbsoluteRow(absRow)
            var sCol = col
            var eCol = col
            if (row != null && col < row.size) {
                fun isWordChar(cp: Int): Boolean = cp > 0x20 && cp != 0x7F
                if (isWordChar(row.chars[col])) {
                    while (sCol > 0 && isWordChar(row.chars[sCol - 1])) sCol--
                    while (eCol < row.size - 1 && isWordChar(row.chars[eCol + 1])) eCol++
                }
            }
            selStartAbsRow = absRow
            selStartCol = sCol
            selEndAbsRow = absRow
            selEndCol = eCol
        }

        selecting = true
        hideKeyboard()
        onSelectionModeChanged?.invoke(true)
        invalidate()
    }

    private fun normalizedSelection(): IntArray {
        return if (selStartAbsRow < selEndAbsRow || (selStartAbsRow == selEndAbsRow && selStartCol <= selEndCol)) {
            intArrayOf(selStartAbsRow, selStartCol, selEndAbsRow, selEndCol)
        } else {
            intArrayOf(selEndAbsRow, selEndCol, selStartAbsRow, selStartCol)
        }
    }

    private fun getHandleCenters(): Pair<Pair<Float, Float>?, Pair<Float, Float>?> {
        val emu = session?.emulator ?: return null to null
        val norm = normalizedSelection()
        return synchronized(emu.lock) {
            val buf = emu.activeBuffer
            val clampedOffset = if (emu.usingAltScreen) 0 else scrollOffsetLines.coerceIn(0, buf.scrollbackSize)
            val topAbs = buf.scrollbackSize - clampedOffset

            val startVisRow = norm[0] - topAbs
            val endVisRow = norm[2] - topAbs

            val startCenter = if (startVisRow in 0 until emu.rows) {
                val hx = paddingLeft + norm[1] * cellWidth
                val hy = paddingTop + (startVisRow + 1) * cellHeight + handleRadiusPx * 0.9f
                hx to hy
            } else {
                null
            }

            val endCenter = if (endVisRow in 0 until emu.rows) {
                val hx = paddingLeft + (norm[3] + 1) * cellWidth
                val hy = paddingTop + (endVisRow + 1) * cellHeight + handleRadiusPx * 0.9f
                hx to hy
            } else {
                null
            }

            startCenter to endCenter
        }
    }

    private fun updateMetrics() {
        val px = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            fontSizeSp,
            resources.displayMetrics
        )
        textPaint.textSize = px
        val fm = textPaint.fontMetrics
        val baseLine = ceil((fm.descent - fm.ascent + fm.leading).toDouble()).toFloat()
        cellWidth = max(2f, textPaint.measureText("M"))
        cellHeight = max(4f, baseLine * lineSpacingMultiplier)
        textBaselineOffset = -fm.ascent + (cellHeight - baseLine) * 0.5f
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        cursorBlinkVisible = true
        removeCallbacks(cursorBlinkRunnable)
        if (cursorBlinkEnabled) {
            postDelayed(cursorBlinkRunnable, 530L)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        syncTerminalSize()
    }

    fun syncTerminalSize() {
        val s = session ?: return
        val usableW = (width - paddingLeft - paddingRight).coerceAtLeast(0)
        val usableH = (height - paddingTop - paddingBottom).coerceAtLeast(0)
        if (usableW <= 0 || usableH <= 0) return

        val cols = floor(usableW / cellWidth).toInt().coerceAtLeast(20)
        val rows = floor(usableH / cellHeight).toInt().coerceAtLeast(6)
        s.resize(rows, cols, cellWidth.roundToInt(), cellHeight.roundToInt())
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or
            EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_ACTION_NONE

        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                val str = text?.toString().orEmpty()
                if (str.isNotEmpty()) {
                    if (selecting) clearSelection()
                    handleCommittedText(str)
                }
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                val s = session ?: return true
                if (selecting) clearSelection()
                scrollToBottom()
                repeat(beforeLength.coerceAtLeast(1)) {
                    s.writeBytes(byteArrayOf(0x7F))
                }
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                return dispatchKeyEvent(event)
            }
        }
    }

    private fun handleCommittedText(str: String) {
        val s = session ?: return
        scrollToBottom()
        if (ctrlStickyActive && str.length == 1) {
            s.sendCtrlChar(str[0])
            ctrlStickyActive = false
            altStickyActive = false
            onModifierConsumed?.invoke()
            return
        }
        if (altStickyActive) {
            s.writeText("\u001B$str")
            altStickyActive = false
            onModifierConsumed?.invoke()
            return
        }
        s.writeText(str)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            when (volumeKeyAction) {
                VolumeKeyAction.SYSTEM -> return super.onKeyDown(keyCode, event)
                VolumeKeyAction.ZOOM -> {
                    val delta = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) 1f else -1f
                    setFontSizeSp(fontSizeSp + delta, notifyListener = true)
                    return true
                }
                VolumeKeyAction.MODIFIERS -> {
                    onVolumeModifierToggle?.invoke(keyCode == KeyEvent.KEYCODE_VOLUME_UP)
                    return true
                }
            }
        }

        val s = session ?: return super.onKeyDown(keyCode, event)
        cursorBlinkVisible = true
        if (selecting) clearSelection()
        scrollToBottom()

        val isCtrl = event.isCtrlPressed || ctrlStickyActive
        val isAlt = event.isAltPressed || altStickyActive

        when (keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                s.writeBytes(byteArrayOf(0x0D))
                return true
            }
            KeyEvent.KEYCODE_DEL -> {
                s.writeBytes(byteArrayOf(0x7F))
                return true
            }
            KeyEvent.KEYCODE_FORWARD_DEL -> {
                s.writeText("\u001B[3~")
                return true
            }
            KeyEvent.KEYCODE_TAB -> {
                s.writeBytes(byteArrayOf(0x09))
                return true
            }
            KeyEvent.KEYCODE_ESCAPE -> {
                s.writeBytes(byteArrayOf(0x1B))
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                s.sendArrowUp()
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                s.sendArrowDown()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                s.sendArrowLeft()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                s.sendArrowRight()
                return true
            }
            KeyEvent.KEYCODE_MOVE_HOME -> {
                s.sendHome()
                return true
            }
            KeyEvent.KEYCODE_MOVE_END -> {
                s.sendEnd()
                return true
            }
            KeyEvent.KEYCODE_PAGE_UP -> {
                s.sendPageUp()
                return true
            }
            KeyEvent.KEYCODE_PAGE_DOWN -> {
                s.sendPageDown()
                return true
            }
        }

        val unicode = event.getUnicodeChar(event.metaState and KeyEvent.META_CTRL_MASK.inv())
        if (unicode > 0) {
            val ch = unicode.toChar()
            if (isCtrl) {
                s.sendCtrlChar(ch)
                if (ctrlStickyActive) {
                    ctrlStickyActive = false
                    onModifierConsumed?.invoke()
                }
                return true
            }
            if (isAlt) {
                s.writeText("\u001B$ch")
                if (altStickyActive) {
                    altStickyActive = false
                    onModifierConsumed?.invoke()
                }
                return true
            }
            s.writeText(ch.toString())
            return true
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            volumeKeyAction != VolumeKeyAction.SYSTEM
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (selecting) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val (startC, endC) = getHandleCenters()
                    val dStart = if (startC != null) hypot((event.x - startC.first).toDouble(), (event.y - startC.second).toDouble()).toFloat() else Float.MAX_VALUE
                    val dEnd = if (endC != null) hypot((event.x - endC.first).toDouble(), (event.y - endC.second).toDouble()).toFloat() else Float.MAX_VALUE
                    if (dStart <= handleHitRadiusPx || dEnd <= handleHitRadiusPx) {
                        // Normalize coordinates first so START is always <= END
                        val norm = normalizedSelection()
                        selStartAbsRow = norm[0]
                        selStartCol = norm[1]
                        selEndAbsRow = norm[2]
                        selEndCol = norm[3]
                        activeDragHandle = if (dStart <= dEnd) DragHandle.START else DragHandle.END
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                }

                MotionEvent.ACTION_MOVE -> {
                    if (activeDragHandle != DragHandle.NONE) {
                        // Offset Y slightly upward so user's finger doesn't hide the row being selected
                        val targetY = (event.y - cellHeight * 0.9f).coerceIn(paddingTop.toFloat(), (height - paddingBottom).toFloat())
                        val cell = screenPointToBufferCell(event.x, targetY)
                        if (cell != null) {
                            if (activeDragHandle == DragHandle.START) {
                                selStartAbsRow = cell.first
                                selStartCol = cell.second
                            } else {
                                selEndAbsRow = cell.first
                                selEndCol = cell.second
                            }
                            postInvalidateOnAnimation()
                        }
                        return true
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (activeDragHandle != DragHandle.NONE) {
                        val norm = normalizedSelection()
                        selStartAbsRow = norm[0]
                        selStartCol = norm[1]
                        selEndAbsRow = norm[2]
                        selEndCol = norm[3]
                        activeDragHandle = DragHandle.NONE
                        parent?.requestDisallowInterceptTouchEvent(false)
                        invalidate()
                        return true
                    }
                }
            }
        }

        scaleDetector.onTouchEvent(event)
        if (!scaleDetector.isInProgress) {
            gestureDetector.onTouchEvent(event)
        }
        return true
    }

    private fun resolveCellFg(row: TerminalRow, c: Int): Int {
        val flags = row.flags[c].toInt()
        val inverse = (flags and TerminalRow.FLAG_INVERSE.toInt()) != 0
        val raw = if (inverse) row.bg[c] else row.fg[c]
        var fg = TerminalColors.remapColor(raw, colorScheme)
        if ((flags and TerminalRow.FLAG_DIM.toInt()) != 0) {
            fg = (fg and 0x00FFFFFF) or (0xAA shl 24)
        }
        return fg
    }

    private fun resolveCellBg(row: TerminalRow, c: Int): Int {
        val flags = row.flags[c].toInt()
        val inverse = (flags and TerminalRow.FLAG_INVERSE.toInt()) != 0
        val raw = if (inverse) row.fg[c] else row.bg[c]
        return TerminalColors.remapColor(raw, colorScheme)
    }

    private fun drawTeardropHandle(canvas: Canvas, tipX: Float, tipY: Float, isStart: Boolean) {
        val r = handleRadiusPx
        val cx = if (isStart) tipX - r * 0.55f else tipX + r * 0.55f
        val cy = tipY + r * 1.05f
        canvas.drawCircle(cx, cy, r, handlePaint)
        handlePath.reset()
        handlePath.moveTo(tipX, tipY)
        handlePath.lineTo(cx - r * 0.65f, cy - r * 0.25f)
        handlePath.lineTo(cx + r * 0.65f, cy - r * 0.25f)
        handlePath.close()
        canvas.drawPath(handlePath, handlePaint)
    }

    override fun onDraw(canvas: Canvas) {
        invalidationScheduled.set(false)
        super.onDraw(canvas)
        bgPaint.color = (colorScheme.bg and 0x00FFFFFF) or (backgroundAlpha shl 24)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val emu = session?.emulator ?: return
        val startX = paddingLeft.toFloat()
        val startY = paddingTop.toFloat()

        synchronized(emu.lock) {
            val buf = emu.activeBuffer
            val clampedOffset = if (emu.usingAltScreen) 0 else scrollOffsetLines.coerceIn(0, buf.scrollbackSize)
            scrollOffsetLines = clampedOffset

            val totalRows = emu.rows
            val totalCols = emu.cols
            val topAbsRow = buf.scrollbackSize - clampedOffset

            if (runChars.size < totalCols * 2 + 4) {
                runChars = CharArray(totalCols * 2 + 16)
            }

            val normSel = if (selecting) normalizedSelection() else null

            for (r in 0 until totalRows) {
                val row = buf.getDisplayRow(r, clampedOffset)
                val rowTop = startY + r * cellHeight
                val baseline = rowTop + textBaselineOffset
                val maxCol = minOf(totalCols, row.size)

                // Pass 1: Batch contiguous non-default background runs
                var c = 0
                while (c < maxCol) {
                    val bg = resolveCellBg(row, c)
                    if (bg == colorScheme.bg) {
                        c++
                        continue
                    }
                    val runStart = c
                    c++
                    while (c < maxCol && resolveCellBg(row, c) == bg) {
                        c++
                    }
                    bgPaint.color = bg
                    canvas.drawRect(
                        startX + runStart * cellWidth,
                        rowTop,
                        startX + c * cellWidth + 0.5f,
                        rowTop + cellHeight,
                        bgPaint
                    )
                }

                // Pass 1.4: Search highlights on this row
                if (searchMatches.isNotEmpty()) {
                    val absRow = topAbsRow + r
                    for (mIdx in searchMatches.indices) {
                        val m = searchMatches[mIdx]
                        if (m.absRow == absRow) {
                            val sCol = m.startCol.coerceIn(0, maxCol - 1)
                            val eCol = m.endCol.coerceIn(sCol, maxCol - 1)
                            canvas.drawRect(
                                startX + sCol * cellWidth,
                                rowTop,
                                startX + (eCol + 1) * cellWidth,
                                rowTop + cellHeight,
                                if (mIdx == activeSearchMatchIndex) activeSearchHighlightPaint else searchHighlightPaint
                            )
                        }
                    }
                }

                // Pass 1.5: Selection highlight on this row
                if (normSel != null) {
                    val absRow = topAbsRow + r
                    if (absRow in normSel[0]..normSel[2]) {
                        val sCol = if (absRow == normSel[0]) normSel[1].coerceIn(0, maxCol - 1) else 0
                        val eCol = if (absRow == normSel[2]) normSel[3].coerceIn(0, maxCol - 1) else maxCol - 1
                        if (sCol <= eCol) {
                            canvas.drawRect(
                                startX + sCol * cellWidth,
                                rowTop,
                                startX + (eCol + 1) * cellWidth,
                                rowTop + cellHeight,
                                selectionPaint
                            )
                        }
                    }
                }

                // Pass 2: Batch contiguous text runs with identical (fg, styleFlags)
                c = 0
                while (c < maxCol) {
                    val cp0 = row.chars[c]
                    val f0 = row.flags[c].toInt()
                    val deco0 = f0 and (TerminalRow.FLAG_UNDERLINE.toInt() or TerminalRow.FLAG_STRIKE.toInt())
                    if (cp0 <= 0x20 && deco0 == 0) {
                        c++
                        continue
                    }

                    val runStart = c
                    val runFg = resolveCellFg(row, c)
                    val runStyle = f0 and (
                        TerminalRow.FLAG_BOLD.toInt() or
                            TerminalRow.FLAG_ITALIC.toInt() or
                            TerminalRow.FLAG_UNDERLINE.toInt() or
                            TerminalRow.FLAG_STRIKE.toInt()
                        )
                    var charCount = 0

                    while (c < maxCol) {
                        val f = row.flags[c].toInt()
                        val style = f and (
                            TerminalRow.FLAG_BOLD.toInt() or
                                TerminalRow.FLAG_ITALIC.toInt() or
                                TerminalRow.FLAG_UNDERLINE.toInt() or
                                TerminalRow.FLAG_STRIKE.toInt()
                            )
                        val fg = resolveCellFg(row, c)
                        if (fg != runFg || style != runStyle) break

                        val cp = row.chars[c]
                        if (cp <= 0xFFFF) {
                            runChars[charCount++] = if (cp >= 0x20) cp.toChar() else ' '
                        } else {
                            charCount += Character.toChars(cp, runChars, charCount)
                        }
                        c++
                    }

                    val hasUnderline = (runStyle and TerminalRow.FLAG_UNDERLINE.toInt()) != 0
                    val hasStrike = (runStyle and TerminalRow.FLAG_STRIKE.toInt()) != 0
                    val runEndCol = c
                    if (!hasUnderline && !hasStrike) {
                        while (charCount > 0 && runChars[charCount - 1] == ' ') {
                            charCount--
                        }
                    }

                    val runLeft = startX + runStart * cellWidth
                    if (charCount > 0) {
                        textPaint.color = runFg
                        textPaint.isFakeBoldText = (runStyle and TerminalRow.FLAG_BOLD.toInt()) != 0
                        textPaint.textSkewX = if ((runStyle and TerminalRow.FLAG_ITALIC.toInt()) != 0) -0.2f else 0f
                        canvas.drawText(runChars, 0, charCount, runLeft, baseline, textPaint)
                    }

                    if (hasUnderline) {
                        linePaint.color = runFg
                        canvas.drawLine(runLeft, baseline + 3f, startX + runEndCol * cellWidth, baseline + 3f, linePaint)
                    }
                    if (hasStrike) {
                        linePaint.color = runFg
                        val mid = rowTop + cellHeight * 0.52f
                        canvas.drawLine(runLeft, mid, startX + runEndCol * cellWidth, mid, linePaint)
                    }
                }
            }

            // Draw selection handles on top of text
            if (normSel != null) {
                val startVisRow = normSel[0] - topAbsRow
                val endVisRow = normSel[2] - topAbsRow
                if (startVisRow in 0 until totalRows) {
                    drawTeardropHandle(
                        canvas,
                        tipX = startX + normSel[1] * cellWidth,
                        tipY = startY + (startVisRow + 1) * cellHeight,
                        isStart = true
                    )
                }
                if (endVisRow in 0 until totalRows) {
                    drawTeardropHandle(
                        canvas,
                        tipX = startX + (normSel[3] + 1) * cellWidth,
                        tipY = startY + (endVisRow + 1) * cellHeight,
                        isStart = false
                    )
                }
            }

            if (clampedOffset == 0 && emu.cursorVisible && !selecting && (!cursorBlinkEnabled || cursorBlinkVisible)) {
                val cLeft = startX + emu.cursorCol * cellWidth
                val cTop = startY + emu.cursorRow * cellHeight
                when (cursorStyle) {
                    CursorStyle.BLOCK -> {
                        canvas.drawRect(cLeft, cTop, cLeft + cellWidth, cTop + cellHeight, cursorPaint)
                    }
                    CursorStyle.UNDERLINE -> {
                        val h = (cellHeight * 0.16f).coerceAtLeast(3f)
                        canvas.drawRect(cLeft, cTop + cellHeight - h, cLeft + cellWidth, cTop + cellHeight, cursorPaint)
                    }
                    CursorStyle.BAR -> {
                        val w = (cellWidth * 0.22f).coerceAtLeast(3f)
                        canvas.drawRect(cLeft, cTop, cLeft + w, cTop + cellHeight, cursorPaint)
                    }
                }
            }
        }
    }
}
