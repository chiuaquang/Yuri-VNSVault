package com.tyranor.runtime.wolf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Typeface
import android.util.LruCache
import android.graphics.Color
import android.graphics.Paint
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil

/** Rasterize at game resolution. The native picture stack handles position, blending and zoom. */
object CaptionRaster {
    private val icons = object : LruCache<String, Bitmap>(2 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        override fun create(key: String): Bitmap? =
            try { BitmapFactory.decodeFile(key) } catch (_: Exception) { null }
    }
    private val failedIcons = LruCache<String, Boolean>(128)
    @Volatile private var fonts: Array<Typeface?> = arrayOfNulls(4)

    fun setFonts(faces: Array<Typeface?>) {
        fonts = Array(4) { faces.getOrNull(it) }
    }

    fun typeface(font: Int): Typeface = fonts.getOrNull(font) ?: Typeface.DEFAULT

    fun clearIcons() {
        icons.evictAll()
        failedIcons.evictAll()
    }

    private fun icon(path: String): Bitmap? {
        if (failedIcons.get(path) != null) return null
        val bitmap = icons.get(path)
        if (bitmap == null) failedIcons.put(path, true)
        return bitmap
    }

    fun measure(runs: JSONArray, paint: Paint): Float {
        val previous = paint.typeface
        var width = 0f
        for (i in 0 until runs.length()) {
            val run = runs.get(i)
            width += when (run) {
                is String -> {
                    paint.typeface = typeface(0)
                    paint.measureText(run)
                }
                is JSONObject -> if (run.has("text")) {
                    paint.typeface = typeface(run.optInt("font", 0))
                    paint.measureText(run.optString("text", ""))
                } else if (run.has("icon")) paint.textSize
                else 0f
                else -> 0f
            }
        }
        paint.typeface = previous
        return width
    }

    fun wrap(runs: JSONArray, paint: Paint, maxWidth: Float): List<JSONArray> {
        val lines = mutableListOf<JSONArray>()
        val previous = paint.typeface
        var current = JSONArray()
        var width = 0f
        var textFont = 0
        val text = StringBuilder()
        fun flushText() {
            if (text.isNotEmpty()) {
                current.put(if (textFont == 0) text.toString()
                    else JSONObject().put("text", text.toString()).put("font", textFont))
                text.setLength(0)
            }
        }
        fun nextLine() {
            flushText()
            if (current.length() > 0) lines.add(current)
            current = JSONArray()
            width = 0f
        }
        fun addWidth(w: Float) {
            if (width + w > maxWidth && (current.length() > 0 || text.isNotEmpty())) nextLine()
            width += w
        }
        fun addText(value: String, font: Int) {
            if (value.isEmpty()) return
            if (text.isNotEmpty() && textFont != font) flushText()
            textFont = font
            paint.typeface = typeface(font)
            var at = 0
            while (at < value.length) {
                val cp = value.codePointAt(at)
                val count = Character.charCount(cp)
                val glyph = value.substring(at, at + count)
                addWidth(paint.measureText(glyph))
                text.append(glyph)
                at += count
            }
            flushText()
        }
        for (i in 0 until runs.length()) {
            val run = runs.get(i)
            if (run is String) addText(run, 0)
            else if (run is JSONObject) {
                if (run.has("text")) addText(run.optString("text", ""), run.optInt("font", 0))
                else if (run.has("icon")) {
                    addWidth(paint.textSize)
                    current.put(run)
                }
            }
        }
        nextLine()
        paint.typeface = previous
        if (lines.isEmpty()) lines.add(JSONArray())
        return lines
    }

    // The core supplies text or a validated icon path. A missing icon keeps
    // its advance so a following count or column stays in place.
    fun draw(canvas: Canvas, runs: JSONArray, left: Float, top: Float, paint: Paint,
             outline: Boolean, stroke: Float = 2f) {
        var x = left
        val y = top + (paint.textSize - paint.ascent() - paint.descent()) / 2f
        val color = paint.color
        val previous = paint.typeface
        for (i in 0 until runs.length()) {
            val run = runs.get(i)
            if (run is JSONObject) {
                if (run.has("icon")) {
                    val path = run.optString("icon", "")
                    if (path.isNotEmpty()) icon(path)?.let {
                        canvas.drawBitmap(it, null, RectF(x, top, x + paint.textSize, top + paint.textSize), null)
                    }
                    x += paint.textSize
                } else if (run.has("text")) {
                    val value = run.optString("text", "")
                    paint.typeface = typeface(run.optInt("font", 0))
                    x = drawTextRun(canvas, value, x, y, paint, color, outline, stroke)
                }
                continue
            }
            if (run !is String) continue
            paint.typeface = typeface(0)
            x = drawTextRun(canvas, run, x, y, paint, color, outline, stroke)
        }
        paint.typeface = previous
    }

    private fun drawTextRun(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint,
                            color: Int, outline: Boolean, stroke: Float): Float {
        paint.color = Color.BLACK
        if (outline) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke
            canvas.drawText(text, x, y, paint)
            paint.style = Paint.Style.FILL
        } else {
            canvas.drawText(text, x + 1, y + 1, paint)
        }
        paint.color = color
        canvas.drawText(text, x, y, paint)
        return x + paint.measureText(text)
    }

    private fun prepare(row: JSONArray, paint: Paint) {
        paint.textSize = row.getInt(1).toFloat()
        paint.letterSpacing = row.getInt(5) / paint.textSize
        paint.isAntiAlias = row.getBoolean(7)
    }

    private fun layoutSize(spec: JSONArray, paint: Paint): Pair<Int,Int> {
        var width = spec.getInt(0).coerceAtLeast(1)
        val height = spec.getInt(1).coerceAtLeast(1)
        val rows = spec.getJSONArray(2)
        for (i in 0 until rows.length()) {
            val row = rows.getJSONArray(i)
            prepare(row,paint)
            val right = measure(row.getJSONArray(0), paint) + row.getInt(2)
            width = maxOf(width, ceil(right).toInt())
        }
        require(width <= 8192 && height <= 8192 && width.toLong() * height <= 2 * 1024 * 1024)
        return width to height
    }

    @JvmStatic
    fun measureLayout(bytes: ByteArray): Int {
        val (width,height) = layoutSize(JSONArray(bytes.decodeToString()),Paint())
        return (width shl 16) or height
    }

    @JvmStatic
    fun render(bytes: ByteArray): Bitmap {
        val spec = JSONArray(bytes.decodeToString())
        val rows = spec.getJSONArray(2)
        val paint = Paint()
        val (width,height) = layoutSize(spec,paint)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        for (i in 0 until rows.length()) {
            val row = rows.getJSONArray(i)
            prepare(row,paint)
            val runs = row.getJSONArray(0)
            val x = row.getInt(2) + (width - measure(runs, paint)) * row.getInt(4) / 2f
            paint.color = Color.BLACK or row.getInt(8)
            draw(canvas, runs, x, row.getInt(3).toFloat(), paint, row.getBoolean(6))
        }
        return bitmap
    }
}
