package com.yourcompany.musicsocial.data.user.repository

import com.yourcompany.musicsocial.core.domain.model.DailySong
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.model.StoryViewer
import com.yourcompany.musicsocial.core.domain.model.UserSummary
import com.yourcompany.musicsocial.core.domain.repository.DailySongRepository
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.result.map
import com.yourcompany.musicsocial.core.domain.result.onFailure
import com.yourcompany.musicsocial.core.network.parseSupabaseTimestamp
import com.yourcompany.musicsocial.data.user.datasource.DailySongDto
import com.yourcompany.musicsocial.data.user.datasource.DailySongRemoteDataSource
import com.yourcompany.musicsocial.data.user.mapper.StoredSongFields
import com.yourcompany.musicsocial.data.user.mapper.toSong
import com.yourcompany.musicsocial.data.user.mapper.toStoredFields
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class DailySongRepositoryImpl @Inject constructor(
    private val remote: DailySongRemoteDataSource,
) : DailySongRepository {

    private val _myPickId = MutableStateFlow<String?>(null)
    override val myPickId: StateFlow<String?> = _myPickId.asStateFlow()

    override suspend fun getFeed(): AppResult<List<DailySong>> =
        remote.getFeed().map { rows ->
            val me = remote.currentUserId()
            _myPickId.value = rows.firstOrNull { it.userId == me }?.songId
            rows.mapNotNull { it.toDomainOrNull() }
        }

    /** Optimistic: the button changes at once and goes back if the backend refuses. */
    override suspend fun pick(song: Song): AppResult<Unit> {
        val before = _myPickId.value
        _myPickId.value = song.id
        return remote.set(song.toStoredFields()).onFailure { _myPickId.value = before }
    }

    override suspend fun removePick(songId: String): AppResult<Unit> {
        val before = _myPickId.value
        _myPickId.value = null
        return remote.delete(songId).onFailure { _myPickId.value = before }
    }

    override suspend fun markSeen(story: DailySong): AppResult<Unit> = remote.markSeen(story.user.id, story.song.id)

    override suspend fun getMyViewers(): AppResult<List<StoryViewer>> =
        remote.getMyViewers().map { rows ->
            rows.mapNotNull { row ->
                parseSupabaseTimestamp(row.viewedAt)?.let { StoryViewer(UserSummary(row.userId, row.username, row.displayName, row.avatarUrl), it) }
            }
        }

    override fun clear() {
        _myPickId.value = null
    }

    internal companion object {
        /** Null for a row without a readable time, so one bad row does not break the list. */
        fun DailySongDto.toDomainOrNull(): DailySong? {
            val pickedAt = parseSupabaseTimestamp(createdAt) ?: return null
            return DailySong(
                user = UserSummary(userId, username, displayName, avatarUrl),
                song = StoredSongFields(songId, title, artistNames, albumTitle, artworkUrl, externalUrl, durationMs).toSong(),
                pickedAt = pickedAt,
                isSeen = seen,
                viewCount = viewCount,
            )
        }
    }
}
