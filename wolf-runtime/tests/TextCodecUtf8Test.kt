package com.tyranor.runtime.wolf

fun main(){
 val phrase="A\uD83D\uDE00B"
 check(TextCodec.decodeAuto(phrase.toByteArray(Charsets.UTF_8))==phrase)
 check(TextCodec.alternateFilenamesUtf8(byteArrayOf(0xff.toByte())).isEmpty())
 val vietnamese="Tiếng Việt có dấu — 한국어 日本語"
 check(TextCodec.decodeModern(vietnamese.toByteArray(Charsets.UTF_8))==vietnamese)
 val legacy="日本語".toByteArray(java.nio.charset.Charset.forName("windows-31j"))
 check(TextCodec.decodeModern(legacy)==TextCodec.decodeAuto(legacy))
 val name="日本語.png"
 check(TextCodec.alternateFilenamesUtf8(name.toByteArray(Charsets.UTF_8)).contentEquals(TextCodec.alternateFilenames(name)))
 println("PASS Unicode supplementary decoder, strict filename bytes, modern Vietnamese UTF8, equivalent legacy transcoding")
}
