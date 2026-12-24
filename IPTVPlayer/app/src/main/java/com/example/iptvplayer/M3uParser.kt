package com.example.iptvplayer

enum class ContentType { LIVE, MOVIE, SERIES }

data class Channel(
    val name: String,
    val url: String,
    val group: String,
    val logo: String?,
    val type: ContentType = ContentType.LIVE,
    val show: String = "",
    val season: Int = 0,
    val episode: Int = 0,
    val tvgId: String = ""
)

data class Show(val name: String, val poster: String?, val episodes: List<Channel>)

/** Listeyi canlı / film / dizi olarak ayırır; dizileri bölümleriyle birlikte gruplar. */
class Library(val all: List<Channel>) {
    val live: List<Channel> = all.filter { it.type == ContentType.LIVE }
    val movies: List<Channel> = all.filter { it.type == ContentType.MOVIE }
    val shows: List<Show>
    val byUrl: Map<String, Channel> = all.associateBy { it.url }
    private val showByKey: Map<String, Show>

    init {
        val map = LinkedHashMap<String, MutableList<Channel>>()
        for (c in all) {
            if (c.type == ContentType.SERIES) map.getOrPut(c.show.lowercase()) { mutableListOf() }.add(c)
        }
        val list = map.map { (key, eps) ->
            val sorted = eps.sortedWith(compareBy<Channel>({ it.season }, { it.episode }))
            Show(eps.first().show, eps.firstOrNull { !it.logo.isNullOrBlank() }?.logo, sorted) to key
        }
        shows = list.map { it.first }
        showByKey = list.associate { it.second to it.first }
    }

    fun episodesOf(c: Channel): List<Channel> =
        showByKey[c.show.lowercase()]?.episodes ?: listOf(c)
}

object M3uParser {
    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")
    private val seriesGroup = Regex("dizi|series|sezon|season")
    private val movieGroup = Regex("film|movie|vod|sinema|cinema")

    private val epgAttr = Regex("(?:url-tvg|x-tvg-url)=\"([^\"]*)\"", RegexOption.IGNORE_CASE)

    /** #EXTM3U başlığındaki EPG (XMLTV) adresi: url-tvg / x-tvg-url */
    fun epgUrl(text: String): String {
        val head = text.lineSequence().firstOrNull { it.isNotBlank() }?.removePrefix("\uFEFF") ?: return ""
        if (!head.startsWith("#EXTM3U", ignoreCase = true)) return ""
        val m = epgAttr.find(head) ?: return ""
        return m.groupValues[1].split(',').firstOrNull { it.isNotBlank() }?.trim() ?: ""
    }

    private val adultRegex = Regex("xxx|adult|porn|\\+18|18\\+|erotik|yetişkin", RegexOption.IGNORE_CASE)

    fun isAdult(c: Channel): Boolean = adultRegex.containsMatchIn(c.group) || adultRegex.containsMatchIn(c.name)

    fun classify(name: String, url: String, group: String): ContentType {
        val u = url.lowercase().substringBefore('?')
        val g = group.lowercase()
        if ("/series/" in u) return ContentType.SERIES
        if ("/movie/" in u) return ContentType.MOVIE
        if (SubtitleUtil.parseEpisode(name) != null) return ContentType.SERIES
        if (seriesGroup.containsMatchIn(g)) return ContentType.SERIES
        if (movieGroup.containsMatchIn(g)) return ContentType.MOVIE
        if (u.endsWith(".mp4") || u.endsWith(".mkv") || u.endsWith(".avi")) return ContentType.MOVIE
        return ContentType.LIVE
    }

    fun parse(text: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var group = ""
        var logo: String? = null
        var tvgId = ""

        for (raw in text.lineSequence()) {
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attrRegex.findAll(line)
                        .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    group = attrs["group-title"] ?: group
                    logo = attrs["tvg-logo"]
                    tvgId = attrs["tvg-id"] ?: ""
                    val title = line.substringAfterLast(',', "").trim()
                    name = title.ifEmpty { attrs["tvg-name"] ?: "Kanal" }
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) ->
                    group = line.substringAfter(':').trim()
                line.startsWith("#") -> Unit
                else -> {
                    val nm = name ?: line.substringAfterLast('/').substringBefore('?')
                    val g = group.ifEmpty { "Diğer" }
                    val type = classify(nm, line, g)
                    var show = ""
                    var season = 0
                    var episode = 0
                    if (type == ContentType.SERIES) {
                        val ep = SubtitleUtil.parseEpisode(nm)
                        if (ep != null) {
                            season = ep.first
                            episode = ep.second
                            show = SubtitleUtil.showName(nm)
                        } else {
                            show = g
                        }
                        if (show.isBlank()) show = nm
                    }
                    out += Channel(nm, line, g, logo?.takeIf { it.isNotBlank() }, type, show, season, episode, tvgId)
                    name = null
                    group = ""
                    logo = null
                    tvgId = ""
                }
            }
        }
        return out
    }
}
