package com.tyranor.runtime.wolf

/** Deadline-based cap, independent of VM's original 60Hz logical clock.
 * Rendering on a 90Hz display alternates intervals instead of dropping to45Hz. */
internal class FramePacer(fps: Int) {
    private val periodUs = if (fps == 30) 33333L else 16667L
    private var deadlineUs = 0L
    fun reset(nowMs: Long) { deadlineUs = nowMs * 1000L }
    fun ready(nowMs: Long): Boolean = nowMs * 1000L >= deadlineUs
    fun rendered(nowMs: Long) {
        val nowUs = nowMs * 1000L
        // Immediate input events can render before the deadline. Don't let
        // these push future deadlines out and freeze animations.
        if (nowUs >= deadlineUs) deadlineUs = if (deadlineUs < nowUs - 2*periodUs) nowUs + periodUs else deadlineUs + periodUs
    }
}
