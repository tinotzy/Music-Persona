package com.tinoxd.musicpersona

import com.tinoxd.musicpersona.data.remote.CatalogueItem
import com.tinoxd.musicpersona.data.remote.SearchResults
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiResultTest {

    private fun item(type: String) = CatalogueItem(
        type = type,
        title = "t",
        subtitle = "s",
        videoId = null,
        browseId = null,
        thumbnail = null,
        duration = null,
        durationSeconds = null
    )

    @Test
    fun emptySearchResultsAreDetected() {
        val empty = SearchResults("q", null, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        assertTrue(empty.isEmpty)
    }

    @Test
    fun populatedSearchResultsAreNotEmpty() {
        val filled = SearchResults(
            query = "q",
            topResult = item("song"),
            shelves = emptyList(),
            songs = listOf(item("song")),
            albums = emptyList(),
            artists = emptyList(),
            playlists = emptyList(),
            videos = emptyList()
        )
        assertFalse(filled.isEmpty)
    }
}
