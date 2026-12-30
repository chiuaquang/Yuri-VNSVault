package com.tyranor.runtime.wolf

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object TextCodec {
    @JvmStatic
    fun decode(bytes: ByteArray, charsetName: String): String {
        val decoder = Charset.forName(charsetName).newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        return decoder.decode(ByteBuffer.wrap(bytes)).toString()
    }

    // Modern WOLF's plain Game.dat UTF-8 marker is authoritative. Preserve
    // valid UTF-8 Latin/Vietnamese rather than applying the ambiguous legacy
    // GBK/CP932 heuristic. Mixed older files may still use the fallback.
    @JvmStatic
    fun decodeModern(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: Exception) { decodeAuto(bytes) }

    @JvmStatic
    fun decodeAuto(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val utf8 = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: Exception) {
            null
        }
        if (utf8 != null) {
            var hasNonAscii = false
            var suspicious = false
            for (c in utf8) {
                val u = c.code
                if (u < 0x80) continue
                hasNonAscii = true
                // Reject 2-byte UTF-8 Latin/Cyrillic/etc. false positives from legacy GBK bytes
                // and private-use/replacement code points.
                if ((u in 0x0080..0x1FFF && u != 0x00B7 && u != 0x00D7 && u != 0x00F7) ||
                    u == 0xFFFD || (u in 0xE000..0xF8FF)) {
                    suspicious = true
                    break
                }
            }
            if (!hasNonAscii || !suspicious) return utf8
        }
        val gbk = decode(bytes, "GBK")
        val sjis = decode(bytes, "windows-31j")
        fun inspect(text: String): Pair<Int, Int> {
            var bad = 0
            var kana = 0
            for (c in text) {
                val u = c.code
                if (u == 0xFFFD || (u in 0xE000..0xF8FF) || (u in 0xFF61..0xFF9F)) ++bad
                if (u in 0x3040..0x30FF) ++kana
            }
            return bad to kana
        }
        val (gbkBad, gbkKana) = inspect(gbk)
        val (sjisBad, sjisKana) = inspect(sjis)
        if (sjisKana > gbkKana && sjisBad == 0) return sjis
        if (gbkBad > sjisBad) return sjis
        var gbkShape = true
        var i = 0
        while (i < bytes.size) {
            val lead = bytes[i].toInt() and 0xFF
            if (lead < 0x80) { ++i; continue }
            if (lead in 0xA1..0xFE && i + 1 < bytes.size) {
                val trail = bytes[i + 1].toInt() and 0xFF
                if (trail in 0xA1..0xFE) { i += 2; continue }
            }
            gbkShape = false
            break
        }
        if (gbkShape) return gbk
        if (sjisBad == 0) return sjis
        return gbk
    }

    /** Native paths use standard UTF-8 bytes, not JNI modified UTF-8 strings. */
    @JvmStatic
    fun alternateFilenamesUtf8(name: ByteArray): Array<String> = try {
        val text=Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(name)).toString()
        alternateFilenames(text)
    } catch (_: Exception) { emptyArray() }

    @JvmStatic
    fun alternateFilenames(name: String): Array<String> {
        val out = ArrayList<String>(2)
        val pairs = arrayOf("GBK" to "windows-31j", "windows-31j" to "GBK")
        for ((from, to) in pairs) {
            try {
                val enc = Charset.forName(from).newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                val buf = enc.encode(java.nio.CharBuffer.wrap(name))
                val bytes = ByteArray(buf.remaining())
                buf.get(bytes)
                val dec = Charset.forName(to).newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                val alt = dec.decode(ByteBuffer.wrap(bytes)).toString()
                if (alt.isNotEmpty() && alt != name && !out.contains(alt)) out.add(alt)
            } catch (_: Exception) {
            }
        }
        return out.toTypedArray()
    }
}
