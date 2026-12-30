package com.yourcompany.musicsocial.feature.home.presentation.viewmodel

import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.model.DailySong
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.model.StoryViewer
import com.yourcompany.musicsocial.core.domain.model.UserProfile
import com.yourcompany.musicsocial.core.domain.model.UserSummary
import com.yourcompany.musicsocial.core.domain.playback.PlaybackState
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.testing.MainDispatcherRule
import com.yourcompany.musicsocial.core.testing.fake.FakeAuthRepository
import com.yourcompany.musicsocial.core.testing.fake.FakeDailySongRepository
import com.yourcompany.musicsocial.core.testing.fake.FakePlaybackController
import com.yourcompany.musicsocial.core.testing.fake.FakeUserRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class StoriesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val me = UserSummary("me", "ada", "Ada", null)
    private val daily = FakeDailySongRepository(me)
    private val playback = FakePlaybackController()

    private fun song(id: String) = Song("itunes:$id", "Song $id", emptyList(), null, null, 0, null, null, null)
    private fun story(user: String, seen: Boolean = false) =
        DailySong(UserSummary(user, user, user, null), song(user.drop(1)), Instant.EPOCH, isSeen = seen)

    private fun viewModel() = StoriesViewModel(
        FakeAuthRepository(AuthState.SignedIn("me", null)),
        FakeUserRepository(meId = "me", initialProfiles = listOf(UserProfile("me", "ada", "Ada", null, null, 0, 0))),
        daily,
        playback,
    )

    private fun StoriesViewModel.friends() = uiState.value.friends.map { it.user.id }

    @Test
    fun `my story is apart and friends' unseen stories come first`() = runTest {
        daily.pick(song("9"))
        daily.others = listOf(story("u1", seen = true), story("u2"), story("u3"))
        val viewModel = viewModel()

        assertEquals("itunes:9", viewModel.uiState.value.mine?.song?.id)
        assertEquals(me, viewModel.uiState.value.me)
        assertEquals(listOf("u2", "u3", "u1"), viewModel.friends())
    }

    @Test
    fun `watching plays the song, tells the owner once and only moves on when tapped`() {
        daily.others = listOf(story("u1"), story("u2"))
        val viewModel = viewModel()

        viewModel.onOpenFriend("u1")
        assertEquals(listOf(song("1")) to 0, playback.playRequests.last())
        viewModel.onTimeUp()
        viewModel.onHold(true)
        viewModel.onHold(false)
        assertEquals("u1", viewModel.uiState.value.player?.story?.user?.id)
        assertFalse(viewModel.uiState.value.player!!.isRunning)
        assertFalse(playback.state.value.isPlaying)
        assertEquals(0, playback.toggleCount)
        viewModel.onNext()
        assertEquals("u2", viewModel.uiState.value.player?.story?.user?.id)
        viewModel.onPrevious()
        assertEquals("u1", viewModel.uiState.value.player?.story?.user?.id)
        viewModel.onNext()
        viewModel.onNext()

        assertNull(viewModel.uiState.value.player)
        assertFalse(playback.state.value.isPlaying)
        assertEquals(listOf("u1", "u2"), daily.seen)
        assertTrue(viewModel.uiState.value.friends.all { it.isSeen })
    }

    @Test
    fun `holding stops time and sound, and loading makes the time wait`() {
        daily.others = listOf(story("u1"))
        val viewModel = viewModel()
        viewModel.onOpenFriend("u1")
        assertTrue(viewModel.uiState.value.player!!.isRunning)

        viewModel.onHold(true)
        assertFalse(viewModel.uiState.value.player!!.isRunning)
        assertFalse(playback.state.value.isPlaying)
        viewModel.onHold(false)
        assertEquals(1, playback.toggleCount)

        playback.setState(PlaybackState(song = song("1"), status = PlaybackState.Status.LOADING))
        assertFalse(viewModel.uiState.value.player!!.isRunning)
        playback.setState(PlaybackState(song = song("1"), status = PlaybackState.Status.PLAYING))
        assertTrue(viewModel.uiState.value.player!!.isRunning)
    }

    @Test
    fun `my story shows who watched it, does not count me, and can be removed`() = runTest {
        daily.pick(song("9"))
        daily.viewers = listOf(StoryViewer(UserSummary("u2", "luna", "Luna", null), Instant.EPOCH))
        val viewModel = viewModel()

        viewModel.onOpenMine()
        viewModel.onOpenViewers()
        val player = viewModel.uiState.value.player!!
        assertEquals(listOf("u2"), player.viewers?.map { it.user.id })
        assertFalse(player.isRunning)
        assertTrue(daily.seen.isEmpty())

        daily.failWith = AppError.Network.Unavailable
        viewModel.onRemoveMine()
        assertEquals(AppError.Network.Unavailable, viewModel.uiState.value.player?.error)
        daily.failWith = null
        viewModel.onRemoveMine()
        assertNull(viewModel.uiState.value.player)
        assertNull(viewModel.uiState.value.mine)
    }

    @Test
    fun `a failed refresh keeps the stories`() {
        daily.others = listOf(story("u1"))
        val viewModel = viewModel()
        daily.failWith = AppError.Network.Unavailable

        viewModel.refresh()

        assertEquals(listOf("u1"), viewModel.friends())
    }
}
