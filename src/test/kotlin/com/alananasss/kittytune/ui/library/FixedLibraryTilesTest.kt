package com.alananasss.kittytune.ui.library

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ImageComposeScene
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.main.LibEntry
import com.alananasss.kittytune.ui.main.rememberFixedLibraryTiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FixedLibraryTilesTest {

    @Test
    fun likedTracksSubtitleFormatsPluralCountsAndInitialSync() {
        val prev = Strings.appLanguage
        try {
            Strings.appLanguage = "ru"
            assertEquals("1 трек", likedTracksSubtitle(1, isSyncing = false))
            assertEquals("2 трека", likedTracksSubtitle(2, isSyncing = false))
            assertEquals("5 треков", likedTracksSubtitle(5, isSyncing = false))
            assertEquals("21 трек", likedTracksSubtitle(21, isSyncing = false))
            assertEquals("21 трек", likedTracksSubtitle(21, isSyncing = true))
            assertEquals(str("lib_liked_subtitle_syncing"), likedTracksSubtitle(0, isSyncing = true))
            assertEquals("0 треков", likedTracksSubtitle(0, isSyncing = false))

            Strings.appLanguage = "fr"
            assertEquals("0 titre", likedTracksSubtitle(0, isSyncing = false))
            assertEquals("1 titre", likedTracksSubtitle(1, isSyncing = false))
            assertEquals("21 titres", likedTracksSubtitle(21, isSyncing = false))

            Strings.appLanguage = "en"
            assertEquals("0 tracks", likedTracksSubtitle(0, isSyncing = false))
            assertEquals("1 track", likedTracksSubtitle(1, isSyncing = false))
            assertEquals("21 tracks", likedTracksSubtitle(21, isSyncing = false))
        } finally {
            Strings.appLanguage = prev
        }
    }

    @Test
    fun fixedLibraryTilesHaveNoPinBadgeAndLikesUsesCountSubtitle() {
        val prev = Strings.appLanguage
        try {
            Strings.appLanguage = "ru"
            var captured: List<LibEntry> = emptyList()
            val scene = ImageComposeScene(width = 320, height = 240) {
                MaterialTheme {
                    captured = rememberFixedLibraryTiles()
                }
            }
            try {
                scene.render().close()
            } finally {
                scene.close()
            }
            val byKey = captured.associateBy { it.key }
            assertFalse("Fixed tiles should never carry a pin badge", captured.any { it.isPinned })
            val likes = byKey["pin_likes"]
            if (likes != null) {
                assertNotEquals(str("lib_liked_subtitle"), likes.subtitle)
                assertTrue(
                    "Liked tracks subtitle should show track count or syncing state, got: ${likes.subtitle}",
                    likes.subtitle.contains("трек") || likes.subtitle == str("lib_liked_subtitle_syncing")
                )
            }
        } finally {
            Strings.appLanguage = prev
        }
    }

    @Test
    fun togetherAndLikedLabelsAvoidPlaylistTracksAndStationCollisionsAcrossLocales() {
        val prev = Strings.appLanguage
        try {
            val forbiddenTogetherWords = listOf("playlist", "плейлист", "lista", "danh sách", "station", "станц")
            val forbiddenLikedWords = listOf("tracks", "titres", "трек", "titel", "faixas", "zenék", "parça", "bài hát")
            for (lang in listOf("en", "fr", "ru", "de", "pt-BR", "hu", "tr", "vi")) {
                Strings.appLanguage = lang
                val together = str("together_title")
                val togetherSub = str("together_library_subtitle")
                val liked = str("lib_liked_tracks")
                val stations = str("lib_stations")
                val playlists = str("lib_playlists")

                assertTrue("$lang/together_title must not repeat subtitle", !together.equals(togetherSub, ignoreCase = true))
                assertTrue("$lang/together_title must not collide with stations/playlists",
                    !together.equals(stations, ignoreCase = true) && !together.equals(playlists, ignoreCase = true))
                for (bad in forbiddenTogetherWords) {
                    assertFalse("$lang/together_title '$together' should not contain '$bad'", together.contains(bad, ignoreCase = true))
                }
                for (bad in forbiddenLikedWords) {
                    assertFalse("$lang/lib_liked_tracks '$liked' should not contain '$bad'", liked.contains(bad, ignoreCase = true))
                }
            }
            Strings.appLanguage = "ru"
            assertEquals("Любимые", str("lib_liked_tracks"))
            assertEquals("Вместе", str("together_title"))
            Strings.appLanguage = "fr"
            assertEquals("Likés", str("lib_liked_tracks"))
            assertEquals("Ensemble", str("together_title"))
            Strings.appLanguage = "en"
            assertEquals("Liked", str("lib_liked_tracks"))
            assertEquals("Together", str("together_title"))
        } finally {
            Strings.appLanguage = prev
        }
    }
}
