package com.example.kelkin.utils

import org.junit.Assert.*
import org.junit.Test

class MediaServerSettingsTest {
    @Test fun preservesActualEscapedMoviePath() {
        val path = "/files/Cinema_Library/Asian_Cinema/Other_Asian_Movies/Iron%20monkey%20(1993)/Iron.Monkey.1993.1080p.BluRay.x265.DD%2B5.1-Pahe.in.mkv"
        assertEquals(DEFAULT_LOCAL_ORIGIN.trimEnd('/') + path,
            routeLibraryUrl(PRIVATE_MEDIA_ORIGIN.trimEnd('/') + path, true, DEFAULT_LOCAL_ORIGIN))
    }
    @Test fun preservesQueryAndFragment() {
        assertEquals("http://192.168.14.3:8080/files/a%2520b.mkv?key=a%2Bb#t=4",
            routeLibraryUrl("http://100.112.83.31:8080/files/a%2520b.mkv?key=a%2Bb#t=4", true, DEFAULT_LOCAL_ORIGIN))
    }
    @Test fun leavesUnrelatedSourcesAndPortsAlone() {
        for (url in listOf("https://vk.com/video1", "http://100.112.83.31:80/files/a.mkv", "http://100.112.83.310:8080/a", "http://example.com/a")) {
            assertEquals(url, routeLibraryUrl(url, true, DEFAULT_LOCAL_ORIGIN))
        }
    }
    @Test fun disabledDoesNotRewriteCatalogUrl() {
        val url = PRIVATE_MEDIA_ORIGIN + "files/Subtitles/a.srt"
        assertEquals(url, routeLibraryUrl(url, false, DEFAULT_LOCAL_ORIGIN))
    }
    @Test fun supportsCustomLocalPortAndSubtitles() {
        assertEquals("http://192.168.14.7:9000/files/Subtitles/a.srt",
            routeLibraryUrl(PRIVATE_MEDIA_ORIGIN + "files/Subtitles/a.srt", true, "http://192.168.14.7:9000/"))
    }
}
