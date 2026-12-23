package com.example.iptvplayer

import android.content.Context
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream

data class Prog(val start: Long, val stop: Long, val title: String)

/** XMLTV (EPG) yükleyici: yalnızca şimdiki zamanın çevresindeki programları tutar. */
object Epg {
    private const val MAX_AGE_MS = 6 * 3600_000L

    fun load(ctx: Context, url: String): Map<String, List<Prog>> {
        val cache = File(ctx.cacheDir, "epg.xml")
        val stamp = File(ctx.cacheDir, "epg.url")
        val sameUrl = stamp.exists() && stamp.readText() == url
        if (!cache.exists() || !sameUrl || System.currentTimeMillis() - cache.lastModified() > MAX_AGE_MS) {
            download(url, cache)
            stamp.writeText(url)
        }
        return parse(cache)
    }

    private fun download(url: String, dest: File) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 120_000
        conn.setRequestProperty("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
        try {
            if (conn.responseCode !in 200..299) error("EPG HTTP ${conn.responseCode}")
            val input = BufferedInputStream(conn.inputStream)
            input.mark(2)
            val b1 = input.read()
            val b2 = input.read()
            input.reset()
            val stream = if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(input) else input
            stream.use { src -> dest.outputStream().use { src.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(file: File): Map<String, List<Prog>> {
        val now = System.currentTimeMillis()
        val from = now - 3 * 3600_000L
        val to = now + 36 * 3600_000L
        val fmtTz = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val fmtLocal = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)

        fun time(s: String?): Long {
            if (s == null) return 0L
            val t = s.trim()
            return try {
                (if (t.length > 14) fmtTz.parse(t) else fmtLocal.parse(t))?.time ?: 0L
            } catch (e: Exception) {
                0L
            }
        }

        val out = HashMap<String, MutableList<Prog>>()
        file.inputStream().buffered().use { input ->
            val p = Xml.newPullParser()
            p.setInput(input, null)
            var ch = ""
            var start = 0L
            var stop = 0L
            var title: String? = null
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name) {
                        "programme" -> {
                            ch = p.getAttributeValue(null, "channel") ?: ""
                            start = time(p.getAttributeValue(null, "start"))
                            stop = time(p.getAttributeValue(null, "stop"))
                            title = null
                        }
                        "title" -> if (title == null) title = p.nextText()
                    }
                } else if (ev == XmlPullParser.END_TAG && p.name == "programme") {
                    val t = title
                    if (t != null && ch.isNotEmpty() && stop > from && start < to) {
                        out.getOrPut(ch.lowercase()) { mutableListOf() }.add(Prog(start, stop, t.trim()))
                    }
                }
                ev = p.next()
            }
        }
        return out.mapValues { (_, v) -> v.sortedBy { it.start } }
    }

    /** "▶ 21:00 Haberler · Sonra 22:00 Dizi" */
    fun line(map: Map<String, List<Prog>>, tvgId: String): String? {
        if (tvgId.isBlank()) return null
        val list = map[tvgId.lowercase()] ?: return null
        val now = System.currentTimeMillis()
        val cur = list.firstOrNull { it.start <= now && now < it.stop }
        val next = list.firstOrNull { it.start > now }
        val hm = SimpleDateFormat("HH:mm", Locale.getDefault())
        val parts = ArrayList<String>()
        if (cur != null) parts += "\u25B6 ${hm.format(Date(cur.start))} ${cur.title}"
        if (next != null) parts += "Sonra ${hm.format(Date(next.start))} ${next.title}"
        return parts.takeIf { it.isNotEmpty() }?.joinToString("  ·  ")
    }
}
