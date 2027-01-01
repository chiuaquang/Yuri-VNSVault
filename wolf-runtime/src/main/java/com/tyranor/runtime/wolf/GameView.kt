package com.tyranor.runtime.wolf

import android.widget.EditText

import android.text.InputFilter

import android.app.AlertDialog

import android.graphics.Insets
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.SoundPool
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.WindowInsets
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.min

class GameView(private val host: LaunchActivity, opened: Long, fps: Int) : View(host) {
    private val framePacer = FramePacer(fps)
    private val quest = false
    private val audio = true
    private var replay: DebugReplay? = null
    companion object {
        init { System.loadLibrary("wolf_android") }
        private const val MINT = 0xff7ce4c2.toInt()
        private const val DARK = 0xff0d171f.toInt()
        private const val PANEL = 0xf21a2b39.toInt()
        private const val INK = 0xffeaf3f9.toInt()
        private const val MUTED = 0xff9db4c7.toInt()
    }

    private external fun render(handle: Long, image: Bitmap, time: Long, key: Int,
                                pointerX: Int, pointerY: Int, buttons: Int, wheel: Int): ByteArray
    private external fun diagnosticContext(handle: Long): String?
    private external fun frameSize(handle: Long): Int
    private external fun replayCell(handle: Long, table: Int, row: Int, field: Int): Int
    private external fun replayGlobal(handle: Long, index: Int): Int
    private external fun replayActor(handle: Long, event: Int): IntArray
    private external fun fontInfo(handle: Long): ByteArray
    private external fun submitText(handle: Long, text: String)
    private external fun setHeldKeys(handle: Long, mask: Int)
    private external fun clearPointer(handle: Long)

    private var handle = opened
    private val frame = frameSize(handle).let { size ->
        Bitmap.createBitmap(size ushr 16, size and 0xffff, Bitmap.Config.ARGB_8888)
    }
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pixels = Paint().apply { isFilterBitmap = false }
    private val aspect = frame.width.toFloat() / frame.height
    // The game's logical height stays 480. The frame, text and pointer share its transform.
    private val screen = RectF(0f, 0f, 480f * aspect, 480f)
    private val pad = PadPainter()
    private val preferences = PadSettings(host)
    private var padDialog: AlertDialog? = null
    private var cutout = Insets.NONE
    private var play = PlayLayout(1, 1, aspect)
    private val unitX = screen.width() / frame.width
    private val unitY = screen.height() / frame.height
    private val windowImages = object : android.util.LruCache<String,Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }
    private val failedWindowImages = android.util.LruCache<String,Boolean>(128)
    private val targets = mutableListOf<Pair<RectF, Int>>()
    private val audioWarnings=LinkedHashSet<String>()
    // TAS can rewind the VM clock. MediaPlayer state is external to the VM.
    private val sound = if (audio && replay == null) {
        try { EffectsAudio { recordAudioWarning(it) } }
        catch (_: RuntimeException) { recordAudioWarning("AUDIO_DEVICE"); null }
    } else null
    private var state = JSONObject()
    private val heldKeys = HeldKeys()
    private val pointer = GamePointer()
    private var wheelPending = 0
    private var wheelRemainder = 0f
    private var replayPointer = PointerSample.Outside
    private val touches = heldKeys.touches
    private val directionKeys = heldKeys.directionKeys
    private var debugWindows = false
    private var running = false
    private var lastTick = 0L
    private var gameTime = 0L
    private var speed = 1
    private var scale = 1f
    private var dx = 0f
    private var dy = 0f
    private var lastMap = ""
    private var wasOpening = false
    private var lastOpening = ""
    private var textDialogShowing = false
    private var textDialog: AlertDialog? = null
    private var released = false
    private var latchedKey = -1
    private var latchedUntil = 0L
    private var frameScheduled = false
    private var renderedFirst = false
    private var titleProgressReported = 0
    private var firstPointerReported = false
    private val next: Runnable = Runnable {
        frameScheduled = false
        val now = SystemClock.uptimeMillis()
        if (replay == null && speed == 1 && !framePacer.ready(now)) {
            scheduleFrame()
            return@Runnable
        }
        val held = if (latchedKey == 0) -1 else heldKeys.direction
        update(if (latchedKey == 0 && state.optBoolean("canWalk")
            && state.optJSONArray("options") == null && state.optString("message").isEmpty()) 0
            else if (state.optBoolean("canWalk")
            && state.optJSONArray("options") == null && state.optString("message").isEmpty()) held else -1)
    }

    private fun scheduleFrame() {
        if (!frameScheduled) {
            frameScheduled = true
            postOnAnimation(next)
        }
    }

    private fun clearLatch() {
        latchedKey = -1
        latchedUntil = 0L
    }

    private fun latchMask(now: Long): Int {
        if (latchedKey < 0) return 0
        if (now >= latchedUntil || !state.optBoolean("canWalk") ||
            state.optJSONArray("options") != null || state.optString("message").isNotEmpty()) {
            clearLatch()
            return 0
        }
        return when (latchedKey) {
            0 -> 1 shl 11
            12 -> 1 shl 12
            else -> 0
        }
    }

    init {
        isFocusableInTouchMode = true
        requestFocus()
        keepScreenOn = true
        loadFonts()
    }

    private fun loadFonts() {
        val faces = arrayOfNulls<Typeface>(4)
        val specs = runCatching { JSONArray(fontInfo(handle).decodeToString()) }.getOrNull()
        for (i in 0 until 4) {
            val spec = specs?.optJSONObject(i) ?: continue
            val path = spec.optString("path", "")
            val name = spec.optString("name", "")
            faces[i] = if (path.isNotEmpty()) {
                runCatching { Typeface.createFromFile(File(path)) }.getOrNull()
            } else if (name.isNotEmpty()) {
                runCatching { Typeface.create(name, Typeface.NORMAL) }.getOrNull()
            } else null
            if (BuildConfig.DEBUG) Log.i("WolfRuntime",
                "Font $i name=$name path=$path loaded=${faces[i] != null}")
        }
        CaptionRaster.setFonts(faces)
    }

    fun resumeGame() {
        if (released || handle == 0L) return
        lastTick = SystemClock.uptimeMillis()
        framePacer.reset(lastTick)
        running = true
        if (padDialog != null) return
        sound?.resume()
        update(-1)
    }

    fun pauseGame() {
        running = false
        clearHeldKeys()
        frameScheduled = false
        removeCallbacks(next)
        sound?.pause()
    }

    fun release() {
        if (released) return
        released = true
        val ownedHandle = handle
        try {
            runCatching { pauseGame() }
            // Clear the handle before callbacks: dismissing a dialog cannot
            // resume a closed native session or submit text during teardown.
            handle = 0
            runCatching { padDialog?.dismiss() }
            runCatching { textDialog?.dismiss() }
            textDialog = null; textDialogShowing = false
            windowImages.evictAll()
            failedWindowImages.evictAll()
            CaptionRaster.clearIcons()
            runCatching { sound?.release() }
        } finally {
            running = false; handle = 0
            removeCallbacks(next)
            if (ownedHandle != 0L) runCatching { NativeSession.close(ownedHandle) }
        }
    }

    private fun stopReplay() {
        replay = null
        replayPointer = PointerSample.Outside
        speed = 1
        if (handle != 0L) setHeldKeys(handle, 0)
        lastTick = SystemClock.uptimeMillis()
    }

    private fun showTextInput(maxLength: Int) {
        if (released || textDialogShowing || handle == 0L) return
        textDialogShowing = true
        val input = EditText(host)
        input.filters = arrayOf(InputFilter.LengthFilter(maxLength.coerceIn(1, 256)))
        input.setSingleLine(true)
        // Submitting can synchronously open another prompt. The old
        // dialog's later onDismiss must not submit that prompt as well.
        var submitted = false
        fun finish(text: String) {
            if (released || submitted || handle == 0L) return
            submitted = true
            textDialogShowing = false
            submitText(handle, text)
            update(-1)
        }
        val dialog = AlertDialog.Builder(host)
            .setTitle(R.string.wolf_text_input)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ -> finish(input.text.toString()) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish("") }
            .setOnCancelListener { finish("") }
            .create()
        textDialog = dialog
        dialog.setOnDismissListener { if (textDialog === dialog) textDialog = null; finish(input.text.toString()) }
        dialog.show()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        input.requestFocus()
    }

    private fun syncHeldKeys() {
        if (handle != 0L && replay == null) {
            val now = SystemClock.uptimeMillis()
            setHeldKeys(handle, heldKeys.mask or latchMask(now))
        }
    }

    fun releaseInput() = clearHeldKeys()

    private fun clearHeldKeys() {
        clearLatch()
        heldKeys.clear()
        pointer.clear()
        if (handle != 0L) clearPointer(handle)
        wheelPending = 0
        wheelRemainder = 0f
        syncHeldKeys()
    }

    private fun update(key: Int) {
        if (!running || handle == 0L || padDialog != null) return
        frameScheduled = false
        removeCallbacks(next)
        var stage="input"
        try {
            val now = SystemClock.uptimeMillis()
            var input = key
            val script = if (BuildConfig.DEBUG) replay else null
            if (script != null && key >= 0) {
                Log.i("WolfTAS","CANCEL ${script.position}")
                stopReplay()
                input = -1
            } else if (script != null && state.length() > 0) {
                val step = try {
                    script.next(state,
                        readCell = { table, row, field -> replayCell(handle, table, row, field) },
                        readGlobal = { index -> replayGlobal(handle, index) },
                        readActor = { event -> replayActor(handle, event) })
                } catch (e: Exception) {
                    Log.e("WolfTAS","FAIL ${script.position} ${e.message}")
                    null
                }
                if (step == null) stopReplay() else if (step.text != null) {
                    submitText(handle, step.text)
                } else if (step.pointer != null) {
                    replayPointer = step.pointer
                } else if (step.heldMask >= 0) {
                    setHeldKeys(handle, step.heldMask)
                } else {
                    gameTime += step.milliseconds
                    input = step.key
                }
            } else if (script == null) {
                val elapsed = (now-lastTick).coerceAtLeast(0)
                gameTime += if (speed == 1) elapsed else minOf(500L,elapsed*speed)
                syncHeldKeys()
            }
            lastTick = now
            framePacer.rendered(now)
            val point = if (replay != null) replayPointer else pointer.read()
            val wheel = wheelPending
            wheelPending = 0 // one delivery per host frame; core keeps it until a logical tick
            val renderStart = SystemClock.uptimeMillis()
            stage="render"
            val frameResult=render(handle, frame, gameTime, input,point.x,point.y,point.buttons,wheel)
            stage="state"
            state = JSONObject(frameResult.decodeToString())
            framePacer.sample(SystemClock.uptimeMillis() - renderStart)
            if (!renderedFirst) { renderedFirst = true; host.checkpoint("Đã vẽ khung hình đầu tiên") }
            recordIssues()
            val openingFrame = state.optInt("openingFrame", -1)
            val bucket = when { openingFrame >= 600 -> 3; openingFrame >= 360 -> 2; openingFrame >= 120 -> 1; else -> 0 }
            if (bucket > titleProgressReported) {
                titleProgressReported = bucket
                host.checkpoint("WOLF tiến trình tiêu đề: frame $openingFrame")
            }
            if (!firstPointerReported && point.buttons != 0) {
                firstPointerReported = true
                host.checkpoint("WOLF đã chuyển thao tác chạm đến runtime")
            }
            if (state.optBoolean("quit")) {
                if (BuildConfig.DEBUG && replay != null) Log.e("WolfTAS","FAIL ${replay?.position} unexpected exit")
                host.finish()
                return
            }
            val time = gameTime
            stage="audio"
            if (state.optBoolean("returnedToTitle")) sound?.stopAll()
            sound?.update(time)
            val opening = state.has("openingFrame")
            if (wasOpening && !opening) sound?.stopEffects()
            wasOpening = opening
            if (BuildConfig.DEBUG) logFrame(opening)
            state.optJSONArray("sounds")?.let { list ->
                for (i in 0 until list.length()) {
                    val cue = list.getJSONArray(i)
                    if (cue.optInt(4) != 2 || replay == null && speed == 1) sound?.play(cue, time)
                }
            }
            stage="dialog"
            if (replay == null && state.has("textInput")) showTextInput(state.optInt("textInput", 32))
            invalidate()
            if (replay != null || state.optBoolean("active") || pointer.hasPending || heldKeys.direction >= 0 || latchedKey >= 0) scheduleFrame()
            else if (state.has("map")) postDelayed(next, 180)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG && replay != null) Log.e("WolfTAS","FAIL ${replay?.position} ${e.javaClass.simpleName}")
            reportFailure(e,stage)
        } catch (e: OutOfMemoryError) {
            reportFailure(e,stage)
        } catch (e: LinkageError) {
            reportFailure(e,stage)
        }
    }

    private fun reportFailure(error: Throwable,stage: String) {
        val context=if(handle!=0L) runCatching { diagnosticContext(handle) }.getOrNull() else null
        host.showError(error,stage,context)
    }

    private fun recordAudioWarning(reason: String) {
        if (reason in setOf("AUDIO_PREPARE","AUDIO_PLAY","AUDIO_SEEK","AUDIO_CONTROL","AUDIO_SAMPLE","AUDIO_DEVICE","AUDIO_ASSET") &&
            audioWarnings.add(reason)) host.checkpoint("WOLF âm thanh: $reason")
    }

    // Store only bounded numeric diagnostic identifiers, never the game
    // dialogue, raw arguments, save content, or paths from the native JSON.
    private val reportedIssues = LinkedHashSet<String>()
    private fun recordIssues() {
        fun emit(label: String) {
            if (reportedIssues.size < 24 && reportedIssues.add(label)) host.checkpoint(label)
        }
        fun issue(label: String, info: JSONArray?) {
            if (info == null || info.length() < 3) return
            val event = info.optInt(0, -1); val pc = info.optInt(1, -1); val opcode = info.optInt(2, -1)
            if (opcode in 1..99999 && event in 0..1000000 && pc in 0..10000000)
                emit("$label: lệnh $opcode, sự kiện $event, bước $pc")
        }
        if (state.optBoolean("audioAssetWarning")) recordAudioWarning("AUDIO_ASSET")
        state.optJSONArray("missingPictures")?.let { list ->
            for (i in 0 until minOf(list.length(),24)) {
                val picture=list.optInt(i,Int.MIN_VALUE)
                if(picture in -1000000..1000000) emit("WOLF thiếu tài nguyên ảnh: picture $picture")
            }
        }
        val opcode = state.optInt("unsupported")
        if (opcode in 1..99999) {
            val info = state.optJSONArray("issue")
            if (info != null) issue("WOLF chưa hỗ trợ", info) else emit("WOLF chưa hỗ trợ lệnh $opcode")
        }
        state.optJSONArray("parallelIssues")?.let { list ->
            for (i in 0 until minOf(list.length(),24)) issue("WOLF sự kiện song song",list.optJSONArray(i))
        }
        state.optJSONArray("deferred")?.let { list ->
            for (i in 0 until minOf(list.length(),24)) {
                val deferred = list.optInt(i, -1)
                if (deferred in 1..99999) emit("WOLF lệnh lúc khởi động chưa chạy $deferred")
            }
        }
    }

    private fun logFrame(opening: Boolean) {
        val map = state.optString("map", state.optString("startupMap"))
        if (map != lastMap) {
            Log.i("WolfRuntime", "Map $map size=" + frame.width + "x" + frame.height + " deferred=${state.optJSONArray("deferred")} parallel=${state.optJSONArray("parallelIssues")}")
            lastMap = map
        }
        if (opening) {
            val layers = state.optJSONArray("layers")
            val issue = state.optJSONArray("issue")
            val eventId = state.optInt("event", -1)
            val face = if (state.optString("message").isEmpty()) -1 else state.optInt("face", -1)
            val position = if (state.has("map")) {
                " x=${state.getInt("x")} y=${state.getInt("y")} walk=${state.optBoolean("canWalk")}"
            } else ""
            val status = "layers=$layers event=$eventId face=$face saved=${state.optInt("saved")}" +
                " loaded=${state.optInt("loaded")}$position issue=$issue"
            if (lastOpening != status) {
                Log.i("WolfRuntime", "Opening frame=" + state.getInt("openingFrame") + " " + status)
                lastOpening = status
            }
        } else {
            lastOpening = ""
        }
    }

    private fun Canvas.label(s: String, x: Float, y: Float, size: Float, tint: Int, center: Boolean = false) {
        paint.color = tint
        paint.textSize = size
        paint.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        drawText(s, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    private fun Canvas.box(rect: RectF, tint: Int, radius: Float = 9f) {
        paint.color = tint
        drawRoundRect(rect, radius, radius, paint)
    }

    // The session supplies validated filenames and vertical frame counts.
    // UI animation follows the same logical clock as replay and fast-forward.
    private fun Canvas.drawSkin(key: String, bounds: RectF? = null, origin: PointF? = null): Boolean {
        val spec = state.optJSONObject("windowArt")?.optJSONArray(key) ?: return false
        if (spec.length() < 2) return false
        val path = spec.optString(0, "")
        if (path.isEmpty()) return false
        val count = spec.optInt(1, 0)
        if (count !in 1..1024) return false
        var cached = windowImages.get(path)
        if (cached == null) {
            if (failedWindowImages.get(path) != null) return false
            // Inspect bounds before allocating a Java bitmap. A frame sheet
            // can be tall; bound both dimensions AND total decoded pixels.
            cached = try {
                val file = java.io.File(path)
                if (!file.isFile || file.length() <= 0 || file.length() > 16L * 1024 * 1024) null else {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, options)
                    if (options.outWidth !in 1..16384 || options.outHeight !in 1..16384 ||
                        options.outWidth.toLong() * options.outHeight > 4L * 1024 * 1024 || options.outHeight % count != 0) null
                    else BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
                        ?.takeIf { it.allocationByteCount <= 16 * 1024 * 1024 }
                }
            } catch (_: Exception) { null }
              catch (_: OutOfMemoryError) { null }
            if (cached == null) {
                failedWindowImages.put(path,true)
                Log.w("WolfRuntime", "Cannot decode validated $key window image; fallback skin")
                return false
            }
            windowImages.put(path,cached)
        }
        val image = cached ?: return false
        if (image.width <= 0 || image.height <= 0 || image.height % count != 0) return false
        val w = image.width
        val h = image.height / count
        if (h <= 0) return false
        val start = (state.optInt("uiFrame") / 8 % count) * h
        if (origin != null) {
            val offset = state.optJSONArray("pauseOffset")
            val x = offset?.optInt(0, -1) ?: -1
            val y = offset?.optInt(1, -1) ?: -1
            val cx = if (x == -1) screen.centerX() else origin.x + x * unitX
            val anchor = if (y == -1) screen.bottom - (h + 2) * unitY else origin.y + y * unitY
            // Keep a visible prompt readable at the bottom edge. Never bring
            // a deliberately offscreen anchor back into the viewport.
            val top = if (screen.contains(cx, anchor)) min(anchor, screen.bottom - h * unitY) else anchor
            val half = w * unitX / 2
            drawBitmap(image, Rect(0, start, w, start + h), RectF(cx - half, top, cx + half, top + h * unitY), pixels)
            return true
        }
        requireNotNull(bounds)
        // Keep the corners at game resolution, stretch only the interior.
        val bx = min(w / 3, (bounds.width() / unitX / 2).toInt())
        val by = min(h / 3, (bounds.height() / unitY / 2).toInt())
        val srcX = intArrayOf(0, bx, w - bx, w)
        val srcY = intArrayOf(start, start + by, start + h - by, start + h)
        val dstX = floatArrayOf(bounds.left, bounds.left + bx * unitX, bounds.right - bx * unitX, bounds.right)
        val dstY = floatArrayOf(bounds.top, bounds.top + by * unitY, bounds.bottom - by * unitY, bounds.bottom)
        for (j in 0..2) for (i in 0..2) {
            if (srcX[i] == srcX[i + 1] || srcY[j] == srcY[j + 1]) continue
            drawBitmap(image, Rect(srcX[i], srcY[j], srcX[i + 1], srcY[j + 1]),
                RectF(dstX[i], dstY[j], dstX[i + 1], dstY[j + 1]), pixels)
        }
        return true
    }

    private fun Canvas.message(text: String) {
        val centered = state.optBoolean("centered")
        val layoutSpec = state.optJSONArray("messageLayout")
        val origin = layoutSpec?.takeUnless { it.getInt(0) == -1 && it.getInt(1) == -1 }
        val fontSize = layoutSpec?.optInt(2)?.takeIf { it > 0 }?.let { it * unitY }
        val lines = state.optJSONArray("messageRuns")
        if (!debugWindows && lines != null &&
            (origin != null || state.optBoolean("messageIcons") || state.optBoolean("messageStyled"))) {
            val size = fontSize ?: 20f
            val originX = origin?.getInt(0)?.takeUnless { it == -1 }
            val originY = origin?.getInt(1)?.takeUnless { it == -1 }
            val bare = originX == null && originY == null && state.optInt("face", -1) == 0 && state.has("openingFrame")
            val x = originX?.let { screen.left + it * unitX } ?: (screen.left + 14f)
            val wrapWidth = min(screen.width() - 76f, screen.right - x - 16f).coerceAtLeast(64f)
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = size
            paint.color = android.graphics.Color.WHITE
            val rendered = mutableListOf<JSONArray>()
            for (i in 0 until lines.length()) {
                val row = lines.getJSONArray(i)
                if (originX == null || originY == null) rendered.addAll(CaptionRaster.wrap(row, paint, wrapWidth))
                else rendered.add(row)
            }
            val top = originY?.let { screen.top + it * unitY }
                ?: (screen.bottom - 16f - rendered.size * size * 1.2f)
            if (originX == null && originY == null && !bare) {
                window(RectF(screen.left + 4f, top - 10f, screen.right - 4f, screen.bottom - 4f))
            }
            for ((i, runs) in rendered.withIndex()) {
                val left = if (centered) screen.centerX() - CaptionRaster.measure(runs, paint) / 2 else x
                CaptionRaster.draw(this, runs, left, top + size * (0.1f + 1.2f * i), paint, true, 2f * unitY)
            }
            if (!bare) drawSkin("pause", origin = PointF(x, top))
            return
        }
        val bare = !debugWindows && state.optInt("face", -1) == 0 && state.has("openingFrame")
        val previousTypeface = paint.typeface
        paint.typeface = CaptionRaster.typeface(0)
        paint.textSize = if (debugWindows) 17f else fontSize ?: 17f
        paint.textAlign = Paint.Align.LEFT
        paint.color = INK
        val textWidth = (screen.width().toInt() - 76).coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, textWidth)
            .setAlignment(if (centered) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).build()
        val top = screen.bottom - 38f - layout.height
        if (!bare) {
            val bounds = RectF(14f, top - 18f, screen.right - 14f, screen.bottom - 12f)
            if (debugWindows) box(bounds, PANEL) else window(bounds)
        }
        paint.color = if (debugWindows) INK else android.graphics.Color.WHITE
        if (!debugWindows) paint.setShadowLayer(1f, 1f, 1f, android.graphics.Color.BLACK)
        save()
        translate(36f, top)
        layout.draw(this)
        restore()
        paint.clearShadowLayer()
        paint.typeface = previousTypeface
        if (debugWindows) label("▾", screen.right - 36f, screen.bottom - 30f, 18f, MINT, true)
        else if (!bare) drawSkin("pause", origin = PointF(36f, top))
    }

    private fun Canvas.window(bounds: RectF) {
        box(bounds, 0xe0000000.toInt(), 0f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = 0xffdcdcdc.toInt()
        drawRect(bounds, paint)
        paint.style = Paint.Style.FILL
    }

    private fun Canvas.menu(list: JSONArray) {
        val rows = state.optJSONArray("optionRuns")
        if (debugWindows || rows == null) return fallbackMenu(list)
        val selected = state.optInt("selection")
        val first = selected / 7 * 7
        val end = min(rows.length(), first + 7)
        val base = state.optInt("menuSize").takeIf { it > 0 }?.let { it * unitY } ?: 20f
        val step = base + 9f
        val pad = 9f
        val configured = state.optJSONObject("windowArt")?.optBoolean("configured") == true
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = base
        var widest = 0f
        for (i in first until end) widest = maxOf(widest, CaptionRaster.measure(rows.getJSONArray(i), paint))
        val inset = 5f
        val width = min(widest + 2 * inset, screen.width() - 28f)
        val size = base * min(1f, (width - 2 * inset) / widest.coerceAtLeast(1f))
        // Native menu positions use a normalized 640 x 480 coordinate space.
        val x = screen.left + state.optDouble("menuX", 320.0).toFloat() * screen.width() / 640f
        val height = (end - first) * step + pad * 2
        // Scripts can position the built-in choices offscreen and draw their own pictures.
        val top = if (state.has("menuY")) screen.top + state.getDouble("menuY").toFloat() else screen.bottom - height
        val left = x - width / 2
        val bounds = RectF(left - 8, top, left + width + 8, top + height)
        if (!RectF.intersects(bounds, screen)) return
        if (state.optBoolean("window") && !drawSkin("frame", bounds) && !configured) window(bounds)
        for (i in first until end) {
            val cy = top + pad + (i - first + 0.5f) * step
            val hit = RectF(left - 6, cy - step / 2, left + width + 6, cy + step / 2)
            if (hit.intersect(screen)) targets.add(hit to 100+i)
            if (selected == i) {
                val half = (base + 3f) / 2
                val cursor = RectF(left, cy - half, left + width, cy + half)
                if (!drawSkin("cursor", cursor) && !configured) box(cursor, 0xff14254d.toInt(), 2f)
            }
            paint.textSize = size
            val color = state.optJSONArray("colors")?.optInt(i, -1) ?: -1
            paint.color = if (color < 0) INK else color or 0xff000000.toInt()
            CaptionRaster.draw(this, rows.getJSONArray(i), left + inset, cy - size / 2, paint, false)
        }
    }

    private fun Canvas.fallbackMenu(list: JSONArray) {
        val selected = state.optInt("selection")
        val count = list.length()
        val first = selected / 7 * 7
        val end = min(count, first + 7)
        val step = 30f
        val last = screen.bottom - 26f
        val x = screen.centerX()
        val firstCenter = last - (end - first - 1) * step
        box(RectF(x-88, firstCenter-20, x+88, firstCenter+(end-first-1)*step+20), PANEL)
        for (i in first until end) {
            val center = firstCenter + (i - first) * step
            val rect = RectF(x-78, center - 14f, x+78, center + 14f)
            targets.add(RectF(x-130, center - step/2, x+130, center + step/2) to 100+i)
            val text = list.getString(i)
            val on = selected == i
            if (on) {
                paint.color = 0xff26375d.toInt()
                drawRect(rect, paint)
            }
            paint.textSize = 20f
            val fontSize = min(20f, 20f * 150f / paint.measureText(text).coerceAtLeast(1f))
            val color = state.optJSONArray("colors")?.optInt(i, -1) ?: -1
            label(text, x, center, fontSize, if (color < 0) INK else color or 0xff000000.toInt(), true)
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val safe = insets.getInsets(WindowInsets.Type.displayCutout())
        if (safe != cutout) {
            cutout = safe
            arrange()
        }
        return super.onApplyWindowInsets(insets)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        arrange()
    }

    private fun arrange() {
        if (width == 0 || height == 0) return
        play = PlayLayout(width, height, aspect, preferences.size, preferences.position,
            cutout.left, cutout.top, cutout.right, cutout.bottom)
        scale = play.gameHeight / screen.height()
        dx = play.gameX
        dy = play.gameY
        targets.clear()
        invalidate()
    }

    private fun configurePad() {
        if (padDialog != null || !running) return
        clearHeldKeys()
        removeCallbacks(next)
        sound?.pause()
        val dialog = preferences.dialog(::arrange)
        padDialog = dialog
        dialog.setOnDismissListener {
            preferences.save()
            padDialog = null
            if (running && handle != 0L) resumeGame()
        }
        dialog.show()
    }

    private fun feedback() {
        if (preferences.vibration) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun toggleWindows() {
        debugWindows = !debugWindows
        Log.i("WolfRuntime", "Debug windows=$debugWindows")
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(DARK)
        if (released) return
        targets.clear()
        canvas.save()
        canvas.translate(dx,dy)
        canvas.scale(scale,scale)
        canvas.save()
        canvas.clipRect(screen)
        canvas.drawBitmap(frame, null, screen, pixels)
        state.optJSONArray("pictures")?.let { pics ->
            for (i in 0 until pics.length()) {
                val pic = pics.getJSONArray(i)
                val x = screen.left + pic.getInt(1)*unitX
                val y = screen.top + pic.getInt(2)*unitY
                val lines = pic.getString(0).lines()
                lines.forEachIndexed { j, line ->
                    val cy = y + (j - (lines.size-1)/2f)*24
                    canvas.label(line, x+1, cy+1, 22f, DARK, true)
                    canvas.label(line, x, cy, 22f, INK, true)
                }
            }
        }
        val options = state.optJSONArray("options")
        val text = state.optString("message")
        val unsupported = state.optInt("unsupported")
        when {
            options != null -> canvas.menu(options)
            text.isNotEmpty() -> canvas.message(text)
            unsupported != 0 -> canvas.message("Lệnh WOLF $unsupported chưa được hỗ trợ. Bấm X để kết thúc sự kiện.")
        }
        state.optJSONArray("screenFlash")?.let {
            canvas.drawColor(android.graphics.Color.argb(it.getInt(3), it.getInt(0), it.getInt(1), it.getInt(2)))
        }
        canvas.restore()
        canvas.restore()
        pad.draw(canvas, play, touches.values)
    }

    private fun point(event: MotionEvent, index: Int, buttons: Int): PointerSample =
        PointerSample.fromViewport(
            ((event.getX(index) - dx) / scale - screen.left) / screen.width(),
            ((event.getY(index) - dy) / scale - screen.top) / screen.height(),
            frame.width, frame.height, buttons
        )

    private fun buttons(event: MotionEvent, index: Int): Int =
        if (event.getToolType(index) == MotionEvent.TOOL_TYPE_MOUSE) event.buttonState and 7 else 1

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (replay == null && event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) {
            if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
                val sample = point(event,0,buttons(event,0))
                if (sample == PointerSample.Outside) return super.onGenericMotionEvent(event)
                pointer.hover(sample)
                // Android wheel deltas can be fractional; preserve sub-notch movement.
                val delta = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                if (delta.isFinite()) {
                    val combined = (wheelRemainder + delta).coerceIn(-100f,100f)
                    val whole = combined.toInt()
                    wheelRemainder = combined - whole
                    wheelPending = (wheelPending + whole).coerceIn(-100,100)
                    if (wheelPending != 0) scheduleFrame()
                }
                return true
            }
            val sample = when (event.actionMasked) {
                MotionEvent.ACTION_HOVER_EXIT -> PointerSample.Outside
                MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE,
                MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_BUTTON_RELEASE ->
                    point(event, 0, buttons(event, 0))
                else -> return super.onGenericMotionEvent(event)
            }
            if (pointer.hover(sample)) scheduleFrame()
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (padDialog != null) return true
        val index = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = event.getX(index)
                val y = event.getY(index)
                val id = event.getPointerId(index)
                val button = play.hit(x, y)
                if (button == PlayLayout.SETTINGS) {
                    configurePad()
                    return true
                }
                val key = button ?: targets.firstOrNull {
                    it.first.contains((x - dx) / scale, (y - dy) / scale)
                }?.second
                if (key != null) {
                    clearLatch()
                    touches[id] = key
                    if (button != null && key >= 0) feedback()
                    if (key == 0 || key == 12) {
                        if (state.optJSONArray("options") == null &&
                            state.optString("message").isEmpty()) {
                            latchedKey = key
                            latchedUntil = SystemClock.uptimeMillis() + 180L
                        }
                    }
                    syncHeldKeys()
                    if (key >= 0) {
                        if (key in directionKeys && frameScheduled && state.optBoolean("canWalk")) {
                            invalidate()
                        } else {
                            update(key)
                        }
                    }
                } else {
                    val down = point(event, index, buttons(event, index))
                    if (pointer.down(id, down)) {
                        if (BuildConfig.DEBUG && replay != null) {
                            Log.i("WolfTAS", "CANCEL ${replay?.position}")
                            stopReplay()
                        }
                        // Preserve tap-to-confirm unless the script polls the cursor.
                        val confirm = down.buttons == 1 && !state.has("options") &&
                            !state.optBoolean("usesPointer")
                        if (confirm) touches[id] = 5
                        if (confirm) update(5) else scheduleFrame()
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    if (pointer.move(id, point(event, i, buttons(event, i)))) scheduleFrame()
                    val previous = touches[id] ?: continue
                    if (previous != -1 && previous !in directionKeys) continue
                    val key = play.direction(event.getX(i), event.getY(i), previous) ?: -1
                    if (key == previous) continue
                    touches.remove(id)
                    touches[id] = key
                    syncHeldKeys()
                    if (key >= 0) {
                        feedback()
                        if (frameScheduled && state.optBoolean("canWalk")) invalidate()
                        else update(key)
                    } else if (previous in directionKeys) {
                        if (frameScheduled && state.optBoolean("canWalk")) invalidate()
                        else update(touches.values.lastOrNull { it in directionKeys } ?: -1)
                    } else invalidate()
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                val id = event.getPointerId(index)
                val released = touches.remove(id)
                val pointerUp = pointer.up(id, point(event, index, 0))
                syncHeldKeys()
                if (pointerUp) scheduleFrame()
                else if (released != null && released in directionKeys) {
                    if (frameScheduled && state.optBoolean("canWalk")) invalidate()
                    else update(touches.values.lastOrNull { it in directionKeys } ?: -1)
                } else if (latchedKey >= 0) {
                    scheduleFrame()
                    invalidate()
                } else invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                pointer.clear()
                if (handle != 0L) clearPointer(handle)
                touches.clear()
                syncHeldKeys()
                if (replay == null) update(-1) else invalidate()
            }
        }
        return true
    }

    override fun onKeyDown(code: Int, event: KeyEvent): Boolean {
        if (BuildConfig.DEBUG && code == KeyEvent.KEYCODE_F8) {
            if (event.repeatCount == 0) toggleWindows()
            return true
        }
        if (BuildConfig.DEBUG && !quest && (code == KeyEvent.KEYCODE_F6 || code == KeyEvent.KEYCODE_F7)) {
            if (event.repeatCount != 0) return true
            clearHeldKeys()
            when {
                replay != null -> {
                    Log.i("WolfTAS","CANCEL ${replay?.position}")
                    stopReplay()
                }
                code == KeyEvent.KEYCODE_F6 -> speed = if (speed >= 8) 1 else speed * 2
                speed > 1 -> stopReplay()
                state.has("openingFrame") && !state.optBoolean("canWalk") && !state.has("options") ->
                    replay = DebugReplay("auto 18000", live = true)
            }
            if (replay != null || speed > 1) sound?.stopEffects()
            update(-1)
            return true
        }
        val key = heldKeys.press(code, event.repeatCount != 0, state.optJSONArray("options") != null)
            ?: return super.onKeyDown(code, event)
        if (key >= 0) update(key)
        return true
    }

    override fun onKeyUp(code: Int, event: KeyEvent): Boolean {
        if (!heldKeys.release(code)) return super.onKeyUp(code, event)
        syncHeldKeys()
        return true
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            clearHeldKeys()
            invalidate()
        }
    }
}

private class EffectsAudio(private val report: (String) -> Unit) {
    private val pool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build()
    private val tracks = Array(2) { BackgroundTrack(report=report) }
    private val streams = mutableListOf<BackgroundTrack>()
    private val loaded = LinkedHashMap<String,Int>(32,0.75f,true)
    // Keep decoded SoundPool effects bounded; long clips are streamed.
    private val sampleLimit=48
    private val pending = mutableMapOf<Int, MutableList<JSONArray>>()
    private var pausedByHost = false
    private var closed = false

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            if (!closed) {
                val queue = pending.remove(id)
                if (status == 0 && !pausedByHost) queue?.forEach { emit(id,it) }
                else if (status != 0) { loaded.values.remove(id); report("AUDIO_SAMPLE") }
            }
        }
    }

    fun update(time: Long) {
        tracks.forEach { it.update(time) }
        streams.removeAll { it.finished }
        streams.forEach { it.update(time) }
    }

    fun play(effect: JSONArray, time: Long) {
        if (closed) return
        try { playCue(effect,time) } catch (_: RuntimeException) { report("AUDIO_SAMPLE") }
    }

    private fun playCue(effect: JSONArray, time: Long) {
        val channel = effect.optInt(4, 2)
        if (channel in tracks.indices) {
            tracks[channel].play(effect, time)
            return
        }
        val file = effect.getString(0)
        if (file.isEmpty()) return stopEffects()
        // Event audio can include a full song on the SE channel.
        if (effect.optBoolean(6) || effect.optLong(5) > 0 || effect.optLong(7) > 0) {
            if (streams.size >= 12) streams.removeAt(0).release()
            val stream = BackgroundTrack(loop = false,report=report)
            streams.add(stream)
            stream.play(effect, time)
            return
        }
        val id = loaded.getOrPut(file) {
            while (loaded.size >= sampleLimit) {
                val entry=loaded.entries.iterator().next()
                val old=entry.value
                loaded.remove(entry.key)
                pending.remove(old)
                try { pool.unload(old) } catch (_: RuntimeException) { report("AUDIO_SAMPLE") }
            }
            val sample = pool.load(file,1)
            if (sample == 0) return
            pending[sample] = mutableListOf()
            sample
        }
        val queue = pending[id]
        if (queue == null) emit(id,effect) else if (queue.size < 12) queue.add(effect)
    }

    private fun emit(id: Int, effect: JSONArray) {
        val gain = effect.getInt(1)/100f
        val pan = effect.getInt(3)/255f
        if (closed || pausedByHost) return
        try {
            pool.play(id, gain*min(1f,1-pan), gain*min(1f,1+pan), 1, 0,
                (effect.getInt(2)/100f).coerceIn(0.5f,2f))
        } catch (_: RuntimeException) { report("AUDIO_SAMPLE") }
    }

    fun stopEffects() {
        streams.forEach { it.release() }
        streams.clear()
        pending.values.forEach { it.clear() }
        try { pool.autoPause() } catch (_: RuntimeException) { report("AUDIO_CONTROL") }
        pausedByHost = false
    }

    fun pause() {
        pending.values.forEach { it.clear() }
        try { pool.autoPause() } catch (_: RuntimeException) { report("AUDIO_CONTROL") }
        pausedByHost = true
        streams.forEach { it.pause() }
        tracks.forEach { it.pause() }
    }

    fun resume() {
        if (pausedByHost) {
            try { pool.autoResume() } catch (_: RuntimeException) { report("AUDIO_CONTROL") }
            pausedByHost = false
        }
        streams.forEach { it.resume() }
        tracks.forEach { it.resume() }
    }

    fun stopAll() {
        stopEffects()
        tracks.forEach { it.release() }
    }

    fun release() {
        if (closed) return
        closed=true
        stopAll()
        try { pool.setOnLoadCompleteListener(null) } catch (_: RuntimeException) { report("AUDIO_CONTROL") }
        try { pool.release() } catch (_: RuntimeException) { report("AUDIO_CONTROL") }
        loaded.clear()
        pending.clear()
    }
}

// BGM and BGS stream independently. SoundPool truncates long clips.
private class BackgroundTrack(private val loop: Boolean = true, private val report: (String) -> Unit) {
    val finished get() = player == null
    private var fadingOut = false
    private var fadeStart = 0L
    private var fadeDuration = 0L
    private var volume = 1f
    private var pan = 0f
    private var player: MediaPlayer? = null
    private var path = ""
    private var ready = false
    private var paused = false
    private var gain = 1f
    private var rate = 1f

    fun update(time: Long) {
        if (fadeDuration <= 0 || paused) return
        val left = fadeDuration - (time - fadeStart)
        if (left <= 0 && fadingOut) return release()
        val remaining = (left.toFloat() / fadeDuration).coerceIn(0f, 1f)
        volume = gain * (if (fadingOut) remaining else 1f - remaining)
        if (left <= 0) fadeDuration = 0
        if (ready) try { setVolume() }
        catch (_: RuntimeException) { report("AUDIO_CONTROL"); release() }
    }

    private fun setVolume() {
        player?.setVolume(volume*min(1f,1-pan), volume*min(1f,1+pan))
    }

    fun play(cue: JSONArray, time: Long) {
        val file = cue.getString(0)
        if (file.isEmpty()) {
            fadeDuration = cue.optLong(5) * 1000 / 60
            if (fadeDuration <= 0 || player == null) return release()
            fadeStart = time
            fadingOut = true
            gain = volume
            return
        }
        if (path != file) release()
        fadingOut = false
        fadeStart = time
        fadeDuration = cue.optLong(5) * 1000 / 60
        pan = cue.getInt(3)/255f
        gain = cue.getInt(1) / 100f
        volume = if (fadeDuration > 0) 0f else gain
        rate = cue.getInt(2) / 100f
        if (path == file) return applyPlayback()
        try {
            val next = MediaPlayer()
            player = next
            path = file
            next.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
            next.setDataSource(file)
            next.isLooping = loop
            if (!loop) next.setOnCompletionListener { if (it === player) release() }
            val seekMs = cue.optLong(7)
            fun startPrepared(source: MediaPlayer) {
                if (player === source) {
                    ready = true
                    applyPlayback()
                }
            }
            next.setOnPreparedListener { source ->
                if (player !== source) return@setOnPreparedListener
                if (seekMs > 0) {
                    try {
                        source.setOnSeekCompleteListener { startPrepared(it) }
                        source.seekTo(seekMs, MediaPlayer.SEEK_CLOSEST)
                    } catch (_: RuntimeException) {
                        report("AUDIO_SEEK")
                        if(source === player) release()
                    }
                } else {
                    startPrepared(source)
                }
            }
            next.setOnErrorListener { source, what, extra ->
                if (source === player) {
                    report("AUDIO_DEVICE")
                    release()
                }
                true
            }
            next.prepareAsync()
        } catch (_: Exception) {
            report("AUDIO_PREPARE")
            release()
        }
    }

    private fun applyPlayback() {
        val current = player ?: return
        if (!ready || paused) return
        try {
            setVolume()
            current.playbackParams = PlaybackParams().setSpeed(rate).setPitch(rate)
            current.start()
            if (BuildConfig.DEBUG) Log.i("WolfRuntime", "Background playing rate=$rate volume=$gain duration=${current.duration}")
        } catch (_: RuntimeException) {
            report("AUDIO_PLAY")
            release()
        }
    }

    fun pause() {
        paused = true
        if (ready) try { player?.pause() } catch (_: RuntimeException) { report("AUDIO_CONTROL"); release() }
    }

    fun resume() {
        paused = false
        applyPlayback()
    }

    fun release() {
        fadeDuration = 0
        val previous = player
        player = null
        path = ""
        ready = false
        try { previous?.release() } catch (_: RuntimeException) { report("AUDIO_CONTROL") }
    }
}
