package com.example.iptvplayer

data class Channel(
    val name: String,
    val url: String,
    val group: String,
    val logo: String?
)

object M3uParser {
    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")

    fun parse(text: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var group = ""
        var logo: String? = null

        for (raw in text.lineSequence()) {
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attrRegex.findAll(line)
                        .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    group = attrs["group-title"] ?: group
                    logo = attrs["tvg-logo"]
                    val title = line.substringAfterLast(',', "").trim()
                    name = title.ifEmpty { attrs["tvg-name"] ?: "Kanal" }
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) ->
                    group = line.substringAfter(':').trim()
                line.startsWith("#") -> Unit
                else -> {
                    out += Channel(
                        name = name ?: line.substringAfterLast('/').substringBefore('?'),
                        url = line,
                        group = group.ifEmpty { "Diğer" },
                        logo = logo
                    )
                    name = null
                    group = ""
                    logo = null
                }
            }
        }
        return out
    }
}
