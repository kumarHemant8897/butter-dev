package com.yourcompany.musicsocial.feature.chat.presentation.viewmodel

import com.yourcompany.musicsocial.core.domain.model.GroupInfo
import com.yourcompany.musicsocial.core.domain.model.UnsentMessage
import com.yourcompany.musicsocial.core.testing.fake.FakeMessageOutbox
import org.junit.Assert.assertNull
import androidx.lifecycle.SavedStateHandle
import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.model.DeliveryStatus
import com.yourcompany.musicsocial.core.domain.model.Message
import com.yourcompany.musicsocial.core.domain.model.MessageContent
import com.yourcompany.musicsocial.core.domain.model.OutgoingMessage
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.usecase.SendTextMessageUseCase
import com.yourcompany.musicsocial.core.testing.MainDispatcherRule
import com.yourcompany.musicsocial.core.testing.fake.FakeAuthRepository
import com.yourcompany.musicsocial.core.testing.fake.FakeChatRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ConversationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val clock = Clock.fixed(Instant.parse("2026-11-11T10:05:00Z"), ZoneOffset.UTC)
    private val chats = FakeChatRepository(meId = "me")
    private val outbox = FakeMessageOutbox(chats)

    private fun message(id: String, sender: String, body: String, at: String) =
        Message(id, "c1", sender, MessageContent.Text(body), Instant.parse(at), null, DeliveryStatus.SENT)

    private fun viewModel() = ConversationViewModel(
        SavedStateHandle(
            mapOf(
                ConversationViewModel.ARG_CONVERSATION_ID to "c1",
                ConversationViewModel.ARG_TITLE to "Luna Waves",
                ConversationViewModel.ARG_OTHER_USER_ID to "u2",
            ),
        ),
        FakeAuthRepository(AuthState.SignedIn("me", null)),
        chats,
        SendTextMessageUseCase(outbox),
        outbox,
        playback,
        clock,
    )

    private val playback = com.yourcompany.musicsocial.core.testing.fake.FakePlaybackController()

    private fun shared(id: String, songId: String, at: String) = Message(
        id, "c1", "u2",
        MessageContent.SharedSong(com.yourcompany.musicsocial.core.domain.model.Song(songId, "Song $songId", emptyList(), null, null, 0, null, null, null), null),
        Instant.parse(at), null, DeliveryStatus.SENT,
    )

    @Test
    fun `tapping a shared song plays the thread's shared songs from it, oldest first`() {
        chats.messages["c1"] = mutableListOf(
            shared("m1", "itunes:1", "2026-11-11T10:00:00Z"),
            message("m2", "me", "nice", "2026-11-11T10:01:00Z"),
            shared("m3", "itunes:2", "2026-11-11T10:02:00Z"),
        )
        val viewModel = viewModel()

        viewModel.onPlaySong("itunes:2")

        val (queue, start) = playback.playRequests.single()
        assertEquals(listOf("itunes:1", "itunes:2"), queue.map { it.id })
        assertEquals(1, start)

        viewModel.onPlaySong("itunes:2")
        assertEquals(1, playback.toggleCount)
    }

    @Test
    fun `history loads newest first, marks the thread read and knows whose messages are whose`() {
        chats.messages["c1"] = mutableListOf(
            message("m1", "u2", "hey", "2026-11-11T10:00:00Z"),
            message("m2", "me", "hi!", "2026-11-11T10:01:00Z"),
        )

        val viewModel = viewModel().apply { onVisible() }
        val state = viewModel.uiState.value

        assertEquals(listOf("m2", "m1"), state.messages.map { it.id })
        assertEquals(listOf(true, false), state.messages.map { it.isMine })
        assertEquals("Luna Waves", state.title)
        // Up to the newest message from the other person, in server time; repeated refreshes do not send it again.
        viewModel.refresh()
        assertEquals(listOf(Instant.parse("2026-11-11T10:00:00Z")), chats.markedReadUpTo)
    }

    @Test
    fun `nothing is marked read while the chat is not on screen`() = runTest {
        chats.messages["c1"] = mutableListOf(message("m1", "u2", "hey", "2026-11-11T10:00:00Z"))
        val viewModel = viewModel()
        chats.emitLive(message("m2", "u2", "you there?", "2026-11-11T10:01:00Z"))
        assertTrue(chats.markedRead.isEmpty())

        viewModel.onVisible()
        assertEquals(1, chats.markedRead.size)

        viewModel.onHidden()
        chats.emitLive(message("m3", "u2", "hello?", "2026-11-11T10:02:00Z"))
        assertEquals(1, chats.markedRead.size)
    }

    private fun history(count: Int) = (1..count).map {
        message("m%03d".format(it), "u2", "message $it", Instant.parse("2026-11-11T08:00:00Z").plusSeconds(it.toLong()).toString())
    }

    @Test
    fun `scrolling up loads older pages until the start of the chat`() {
        chats.messages["c1"] = history(120).toMutableList()
        val viewModel = viewModel()
        assertEquals(50, viewModel.uiState.value.messages.size)
        assertTrue(viewModel.uiState.value.hasOlder)

        viewModel.onLoadOlder()
        assertEquals(100, viewModel.uiState.value.messages.size)
        viewModel.onLoadOlder()

        val state = viewModel.uiState.value
        assertEquals((120 downTo 1).map { "m%03d".format(it) }, state.messages.map { it.id })
        assertFalse(state.hasOlder)
    }

    @Test
    fun `more than a page of new messages leaves no hole in the thread`() {
        val all = history(130)
        chats.messages["c1"] = all.take(20).toMutableList()
        val viewModel = viewModel()

        chats.messages["c1"] = all.toMutableList()
        viewModel.refresh()

        // Restarted at the newest page; scrolling up reaches everything in between.
        assertEquals(50, viewModel.uiState.value.messages.size)
        viewModel.onLoadOlder()
        viewModel.onLoadOlder()
        assertEquals(130, viewModel.uiState.value.messages.size)
    }

    @Test
    fun `reacting shows at once, replaces my earlier emoji and a second tap removes it`() {
        chats.messages["c1"] = mutableListOf(message("m1", "u2", "hey", "2026-11-11T10:00:00Z"))
        val viewModel = viewModel()
        fun emojis() = viewModel.uiState.value.messages.single().reactions.map { it.emoji }

        viewModel.onReact("m1", "🔥")
        viewModel.onReact("m1", "❤️")
        assertEquals(listOf("❤️"), emojis())
        viewModel.refresh()
        assertEquals(listOf("❤️"), emojis())

        viewModel.onReact("m1", "❤️")
        assertTrue(emojis().isEmpty())
        assertEquals(listOf("m1" to "🔥", "m1" to "❤️", "m1" to null), chats.reactionRequests)
    }

    @Test
    fun `a reaction the server refuses is taken back`() {
        chats.messages["c1"] = mutableListOf(message("m1", "u2", "hey", "2026-11-11T10:00:00Z"))
        val viewModel = viewModel()
        chats.failWith = AppError.Auth.Forbidden

        viewModel.onReact("m1", "🔥")

        assertTrue(viewModel.uiState.value.messages.single().reactions.isEmpty())
        assertEquals(AppError.Auth.Forbidden, viewModel.uiState.value.sendError)
    }

    @Test
    fun `an unsent message stays at the bottom even when the phone clock is behind`() {
        chats.messages["c1"] = mutableListOf(message("m1", "u2", "from the future", "2026-11-11T12:00:00Z"))
        val viewModel = viewModel()
        chats.failWith = AppError.Network.Unavailable
        viewModel.onDraftChange("hello")
        viewModel.onSend()
        chats.failWith = null
        viewModel.refresh()

        assertEquals(DeliveryStatus.QUEUED, viewModel.uiState.value.messages.first().status)
    }

    @Test
    fun `a live message from the other person appears once and is marked read`() = runTest {
        val viewModel = viewModel().apply { onVisible() }
        val live = message("m9", "u2", "you there?", "2026-11-11T10:04:00Z")

        chats.emitLive(live)
        chats.emitLive(live)

        assertEquals(listOf("m9"), viewModel.uiState.value.messages.map { it.id })
        assertEquals(listOf(live.sentAt), chats.markedReadUpTo)
    }

    @Test
    fun `sending clears the box and shows the stored message`() {
        val viewModel = viewModel()

        viewModel.onDraftChange("  this song is a vibe ")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals("", state.draft)
        assertEquals(listOf("c1" to OutgoingMessage.Text("this song is a vibe")), chats.sent)
        val bubble = state.messages.single()
        assertTrue(bubble.isMine)
        assertEquals(DeliveryStatus.SENT, bubble.status)
    }

    @Test
    fun `without a connection a message waits and goes out by itself later`() = runTest {
        val viewModel = viewModel()
        chats.failWith = AppError.Network.Unavailable

        viewModel.onDraftChange("hello")
        viewModel.onSend()
        assertEquals(DeliveryStatus.QUEUED, viewModel.uiState.value.messages.single().status)
        assertNull(viewModel.uiState.value.sendError)

        chats.failWith = null
        outbox.flush()

        assertEquals(DeliveryStatus.SENT, viewModel.uiState.value.messages.single().status)
        assertEquals(1, chats.sent.size)
    }

    @Test
    fun `a waiting message is still there after the chat was closed`() {
        chats.failWith = AppError.Network.Unavailable
        viewModel().apply { onDraftChange("hello"); onSend() }

        val bubble = viewModel().uiState.value.messages.single()

        assertEquals(MessageContent.Text("hello"), bubble.content)
        assertEquals(DeliveryStatus.QUEUED, bubble.status)
    }

    @Test
    fun `a refused message says so and a tap sends it again`() {
        val viewModel = viewModel()
        chats.failWith = AppError.Auth.Forbidden

        viewModel.onDraftChange("hello")
        viewModel.onSend()
        val failed = viewModel.uiState.value.messages.single()
        assertEquals(DeliveryStatus.FAILED, failed.status)
        assertEquals(AppError.Auth.Forbidden, viewModel.uiState.value.sendError)

        chats.failWith = null
        viewModel.onRetrySend(failed.id)

        val after = viewModel.uiState.value.messages.single()
        assertEquals(DeliveryStatus.SENT, after.status)
        assertEquals(1, chats.sent.size)
        assertNull(viewModel.uiState.value.sendError)
    }

    @Test
    fun `sending too fast keeps the message and says why`() {
        val viewModel = viewModel()
        chats.failWith = AppError.RateLimited

        viewModel.onDraftChange("hello")
        viewModel.onSend()

        assertEquals(DeliveryStatus.QUEUED, viewModel.uiState.value.messages.single().status)
        assertEquals(AppError.RateLimited, viewModel.uiState.value.sendError)
    }

    @Test
    fun `an unsent message can be deleted, and a late report does not bring it back`() {
        val viewModel = viewModel()
        chats.failWith = AppError.Network.Unavailable
        viewModel.onDraftChange("oops")
        viewModel.onSend()
        val stale = outbox.rows.value

        viewModel.onDiscard(viewModel.uiState.value.messages.single().id)
        assertTrue(outbox.rows.value.isEmpty())
        outbox.rows.value = stale

        assertTrue(viewModel.uiState.value.messages.isEmpty())
    }

    @Test
    fun `unsent messages of another chat are not shown`() {
        outbox.rows.value = listOf(UnsentMessage("x", "c2", "for someone else", clock.instant(), isRefused = false))
        assertTrue(viewModel().uiState.value.messages.isEmpty())
    }

    @Test
    fun `blank drafts are not sent`() {
        val viewModel = viewModel()

        viewModel.onDraftChange("   ")
        viewModel.onSend()

        assertTrue(chats.sent.isEmpty())
        assertTrue(viewModel.uiState.value.messages.isEmpty())
    }
}

class GroupChatTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val chats = FakeChatRepository(meId = "me")
    private val outbox = FakeMessageOutbox(chats)
    private val users = com.yourcompany.musicsocial.core.testing.fake.FakeUserRepository(meId = "me")
    private val auth = FakeAuthRepository(AuthState.SignedIn("me", null))
    private fun person(id: String, name: String) = com.yourcompany.musicsocial.core.domain.model.UserProfile(id, id, name, null, null, 0, 0)

    @Test
    fun `new group lists the people I am connected with once each and creates the group`() {
        users.followerLists["me"] = listOf(person("b", "Ben"), person("c", "Cara"))
        users.followingLists["me"] = listOf(person("b", "Ben"), person("a", "Asha"))
        val viewModel = NewGroupViewModel(SavedStateHandle(), auth, users, chats)
        assertEquals(listOf("Asha", "Ben", "Cara"), viewModel.uiState.value.people.map { it.displayName })

        viewModel.onTitleChange("  Weekend ")
        assertFalse(viewModel.uiState.value.canCreate)
        viewModel.onToggle("a")
        viewModel.onToggle("c")
        viewModel.onCreate()

        assertEquals(listOf("Weekend" to listOf("a", "c")), chats.createdGroups.map { it.first to it.second.sorted() })
        val opened = viewModel.uiState.value.created!!
        assertTrue(opened.isGroup)
        assertEquals("Weekend", opened.title)
    }

    @Test
    fun `a group conversation names senders and can be left`() {
        chats.members["g1"] = listOf(
            com.yourcompany.musicsocial.core.domain.model.UserSummary("me", "me", "Hemant Kumar", null),
            com.yourcompany.musicsocial.core.domain.model.UserSummary("u2", "riya", "Riya Sharma", null),
        )
        chats.messages["g1"] = mutableListOf(
            Message("m1", "g1", "u2", MessageContent.Text("see you there"), Instant.parse("2026-11-11T10:00:00Z"), null, DeliveryStatus.SENT),
        )
        val viewModel = ConversationViewModel(
            SavedStateHandle(
                mapOf(
                    ConversationViewModel.ARG_CONVERSATION_ID to "g1",
                    ConversationViewModel.ARG_TITLE to "Weekend",
                    ConversationViewModel.ARG_IS_GROUP to true,
                ),
            ),
            auth,
            chats,
            SendTextMessageUseCase(outbox),
            outbox,
            com.yourcompany.musicsocial.core.testing.fake.FakePlaybackController(),
            Clock.fixed(Instant.parse("2026-11-11T10:05:00Z"), ZoneOffset.UTC),
        )

        val state = viewModel.uiState.value
        assertTrue(state.isGroup)
        assertEquals(2, state.members.size)
        assertEquals("Riya", state.senderName(state.messages.single().senderId))

        viewModel.onRequestLeave()
        assertTrue(viewModel.uiState.value.isConfirmingLeave)
        viewModel.onConfirmLeave()
        assertEquals(listOf("g1"), chats.left)
        assertTrue(viewModel.uiState.value.hasLeft)
    }

    private fun groupChat() = ConversationViewModel(
        SavedStateHandle(
            mapOf(
                ConversationViewModel.ARG_CONVERSATION_ID to "g1",
                ConversationViewModel.ARG_TITLE to "Weekend",
                ConversationViewModel.ARG_IS_GROUP to true,
            ),
        ),
        auth,
        chats,
        SendTextMessageUseCase(outbox),
        outbox,
        com.yourcompany.musicsocial.core.testing.fake.FakePlaybackController(),
        Clock.fixed(Instant.parse("2026-11-11T10:05:00Z"), ZoneOffset.UTC),
    )

    @Test
    fun `the owner renames the group`() {
        chats.groups["g1"] = GroupInfo("Weekend", isOwner = true)
        val viewModel = groupChat()

        viewModel.onRequestRename()
        viewModel.onRenameChange("x".repeat(81))
        assertFalse(viewModel.uiState.value.canSaveName)
        viewModel.onRenameChange("  Goa trip ")
        viewModel.onConfirmRename()

        assertEquals("Goa trip", viewModel.uiState.value.title)
        assertEquals("Goa trip", chats.groups["g1"]!!.title)
        assertNull(viewModel.uiState.value.renameDraft)
    }

    @Test
    fun `a member sees the current name but cannot rename`() {
        chats.groups["g1"] = GroupInfo("Goa trip", isOwner = false)
        val viewModel = groupChat()

        viewModel.onRequestRename()

        assertEquals("Goa trip", viewModel.uiState.value.title)
        assertNull(viewModel.uiState.value.renameDraft)
    }

    @Test
    fun `adding people offers only those who are not in the group yet`() {
        users.followerLists["me"] = listOf(person("b", "Ben"), person("c", "Cara"))
        chats.members["g1"] = listOf("me", "b").map { com.yourcompany.musicsocial.core.domain.model.UserSummary(it, it, it, null) }
        val viewModel = NewGroupViewModel(SavedStateHandle(mapOf(NewGroupViewModel.ARG_CONVERSATION_ID to "g1")), auth, users, chats)
        assertEquals(listOf("c"), viewModel.uiState.value.people.map { it.id })
        assertFalse(viewModel.uiState.value.canCreate)

        viewModel.onToggle("c")
        viewModel.onCreate()

        assertEquals(listOf("g1" to listOf("c")), chats.addedMembers)
        assertTrue(viewModel.uiState.value.hasAdded)
        assertTrue(chats.createdGroups.isEmpty())
    }

    @Test
    fun `a group cannot grow past 50 people`() {
        users.followerLists["me"] = listOf(person("x", "Xena"), person("y", "Yash"))
        chats.members["g1"] = (1..49).map { com.yourcompany.musicsocial.core.domain.model.UserSummary("m$it", "m$it", "M$it", null) }
        val viewModel = NewGroupViewModel(SavedStateHandle(mapOf(NewGroupViewModel.ARG_CONVERSATION_ID to "g1")), auth, users, chats)

        viewModel.onToggle("x")
        assertTrue(viewModel.uiState.value.canCreate)
        viewModel.onToggle("y")
        assertFalse(viewModel.uiState.value.canCreate)
    }
}
