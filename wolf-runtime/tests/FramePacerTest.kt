package com.tyranor.runtime.wolf

import kotlin.math.abs

fun main() {
    for (refresh in listOf(60,90,120)) {
        for (fps in listOf(30,60)) {
            val p = FramePacer(fps)
            p.reset(0)
            var renders = 0
            for (i in 0 until refresh*10) {
                val now = (1000L*i)/refresh
                if (p.ready(now)) { p.rendered(now); ++renders }
            }
            check(abs(renders-fps*10) <= 2) { "${refresh}Hz: cap=$fps, got=$renders" }
            println("PASS ${refresh}Hz display cap=$fps yields $renders renders/10s")
        }
    }
    val p = FramePacer(60)
    p.reset(0); p.rendered(0)
    repeat(10) { p.rendered(3) } // rapid event-triggered updates
    check(p.ready(17)) { "Input events deferred regular rendering" }
    p.rendered(5000); check(!p.ready(5001) && p.ready(5017)) { "Stall causes render catch-up storm" }
    p.reset(10000); check(p.ready(10000)) { "Resume delays first frame" }
    println("PASS input bursts, stalls and resume preserve responsive scheduling")
    val auto = FramePacer(0)
    repeat(11) { auto.sample(16) }; check(auto.fps == 60)
    auto.sample(16); check(auto.fps == 30)
    repeat(89) { auto.sample(5) }; check(auto.fps == 30)
    auto.sample(5); check(auto.fps == 60)
    val fixed = FramePacer(60); repeat(100) { fixed.sample(50) }; check(fixed.fps == 60)
    println("PASS adaptive rate reduces render load after sustained slow frames with recovery hysteresis")
}
