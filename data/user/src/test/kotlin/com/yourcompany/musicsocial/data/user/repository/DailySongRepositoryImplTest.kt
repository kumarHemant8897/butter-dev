package com.yourcompany.musicsocial.data.user.repository

import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.data.user.datasource.DailySongDto
import com.yourcompany.musicsocial.data.user.datasource.DailySongRemoteDataSource
import com.yourcompany.musicsocial.data.user.datasource.StoryViewerDto
import com.yourcompany.musicsocial.data.user.mapper.StoredSongFields
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailySongRepositoryImplTest {

    private class Remote : DailySongRemoteDataSource {
        var rows: List<DailySongDto> = emptyList()
        var writeResult: AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun getFeed() = AppResult.Success(rows)
        override suspend fun set(song: StoredSongFields) = writeResult
        override suspend fun delete(songId: String) = writeResult
        val seen = mutableListOf<Pair<String, String>>()
        override suspend fun markSeen(ownerId: String, songId: String): AppResult<Unit> {
            seen += ownerId to songId
            return writeResult
        }
        override suspend fun getMyViewers() = AppResult.Success(
            listOf(
                StoryViewerDto("u2", "luna", "Luna", null, "2026-11-11T10:00:00+00:00"),
                StoryViewerDto("u3", "ben", "Ben", null, "soon"),
            ),
        )
        override fun currentUserId() = "me"
    }

    private val remote = Remote()
    private val repository = DailySongRepositoryImpl(remote)
    private val song = Song("itunes:9", "Song", emptyList(), null, null, 0, null, null, null)

    private fun row(userId: String, songId: String, at: String = "2026-11-11T10:00:00.123456+00:00") =
        DailySongDto(userId, userId, userId, null, songId, "Song", "Artist", createdAt = at)

    @Test
    fun `the feed keeps its order, finds my pick and skips a row with a broken time`() = runTest {
        remote.rows = listOf(row("u2", "itunes:1"), row("me", "itunes:2"), row("u3", "itunes:3", at = "soon"))

        val feed = (repository.getFeed() as AppResult.Success).data

        assertEquals(listOf("u2", "me"), feed.map { it.user.id })
        assertEquals("Artist", feed.first().song.artistNames)
        assertEquals("itunes:2", repository.myPickId.value)
    }

    @Test
    fun `stories carry seen and view count, and a watched one is reported to its owner`() = runTest {
        remote.rows = listOf(row("u2", "itunes:1").copy(seen = true), row("me", "itunes:2").copy(viewCount = 3))

        val feed = (repository.getFeed() as AppResult.Success).data
        assertEquals(listOf(true, false), feed.map { it.isSeen })
        assertEquals(3, feed.last().viewCount)

        repository.markSeen(feed.first())
        assertEquals(listOf("u2" to "itunes:1"), remote.seen)
        assertEquals(listOf("u2"), (repository.getMyViewers() as AppResult.Success).data.map { it.user.id })
    }

    @Test
    fun `a refused pick or removal puts the button back`() = runTest {
        repository.pick(song)
        assertEquals("itunes:9", repository.myPickId.value)

        remote.writeResult = AppResult.Failure(AppError.Network.Unavailable)
        repository.removePick(song.id)
        assertEquals("itunes:9", repository.myPickId.value)

        repository.clear()
        repository.pick(song)
        assertNull(repository.myPickId.value)
    }
}
