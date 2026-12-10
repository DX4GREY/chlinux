package com.chlinux.app.vnc

import android.view.KeyEvent

object VncKeySyms {
    const val BACKSPACE = 0xFF08
    const val TAB = 0xFF09
    const val RETURN = 0xFF0D
    const val ESCAPE = 0xFF1B
    const val DELETE = 0xFFFF
    const val HOME = 0xFF50
    const val LEFT = 0xFF51
    const val UP = 0xFF52
    const val RIGHT = 0xFF53
    const val DOWN = 0xFF54
    const val PAGE_UP = 0xFF55
    const val PAGE_DOWN = 0xFF56
    const val END = 0xFF57
    const val INSERT = 0xFF63

    const val F1 = 0xFFBE
    const val F2 = 0xFFBF
    const val F3 = 0xFFC0
    const val F4 = 0xFFC1
    const val F5 = 0xFFC2
    const val F6 = 0xFFC3
    const val F7 = 0xFFC4
    const val F8 = 0xFFC5
    const val F9 = 0xFFC6
    const val F10 = 0xFFC7
    const val F11 = 0xFFC8
    const val F12 = 0xFFC9

    const val SHIFT_L = 0xFFE1
    const val CONTROL_L = 0xFFE3
    const val ALT_L = 0xFFE9
    const val SUPER_L = 0xFFEB

    fun fromUnicodeChar(codePoint: Int): Int {
        return when {
            codePoint == '\n'.code || codePoint == '\r'.code -> RETURN
            codePoint == '\t'.code -> TAB
            codePoint in 0x0020..0x00FF -> codePoint
            codePoint > 0x00FF -> 0x01000000 or codePoint
            else -> 0
        }
    }

    fun fromAndroidKeyEvent(event: KeyEvent): Int {
        return when (event.keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> RETURN
            KeyEvent.KEYCODE_DEL -> BACKSPACE
            KeyEvent.KEYCODE_FORWARD_DEL -> DELETE
            KeyEvent.KEYCODE_TAB -> TAB
            KeyEvent.KEYCODE_ESCAPE -> ESCAPE
            KeyEvent.KEYCODE_DPAD_LEFT -> LEFT
            KeyEvent.KEYCODE_DPAD_UP -> UP
            KeyEvent.KEYCODE_DPAD_RIGHT -> RIGHT
            KeyEvent.KEYCODE_DPAD_DOWN -> DOWN
            KeyEvent.KEYCODE_MOVE_HOME -> HOME
            KeyEvent.KEYCODE_MOVE_END -> END
            KeyEvent.KEYCODE_PAGE_UP -> PAGE_UP
            KeyEvent.KEYCODE_PAGE_DOWN -> PAGE_DOWN
            KeyEvent.KEYCODE_INSERT -> INSERT
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> SHIFT_L
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> CONTROL_L
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> ALT_L
            KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> SUPER_L
            KeyEvent.KEYCODE_F1 -> F1
            KeyEvent.KEYCODE_F2 -> F2
            KeyEvent.KEYCODE_F3 -> F3
            KeyEvent.KEYCODE_F4 -> F4
            KeyEvent.KEYCODE_F5 -> F5
            KeyEvent.KEYCODE_F6 -> F6
            KeyEvent.KEYCODE_F7 -> F7
            KeyEvent.KEYCODE_F8 -> F8
            KeyEvent.KEYCODE_F9 -> F9
            KeyEvent.KEYCODE_F10 -> F10
            KeyEvent.KEYCODE_F11 -> F11
            KeyEvent.KEYCODE_F12 -> F12
            else -> {
                val uni = event.unicodeChar
                if (uni > 0) fromUnicodeChar(uni) else 0
            }
        }
    }
}
