package com.tyranor.runtime.wolf

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface

/** Controls are drawn in device pixels, independently of the game's logical resolution. */
internal class PadPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val arrow = Path()
    private val ink = 0xffe4f0f8.toInt()
    private val mint = 0xff79e5c3.toInt()
    private val dark = 0xff102630.toInt()
    private val face = 0xff213746.toInt()
    private val rim = 0xff385465.toInt()

    fun draw(canvas: Canvas, layout: PlayLayout, pressed: Collection<Int>) = with(canvas) {
        val r = layout.radius
        save()
        translate(layout.padX, layout.padY)
        paint.color = 0xff142531.toInt()
        drawCircle(0f, 0f, r * 1.04f, paint)
        paint.color = rim
        drawCircle(0f, 0f, r * .085f, paint)
        // Draw one upward chevron and rotate the entire key for the other directions.
        arrow.rewind()
        arrow.moveTo(-.126f * r, -.58f * r)
        arrow.lineTo(0f, -.706f * r)
        arrow.lineTo(.126f * r, -.58f * r)
        for (code in directions) {
            val active = code in pressed
            paint.color = if (active) mint else face
            drawRoundRect(-r * .375f, -r, r * .375f, -r * .29f, r * .25f, r * .25f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = r * .012f
            paint.color = if (active) mint else rim
            drawRoundRect(-r * .375f, -r, r * .375f, -r * .29f, r * .25f, r * .25f, paint)
            paint.strokeWidth = r * .068f
            paint.color = if (active) dark else ink
            drawPath(arrow, paint)
            paint.style = Paint.Style.FILL
            rotate(90f)
        }
        restore()
        key(layout.confirm, "Z", pressed)
        key(layout.cancel, "X", pressed)
        key(layout.shift, "Shift", pressed)
        val settings = layout.settings
        save()
        translate(settings.x, settings.y)
        val s = settings.r
        paint.color = 0xff192d3b.toInt()
        drawCircle(0f, 0f, s, paint)
        paint.color = 0xffbbcfdd.toInt()
        paint.strokeWidth = .084f * s
        for (i in -1..1) {
            val y = i * .347f * s
            drawLine(-s * .456f, y, s * .456f, y, paint)
            drawCircle(if (i == 0) -.18f * s else .18f * s, y, .128f * s, paint)
        }
        restore()
    }

    private val directions = intArrayOf(8, 6, 2, 4)

    private fun Canvas.key(k: PlayLayout.Key, label: String, pressed: Collection<Int>) {
        val active = k.code in pressed
        val r = k.r
        val w = k.halfBar + r
        val primary = k.code == 5
        save()
        translate(k.x, k.y)
        paint.color = when {
            active -> mint
            primary -> 0xff183e3e.toInt()
            else -> face
        }
        drawRoundRect(-w, -r, w, r, r, r, paint)
        paint.color = if (primary || active) mint else rim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * .032f
        drawRoundRect(-w, -r, w, r, r, r, paint)
        paint.style = Paint.Style.FILL
        paint.color = if (active) dark else if (primary) mint else ink
        paint.textSize = if (k.code == 12) r * .82f else r * .84f
        drawText(label, 0f, -(paint.ascent() + paint.descent()) * .5f, paint)
        restore()
    }
}
