package com.example.kelkin.utils

import android.content.Context
import android.text.Html
import android.text.Spanned
import android.text.style.URLSpan
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal data class ServerSubtitleEntry(val name: String, val url: String, val folder: Boolean)

/** Restrict browsing and downloads to the configured library directory, including nested folders. */
internal fun subtitleEntry(root: String, current: String, link: String): ServerSubtitleEntry? = runCatching {
    val base = URI(root)
    val uri = URI(current).resolve(link).normalize()
    val path = uri.path ?: return null
    if (uri.scheme != base.scheme || uri.rawAuthority != base.rawAuthority || uri.rawUserInfo != null ||
        !path.startsWith(base.path) || path.split('/').any { it == ".." || it == "." } || path.contains('\\') || uri.fragment != null) return null
    val folder = path.endsWith('/')
    if (!folder && !path.endsWith(".srt", ignoreCase = true)) return null
    if (uri.toString() == current || uri.toString() == root) return null
    ServerSubtitleEntry(path.trimEnd('/').substringAfterLast('/'), uri.toASCIIString(), folder)
}.getOrNull()

internal fun parseSubtitleIndex(root: String, current: String, body: String): List<ServerSubtitleEntry> {
    val trimmed = body.trimStart()
    val links = if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
        val json = JsonParser.parseString(body)
        val files = if (json.isJsonArray) json.asJsonArray else json.asJsonObject.getAsJsonArray("files")
        files?.mapNotNull { item ->
            if (item.isJsonPrimitive && item.asJsonPrimitive.isString) item.asString
            else if (item.isJsonObject) item.asJsonObject.get("url")?.asString else null
        }.orEmpty()
    } else {
        @Suppress("DEPRECATION")
        val html = Html.fromHtml(body) as Spanned
        html.getSpans(0, html.length, URLSpan::class.java).map { it.url }
    }
    return links.mapNotNull { subtitleEntry(root, current, it) }.distinctBy { it.url }
        .sortedWith(compareByDescending<ServerSubtitleEntry> { it.folder }.thenBy { it.name.lowercase() })
}

internal fun subtitleCacheKey(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

internal class ServerSubtitleLibrary(private val context: Context) {
    private val settings = MediaServerSettings(context)
    private val prefs = context.getSharedPreferences("chosen_server_subtitles", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()
    private val directory get() = File(context.cacheDir, "server-subtitles").apply { mkdirs() }
    private fun movieKey(movieUrl: String) = subtitleCacheKey(settings.canonical(movieUrl))
    fun selectedFile(movieUrl: String): File? {
        val name = prefs.getString(movieKey(movieUrl), null) ?: return null
        return File(directory, "$name.srt").takeIf { it.isFile }
    }
    suspend fun list(root: String, current: String): List<ServerSubtitleEntry> = withContext(Dispatchers.IO) {
        val body = read(current, 2_000_000).toString(Charsets.UTF_8)
        ensureActive()
        parseSubtitleIndex(root, current, body)
    }
    suspend fun download(entry: ServerSubtitleEntry, movieUrl: String): File = withContext(Dispatchers.IO) {
        val bytes = read(entry.url, 2_000_000)
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        require(Regex("(?m)\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{3}\\s*-->\\s*\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{3}").containsMatchIn(text)) {
            "فایل زیرنویس SRT معتبر با کدگذاری UTF-8 نیست."
        }
        ensureActive()
        val key = subtitleCacheKey(settings.canonical(entry.url))
        val file = File(directory, "$key.srt")
        file.writeText(text, Charsets.UTF_8)
        ensureActive()
        prefs.edit().putString(movieKey(movieUrl), key).apply()
        file
    }
    private fun read(url: String, limit: Int): ByteArray {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            check(response.isSuccessful) { "سرور پاسخ معتبر نداد (${response.code})." }
            val body = response.body ?: error("پاسخ سرور خالی است.")
            require(body.contentLength() <= limit) { "فایل یا فهرست زیرنویس بیش از حد بزرگ است." }
            body.byteStream().use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= limit) { "فایل یا فهرست زیرنویس بیش از حد بزرگ است." }
                    output.write(buffer, 0, count)
                }
                return output.toByteArray()
            }
        }
    }
}
