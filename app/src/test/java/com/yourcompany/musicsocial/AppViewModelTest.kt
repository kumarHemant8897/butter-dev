package com.yourcompany.musicsocial

import com.yourcompany.musicsocial.core.testing.fake.FakeChatRepository
import com.yourcompany.musicsocial.core.testing.fake.FakeMessageOutbox
import com.yourcompany.musicsocial.core.testing.fake.FakeNetworkMonitor
import com.yourcompany.musicsocial.core.testing.fake.FakeWelcomeState
import app.cash.turbine.test
import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.model.LibraryKind
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.model.UserProfile
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.testing.MainDispatcherRule
import com.yourcompany.musicsocial.core.testing.fake.FakeAuthRepository
import com.yourcompany.musicsocial.core.testing.fake.FakeDailySongRepository
import com.yourcompany.musicsocial.core.testing.fake.FakeLibraryRepository
import com.yourcompany.musicsocial.core.testing.fake.FakePlaybackController
import com.yourcompany.musicsocial.core.testing.fake.FakeUserRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val auth = FakeAuthRepository(AuthState.SignedIn("me", null))
    private val users = FakeUserRepository(meId = "me", initialProfiles = listOf(UserProfile("u2", "luna", "Luna", null, null, 0, 0)))
    private val library = FakeLibraryRepository(meId = "me")
    private val daily = FakeDailySongRepository()
    private val playback = FakePlaybackController()
    private val chats = FakeChatRepository(meId = "me")
    private val outbox = FakeMessageOutbox(chats)
    private val welcome = FakeWelcomeState()
    private val network = FakeNetworkMonitor()
    private val viewModel by lazy { AppViewModel(auth, users, library, daily, playback, outbox, welcome, network) }
    private val song = Song("itunes:1", "Song", emptyList(), null, null, 0, null, null, null)

    @Test
    fun `nothing of an account is left behind when it signs out`() = runTest {
        viewModel
        playback.play(listOf(song), 0)
        library.add(LibraryKind.LIKED, song)
        daily.pick(song)

        auth.emit(AuthState.SignedOut)

        assertEquals(1, playback.stopCount)
        assertNull(playback.state.value.song)
        assertTrue(playback.recentlyPlayed.value.isEmpty())
        assertTrue(library.mySongIds.value.values.all { it.isEmpty() })
        assertNull(daily.myPickId.value)
    }

    @Test
    fun `a waiting message goes out when the connection returns`() = runTest {
        network.setOnline(false)
        chats.failWith = AppError.Network.Unavailable
        viewModel
        outbox.send("c1", "hello", "client-1")
        assertTrue(chats.sent.isEmpty())

        chats.failWith = null
        network.setOnline(true)

        assertEquals(1, chats.sent.size)
        assertTrue(outbox.rows.value.isEmpty())
    }

    @Test
    fun `unsent messages do not stay on the phone after signing out`() = runTest {
        chats.failWith = AppError.Network.Unavailable
        viewModel
        outbox.send("c1", "private", "client-1")

        auth.emit(AuthState.SignedOut)

        assertTrue(outbox.rows.value.isEmpty())
    }

    @Test
    fun `a new account sees the welcome screen once, and can go straight to finding friends`() = runTest {
        welcome.setPending(true)
        viewModel.gate.test {
            assertEquals(AppGate.WELCOME, expectMostRecentItem())
            viewModel.onWelcomeDone(findFriends = true)
            assertEquals(AppGate.MAIN, expectMostRecentItem())
        }
        assertTrue(viewModel.openPeopleSearch.value)
        viewModel.onPeopleSearchOpened()
        assertEquals(false, viewModel.openPeopleSearch.value)
    }

    @Test
    fun `reloading the session of the same account keeps the music playing`() {
        viewModel
        playback.play(listOf(song), 0)

        auth.emit(AuthState.Initializing)
        auth.emit(AuthState.SignedIn("me", null))
        assertEquals(0, playback.stopCount)

        auth.emit(AuthState.Initializing)
        auth.emit(AuthState.SignedIn("someone-else", null))
        assertEquals(1, playback.stopCount)
    }

    @Test
    fun `starting up already signed in does not stop anything`() {
        viewModel
        assertEquals(0, playback.stopCount)
    }

    @Test
    fun `an invite opens the profile, after signing in when needed`() {
        auth.emit(AuthState.SignedOut)
        viewModel.onLink("butter://u/luna")
        assertNull(viewModel.openProfile.value)

        auth.emit(AuthState.SignedIn("me", null))
        assertEquals("u2", viewModel.openProfile.value)

        viewModel.onProfileOpened()
        assertNull(viewModel.openProfile.value)
    }

    @Test
    fun `an invite to nobody says so`() {
        viewModel.onLink("butter://u/nobody")
        assertEquals(LinkProblem.PERSON_NOT_FOUND, viewModel.linkProblem.value)
    }

    @Test
    fun `the reset link leads to a new password and then into the app`() = runTest {
        auth.emit(AuthState.SignedOut)
        viewModel.gate.test {
            viewModel.onLink("butter://reset-password?code=abc")
            assertEquals(AppGate.NEW_PASSWORD, expectMostRecentItem())
            auth.updatePassword("a-better-secret")
            assertEquals(AppGate.MAIN, expectMostRecentItem())
        }
    }

    @Test
    fun `a reset link that starts the app waits for the session to be restored`() {
        auth.emit(AuthState.Initializing)
        viewModel.onLink("butter://reset-password?code=abc")
        assertEquals(false, auth.isRecoveringPassword.value)

        auth.emit(AuthState.SignedOut)
        assertTrue(auth.isRecoveringPassword.value)
    }

    @Test
    fun `an old or broken reset link explains itself`() {
        viewModel.onLink("butter://reset-password?error_code=otp_expired")
        assertEquals(LinkProblem.RESET_EXPIRED, viewModel.linkProblem.value)
        viewModel.onLinkProblemShown()

        auth.passwordResult = AppResult.Failure(AppError.Network.Unavailable)
        viewModel.onLink("butter://reset-password?code=abc")
        assertEquals(LinkProblem.FAILED, viewModel.linkProblem.value)
    }
}
