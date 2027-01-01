package com.yourcompany.musicsocial.core.domain.repository

import com.yourcompany.musicsocial.core.domain.model.ArtistDetail
import com.yourcompany.musicsocial.core.domain.model.ArtistProfile
import com.yourcompany.musicsocial.core.domain.model.ChartGenre
import com.yourcompany.musicsocial.core.domain.model.Mix
import com.yourcompany.musicsocial.core.domain.model.MixDetail
import com.yourcompany.musicsocial.core.domain.model.SimilarSongs
import com.yourcompany.musicsocial.core.domain.model.Page
import com.yourcompany.musicsocial.core.domain.model.PageRequest
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.result.AppResult

interface MusicRepository {
    /** Returns the song, preferring the local cache and falling back to the backend. */
    suspend fun getSong(songId: String): AppResult<Song>

    suspend fun searchSongs(query: String, page: PageRequest): AppResult<Page<Song>>

    /**
     * Address of the audio for [songId]: a 30-second preview, or the whole song when
     * [Song.isFullLength]. Never stored: the audio may be streamed but not saved or cached.
     */
    suspend fun getPreviewUrl(songId: String): AppResult<String>

    /** Hand-picked songs that play in full. Empty when the build has them switched off. */
    suspend fun getFullSongs(): AppResult<List<Song>>

    /** Most played songs in India right now, in chart order (at most [limit]). */
    suspend fun getTopSongs(limit: Int): AppResult<List<Song>>

    /** Top songs of one genre in India, in chart order (at most [limit]). */
    suspend fun getGenreChart(genre: ChartGenre, limit: Int): AppResult<List<Song>>

    /** The lead artists of the current India chart, in chart order, without duplicates. */
    suspend fun getTopArtists(limit: Int): AppResult<List<ArtistProfile>>

    /** [artistId] as found in [ArtistProfile.id] or [com.yourcompany.musicsocial.core.domain.model.Artist.id]. */
    suspend fun getArtist(artistId: String): AppResult<ArtistDetail>

    /** Songs like [song] (same genre, same artist), without [song] itself; at most [limit]. */
    suspend fun getSimilarSongs(song: Song, limit: Int): AppResult<SimilarSongs>

    /** The themed mixes for Home, in display order. */
    suspend fun getMixes(): AppResult<List<Mix>>

    /** One mix and its songs (at most [limit]). */
    suspend fun getMix(mixId: String, limit: Int): AppResult<MixDetail>
}
