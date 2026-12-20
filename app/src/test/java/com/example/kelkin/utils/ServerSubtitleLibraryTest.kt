package com.example.kelkin.utils

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class ServerSubtitleLibraryTest {
    private val root = PRIVATE_MEDIA_ORIGIN + "files/Subtitles/"
    @Test fun readsHtmlAndPreservesEscaping() {
        val entries = parseSubtitleIndex(root, root,
            "<a href='Iron%20Monkey.fa.srt'>file</a><a href='Series/'>Series</a><a href='Iron%20Monkey.fa.srt'>duplicate</a>")
        assertEquals(2, entries.size)
        assertTrue(entries.first().folder)
        assertEquals(root + "Iron%20Monkey.fa.srt", entries.last().url)
        assertEquals("Iron Monkey.fa.srt", entries.last().name)
    }
    @Test fun rejectsEscapesAndOtherHosts() {
        for (link in listOf("../private.srt", "https://example.com/a.srt", "../../a.srt", "%2e%2e/a.srt", "/files/SubtitlesOther/a.srt", "http://evil@100.112.83.31:8080/files/Subtitles/a.srt")) {
            assertNull(link, subtitleEntry(root, root, link))
        }
    }
    @Test fun ignoresNonSubtitlesAndAcceptsUppercaseExtension() {
        assertNull(subtitleEntry(root, root, "a.mkv"))
        assertNotNull(subtitleEntry(root, root, "a.SRT"))
    }
    @Test fun readsExplicitJsonIndex() {
        val entries = parseSubtitleIndex(root, root, "{\"files\":[\"a.fa.srt\",{\"url\":\"b.fa.srt\"},\"movie.mkv\"]}")
        assertEquals(listOf("a.fa.srt", "b.fa.srt"), entries.map { it.name })
    }
}
