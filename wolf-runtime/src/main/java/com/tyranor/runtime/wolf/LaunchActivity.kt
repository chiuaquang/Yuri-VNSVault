package com.tyranor.runtime.wolf

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.TextView
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.Executors

/** In-process-package, nonexported host. The native core never launches an EXE. */
class LaunchActivity : Activity() {
    companion object {
        private val active = AtomicBoolean(false)
        private val diagnostics = Executors.newSingleThreadExecutor { r -> Thread(r,"wolf-diagnostics").apply { isDaemon = true } }
    }
    private var game: GameView? = null
    private var started = false
    private var resumed = false
    private var disposed = false
    private var failed = false
    private var id = ""
    private var ownsSession = false
    private var gameFile: RandomAccessFile? = null
    private var gameLock: FileLock? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        id = intent.getStringExtra("YURI_WOLF_GAME_ID").orEmpty()
        setContentView(TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 18f
            text = "Yuri WOLF RPG\n\nĐang tải dữ liệu trò chơi…"
        })
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && Build.VERSION.SDK_INT >= 30) window.decorView.windowInsetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        if (!hasFocus) game?.releaseInput()
    }
    override fun onResume() {
        super.onResume()
        resumed = true
        if (failed) return
        game?.let { it.resumeGame(); return }
        if (started) return
        started = true
        if (Build.VERSION.SDK_INT < 30) { showError(IllegalStateException("WOLF yêu cầu Android 11 trở lên")); return }
        val folder = intent.getStringExtra("YURI_WOLF_GAME_PATH")
        if (!id.matches(Regex("[A-Za-z0-9_-]{1,100}")) || folder.isNullOrBlank() || !File(folder).isAbsolute) {
            showError(IllegalArgumentException("Thư mục game không hợp lệ")); return
        }
        if (!active.compareAndSet(false,true)) { showError(IllegalStateException("Một phiên WOLF đang chạy. Thoát game trước.")); return }
        ownsSession = true
        checkpoint("Chuẩn bị dữ liệu WOLF")
        // Native parsing, archive decompression and title image preloading can
        // take seconds; never block the Android UI thread or trigger an ANR.
        Thread({
            var handle = 0L
            var file: RandomAccessFile? = null
            var lock: FileLock? = null
            var error: Throwable? = null
            try {
                val root = File(folder).canonicalFile
                require(root.isDirectory && root.canRead()) { "Không đọc được thư mục trò chơi" }
                val locks = File(filesDir,"rgss-locks").apply { mkdirs() }
                file = RandomAccessFile(File(locks,"$id.lock"),"rw")
                lock = file.channel.tryLock() ?: throw IllegalStateException("Game đang chạy hoặc đang xuất save")
                val saves = File(filesDir,"saves/$id").apply { mkdirs() }
                require(saves.isDirectory && !Files.isSymbolicLink(saves.toPath()) &&
                    saves.canonicalFile.parentFile == File(filesDir,"saves").canonicalFile) { "Thư mục save không hợp lệ" }
                handle = NativeSession.open(root.path.toByteArray(Charsets.UTF_8),
                    cacheDir.path.toByteArray(Charsets.UTF_8), saves.path.toByteArray(Charsets.UTF_8))
                check(handle != 0L) { "Không mở được runtime WOLF" }
            } catch (e: Exception) { error = e }
              catch (e: LinkageError) { error = e }
              catch (e: OutOfMemoryError) { error = e }
            val opened = handle
            val ownedFile = file
            val ownedLock = lock
            val failure = error
            runOnUiThread {
                if (disposed || failure != null || opened == 0L) {
                    if (opened != 0L) NativeSession.close(opened)
                    runCatching { ownedLock?.release() }; runCatching { ownedFile?.close() }
                    if (!disposed) showError(failure ?: IllegalStateException("Không mở được WOLF"))
                    releaseSession()
                } else {
                    gameFile = ownedFile; gameLock = ownedLock
                    try {
                        val view = GameView(this, opened, intent.getIntExtra("YURI_WOLF_FPS",0))
                        game = view
                        val panel=android.widget.FrameLayout(this)
                        panel.addView(view,android.widget.FrameLayout.LayoutParams(-1,-1))
                        val bubble=android.widget.ImageButton(this)
                        val icon=resources.getIdentifier("yuri_brand","drawable",packageName)
                        if(icon!=0)bubble.setImageResource(icon) else bubble.setImageResource(android.R.drawable.ic_dialog_email)
                        bubble.scaleType=android.widget.ImageView.ScaleType.FIT_CENTER
                        bubble.contentDescription="Mở Yuri AI"
                        val bg=android.graphics.drawable.GradientDrawable().apply { shape=android.graphics.drawable.GradientDrawable.OVAL;setColor(0xff087ded.toInt()) }
                        bubble.background=bg
                        val size=(48*resources.displayMetrics.density).toInt()
                        val lp=android.widget.FrameLayout.LayoutParams(size,size,Gravity.TOP or Gravity.RIGHT).apply { topMargin=(82*resources.displayMetrics.density).toInt();rightMargin=(12*resources.displayMetrics.density).toInt() }
                        panel.addView(bubble,lp)
                        bubble.setOnClickListener { view.releaseInput();try { startActivity(Intent().setClassName("yuri.vnsvault.vn","yuri.vnsvault.vn.YuriChatActivity").putExtra("YURI_CHAT_GAME_ID",id)) } catch(e:RuntimeException){ android.widget.Toast.makeText(this,"Không mở được Yuri AI",android.widget.Toast.LENGTH_SHORT).show() } }
                        setContentView(panel)
                        checkpoint("Runtime WOLF đã nạp dữ liệu")
                        if (resumed) view.resumeGame()
                    } catch (e: Exception) { disposeView(opened); showError(e); releaseLock(); releaseSession() }
                      catch (e: OutOfMemoryError) { disposeView(opened); showError(e); releaseLock(); releaseSession() }
                      catch (e: LinkageError) { disposeView(opened); showError(e); releaseLock(); releaseSession() }
                }
            }
        },"yuri-wolf-load").start()
    }
    fun checkpoint(message: String) {
        val gameId = id
        if (!gameId.matches(Regex("[A-Za-z0-9_-]{1,100}")) || message.length > 250) return
        val whenMs = System.currentTimeMillis()
        val privateRoot = filesDir
        diagnostics.execute {
            runCatching {
                val root = privateRoot.canonicalFile
                val dir = File(root,"wolf-diagnostics")
                if (Files.isSymbolicLink(dir.toPath()) || dir.canonicalFile != dir) return@runCatching
                if (!dir.isDirectory && !dir.mkdirs()) return@runCatching
                val file = File(dir,"$gameId.txt")
                if (Files.isSymbolicLink(file.toPath()) || file.canonicalFile != file) return@runCatching
                if (message == "Chuẩn bị dữ liệu WOLF") file.writeText("")
                val line = "${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date(whenMs))} • $message\n"
                val bytes=line.toByteArray(Charsets.UTF_8).size
                if (file.length() + bytes <= 16384) file.appendText(line)
                else if (message.startsWith("WOLF lỗi:")) {
                    val lines=file.readLines().toMutableList()
                    while (lines.isNotEmpty() && lines.joinToString("\n",postfix="\n").toByteArray(Charsets.UTF_8).size + bytes > 16384)
                        lines.removeAt(0)
                    file.writeText(lines.joinToString("\n",postfix=if(lines.isEmpty()) "" else "\n")+line)
                }
            }
        }
    }
    fun showError(error: Throwable, stage: String = "load", context: String? = null) {
        failed = true
        checkpoint(WolfFailure.report(error, stage, context))
        val view = game; game = null
        if (view != null) {
            try { view.release() } finally { releaseLock(); releaseSession() }
        }
        // The report above never serializes the game path, dialogue, or saves.
        setContentView(TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 17f
            val path = intent.getStringExtra("YURI_WOLF_GAME_PATH").orEmpty()
            val detail = error.message.orEmpty().let { if (path.isNotEmpty()) it.replace(path, "[Game]") else it }.take(500)
            text = "Yuri WOLF RPG\n\n${detail.ifBlank { "Không thể khởi chạy game này" }}\n\nChạm để quay lại thư viện"
            setOnClickListener { finish() }
        })
    }
    private fun disposeView(opened: Long) { val view = game; game = null; runCatching { if (view != null) view.release() else NativeSession.close(opened) } }
    private fun releaseSession() { if (ownsSession) { ownsSession = false; active.set(false) } }
    private fun releaseLock() { runCatching { gameLock?.release() }; runCatching { gameFile?.close() }; gameLock = null; gameFile = null }
    override fun onPause() { resumed = false; try { game?.pauseGame() } finally { super.onPause() } }
    override fun onDestroy() {
        disposed = true
        val view = game; game = null
        if (view != null) {
            if (!failed) checkpoint("Đóng phiên WOLF")
            try { view.release() } finally { releaseLock(); releaseSession() }
        }
        // A pending worker owns its own resources until its result is delivered.
        super.onDestroy()
    }
}
