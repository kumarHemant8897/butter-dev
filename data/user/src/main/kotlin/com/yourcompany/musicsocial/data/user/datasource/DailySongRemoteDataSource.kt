package com.yourcompany.musicsocial.data.user.datasource

import com.yourcompany.musicsocial.core.common.logging.AppLogger
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.result.map
import com.yourcompany.musicsocial.core.network.SupabaseClientProvider
import com.yourcompany.musicsocial.core.network.call
import com.yourcompany.musicsocial.core.network.requireUserId
import com.yourcompany.musicsocial.data.user.mapper.StoredSongFields
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

/** `public.daily_songs` (migration 13) and who saw them (migration 15). The server sets the day and time, and RLS decides who sees what. */
internal interface DailySongRemoteDataSource {
    suspend fun getFeed(): AppResult<List<DailySongDto>>

    suspend fun set(song: StoredSongFields): AppResult<Unit>

    suspend fun delete(songId: String): AppResult<Unit>

    suspend fun markSeen(ownerId: String, songId: String): AppResult<Unit>

    suspend fun getMyViewers(): AppResult<List<StoryViewerDto>>

    fun currentUserId(): String?
}

/** One row of `my_story_viewers()`. */
@Serializable
internal data class StoryViewerDto(
    @SerialName("user_id") val userId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("viewed_at") val viewedAt: String,
)

/** One row of `daily_song_stories()`. */
@Serializable
internal data class DailySongDto(
    @SerialName("user_id") val userId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("song_id") val songId: String,
    val title: String,
    @SerialName("artist_names") val artistNames: String,
    @SerialName("album_title") val albumTitle: String? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("external_url") val externalUrl: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0,
    @SerialName("created_at") val createdAt: String,
    val seen: Boolean = false,
    @SerialName("view_count") val viewCount: Int = 0,
)

internal class SupabaseDailySongRemoteDataSource @Inject constructor(
    private val supabase: SupabaseClientProvider,
    private val logger: AppLogger,
) : DailySongRemoteDataSource {

    override suspend fun getFeed(): AppResult<List<DailySongDto>> =
        supabase.call(logger, "daily.feed") { client -> client.postgrest.rpc("daily_song_stories").decodeList<DailySongDto>() }

    override suspend fun set(song: StoredSongFields): AppResult<Unit> =
        supabase.call(logger, "daily.set") { client ->
            val params = buildJsonObject {
                put("song_id", song.songId)
                put("title", song.title)
                put("artist_names", song.artistNames)
                put("album_title", song.albumTitle)
                put("artwork_url", song.artworkUrl)
                put("external_url", song.externalUrl)
                put("duration_ms", song.durationMs)
            }
            client.postgrest.rpc("set_daily_song", params)
        }.map { }

    override suspend fun delete(songId: String): AppResult<Unit> =
        supabase.call(logger, "daily.remove") { client ->
            val me = client.requireUserId()
            client.from("daily_songs").delete {
                filter {
                    eq("user_id", me)
                    eq("song_id", songId)
                }
            }
        }.map { }

    override suspend fun markSeen(ownerId: String, songId: String): AppResult<Unit> =
        supabase.call(logger, "daily.seen") { client ->
            val params = buildJsonObject {
                put("story_owner", ownerId)
                put("story_song", songId)
            }
            client.postgrest.rpc("mark_story_seen", params)
        }.map { }

    override suspend fun getMyViewers(): AppResult<List<StoryViewerDto>> =
        supabase.call(logger, "daily.viewers") { client -> client.postgrest.rpc("my_story_viewers").decodeList<StoryViewerDto>() }

    override fun currentUserId(): String? = supabase.clientOrNull()?.auth?.currentUserOrNull()?.id
}
