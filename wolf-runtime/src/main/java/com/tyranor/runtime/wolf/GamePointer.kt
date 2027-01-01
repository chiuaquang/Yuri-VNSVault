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
    private val transitions = ArrayDeque<PointerSample>()
    val hasPending: Boolean get() = transitions.isNotEmpty()

    private fun replace(point: PointerSample) {
        if (sample.buttons != point.buttons) {
            if (transitions.size >= 32) transitions.clear()
            transitions.addLast(point)
        }
        sample = point
    }

    fun down(id: Int, point: PointerSample): Boolean {
        if (owner != -1 || point == PointerSample.Outside) return false
        owner = id
        replace(point)
        return true
    }

    fun move(id: Int, point: PointerSample): Boolean {
        if (id != owner || point == sample) return false
        // Continue owning a drag after crossing the viewport; a second
        // finger cannot take over. Release outside remains a release.
        replace(point)
        return true
    }

    fun up(id: Int, point: PointerSample): Boolean {
        if (id != owner) return false
        owner = -1
        replace(point.copy(buttons = 0))
        return true
    }

    fun hover(point: PointerSample): Boolean {
        if (owner != -1 || sample == point) return false
        replace(point)
        return true
    }

    fun clear() {
        owner = -1
        sample = PointerSample.Outside
        transitions.clear()
    }

    // Native World owns the logical-frame queue; return one edge per
    // render even if Android delivered several events before VSYNC.
    fun read(): PointerSample =
        if (transitions.isEmpty()) sample else transitions.removeFirst()
}
