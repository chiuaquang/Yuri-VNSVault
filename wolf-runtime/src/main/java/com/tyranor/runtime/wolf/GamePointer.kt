package com.tyranor.runtime.wolf

/** Game pixels, with the WOLF left/right/middle bits (1, 2, 4). */
data class PointerSample(val x: Int, val y: Int, val buttons: Int) {
    init {
        require(buttons in 0..7 && (x in 0..65535 && y in 0..65535 ||
            x == -1 && y == -1 && buttons == 0))
    }

    companion object {
        val Outside = PointerSample(-1, -1, 0)

        fun fromViewport(x: Float, y: Float, width: Int, height: Int, buttons: Int): PointerSample {
            if (!(x >= 0f && x < 1f && y >= 0f && y < 1f)) return Outside
            return PointerSample((x * width).toInt(), (y * height).toInt(), buttons)
        }
    }
}

// The first contact inside the game owns its single cursor. Other fingers
// remain available to the virtual pad and never inherit a drag on release.
internal class GamePointer {
    private var owner = -1
    private var sample = PointerSample.Outside
    private var pressFrame = -1L
    private var observed = false
    private var pendingRelease: PointerSample? = null

    fun down(id: Int, point: PointerSample): Boolean {
        if (owner != -1 || point == PointerSample.Outside) return false
        owner = id
        sample = point
        pressFrame = -1
        observed = false
        pendingRelease = null
        return true
    }

    fun move(id: Int, point: PointerSample): Boolean {
        if (id != owner || point == sample) return false
        if (point == PointerSample.Outside) clear() else sample = point
        return true
    }

    fun up(id: Int, point: PointerSample): Boolean {
        if (id != owner) return false
        owner = -1
        if (point == PointerSample.Outside) clear()
        else if (observed) sample = point.copy(buttons = 0)
        else pendingRelease = point.copy(buttons = 0)
        return true
    }

    fun hover(point: PointerSample): Boolean {
        if (owner != -1 || sample == point && pendingRelease == null) return false
        sample = point
        pendingRelease = null
        return true
    }

    fun clear() {
        owner = -1
        sample = PointerSample.Outside
        pendingRelease = null
        pressFrame = -1
    }

    fun read(milliseconds: Long): PointerSample {
        val frame = milliseconds * 60 / 1000
        if (owner != -1) {
            if (pressFrame < 0) pressFrame = frame
            if (frame != pressFrame) observed = true
        }
        val release = pendingRelease ?: return sample
        // A fast tap can start and end before the VM advances. Keep the
        // press until the first frame that can observe it, then release.
        val pressed = sample
        if (frame != pressFrame) {
            sample = release
            pendingRelease = null
        }
        return pressed
    }
}
