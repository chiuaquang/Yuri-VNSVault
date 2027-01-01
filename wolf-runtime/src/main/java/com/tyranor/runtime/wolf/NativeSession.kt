package com.tyranor.runtime.wolf

/** No Android view is constructed during slow data/archive loading. */
internal object NativeSession {
    init { System.loadLibrary("wolf_android") }
    external fun open(folder: ByteArray, cache: ByteArray, save: ByteArray): Long
    external fun close(handle: Long)
}
