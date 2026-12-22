package com.example.iptvplayer

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Arama sonucu satırı. [isMovie] true ise film/dizi sayfasıdır, dokununca altyazı listesi açılır.
 * [meta] sıralama için kullanılan ham (küçük harfli) metindir, ekranda gösterilmez.
 */
data class SubItem(
    val ref: String,
    val title: String,
    val detail: String,
    val isMovie: Boolean,
    val meta: String = ""
)

interface SubtitleSource {
    val name: String

    /** Başlığa göre arar. */
    fun search(query: String, lang: String): List<SubItem>

    /** Film satırını altyazı listesine açar (en uygun olan başta). Altyazı satırı için kendisini döndürür. */
    fun expand(item: SubItem, lang: String, episode: Pair<Int, Int>?): List<SubItem>

    /** Altyazıyı indirip UTF-8 .srt olarak [dest] dosyasına yazar. */
    fun download(item: SubItem, dest: File, episode: Pair<Int, Int>?): File
}

/** OpenSubtitles'ı ortak arayüze uyarlar (yedek kaynak). */
class OpenSubtitlesSource(private val client: OpenSubtitlesClient) : SubtitleSource {
    override val name = "OpenSubtitles"

    override fun search(query: String, lang: String): List<SubItem> =
        client.search(query, lang).map {
            SubItem(
                ref = it.fileId.toString(),
                title = it.title,
                detail = "${it.release} · ${it.language} · ${it.downloads} indirme",
                isMovie = false
            )
        }

    override fun expand(item: SubItem, lang: String, episode: Pair<Int, Int>?) = listOf(item)

    override fun download(item: SubItem, dest: File, episode: Pair<Int, Int>?): File =
        client.download(item.ref.toLong(), dest)
}

object SubtitleUtil {
    private val episodeRegex =
        Regex("""(?i)\bS(\d{1,2})\s*[ .x-]?\s*E(\d{1,3})\b|\b(\d{1,2})x(\d{2,3})\b""")

    /** "Dizi Adı S01E03" -> (1, 3) */
    fun parseEpisode(title: String): Pair<Int, Int>? {
        val m = episodeRegex.find(title) ?: return null
        return if (m.groupValues[1].isNotEmpty()) {
            m.groupValues[1].toInt() to m.groupValues[2].toInt()
        } else {
            m.groupValues[3].toInt() to m.groupValues[4].toInt()
        }
    }

    /** "Dizi Adı S01E03 - Bölüm" -> "Dizi Adı" */
    fun showName(title: String): String {
        val m = episodeRegex.find(title) ?: return title.trim()
        val head = title.substring(0, m.range.first).trim().trim('-', '–', ':', '|', ' ')
        return head.ifEmpty { stripEpisode(title) }
    }

    fun stripEpisode(title: String): String =
        episodeRegex.replace(title, " ").replace(Regex("""\s+"""), " ").trim()

    /** UTF-8 değilse (eski Türkçe altyazılar) windows-1254'ten UTF-8'e çevirir. */
    fun normalizeToUtf8(file: File) {
        val bytes = file.readBytes()
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        try {
            decoder.decode(ByteBuffer.wrap(bytes))
        } catch (e: CharacterCodingException) {
            file.writeText(String(bytes, charset("windows-1254")), Charsets.UTF_8)
        }
    }
}
