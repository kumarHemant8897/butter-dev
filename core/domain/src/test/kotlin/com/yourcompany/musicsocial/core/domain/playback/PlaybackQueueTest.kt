package com.yourcompany.musicsocial.core.domain.playback

import com.yourcompany.musicsocial.core.domain.model.CatalogRef
import com.yourcompany.musicsocial.core.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaybackQueueTest {

    private fun song(id: String) = Song(id, id, emptyList(), null, null, 0, null, null, null)
    private val songs = listOf(song("a"), song("b"), song("c"))

    @Test
    fun `plays in order and ends when repeat is off`() {
        val queue = PlaybackQueue(songs, startIndex = 0)

        assertEquals("a", queue.current.id)
        assertEquals("b", queue.next()?.id)
        assertEquals("c", queue.next()?.id)
        assertNull(queue.next())
        assertEquals("c", queue.current.id)
    }

    private fun fullSong(id: String) = song(id).copy(catalogRef = CatalogRef(CatalogRef.AUDIUS, id))

    @Test
    fun `full songs play on by themselves until the list ends`() {
        val queue = PlaybackQueue(listOf(fullSong("a"), fullSong("b")), startIndex = 0)

        assertEquals("b", queue.nextAutomatically()?.id)
        assertNull(queue.nextAutomatically())
        queue.repeatMode = RepeatMode.ALL
        assertEquals("a", queue.nextAutomatically()?.id)
    }

    @Test
    fun `previews never start or continue by themselves`() {
        val previews = PlaybackQueue(songs, startIndex = 0, repeatMode = RepeatMode.ALL)
        val fullThenPreview = PlaybackQueue(listOf(fullSong("a"), song("b")), startIndex = 0)

        assertNull(previews.nextAutomatically())
        assertEquals("a", previews.current.id)
        assertNull(fullThenPreview.nextAutomatically())
        assertEquals("a", fullThenPreview.current.id)
    }

    @Test
    fun `starting in the middle keeps the rest of the list`() {
        val queue = PlaybackQueue(songs, startIndex = 1)

        assertEquals("b", queue.current.id)
        assertTrue(queue.hasPrevious)
        assertEquals("c", queue.next()?.id)
        assertFalse(queue.hasNext)
    }

    @Test
    fun `repeat all wraps in both directions`() {
        val queue = PlaybackQueue(songs, startIndex = 2, repeatMode = RepeatMode.ALL)

        assertTrue(queue.hasNext)
        assertEquals("a", queue.next()?.id)
        assertEquals("c", queue.previous().id)
    }

    @Test
    fun `next moves on even with repeat one`() {
        val queue = PlaybackQueue(songs, startIndex = 0, repeatMode = RepeatMode.ONE)

        assertEquals("b", queue.next()?.id)
    }

    @Test
    fun `previous stops at the first song when repeat is off`() {
        val queue = PlaybackQueue(songs, startIndex = 0)

        assertEquals("a", queue.previous().id)
        assertFalse(queue.hasPrevious)
    }

    @Test
    fun `turning shuffle on keeps the current song and plays every song once`() {
        val many = (0 until 20).map { song("s$it") }
        val queue = PlaybackQueue(many, startIndex = 7, random = Random(42))

        queue.setShuffle(true)

        assertEquals("s7", queue.current.id)
        val played = mutableListOf(queue.current.id)
        while (true) played += queue.next()?.id ?: break
        assertEquals(20, played.size)
        assertEquals(many.map { it.id }.toSet(), played.toSet())
        assertFalse("a shuffled order should differ from the plain one", played == many.map { it.id }.drop(7) + many.map { it.id }.take(7))
    }

    @Test
    fun `turning shuffle off returns to list order from the current song`() {
        val queue = PlaybackQueue(songs, startIndex = 1, shuffle = true, random = Random(1))
        val current = queue.current.id

        queue.setShuffle(false)

        assertEquals(current, queue.current.id)
        val expectedNext = songs.getOrNull(songs.indexOfFirst { it.id == current } + 1)?.id
        assertEquals(expectedNext, queue.next()?.id)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `an empty queue is rejected`() {
        PlaybackQueue(emptyList(), startIndex = 0)
    }
}
