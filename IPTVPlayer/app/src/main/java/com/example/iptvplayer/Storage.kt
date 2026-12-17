package com.example.iptvplayer

import android.content.Context
import java.io.File

/** Ayarlar (OpenSubtitles bilgileri, son kullanılan liste adresi). */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE)

    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) { sp.edit().putString("apiKey", v.trim()).apply() }

    var username: String
        get() = sp.getString("username", "") ?: ""
        set(v) { sp.edit().putString("username", v.trim()).apply() }

    var password: String
        get() = sp.getString("password", "") ?: ""
        set(v) { sp.edit().putString("password", v).apply() }

    var playlistUrl: String
        get() = sp.getString("playlistUrl", "") ?: ""
        set(v) { sp.edit().putString("playlistUrl", v.trim()).apply() }
}

/** M3U içeriğini cihazda saklar; uygulama açılınca liste hemen gelir. */
object PlaylistStore {
    private fun file(ctx: Context) = File(ctx.filesDir, "playlist.m3u")

    fun save(ctx: Context, text: String) = file(ctx).writeText(text)

    fun loadCached(ctx: Context): String? =
        file(ctx).takeIf { it.exists() }?.readText()
}
