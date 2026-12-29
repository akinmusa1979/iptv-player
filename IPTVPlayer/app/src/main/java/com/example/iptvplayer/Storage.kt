package com.example.iptvplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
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

    var hiddenGroups: Set<String>
        get() = (sp.getString("hiddenGroups", "") ?: "").split("\n").filter { it.isNotBlank() }.toSet()
        set(v) { sp.edit().putString("hiddenGroups", v.joinToString("\n")).apply() }

    var groupAlpha: Boolean
        get() = sp.getBoolean("groupAlpha", true)
        set(v) { sp.edit().putBoolean("groupAlpha", v).apply() }

    fun subOffset(url: String): Long = sp.getLong("suboff_" + url.hashCode(), 0L)
    fun saveSubOffset(url: String, v: Long) { sp.edit().putLong("suboff_" + url.hashCode(), v).apply() }

    var pin: String
        get() = sp.getString("pin", "") ?: ""
        set(v) { sp.edit().putString("pin", v.trim()).apply() }

    var hideAdult: Boolean
        get() = sp.getBoolean("hideAdult", true)
        set(v) { sp.edit().putBoolean("hideAdult", v).apply() }

    /** 0 = her açılışta, 1 = günde bir, 2 = yalnızca elle */
    var refreshMode: Int
        get() = sp.getInt("refreshMode", 2)
        set(v) { sp.edit().putInt("refreshMode", v).apply() }

    /** Eski sürümlerde seçilmiş otomatik güncelleme tek seferlik "elle" moduna alınır. */
    fun migrateManualRefresh() {
        if (!sp.getBoolean("manualMigrated", false)) {
            sp.edit().putInt("refreshMode", 2).putBoolean("manualMigrated", true).apply()
        }
    }

    var lastUpdate: Long
        get() = sp.getLong("lastUpdate", 0L)
        set(v) { sp.edit().putLong("lastUpdate", v).apply() }

    var lastCount: Int
        get() = sp.getInt("lastCount", 0)
        set(v) { sp.edit().putInt("lastCount", v).apply() }

    /** Son güncellemede listeye yeni eklenen kayıtların adresleri. */
    var newUrls: Set<String>
        get() = HashSet(sp.getStringSet("newUrls", emptySet()) ?: emptySet())
        set(v) { sp.edit().putStringSet("newUrls", HashSet(v)).apply() }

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

    fun main(ctx: Context): File = file(ctx)
    fun tmp(ctx: Context): File = File(ctx.filesDir, "playlist.tmp")

    /** Geçici dosyayı asıl liste yapar (indirme/ayrıştırma başarılıysa). */
    fun commit(ctx: Context) {
        val t = tmp(ctx)
        val m = file(ctx)
        if (m.exists()) m.delete()
        if (!t.renameTo(m)) { t.copyTo(m, overwrite = true); t.delete() }
    }

    fun loadCached(ctx: Context): File? =
        file(ctx).takeIf { it.exists() && it.length() > 0 }
}

/** Ayarları, favorileri ve geçmişi dosyaya yedekler / geri yükler (şifreler yedeğe girmez). */
object Backup {
    fun export(p: Prefs): String = JSONObject()
        .put("v", 1)
        .put("playlistUrl", p.playlistUrl)
        .put("epgUrl", p.epgUrl)
        .put("favorites", JSONArray(p.favorites.toList()))
        .put("recents", JSONArray(p.recents))
        .put("subSource", p.subSource)
        .put("subtitleSize", p.subtitleSize.toDouble())
        .put("hideAdult", p.hideAdult)
        .put("refreshMode", p.refreshMode)
        .toString(2)

    fun import(p: Prefs, text: String) {
        val o = JSONObject(text)
        p.playlistUrl = o.optString("playlistUrl", p.playlistUrl)
        p.epgUrl = o.optString("epgUrl", p.epgUrl)
        o.optJSONArray("favorites")?.let { a ->
            p.favorites = (0 until a.length()).map { a.getString(it) }.toSet()
        }
        o.optJSONArray("recents")?.let { a ->
            p.recents = (0 until a.length()).map { a.getString(it) }
        }
        p.subSource = o.optString("subSource", p.subSource)
        p.subtitleSize = o.optDouble("subtitleSize", p.subtitleSize.toDouble()).toFloat()
        p.hideAdult = o.optBoolean("hideAdult", p.hideAdult)
        p.refreshMode = o.optInt("refreshMode", p.refreshMode)
    }
}
