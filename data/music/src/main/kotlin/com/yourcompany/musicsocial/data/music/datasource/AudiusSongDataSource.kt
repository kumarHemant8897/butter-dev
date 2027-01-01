package com.yourcompany.musicsocial.data.music.datasource

import com.yourcompany.musicsocial.core.common.logging.AppLogger
import com.yourcompany.musicsocial.core.common.logging.LogCategory
import com.yourcompany.musicsocial.core.domain.model.CatalogRef
import com.yourcompany.musicsocial.core.domain.playback.FullSongSettings
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.network.await
import com.yourcompany.musicsocial.core.network.toAppError
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** Full-length songs, next to the preview catalogue in [MusicRemoteDataSource]. */
internal interface FullSongDataSource {
    /** The songs on offer, in display order. Empty when this build has full songs switched off. */
    suspend fun getSongs(): AppResult<List<SongDto>>

    /** Address of the whole song's audio, or [AppError.NotFound] for songs that are not on offer. */
    fun getStreamUrl(songId: String): AppResult<String>
}

/**
 * Full songs from Audius (https://api.audius.co/v1), which needs no key for reading.
 *
 * Anyone can upload to Audius, including songs they do not own, so only the hand-picked
 * [TRACK_IDS] are listed or played. That also covers song ids sent by other phones.
 */
internal class AudiusSongDataSource @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val settings: FullSongSettings,
    private val logger: AppLogger,
) : FullSongDataSource {

    /** Cover servers that are down often hang; the next one should get its turn quickly. */
    private val coverClient: OkHttpClient by lazy { okHttpClient.newBuilder().callTimeout(COVER_TIMEOUT_SECONDS, TimeUnit.SECONDS).build() }

    override suspend fun getSongs(): AppResult<List<SongDto>> {
        if (!settings.isEnabled) return AppResult.Success(emptyList())
        val url = BASE.newBuilder().addPathSegment("tracks")
            .apply { TRACK_IDS.forEach { addQueryParameter("id", it.toString()) } }
            .build()
        return try {
            val request = Request.Builder().url(url).header("Accept", "application/json").build()
            okHttpClient.newCall(request).await().use { response ->
                if (response.isSuccessful) {
                    AppResult.Success(withWorkingCovers(decodeTracks(response.body.string())))
                } else {
                    logger.warn(LogCategory.Network, "audius.tracks failed: HTTP ${response.code}")
                    AppResult.Failure(if (response.code == 429) AppError.RateLimited else response.code.toAppError())
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val error = e.toAppError()
            logger.warn(LogCategory.Network, "audius.tracks failed: $error", e)
            AppResult.Failure(error)
        }
    }

    /** Each song with the first of its cover addresses that answers. */
    private suspend fun withWorkingCovers(tracks: List<AudiusTrack>): List<SongDto> = coroutineScope {
        tracks.map { track ->
            async {
                val urls = track.coverUrls()
                track.toSongDto()?.copy(artworkUrl = urls.firstOrNull { answers(it) } ?: urls.firstOrNull())
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun answers(url: String): Boolean = try {
        coverClient.newCall(Request.Builder().url(url).head().build()).await().use { it.isSuccessful }
    } catch (e: IOException) {
        false
    }

    /** Audius redirects this address to a server that has the file, so it never goes stale. */
    override fun getStreamUrl(songId: String): AppResult<String> {
        val trackId = TRACK_IDS.firstOrNull { "$ID_PREFIX$it" == songId }
        if (!settings.isEnabled || trackId == null) return AppResult.Failure(AppError.NotFound)
        return AppResult.Success("${BASE}/tracks/$trackId/stream")
    }

    internal companion object {
        private val BASE = "https://api.audius.co/v1".toHttpUrl()
        private val JSON = Json { ignoreUnknownKeys = true }
        const val ID_PREFIX = "${CatalogRef.AUDIUS}:"

        /** Test songs: originals on verified accounts. Ownership is not proven; confirm it before a public release. */
        val TRACK_IDS: List<Long> = listOf(
            632275653, // C Y G N - Morning Star (Chillhop Music)
            107829, // RUSS - Freed Up
            438895, // Mike Shinoda - Uproar
            86233802, // sammie zonana - Honey
            336937, // Alan Gogoll - Owl's Friend
            1795211897, // JVR Rams - Spice of India
        )

        private const val COVER_TIMEOUT_SECONDS = 3L

        /** The picked tracks of a response, in the order of [TRACK_IDS]. */
        fun decodeTracks(body: String): List<AudiusTrack> {
            val byId = JSON.decodeFromString<AudiusResponse>(body).data.associateBy { it.trackId }
            return TRACK_IDS.mapNotNull { byId[it] }
        }

        /**
         * The cover on its main server, then on the servers that keep a copy. These are many
         * independent hosts, so there is no fixed one to check for; https is required.
         */
        fun AudiusTrack.coverUrls(): List<String> {
            val main = artwork?.medium?.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return emptyList()
            val copies = artwork.mirrors.mapNotNull { it.toHttpUrlOrNull() }.filter { it.isHttps }
                .map { main.newBuilder().host(it.host).port(it.port).build() }
            return (listOf(main) + copies).map { it.toString() }.distinct()
        }

        /** Null for songs that are paid, hidden, removed or reserved for other apps. */
        fun AudiusTrack.toSongDto(): SongDto? {
            val id = trackId ?: return null
            val name = title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val artist = user?.name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (!isStreamable || !isAvailable || isGated || isUnlisted || isDeleted || !allowedApiKeys.isNullOrEmpty()) return null
            return SongDto(
                id = "$ID_PREFIX$id",
                title = name,
                artworkUrl = coverUrls().firstOrNull(),
                durationMs = durationSeconds * 1_000,
                externalUrl = permalink?.takeIf { it.startsWith("/") }?.let { "https://audius.co$it" },
                catalogProvider = CatalogRef.AUDIUS,
                catalogExternalId = id.toString(),
                songArtists = listOf(SongArtistDto(position = 1, artist = ArtistDto(id = "audius-artist:${user.id ?: id}", name = artist))),
                genre = genre?.takeIf { it.isNotBlank() },
            )
        }
    }
}

@Serializable
internal data class AudiusResponse(val data: List<AudiusTrack> = emptyList())

@Serializable
internal data class AudiusTrack(
    @SerialName("track_id") val trackId: Long? = null,
    val title: String? = null,
    val genre: String? = null,
    @SerialName("duration") val durationSeconds: Long = 0,
    val permalink: String? = null,
    val artwork: AudiusArtwork? = null,
    val user: AudiusUser? = null,
    @SerialName("is_streamable") val isStreamable: Boolean = false,
    @SerialName("is_available") val isAvailable: Boolean = true,
    @SerialName("is_stream_gated") val isGated: Boolean = false,
    @SerialName("is_unlisted") val isUnlisted: Boolean = false,
    @SerialName("is_delete") val isDeleted: Boolean = false,
    /** Set when the artist lets only certain apps play the song. */
    @SerialName("allowed_api_keys") val allowedApiKeys: List<String>? = null,
)

@Serializable
internal data class AudiusArtwork(
    @SerialName("480x480") val medium: String? = null,
    /** Other servers with the same files, e.g. "https://node.example". */
    val mirrors: List<String> = emptyList(),
)

@Serializable
internal data class AudiusUser(val id: String? = null, val name: String? = null)
