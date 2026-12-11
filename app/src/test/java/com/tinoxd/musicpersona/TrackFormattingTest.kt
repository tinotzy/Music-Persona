package com.tinoxd.musicpersona

import com.tinoxd.musicpersona.data.Prefs
import com.tinoxd.musicpersona.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM unit tests for the data layer. They run in CI (`gradle :app:testDebugUnitTest`)
 * without an emulator, guarding the formatting and persistence contracts the UI relies on.
 */
class TrackFormattingTest {

    @Test
    fun formatsDurationsBelowAnHour() {
        assertEquals("3:05", Track.formatDuration(185_000L))
        assertEquals("0:07", Track.formatDuration(7_000L))
        assertEquals("59:59", Track.formatDuration(3_599_000L))
    }

    @Test
    fun formatsDurationsOverAnHour() {
        assertEquals("1:00:00", Track.formatDuration(3_600_000L))
        assertEquals("2:03:04", Track.formatDuration(7_384_000L))
    }

    @Test
    fun unknownDurationShowsPlaceholder() {
        assertEquals("--:--", Track.formatDuration(0L))
        assertEquals("--:--", Track.formatDuration(-5L))
    }

    @Test
    fun localTracksWithContentUrisArePlayable() {
        val track = Track(
            mediaId = "local:42",
            title = "Song",
            artist = "Artist",
            album = "Album",
            durationMs = 120_000L,
            uri = "content://media/external/audio/media/42"
        )
        assertTrue(track.isPlayable)
        assertTrue(track.isLocal)
    }

    @Test
    fun httpsTracksAreStreamable() {
        val track = Track(
            mediaId = "archive:item/track.mp3",
            title = "Free",
            artist = "CC",
            album = "Archive",
            durationMs = 0L,
            uri = "https://archive.org/download/item/track.mp3",
            isLocal = false,
            source = Track.Source.ARCHIVE
        )
        assertTrue(track.isPlayable)
        assertFalse(track.isLocal)
    }

    @Test
    fun unsupportedSchemesAreNotPlayable() {
        val track = Track(
            mediaId = "x",
            title = "x",
            artist = "x",
            album = "x",
            durationMs = 0L,
            uri = "javascript:alert(1)"
        )
        assertFalse(track.isPlayable)
    }

    @Test
    fun apiBaseIsNormalisedToHttpsWithoutTrailingSlash() {
        assertEquals("https://demo.vercel.app", Prefs.normalizeBase("demo.vercel.app/"))
        assertEquals("https://demo.vercel.app", Prefs.normalizeBase("  https://demo.vercel.app///  "))
        assertEquals("", Prefs.normalizeBase(null))
        assertEquals("", Prefs.normalizeBase("   "))
    }

    @Test
    fun trackKeyPrefersMediaId() {
        val track = Track("local:7", "t", "a", "al", 0L, "content://media/7")
        assertEquals("local:7", Prefs.trackKey(track))
    }
}
