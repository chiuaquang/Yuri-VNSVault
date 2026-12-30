package com.tyranor.runtime.wolf

/** Deadline cap, independent of the original 60Hz logical clock. The
 * automatic mode throttles only bitmap rendering under sustained load. */
internal class FramePacer(private val requestedFps: Int) {
    var fps = if (requestedFps == 30) 30 else 60
        private set
    private val periodUs get() = if (fps == 30) 33333L else 16667L
    private var deadlineUs = 0L
    private var slow = 0
    private var fast = 0
    fun reset(nowMs: Long) { deadlineUs = nowMs * 1000L; slow = 0; fast = 0 }
    fun ready(nowMs: Long): Boolean = nowMs * 1000L >= deadlineUs
    fun rendered(nowMs: Long) {
        val nowUs = nowMs * 1000L
        if (nowUs >= deadlineUs) deadlineUs = if (deadlineUs < nowUs - 2*periodUs) nowUs + periodUs else deadlineUs + periodUs
    }
    fun sample(renderMs: Long) {
        if (requestedFps != 0) return
        // Sustained render cost near or above the 16.7ms refresh budget
        // leaves no headroom for Android touch dispatch / bitmap upload.
        if (fps == 60) {
            slow = if (renderMs >= 13) slow + 1 else (slow - 1).coerceAtLeast(0)
            if (slow >= 12) { fps = 30; slow = 0; fast = 0 }
        } else {
            fast = if (renderMs <= 7) fast + 1 else 0
            // Hysteresis avoids rapid switching between rendering rates.
            if (fast >= 90) { fps = 60; slow = 0; fast = 0 }
        }
    }
}
