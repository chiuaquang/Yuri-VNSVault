package com.tyranor.runtime.wolf

import kotlin.math.abs
import kotlin.math.min

/** Pixel geometry shared by drawing and touch handling. The game never overlaps a pad. */
internal class PlayLayout(
    width: Int, height: Int, aspect: Float, size: Int = 100, position: Int = 60,
    leftInset: Int = 0, topInset: Int = 0, rightInset: Int = 0, bottomInset: Int = 0
) {
    val w = (width - leftInset - rightInset).coerceAtLeast(1).toFloat()
    val h = (height - topInset - bottomInset).coerceAtLeast(1).toFloat()
    private val zoom = size.coerceIn(75, 115) * .01f
    // Use natural side space first. Only reduce the frame if the requested controls need it.
    private val naturalRail = (w - h * aspect) * .5f
    private val normalRail = maxOf(naturalRail, min(w * .17f, h * .29f))
    private val unit = min(h, normalRail / .39f) * zoom
    private val reserve = .39f * unit
    val gameHeight = min(h, (w - 2 * reserve) / aspect)
    val gameWidth = gameHeight * aspect
    val rail = (w - gameWidth) * .5f
    val gameX = leftInset + rail
    val gameY = topInset + (h - gameHeight) * .5f

    // Keep the pad reachable on very wide displays and out of the gesture strip.
    private val center = min(rail * .5f, h * .26f)
    val padX = leftInset + center
    private val high = maxOf(.46f * h, .18f * h + .34f * unit)
    private val low = min(.81f * h, h - .25f * unit)
    val padY = topInset + high + (low - high) * (position.coerceIn(0, 100) * .01f)
    val radius = .18f * unit
    private val right = leftInset + w - center
    val confirm = Key(5, right + .044f * unit, padY - .05f * unit, .096f * unit)
    val cancel = Key(0, right - .061f * unit, padY + .144f * unit, .084f * unit)
    val shift = Key(12, right - .018f * unit, padY - .256f * unit, .066f * unit, .052f * unit)
    val settings = Key(SETTINGS, right, topInset + .103f * min(h, rail * 3f), min(h * .057f, rail * .2f))
    val debugX = padX
    val debugY = topInset + .105f * h
    val debugWidth = min(rail * .84f, .19f * h)

    class Key(val code: Int, val x: Float, val y: Float, val r: Float, val halfBar: Float = 0f) {
        fun contains(px: Float, py: Float, extra: Float): Boolean {
            val dx = (abs(px - x) - halfBar).coerceAtLeast(0f)
            val dy = py - y
            return dx * dx + dy * dy <= (r + extra) * (r + extra)
        }
    }

    // null is outside the pad. -1 captures a thumb in the neutral area for the next slide.
    fun hit(x: Float, y: Float): Int? {
        if (x >= gameX && x < gameX + gameWidth) return null
        if (settings.contains(x, y, settings.r * .28f)) return SETTINGS
        val margin = .014f * unit
        if (confirm.contains(x, y, margin)) return confirm.code
        if (cancel.contains(x, y, margin)) return cancel.code
        if (shift.contains(x, y, margin)) return shift.code
        return direction(x, y, -1)
    }

    fun direction(x: Float, y: Float, previous: Int): Int? {
        val dx = x - padX
        val dy = y - padY
        val distance2 = dx * dx + dy * dy
        val reach = radius * if (previous < 0) 1.08f else 1.24f
        if (distance2 > reach * reach) return null
        if (distance2 < radius * radius * .026f) return -1
        val horizontal = if (dx < 0f) 4 else 6
        val vertical = if (dy < 0f) 8 else 2
        // Around a diagonal, keep the previous direction until the thumb clearly crosses it.
        if (abs(abs(dx) - abs(dy)) < radius * .12f &&
            (previous == horizontal || previous == vertical)) return previous
        return if (abs(dx) > abs(dy)) horizontal else vertical
    }

    companion object {
        const val SETTINGS = -2
    }
}
