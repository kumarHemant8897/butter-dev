package com.yourcompany.musicsocial.data.music.datasource

import com.yourcompany.musicsocial.core.common.logging.AppLogger
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.network.SupabaseClientProvider
import com.yourcompany.musicsocial.core.network.call
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.inject.Inject

/** `public.mixes` and `public.mix_songs` (migration 12). Read-only for app users; RLS hides inactive mixes. */
internal interface MixRemoteDataSource {
    suspend fun getMixes(): AppResult<List<MixDto>>

    /** The first song of every mix, for the cover art on Home. */
    suspend fun getCoverSongs(): AppResult<List<MixSongDto>>

    /** Null when the mix does not exist or is switched off. */
    suspend fun getMix(mixId: String): AppResult<MixDto?>

    suspend fun getSongs(mixId: String): AppResult<List<MixSongDto>>
}

@Serializable
internal data class MixDto(
    val id: String,
    val title: String,
    val tagline: String? = null,
    @SerialName("fallback_genre_ids") val fallbackGenreIds: List<String> = emptyList(),
    @SerialName("sort_order") val sortOrder: Int = 0,
)

@Serializable
internal data class MixSongDto(
    @SerialName("mix_id") val mixId: String,
    @SerialName("song_id") val songId: String,
    val position: Int = 0,
    val title: String,
    @SerialName("artist_names") val artistNames: String,
    @SerialName("album_title") val albumTitle: String? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("external_url") val externalUrl: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0,
)

internal class SupabaseMixRemoteDataSource @Inject constructor(
    private val supabase: SupabaseClientProvider,
    private val logger: AppLogger,
) : MixRemoteDataSource {

    override suspend fun getMixes(): AppResult<List<MixDto>> =
        supabase.call(logger, "mixes.list") { client ->
            client.from(MIXES).select(MIX_COLUMNS) {
                order("sort_order", Order.ASCENDING)
                limit(MAX_MIXES)
            }.decodeList<MixDto>()
        }

    override suspend fun getCoverSongs(): AppResult<List<MixSongDto>> =
        supabase.call(logger, "mixes.covers") { client ->
            client.from(SONGS).select(SONG_COLUMNS) {
                order("position", Order.ASCENDING)
                limit(MAX_MIXES * COVER_CANDIDATES)
                filter { lte("position", COVER_CANDIDATES) }
            }.decodeList<MixSongDto>()
        }

    override suspend fun getMix(mixId: String): AppResult<MixDto?> =
        supabase.call(logger, "mixes.get") { client ->
            client.from(MIXES).select(MIX_COLUMNS) { filter { eq("id", mixId) } }.decodeSingleOrNull<MixDto>()
        }

    override suspend fun getSongs(mixId: String): AppResult<List<MixSongDto>> =
        supabase.call(logger, "mixes.songs") { client ->
            client.from(SONGS).select(SONG_COLUMNS) {
                filter { eq("mix_id", mixId) }
                order("position", Order.ASCENDING)
                limit(MAX_SONGS)
            }.decodeList<MixSongDto>()
        }

    private companion object {
        const val MIXES = "mixes"
        const val SONGS = "mix_songs"
        const val MAX_MIXES = 30L
        const val MAX_SONGS = 100L

        /** Positions looked at for a cover; usually position 1 exists, this covers gaps after edits. */
        const val COVER_CANDIDATES = 3L
        val MIX_COLUMNS = Columns.list("id", "title", "tagline", "fallback_genre_ids", "sort_order")
        val SONG_COLUMNS = Columns.list(
            "mix_id", "song_id", "position", "title", "artist_names", "album_title", "artwork_url", "external_url", "duration_ms",
        )
    }
}
