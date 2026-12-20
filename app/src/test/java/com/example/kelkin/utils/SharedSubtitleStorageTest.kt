package com.example.kelkin.utils

import android.database.sqlite.SQLiteDatabase
import com.example.kelkin.DataClass.Movie
import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class SharedSubtitleStorageTest {
    @Test fun upgradePreservesExistingMovieAndAddsOptionalSubtitle() {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("kelkin.db")
        val path = context.getDatabasePath("kelkin.db")
        path.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            old.execSQL("CREATE TABLE movies (id INTEGER PRIMARY KEY, name_fa TEXT, videoUrl1 TEXT)")
            old.execSQL("INSERT INTO movies (id,name_fa,videoUrl1) VALUES (7,'existing movie','http://example.com/a.mkv')")
            old.version = 8
        }
        val helper = DatabaseHelper(context)
        try {
            helper.writableDatabase.rawQuery("SELECT name_fa,subtitleUrl FROM movies WHERE id=7", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("existing movie", cursor.getString(0))
                assertEquals("", cursor.getString(1))
            }
            helper.writableDatabase.execSQL("UPDATE movies SET subtitleUrl='http://100.112.83.31:8080/files/Subtitles/a.srt' WHERE id=7")
            assertEquals(9, helper.writableDatabase.version)
        } finally { helper.close(); context.deleteDatabase("kelkin.db") }
    }
    @Test fun subtitleSurvivesPlayerIntentSerialization() {
        val movie = Movie(id = 1, subtitleUrl = PRIVATE_MEDIA_ORIGIN + "files/Subtitles/Iron%20Monkey.fa.srt")
        val restored = Gson().fromJson(Gson().toJson(movie), Movie::class.java)
        assertEquals(movie.subtitleUrl, restored.subtitleUrl)
    }
    @Test fun localAdminSelectionStoresPortableAddress() {
        val context = RuntimeEnvironment.getApplication()
        val settings = MediaServerSettings(context)
        settings.save(true, DEFAULT_LOCAL_ORIGIN, "/files/Subtitles/")
        val publicUrl = PRIVATE_MEDIA_ORIGIN + "files/Subtitles/a%20b.srt"
        assertEquals(publicUrl, settings.canonical(settings.resolve(publicUrl)))
        assertEquals(DEFAULT_LOCAL_ORIGIN + "files/Subtitles/a%20b.srt", settings.resolve(publicUrl))
        settings.save(false, DEFAULT_LOCAL_ORIGIN, "/files/Subtitles/")
        assertEquals(publicUrl, settings.resolve(publicUrl))
    }
}
