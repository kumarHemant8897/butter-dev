package com.yourcompany.musicsocial.data.music.datasource

import com.yourcompany.musicsocial.core.domain.playback.FullSongSettings
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class AudiusSongDataSourceTest {

    private val first = AudiusSongDataSource.TRACK_IDS[0]
    private val second = AudiusSongDataSource.TRACK_IDS[1]
    private val client = mockk<OkHttpClient>()

    private fun source(enabled: Boolean) = AudiusSongDataSource(client, FullSongSettings(enabled), mockk(relaxed = true))

    private fun track(id: Long) =
        """{"track_id":$id,"title":" Song $id ","duration":173,"genre":"Lo-Fi","permalink":"/artist/song-$id","is_streamable":true,
            "is_available":true,"is_stream_gated":false,"is_unlisted":false,"is_delete":false,"allowed_api_keys":null,"play_count":3,
            "artwork":{"150x150":"https://node.example/s.jpg","480x480":"https://node.example/m.jpg"},
            "user":{"id":"abc","name":"Artist"}}"""

    private fun decode(vararg tracks: String) = with(AudiusSongDataSource) { decodeTracks("""{"data":[${tracks.joinToString(",")}]}""").mapNotNull { it.toSongDto() } }

    @Test
    fun `tracks map to songs in the hand-picked order`() {
        val songs = decode(track(second), track(first))

        assertEquals(listOf("audius:$first", "audius:$second"), songs.map { it.id })
        val song = songs.first()
        assertEquals("Song $first", song.title)
        assertEquals(173_000, song.durationMs)
        assertEquals("https://node.example/m.jpg", song.artworkUrl)
        assertEquals("https://audius.co/artist/song-$first", song.externalUrl)
        assertEquals("Artist", song.songArtists.single().artist.name)
        assertNull(song.previewUrl)
    }

    @Test
    fun `tracks that were not picked are ignored`() {
        assertEquals(emptyList<SongDto>(), decode(track(1)))
    }

    @Test
    fun `paid, hidden, removed and restricted tracks are left out`() {
        val blocked = listOf(
            AudiusTrack(isGated = true), AudiusTrack(isUnlisted = true), AudiusTrack(isDeleted = true),
            AudiusTrack(isAvailable = false), AudiusTrack(allowedApiKeys = listOf("other-app")),
        ).map { it.copy(trackId = first, title = "Song", user = AudiusUser("abc", "Artist"), isStreamable = true) }

        with(AudiusSongDataSource) {
            assertEquals(List(blocked.size) { null }, blocked.map { it.toSongDto() })
            assertNull(AudiusTrack(first, "Song", user = AudiusUser("abc", "Artist"), isStreamable = false).toSongDto())
        }
    }

    @Test
    fun `artwork must be https`() {
        val song = with(AudiusSongDataSource) {
            AudiusTrack(first, "Song", user = AudiusUser("abc", "Artist"), isStreamable = true, artwork = AudiusArtwork("http://node.example/m.jpg")).toSongDto()
        }

        assertNull(song?.artworkUrl)
    }

    @Test
    fun `covers list the main server first and then the https copies`() {
        val artwork = AudiusArtwork("https://main.example/content/a/480x480.jpg", listOf("https://main.example", "http://plain.example", "https://copy.example"))

        val urls = with(AudiusSongDataSource) { AudiusTrack(artwork = artwork).coverUrls() }

        assertEquals(listOf("https://main.example/content/a/480x480.jpg", "https://copy.example/content/a/480x480.jpg"), urls)
    }

    @Test
    fun `a cover server that is down is skipped`() = runTest {
        val body = """{"data":[${track(first).replace("\"480x480\"", "\"mirrors\":[\"https://copy.example\"],\"480x480\"")}]}"""
        val fakeServer = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            if (request.url.host == "node.example") throw IOException("down")
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body.toResponseBody()).build()
        }.build()

        val songs = AudiusSongDataSource(fakeServer, FullSongSettings(true), mockk(relaxed = true)).getSongs()

        assertEquals("https://copy.example/m.jpg", (songs as AppResult.Success).data.single().artworkUrl)
    }

    @Test
    fun `only picked songs have a stream address`() {
        assertEquals(AppResult.Success("https://api.audius.co/v1/tracks/$first/stream"), source(enabled = true).getStreamUrl("audius:$first"))
        assertEquals(AppResult.Failure(AppError.NotFound), source(enabled = true).getStreamUrl("audius:1"))
        assertEquals(AppResult.Failure(AppError.NotFound), source(enabled = true).getStreamUrl("itunes:$first"))
    }

    @Test
    fun `switched off means no songs, no audio and no request`() = runTest {
        assertEquals(AppResult.Success(emptyList<SongDto>()), source(enabled = false).getSongs())
        assertEquals(AppResult.Failure(AppError.NotFound), source(enabled = false).getStreamUrl("audius:$first"))
        verify(exactly = 0) { client.newCall(any()) }
    }
}
