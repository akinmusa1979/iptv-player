package com.example.iptvplayer

import java.io.File
import java.util.Locale

/** SRT dosyasındaki tüm zamanları [offsetMs] kadar kaydırır (+ geç gösterir, - erken gösterir). */
object SrtShifter {
    private val time = Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")

    /** İlk altyazı satırının başlangıç zamanı (ms), yoksa null. */
    fun firstCueMs(src: File): Long? {
        val m = time.find(src.readText()) ?: return null
        val h = m.groupValues[1].toLong()
        val mi = m.groupValues[2].toLong()
        val s = m.groupValues[3].toLong()
        val ms = m.groupValues[4].toLong()
        return h * 3_600_000 + mi * 60_000 + s * 1_000 + ms
    }

    fun shift(src: File, dest: File, offsetMs: Long, scale: Double = 1.0) {
        val text = src.readText()
        val out = time.replace(text) { m ->
            val h = m.groupValues[1].toLong()
            val mi = m.groupValues[2].toLong()
            val s = m.groupValues[3].toLong()
            val ms = m.groupValues[4].toLong()
            var t = Math.round((h * 3_600_000 + mi * 60_000 + s * 1_000 + ms) * scale) + offsetMs
            if (t < 0) t = 0
            String.format(
                Locale.US, "%02d:%02d:%02d,%03d",
                t / 3_600_000, (t / 60_000) % 60, (t / 1_000) % 60, t % 1_000
            )
        }
        dest.writeText(out)
    }
}
