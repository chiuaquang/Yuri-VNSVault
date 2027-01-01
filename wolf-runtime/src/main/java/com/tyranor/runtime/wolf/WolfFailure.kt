package com.tyranor.runtime.wolf

/** Report stable categories rather than an exception's potentially sensitive
 * path, text, native arguments or raw stack trace. */
internal object WolfFailure {
    private val stages = setOf("load","input","render","state","audio","dialog","draw","lifecycle")
    private val native = Regex("stage=(bitmap|input|vm|transition|audio|map|layer|caption|texture|json|unknown) map=(-?[0-9]{1,8}) frame=(-?[0-9]{1,10}) event=([0-9]{1,10}) pc=([0-9]{1,10}) op=([0-9]{1,10}) pic=(-?[0-9]{1,10})")
    fun code(error: Throwable): String {
        val m = error.message.orEmpty()
        return when {
            error is OutOfMemoryError || m.startsWith("std::bad_alloc") -> "MEMORY"
            error is LinkageError -> "JNI_LINK"
            m.startsWith("Invalid caption bitmap") || m.startsWith("Caption pixels unavailable") ||
              m.startsWith("Caption allocation failed") -> "CAPTION_BITMAP"
            m.startsWith("Cannot draw into bitmap") -> "FRAME_BITMAP"
            m.startsWith("Sprite outside image") -> "SPRITE_BOUNDS"
            m.startsWith("Invalid character sheet") -> "CHARACTER_SHEET"
            m.startsWith("Unsupported autotile") -> "AUTOTILE"
            m.startsWith("Invalid image") || m.startsWith("Invalid PNG size") ||
              m.startsWith("Image decode failed") || m.startsWith("Unsupported image") -> "IMAGE_DECODE"
            m.startsWith("Ảnh vượt giới hạn") || m.startsWith("WOLF frame exceeds") -> "IMAGE_BUDGET"
            m.startsWith("Unsupported audio extension") || m.startsWith("Audio file exceeds") -> "AUDIO_FORMAT"
            m.startsWith("Resource outside Data") || m.startsWith("Invalid resource name") ||
              m.startsWith("Invalid relative asset path") || m.startsWith("Ambiguous asset") -> "ASSET_PATH"
            m.startsWith("filesystem error") || m.startsWith("Cannot resolve asset") ||
              m.startsWith("Cannot read image") || error is java.io.IOException -> "ASSET_IO"
            m.startsWith("Invalid title time") || m.startsWith("Session time outside limits") -> "VM_CLOCK"
            m.startsWith("Title frame limit exceeded") || m.startsWith("Parallel execution limit exceeded") -> "VM_BUDGET"
            m.startsWith("[json.exception") -> "NATIVE_JSON"
            m.startsWith("Android text codec") || m.startsWith("Cannot allocate Android text codec") -> "TEXT_CODEC"
            error is IllegalStateException -> "ILLEGAL_STATE"
            error is IllegalArgumentException -> "ILLEGAL_ARGUMENT"
            else -> "UNKNOWN"
        }
    }
    fun report(error: Throwable, stage: String, context: String?): String {
        val phase=if(stage in stages) stage else "unknown"
        val safeContext=context?.takeIf { it.length <= 150 && native.matches(it) }
        val type=when(error) {
            is IllegalStateException -> "IllegalStateException"
            is IllegalArgumentException -> "IllegalArgumentException"
            is OutOfMemoryError -> "OutOfMemoryError"
            is LinkageError -> "LinkageError"
            is java.io.IOException -> "IOException"
            else -> "Exception"
        }
        return "WOLF lỗi: $type • $phase • ${code(error)}" +
            if (safeContext != null) " • $safeContext" else ""
    }
}
