package com.example.iptvplayer

import com.github.junrar.Junrar
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.CookieHandler
import java.net.CookieManager
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * turkcealtyazi.org istemcisi.
 *
 * Akış: find.php ile arama -> /mov/... sayfası (altyazı listesi) -> /sub/... sayfası
 * (indirme formu) -> form POST -> zip / rar / srt -> .srt çıkarılır.
 *
 * Sitenin HTML'i sabit varsayılmaz: bağlantılar ve indirme formu (gizli alanlarıyla) çalışma anında okunur.
 */
class TurkceAltyaziClient(private val workDir: File) : SubtitleSource {
    private companion object {
        const val BASE = "https://turkcealtyazi.org"
        const val UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        const val MAX_BYTES = 25 * 1024 * 1024

        val dotAll = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        val movieLink = Regex(
            """<a[^>]+href=["'](?:https?://(?:www\.)?turkcealtyazi\.org)?(/mov/(\d+)/[^"']*)["'][^>]*>(.*?)</a>""",
            dotAll
        )
        val subLink = Regex(
            """<a[^>]+href=["'](?:https?://(?:www\.)?turkcealtyazi\.org)?(/sub/(\d+)/[^"']*)["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        val formRegex = Regex("""<form[^>]*action=["']([^"']*)["'][^>]*>(.*?)</form>""", dotAll)
        val inputRegex = Regex("""<input[^>]*>""", RegexOption.IGNORE_CASE)
        val tagRegex = Regex("<[^>]*>")
        val spaceRegex = Regex("""\s+""")
    }

    override val name = "TürkçeAltyazı"

    init {
        if (CookieHandler.getDefault() == null) CookieHandler.setDefault(CookieManager())
    }

    // ------------------------------------------------------------------ Arama

    override fun search(query: String, lang: String): List<SubItem> {
        val q = SubtitleUtil.stripEpisode(query)
        val html = get("$BASE/find.php?cat=sub&find=" + URLEncoder.encode(q, "UTF-8"))

        val movies = LinkedHashMap<String, SubItem>()
        for (m in movieLink.findAll(html)) {
            val path = m.groupValues[1]
            val id = m.groupValues[2]
            if (path.endsWith("/page.html") || id in movies) continue
            val title = text(m.groupValues[3])
            if (title.length < 2) continue
            movies[id] = SubItem(path, title, "", true)
        }
        if (movies.isNotEmpty()) return movies.values.toList()

        // Sonuçlar doğrudan altyazı sayfalarına bağlanıyor olabilir.
        return subItems(html)
    }

    override fun expand(item: SubItem, lang: String, episode: Pair<Int, Int>?): List<SubItem> {
        if (!item.isMovie) return listOf(item)
        return rank(subItems(get(BASE + item.ref)), lang, episode)
    }

    /** Sayfadaki her /sub/ bağlantısını, çevresindeki satır metniyle birlikte listeler. */
    private fun subItems(html: String): List<SubItem> {
        val matches = subLink.findAll(html).toList()
        val out = LinkedHashMap<String, SubItem>()
        var prevIdEnd = 0
        var lastId = ""
        var lastEnd = 0
        for ((i, m) in matches.withIndex()) {
            val id = m.groupValues[2]
            if (id != lastId) {
                prevIdEnd = lastEnd
                lastId = id
            }
            lastEnd = m.range.last + 1
            if (id in out) continue

            val start = m.range.first
            val nextStart = matches.drop(i + 1).firstOrNull { it.groupValues[2] != id }?.range?.first
                ?: html.length
            val begin = maxOf(prevIdEnd, start - 1500, 0)
            val end = minOf(nextStart, start + 2500, html.length)
            val chunk = html.substring(begin, maxOf(begin, end))
            out[id] = SubItem(m.groupValues[1], text(chunk).take(120), "", false, chunk.lowercase())
        }
        return out.values.toList()
    }

    /** Dil ve bölüm eşleşmesine göre en uygun altyazıyı başa alır. */
    private fun rank(items: List<SubItem>, lang: String, episode: Pair<Int, Int>?): List<SubItem> {
        val wanted = if (lang.lowercase().startsWith("en")) {
            listOf("english", "ingilizce", "enflag", "/en.")
        } else {
            listOf("turkish", "türkçe", "turkce", "trflag", "/tr.")
        }
        val episodeRe = episode?.let {
            Regex("""(?i)s0*${it.first}\s*[|x ]?\s*e0*${it.second}(?!\d)""")
        }
        val packRe = episode?.let { Regex("""(?i)s0*${it.first}\s*paket""") }

        fun score(i: SubItem): Int {
            var s = 0
            val t = (i.title + " " + i.meta).lowercase()
            if (wanted.any { t.contains(it) }) s += 2
            if (episodeRe?.containsMatchIn(i.title) == true) s += 4
            else if (packRe?.containsMatchIn(i.title) == true) s += 1
            return s
        }
        return items.sortedByDescending { score(it) }
    }

    // ------------------------------------------------------------------ İndirme

    override fun download(item: SubItem, dest: File, episode: Pair<Int, Int>?): File {
        val pageUrl = BASE + item.ref
        val html = get(pageUrl)

        val form = formRegex.findAll(html).firstOrNull {
            it.groupValues[2].contains("idid", ignoreCase = true)
        } ?: formRegex.findAll(html).firstOrNull {
            it.groupValues[1].trimEnd('/').endsWith("ind", ignoreCase = true)
        } ?: throw IOException("İndirme formu bulunamadı (site yapısı değişmiş olabilir).")

        val fields = LinkedHashMap<String, String>()
        for (tag in inputRegex.findAll(form.groupValues[2])) {
            val t = tag.value
            val name = attr(t, "name") ?: continue
            val type = attr(t, "type")?.lowercase()
            if (type == "submit" || type == "button") continue
            fields[name] = attr(t, "value").orEmpty()
        }
        if (fields.isEmpty()) throw IOException("İndirme formunda alan bulunamadı.")

        val action = form.groupValues[1].trim()
        val target = when {
            action.isEmpty() -> pageUrl
            action.startsWith("http") -> action
            action.startsWith("/") -> BASE + action
            else -> "$BASE/$action"
        }

        val body = fields.entries.joinToString("&") {
            URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
        }
        val bytes = post(target, body, pageUrl)
        val srt = extractSrt(bytes, episode)

        dest.writeBytes(srt)
        SubtitleUtil.normalizeToUtf8(dest)
        return dest
    }

    private fun extractSrt(bytes: ByteArray, episode: Pair<Int, Int>?): ByteArray {
        if (bytes.size < 4) throw IOException("İndirilen dosya boş.")
        val isZip = bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        val isRar = bytes[0] == 'R'.code.toByte() && bytes[1] == 'a'.code.toByte() &&
            bytes[2] == 'r'.code.toByte() && bytes[3] == '!'.code.toByte()
        return when {
            isZip -> pick(fromZip(bytes), episode)
            isRar -> pick(fromRar(bytes), episode)
            String(bytes, Charsets.ISO_8859_1).contains("-->") -> bytes
            else -> throw IOException(
                "Site altyazı yerine bir sayfa döndürdü. İndirme giriş ya da doğrulama istiyor olabilir."
            )
        }
    }

    private fun fromZip(bytes: ByteArray): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                if (!e.isDirectory && e.name.lowercase().endsWith(".srt")) out[e.name] = zin.readBytes()
                e = zin.nextEntry
            }
        }
        return out
    }

    private fun fromRar(bytes: ByteArray): Map<String, ByteArray> {
        val tmp = File(workDir, "rar_${System.nanoTime()}")
        tmp.mkdirs()
        try {
            val rar = File(tmp, "a.rar")
            rar.writeBytes(bytes)
            val outDir = File(tmp, "out")
            outDir.mkdirs()
            try {
                Junrar.extract(rar, outDir)
            } catch (e: Exception) {
                throw IOException("RAR arşivi açılamadı: ${e.message}")
            }
            return outDir.walkTopDown()
                .filter { it.isFile && it.name.lowercase().endsWith(".srt") }
                .associate { it.name to it.readBytes() }
        } finally {
            tmp.deleteRecursively()
        }
    }

    /** Paket arşivlerinde istenen bölümün dosyasını seçer, yoksa ilk dosyayı verir. */
    private fun pick(files: Map<String, ByteArray>, episode: Pair<Int, Int>?): ByteArray {
        if (files.isEmpty()) throw IOException("Arşivde .srt dosyası yok.")
        if (episode != null) {
            val (s, e) = episode
            val patterns = listOf(
                String.format(Locale.US, "s%02de%02d", s, e),
                String.format(Locale.US, "s%de%d", s, e),
                String.format(Locale.US, "%dx%02d", s, e)
            )
            val cleaned = files.entries.map { it to it.key.lowercase().replace(Regex("[\\s._-]"), "") }
            for (p in patterns) {
                cleaned.firstOrNull { it.second.contains(p) }?.let { return it.first.value }
            }
        }
        return files.entries.sortedBy { it.key }.first().value
    }

    // ------------------------------------------------------------------ HTTP

    private fun open(url: String, method: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.8")
        return c
    }

    private fun readAll(c: HttpURLConnection): ByteArray {
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
        if (code !in 200..299) {
            val hint = if (code == 403 || code == 503) " (site otomatik erişimi engelliyor olabilir)" else ""
            throw IOException("TürkçeAltyazı HTTP $code$hint")
        }
        if (bytes.size > MAX_BYTES) throw IOException("Dosya çok büyük.")
        return bytes
    }

    private fun get(url: String): String {
        val c = open(url, "GET")
        c.setRequestProperty("Referer", "$BASE/")
        try {
            val bytes = readAll(c)
            val ct = c.contentType.orEmpty().lowercase()
            val cs = when {
                ct.contains("8859-9") || ct.contains("windows-1254") -> charset("windows-1254")
                else -> Charsets.UTF_8
            }
            return String(bytes, cs)
        } finally {
            c.disconnect()
        }
    }

    private fun post(url: String, body: String, referer: String): ByteArray {
        val c = open(url, "POST")
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.setRequestProperty("Referer", referer)
        c.setRequestProperty("Origin", BASE)
        try {
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            return readAll(c)
        } finally {
            c.disconnect()
        }
    }

    // ------------------------------------------------------------------ Yardımcılar

    private fun attr(tag: String, name: String): String? =
        Regex("""(?<![\w-])$name\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
            .find(tag)?.groupValues?.get(1)

    private fun text(html: String): String =
        tagRegex.replace(html, " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .let { spaceRegex.replace(it, " ") }
            .trim()
}
