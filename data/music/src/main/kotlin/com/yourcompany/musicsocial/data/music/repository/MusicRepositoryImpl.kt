package com.yourcompany.musicsocial.data.music.repository

import com.yourcompany.musicsocial.core.common.logging.AppLogger
import com.yourcompany.musicsocial.core.common.logging.LogCategory
import com.yourcompany.musicsocial.core.database.dao.SongDao
import com.yourcompany.musicsocial.core.database.entity.CachedSongEntity
import com.yourcompany.musicsocial.core.domain.model.ArtistDetail
import com.yourcompany.musicsocial.core.domain.model.ArtistProfile
import com.yourcompany.musicsocial.core.domain.model.ChartGenre
import com.yourcompany.musicsocial.core.domain.model.Page
import com.yourcompany.musicsocial.core.domain.model.PageRequest
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.repository.MusicRepository
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.result.map
import com.yourcompany.musicsocial.core.domain.model.Mix
import com.yourcompany.musicsocial.core.domain.model.MixDetail
import com.yourcompany.musicsocial.core.domain.model.SimilarSongs
import com.yourcompany.musicsocial.data.music.datasource.AudiusSongDataSource
import com.yourcompany.musicsocial.data.music.datasource.FullSongDataSource
import com.yourcompany.musicsocial.data.music.datasource.ItunesGenres
import com.yourcompany.musicsocial.data.music.datasource.MixRemoteDataSource
import com.yourcompany.musicsocial.data.music.datasource.MusicRemoteDataSource
import com.yourcompany.musicsocial.data.music.mapper.toDomain
import com.yourcompany.musicsocial.data.music.mapper.toEntity
import com.yourcompany.musicsocial.data.music.mapper.toSong
import java.time.Clock
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/**
 * Cache policy for catalogue songs (metadata changes rarely):
 * 1. Fresh cache hit (younger than [CACHE_TTL]) -> return it, no network request.
 * 2. Otherwise fetch remotely and update the cache.
 * 3. If the fetch fails for a network reason and a stale copy exists -> return the stale copy,
 *    so previously seen songs keep working offline.
 */
@Singleton
internal class MusicRepositoryImpl @Inject constructor(
    private val remote: MusicRemoteDataSource,
    private val mixRemote: MixRemoteDataSource,
    private val fullSongRemote: FullSongDataSource,
    private val songDao: SongDao,
    private val clock: Clock,
    private val logger: AppLogger,
) : MusicRepository {

    override suspend fun getSong(songId: String): AppResult<Song> {
        val cached = readCache(songId)
        if (cached != null && cached.isFresh()) return AppResult.Success(cached.toDomain())

        return when (val remoteResult = remote.getSong(songId)) {
            is AppResult.Success -> {
                val song = remoteResult.data.toDomain()
                writeCache(listOf(song))
                AppResult.Success(song)
            }
            is AppResult.Failure ->
                if (cached != null && remoteResult.error is AppError.Network) {
                    AppResult.Success(cached.toDomain())
                } else {
                    remoteResult
                }
        }
    }

    override suspend fun searchSongs(query: String, page: PageRequest): AppResult<Page<Song>> {
        val trimmed = query.trim()
        if (trimmed.length < MIN_QUERY_LENGTH) return AppResult.Success(Page(emptyList(), nextCursor = null))

        val offset = page.cursor?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val key = SearchKey(trimmed.lowercase(), offset, page.limit)
        searches[key]?.let { (fetchedAt, cached) -> if (isRecent(fetchedAt)) return AppResult.Success(cached) }
        return remote.searchSongs(trimmed, offset, page.limit).map { dtos ->
            val songs = dtos.map { it.toDomain() }
            writeCache(songs)
            val reachedEnd = songs.size < page.limit || offset + songs.size >= MAX_SEARCH_RESULTS
            Page(songs, nextCursor = if (reachedEnd) null else (offset + songs.size).toString()).also {
                if (searches.size >= SEARCH_CACHE_MAX) searches.clear()
                searches[key] = clock.millis() to it
            }
        }
    }

    private data class SearchKey(val query: String, val offset: Int, val limit: Int)

    /** Recent searches, so typing back to the same words does not use up the provider's rate limit. */
    private val searches = ConcurrentHashMap<SearchKey, Pair<Long, Page<Song>>>()

    /**
     * Preview addresses by song id. Kept in memory only and for a short time: the audio itself is
     * always streamed and never saved. Songs from chats and playlists would otherwise cost one
     * provider request per play.
     */
    private val previewUrls = ConcurrentHashMap<String, Pair<Long, String>>()

    override suspend fun getPreviewUrl(songId: String): AppResult<String> {
        if (songId.startsWith(AudiusSongDataSource.ID_PREFIX)) return fullSongRemote.getStreamUrl(songId)
        previewUrls[songId]?.let { (fetchedAt, url) -> if (isRecent(fetchedAt)) return AppResult.Success(url) }
        return remote.getPreviewUrl(songId).map { url -> url.also { rememberPreviewUrl(songId, it) } }
    }

    private fun rememberPreviewUrl(songId: String, url: String) {
        if (previewUrls.size >= PREVIEW_CACHE_MAX) previewUrls.clear()
        previewUrls[songId] = clock.millis() to url
    }

    private fun isRecent(fetchedAt: Long): Boolean = clock.millis() - fetchedAt < CHART_TTL.toMillis()

    @Volatile private var fullSongs: Pair<Long, List<Song>>? = null

    override suspend fun getFullSongs(): AppResult<List<Song>> {
        fullSongs?.let { (fetchedAt, songs) -> if (isRecent(fetchedAt)) return AppResult.Success(songs) }
        return fullSongRemote.getSongs().map { dtos ->
            dtos.map { it.toDomain() }.also { if (it.isNotEmpty()) fullSongs = clock.millis() to it }
        }.orOlder(fullSongs?.second)
    }

    /** Last chart and when it was fetched. Home and Discover share it, and it keeps under the provider's rate limit. */
    @Volatile private var chart: Pair<Long, List<Song>>? = null

    /** Home, Discover and the artists row ask for the chart at the same moment; only one download runs. */
    private val chartMutex = Mutex()

    override suspend fun getTopSongs(limit: Int): AppResult<List<Song>> {
        freshChart(limit)?.let { return AppResult.Success(it) }
        return chartMutex.withLock {
            // Another caller may have downloaded it while this one waited.
            freshChart(limit)?.let { return@withLock AppResult.Success(it) }
            remote.getTopSongs(limit).map { dtos ->
                val songs = dtos.map { it.toDomain() }
                writeCache(songs)
                if (songs.isNotEmpty()) chart = clock.millis() to songs
                songs
            }.orOlder(chart?.second?.take(limit))
        }
    }

    /** An older chart is better than an error, for example when the provider's rate limit is reached. */
    private fun AppResult<List<Song>>.orOlder(older: List<Song>?): AppResult<List<Song>> =
        if (this is AppResult.Failure && !older.isNullOrEmpty()) AppResult.Success(older) else this

    private fun freshChart(limit: Int): List<Song>? = chart?.let { (fetchedAt, songs) ->
        if (clock.millis() - fetchedAt < CHART_TTL.toMillis() && songs.size >= limit) songs.take(limit) else null
    }

    /** Genre charts by provider genre id, with fetch time. Same TTL as the main chart. */
    private val genreCharts = ConcurrentHashMap<String, Pair<Long, List<Song>>>()

    override suspend fun getGenreChart(genre: ChartGenre, limit: Int): AppResult<List<Song>> = genreChart(genre.id, limit)

    /** Every chart is 25 songs; asking for all of them lets one download serve every caller. */
    private suspend fun genreChart(genreId: String, limit: Int): AppResult<List<Song>> {
        genreCharts[genreId]?.let { (fetchedAt, songs) ->
            if (clock.millis() - fetchedAt < CHART_TTL.toMillis()) return AppResult.Success(songs.take(limit))
        }
        return remote.getGenreChart(genreId, GENRE_CHART_SIZE).map { dtos ->
            val songs = dtos.map { it.toDomain() }
            writeCache(songs)
            if (songs.isNotEmpty()) genreCharts[genreId] = clock.millis() to songs
            songs.take(limit)
        }.orOlder(genreCharts[genreId]?.second?.take(limit))
    }

    // ---- similar songs ---------------------------------------------------------------------------

    /** Results by song id: the Player asks again each time it is opened, and songs repeat. */
    private val similarCache = ConcurrentHashMap<String, Pair<Long, SimilarSongs>>()

    /**
     * The India chart of the song's genre, with a few of the artist's popular songs mixed in
     * (one after every [GENRE_RUN] chart songs). Songs from playlists or the library carry no genre
     * or real artist id, so those are looked up first. Fails only when neither source gave anything.
     */
    override suspend fun getSimilarSongs(song: Song, limit: Int): AppResult<SimilarSongs> {
        similarCache[song.id]?.let { (fetchedAt, cached) ->
            if (clock.millis() - fetchedAt < CHART_TTL.toMillis()) return AppResult.Success(cached.take(limit))
        }
        val known = if (song.genre == null || song.artists.firstOrNull()?.id?.startsWith(ARTIST_ID_PREFIX) != true) {
            (remote.getSong(song.id) as? AppResult.Success)?.data?.toDomain() ?: song
        } else {
            song
        }
        val genreId = ItunesGenres.idFor(known.genre)
        val artist = known.artists.firstOrNull()?.takeIf { it.id.startsWith(ARTIST_ID_PREFIX) }

        val (genreResult, artistResult) = coroutineScope {
            val genreSongs = async { genreId?.let { genreChart(it, GENRE_CHART_SIZE) } }
            val artistSongs = async { artist?.let { remote.getArtistWithSongs(it.id, ARTIST_SIMILAR_FETCH) } }
            genreSongs.await() to artistSongs.await()
        }

        val genreSongs = (genreResult as? AppResult.Success)?.data.orEmpty()
        val artistSongs = (artistResult as? AppResult.Success)?.data?.second.orEmpty().map { it.toDomain() }
        if (genreSongs.isEmpty() && artistSongs.isEmpty()) {
            val error = (genreResult as? AppResult.Failure)?.error ?: (artistResult as? AppResult.Failure)?.error
            return if (error != null) AppResult.Failure(error) else AppResult.Success(SimilarSongs(known.genre, null, emptyList()))
        }
        writeCache(artistSongs)

        val same = SongKey.of(known)
        // Charts file some devotional tracks and instrumentals under pop genres; they only fit
        // when the playing song is one of those too.
        val keepOffTheme = ItunesGenres.isOffTheme(known.title)
        val fromGenre = genreSongs.filterNot { SongKey.of(it) == same || (!keepOffTheme && ItunesGenres.isOffTheme(it.title)) }
        val fromArtist = artistSongs.filterNot { SongKey.of(it) == same }.take(ARTIST_SIMILAR_MAX)
        val mixed = buildList {
            val chart = fromGenre.iterator()
            val more = fromArtist.iterator()
            while (chart.hasNext() || more.hasNext()) {
                repeat(GENRE_RUN) { if (chart.hasNext()) add(chart.next()) }
                if (more.hasNext()) add(more.next())
            }
        }.distinctBy { SongKey.of(it) }.take(SIMILAR_MAX)

        val result = SimilarSongs(
            genre = known.genre.takeIf { fromGenre.isNotEmpty() },
            // iTunes names the whole credit ("Karan Aujla & MXRCI"); the songs come from the lead artist.
            artistName = artist?.name?.substringBefore(" & ")?.substringBefore(", ")?.trim()?.takeIf { fromArtist.isNotEmpty() },
            songs = mixed,
        )
        if (similarCache.size > SIMILAR_CACHE_MAX) similarCache.clear()
        similarCache[song.id] = clock.millis() to result
        return AppResult.Success(result.take(limit))
    }

    private fun SimilarSongs.take(limit: Int) = copy(songs = songs.take(limit))

    // ---- themed mixes ------------------------------------------------------------------------------

    @Volatile private var mixes: Pair<Long, List<Mix>>? = null

    override suspend fun getMixes(): AppResult<List<Mix>> {
        mixes?.let { (fetchedAt, cached) -> if (clock.millis() - fetchedAt < CHART_TTL.toMillis()) return AppResult.Success(cached) }
        return when (val rows = mixRemote.getMixes()) {
            is AppResult.Failure -> rows
            is AppResult.Success -> {
                // A missing cover is only cosmetic: the card falls back to its gradient.
                val covers = (mixRemote.getCoverSongs() as? AppResult.Success)?.data.orEmpty()
                    .sortedBy { it.position }
                    .groupBy { it.mixId }
                    .mapValues { (_, songs) -> songs.firstNotNullOfOrNull { it.artworkUrl } }
                val list = rows.data.map { Mix(it.id, it.title, it.tagline, covers[it.id]) }
                if (list.isNotEmpty()) mixes = clock.millis() to list
                AppResult.Success(list)
            }
        }
    }

    /**
     * The hand-picked songs in order, then the current India charts of the mix's fallback genres,
     * taken in turns so no single chart dominates. Chart songs repeat neither a hand-picked song nor
     * each other, and genres that rarely fit a mood (devotional, ringtones) are left out.
     */
    override suspend fun getMix(mixId: String, limit: Int): AppResult<MixDetail> {
        val mixResult = mixRemote.getMix(mixId)
        val row = when (mixResult) {
            is AppResult.Failure -> return mixResult
            is AppResult.Success -> mixResult.data ?: return AppResult.Failure(AppError.NotFound)
        }
        val picked = when (val songs = mixRemote.getSongs(mixId)) {
            is AppResult.Failure -> return songs
            is AppResult.Success -> songs.data.map { it.toSong() }
        }
        val charts = coroutineScope {
            row.fallbackGenreIds.take(MAX_FALLBACK_GENRES).map { id -> async { genreChart(id, GENRE_CHART_SIZE) } }.map { it.await() }
        }.mapNotNull { (it as? AppResult.Success)?.data }
            .map { songs -> songs.filter { ItunesGenres.fitsMix(it.title, it.genre) } }

        val seen = picked.mapTo(HashSet()) { SongKey.of(it) }
        val topUp = buildList {
            val iterators = charts.map { it.iterator() }
            while (iterators.any { it.hasNext() }) {
                iterators.forEach { iterator ->
                    while (iterator.hasNext()) {
                        val next = iterator.next()
                        if (seen.add(SongKey.of(next))) {
                            add(next)
                            break
                        }
                    }
                }
            }
        }
        val mix = Mix(row.id, row.title, row.tagline, picked.firstNotNullOfOrNull { it.artworkUrl })
        return AppResult.Success(MixDetail(mix, (picked + topUp).take(limit)))
    }

    /** Same song in another release (single, album, film soundtrack): same title start and lead artist. */
    private data class SongKey(val title: String, val artist: String) {
        companion object {
            fun of(song: Song) = SongKey(
                title = song.title.substringBefore(" (").substringBefore(" - ").trim().lowercase(),
                artist = song.artists.firstOrNull()?.name?.substringBefore(",")?.substringBefore(" & ")?.trim()?.lowercase().orEmpty(),
            )
        }
    }

    @Volatile private var topArtists: Pair<Long, List<ArtistProfile>>? = null

    /**
     * The chart's lead artists in rank order. The catalogue has no artist photos, so each artist is
     * shown with the art of their highest-ranked chart song.
     */
    override suspend fun getTopArtists(limit: Int): AppResult<List<ArtistProfile>> {
        topArtists?.let { (fetchedAt, artists) ->
            if (clock.millis() - fetchedAt < CHART_TTL.toMillis() && artists.size >= limit) return AppResult.Success(artists.take(limit))
        }
        return when (val chartResult = getTopSongs(CHART_FOR_ARTISTS)) {
            is AppResult.Failure -> chartResult
            is AppResult.Success -> {
                val leads = chartResult.data
                    .mapNotNull { song -> song.artists.firstOrNull()?.let { it to song.artworkUrl } }
                    .distinctBy { (artist, _) -> artist.id }
                    .take(limit)
                val artByArtist = leads.associate { (artist, art) -> artist.id to art }
                val nameByArtist = leads.associate { (artist, _) -> artist.id to artist.name }
                remote.getArtists(leads.map { it.first.id }).map { infos ->
                    val infoById = infos.associateBy { it.id }
                    // Keep chart order; if the lookup misses an artist, the name from the chart is enough.
                    val artists = leads.map { (artist, _) ->
                        val info = infoById[artist.id]
                        ArtistProfile(
                            id = artist.id,
                            name = info?.name ?: nameByArtist.getValue(artist.id),
                            genre = info?.genre,
                            imageUrl = artByArtist[artist.id],
                        )
                    }
                    if (artists.isNotEmpty()) topArtists = clock.millis() to artists
                    artists
                }
            }
        }
    }

    private val artistPages = ConcurrentHashMap<String, Pair<Long, ArtistDetail>>()

    override suspend fun getArtist(artistId: String): AppResult<ArtistDetail> {
        artistPages[artistId]?.let { (fetchedAt, page) -> if (isRecent(fetchedAt)) return AppResult.Success(page) }
        return fetchArtist(artistId).map { page ->
            if (artistPages.size >= ARTIST_CACHE_MAX) artistPages.clear()
            artistPages[artistId] = clock.millis() to page
            page
        }
    }

    private suspend fun fetchArtist(artistId: String): AppResult<ArtistDetail> =
        remote.getArtistWithSongs(artistId, ARTIST_SONG_LIMIT).map { (info, dtos) ->
            val songs = dtos.map { it.toDomain() }
            writeCache(songs)
            ArtistDetail(
                artist = ArtistProfile(
                    id = info.id,
                    name = info.name,
                    genre = info.genre,
                    imageUrl = songs.firstNotNullOfOrNull { it.artworkUrl },
                ),
                songs = songs,
            )
        }

    private fun CachedSongEntity.isFresh(): Boolean =
        clock.millis() - cachedAtEpochMs < CACHE_TTL.toMillis()

    /** A broken cache must never break the feature: failures are logged and treated as a miss. */
    private suspend fun readCache(songId: String): CachedSongEntity? = try {
        songDao.getById(songId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(LogCategory.Database, "Reading song cache failed", e)
        null
    }

    private suspend fun writeCache(songs: List<Song>) {
        if (songs.isEmpty()) return
        songs.forEach { song -> song.previewUrl?.let { rememberPreviewUrl(song.id, it) } }
        try {
            val now = clock.millis()
            songDao.upsert(songs.map { it.toEntity(cachedAtEpochMs = now) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(LogCategory.Database, "Writing song cache failed", e)
        }
    }

    companion object {
        val CACHE_TTL: Duration = Duration.ofHours(24)
        val CHART_TTL: Duration = Duration.ofMinutes(30)
        const val MIN_QUERY_LENGTH = 2
        const val MAX_SEARCH_RESULTS = 200
        const val CHART_FOR_ARTISTS = 25
        const val ARTIST_SONG_LIMIT = 50

        /** The genre chart feed has 25 songs. */
        const val GENRE_CHART_SIZE = 25
        private const val ARTIST_ID_PREFIX = "itunes-artist:"

        /** Similar songs: chart songs in runs of [GENRE_RUN], then one by the same artist, at most [ARTIST_SIMILAR_MAX] of those. */
        const val GENRE_RUN = 3
        const val ARTIST_SIMILAR_MAX = 5
        private const val ARTIST_SIMILAR_FETCH = 12
        const val SIMILAR_MAX = 25
        private const val SIMILAR_CACHE_MAX = 60
        private const val SEARCH_CACHE_MAX = 60
        private const val ARTIST_CACHE_MAX = 30
        private const val PREVIEW_CACHE_MAX = 1_000
        private const val MAX_FALLBACK_GENRES = 3
    }
}
