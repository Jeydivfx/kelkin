package com.example.kelkin.utils

import android.content.Context
import java.net.URI

internal const val PRIVATE_MEDIA_ORIGIN = "http://100.112.83.31:8080/"
internal const val DEFAULT_LOCAL_ORIGIN = "http://192.168.14.3:8080/"

/** Replace only this library's origin. Preserve escaped filenames, query and fragment verbatim. */
internal fun routeLibraryUrl(url: String, local: Boolean, localOrigin: String): String {
    if (!local) return url
    val source = runCatching { URI(url) }.getOrNull() ?: return url
    val expected = URI(PRIVATE_MEDIA_ORIGIN)
    if (source.scheme != expected.scheme || source.host != expected.host || source.port != expected.port || source.rawUserInfo != null) return url
    val target = runCatching { URI(localOrigin) }.getOrNull() ?: return url
    if (target.scheme !in listOf("http", "https") || target.host.isNullOrBlank() || target.rawUserInfo != null) return url
    return "${target.scheme}://${target.rawAuthority}" + source.rawPath.orEmpty() +
        (source.rawQuery?.let { "?$it" } ?: "") + (source.rawFragment?.let { "#$it" } ?: "")
}

internal class MediaServerSettings(context: Context) {
    private val preferences = context.getSharedPreferences("media_server", Context.MODE_PRIVATE)
    val local get() = preferences.getBoolean("local", false)
    val localOrigin get() = preferences.getString("local_origin", DEFAULT_LOCAL_ORIGIN)!!
    val subtitlePath get() = preferences.getString("subtitle_path", "/files/Subtitles/")!!
    fun resolve(url: String) = routeLibraryUrl(url, local, localOrigin)
    fun canonical(url: String): String = routeLibraryUrlFromLocal(url, localOrigin)
    val subtitleRoot get() = resolve(PRIVATE_MEDIA_ORIGIN.trimEnd('/') + subtitlePath)
    fun save(local: Boolean, origin: String, path: String) {
        preferences.edit().putBoolean("local", local).putString("local_origin", origin)
            .putString("subtitle_path", path).apply()
    }
}

private fun routeLibraryUrlFromLocal(url: String, origin: String): String {
    val uri = runCatching { URI(url) }.getOrNull() ?: return url
    val local = runCatching { URI(origin) }.getOrNull() ?: return url
    return if (uri.scheme == local.scheme && uri.rawAuthority == local.rawAuthority)
        PRIVATE_MEDIA_ORIGIN.trimEnd('/') + uri.rawPath.orEmpty() +
            (uri.rawQuery?.let { "?$it" } ?: "") + (uri.rawFragment?.let { "#$it" } ?: "")
    else url
}
