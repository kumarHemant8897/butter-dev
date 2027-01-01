package com.yourcompany.musicsocial.core.domain.playback

import com.yourcompany.musicsocial.core.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SelectionOnlyControllerTest {
    private val controller = SelectionOnlyController()
    private val songs = listOf(song("1"), song("2"))

    @Test
    fun `a song is selected but never plays or loads`() {
        controller.play(songs, 1)
        controller.togglePlayPause()

        assertEquals("2", controller.state.value.song?.id)
        assertFalse(controller.state.value.isPlaying)
        assertFalse(controller.state.value.isLoading)
    }

    @Test
    fun `recent songs are kept once each, newest first, until the account changes`() {
        controller.play(songs, 0)
        controller.play(songs, 1)
        controller.play(songs, 0)
        assertEquals(listOf("1", "2"), controller.recentlyPlayed.value.map { it.id })

        controller.reset()
        assertNull(controller.state.value.song)
        assertEquals(emptyList<Song>(), controller.recentlyPlayed.value)
    }

    @Test
    fun `a position outside the list is ignored`() {
        controller.play(songs, 5)
        assertNull(controller.state.value.song)
    }

    private fun song(id: String) = Song(id, "Song $id", emptyList(), null, null, 0, "https://audio-ssl.itunes.apple.com/$id.m4a", null, null)
}
