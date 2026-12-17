package com.example.iptvplayer

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

data class SubResult(
    val fileId: Long,
    val title: String,
    val release: String,
    val language: String,
    val downloads: Int
)

/**
 * OpenSubtitles.com REST API v1 istemcisi.
 * Arama için API anahtarı yeterli; indirme için kullanıcı adı/şifre ile giriş gerekir.
 */
class OpenSubtitlesClient(
    private val apiKey: String,
    private val username: String = "",
    private val password: String = ""
) {
    private companion object {
        const val BASE = "https://api.opensubtitles.com/api/v1"
        const val USER_AGENT = "IPTVPlayer v1.0"
    }

    private var token: String? = null

    fun search(query: String, language: String): List<SubResult> {
        val q = URLEncoder.encode(query.lowercase().trim(), "UTF-8")
        val lang = URLEncoder.encode(language.lowercase().trim(), "UTF-8")
        val json = JSONObject(
            request("$BASE/subtitles?query=$q&languages=$lang&order_by=download_count&order_direction=desc", "GET", null)
        )
        val data = json.optJSONArray("data") ?: return emptyList()
        val out = ArrayList<SubResult>()
        for (i in 0 until data.length()) {
            val attrs = data.getJSONObject(i).optJSONObject("attributes") ?: continue
            val files = attrs.optJSONArray("files") ?: continue
            if (files.length() == 0) continue
            val fileId = files.getJSONObject(0).optLong("file_id", -1)
            if (fileId < 0) continue
            val details = attrs.optJSONObject("feature_details")
            val title = buildString {
                append(details?.optString("title").orEmpty())
                val year = details?.optInt("year", 0) ?: 0
                if (year > 0) append(" ($year)")
            }.ifBlank { attrs.optString("release") }
            out += SubResult(
                fileId = fileId,
                title = title,
                release = attrs.optString("release"),
                language = attrs.optString("language"),
                downloads = attrs.optInt("download_count", 0)
            )
        }
        return out
    }

    /** Altyazıyı indirir, UTF-8'e çevirip [dest] dosyasına yazar. */
    fun download(fileId: Long, dest: File): File {
        ensureLogin()
        val body = JSONObject().put("file_id", fileId).put("sub_format", "srt").toString()
        val link = JSONObject(request("$BASE/download", "POST", body, token)).getString("link")

        val conn = URL(link).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", USER_AGENT)
        try {
            if (conn.responseCode !in 200..299) throw IOException("İndirme hatası: HTTP ${conn.responseCode}")
            conn.inputStream.use { input -> dest.outputStream().use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
        normalizeToUtf8(dest)
        return dest
    }

    private fun ensureLogin() {
        if (token != null) return
        if (username.isBlank() || password.isBlank()) {
            throw IOException("İndirmek için Ayarlar'dan OpenSubtitles kullanıcı adı ve şifresini girin.")
        }
        val body = JSONObject().put("username", username).put("password", password).toString()
        token = JSONObject(request("$BASE/login", "POST", body)).getString("token")
    }

    private fun request(url: String, method: String, body: String?, bearer: String? = null): String {
        if (apiKey.isBlank()) throw IOException("Ayarlar'dan OpenSubtitles API anahtarını girin.")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("Api-Key", apiKey)
        conn.setRequestProperty("User-Agent", USER_AGENT)
        conn.setRequestProperty("Accept", "application/json")
        bearer?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("OpenSubtitles HTTP $code: ${text.take(200)}")
            return text
        } finally {
            conn.disconnect()
        }
    }

    /** UTF-8 değilse (eski Türkçe altyazılar) windows-1254'ten UTF-8'e çevirir. */
    private fun normalizeToUtf8(file: File) {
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
