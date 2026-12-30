package com.tyranor.runtime.wolf

import android.view.KeyEvent

// Preserve each physical key independently. Z and Enter can both hold confirm.
internal class HeldKeys {
    private val physical = LinkedHashMap<Int, Int>()
    val touches = mutableMapOf<Int, Int>()
    val directionKeys = setOf(2, 4, 6, 8)

    val direction: Int
        get() = touches.values.lastOrNull { it in directionKeys }
            ?: physical.values.lastOrNull { it in directionKeys } ?: -1

    val mask: Int
        get() = wolfKeyMask(touches.values) or wolfKeyMask(physical.values)

    // null delegates unrelated keys to View. -1 consumes a repeat without
    // injecting a new action. Walking uses the per-frame direction above.
    fun press(code: Int, repeat: Boolean, menu: Boolean): Int? {
        val key = when (code) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> 8
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> 2
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> 4
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> 6
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_A -> 5
            KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> 0
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> 12
            else -> return null
        }
        if (repeat) return if (menu && key in directionKeys && code in physical) key else -1
        physical.remove(code)
        physical[code] = key
        return key
    }

    fun release(code: Int) = physical.remove(code) != null

    fun clear() {
        touches.clear()
        physical.clear()
    }

    private fun wolfKeyMask(keys: Iterable<Int>): Int {
        var mask = 0
        for (k in keys) {
            val wolf = when (k) {
                5 -> 10
                0 -> 11
                12, 2, 4, 6, 8 -> k
                else -> 0
            }
            if (wolf > 0) mask = mask or (1 shl wolf)
        }
        return mask
    }
}
