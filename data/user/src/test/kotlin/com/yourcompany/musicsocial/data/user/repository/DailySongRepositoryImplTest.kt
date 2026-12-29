package com.yourcompany.musicsocial.data.user.repository

import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.data.user.datasource.DailySongDto
import com.yourcompany.musicsocial.data.user.datasource.DailySongRemoteDataSource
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
