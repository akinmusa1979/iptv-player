package com.example.iptvplayer

import android.content.Context
import java.io.File

/** Ayarlar, favoriler, son izlenenler ve kaldığı yer bilgileri. */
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

    var favorites: Set<String>
        get() = HashSet(sp.getStringSet("fav", emptySet()) ?: emptySet())
        set(v) { sp.edit().putStringSet("fav", HashSet(v)).apply() }

    var recents: List<String>
        get() = (sp.getString("recents", "") ?: "").split("\n").filter { it.isNotBlank() }
        set(v) { sp.edit().putString("recents", v.joinToString("\n")).apply() }

    /** "ta" = TürkçeAltyazı, "os" = OpenSubtitles */
    var subSource: String
        get() = sp.getString("subSource", "ta") ?: "ta"
        set(v) { sp.edit().putString("subSource", v).apply() }

    var subtitleSize: Float
        get() = sp.getFloat("subSize", 0.0533f)
        set(v) { sp.edit().putFloat("subSize", v).apply() }

    /** Kullanıcının girdiği EPG (XMLTV) adresi; boşsa M3U başlığındaki adres kullanılır. */
    var epgUrl: String
        get() = sp.getString("epgUrl", "") ?: ""
        set(v) { sp.edit().putString("epgUrl", v.trim()).apply() }

    var m3uEpg: String
        get() = sp.getString("m3uEpg", "") ?: ""
        set(v) { sp.edit().putString("m3uEpg", v.trim()).apply() }

    fun saveDuration(url: String, ms: Long) {
        sp.edit().putLong("dur_" + url.hashCode(), ms).apply()
    }

    fun duration(url: String): Long = sp.getLong("dur_" + url.hashCode(), 0L)

    fun savePosition(url: String, ms: Long) {
        sp.edit().putLong("pos_" + url.hashCode(), ms).apply()
    }

    fun position(url: String): Long = sp.getLong("pos_" + url.hashCode(), 0L)
}

/** M3U içeriğini cihazda saklar; uygulama açılınca liste hemen gelir. */
object PlaylistStore {
    private fun file(ctx: Context) = File(ctx.filesDir, "playlist.m3u")

    fun save(ctx: Context, text: String) = file(ctx).writeText(text)

    fun loadCached(ctx: Context): String? =
        file(ctx).takeIf { it.exists() }?.readText()
}
