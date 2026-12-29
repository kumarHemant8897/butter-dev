package com.yourcompany.musicsocial.feature.chat.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.model.DeliveryStatus
import com.yourcompany.musicsocial.core.domain.model.Message
import com.yourcompany.musicsocial.core.domain.model.MessageContent
import com.yourcompany.musicsocial.core.domain.model.MessageReaction
import com.yourcompany.musicsocial.core.domain.model.PageRequest
import com.yourcompany.musicsocial.core.domain.model.UserSummary
import com.yourcompany.musicsocial.core.domain.result.getOrNull
import com.yourcompany.musicsocial.core.domain.playback.PlaybackController
import com.yourcompany.musicsocial.core.domain.repository.AuthRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.yourcompany.musicsocial.core.domain.repository.ChatRepository
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.usecase.SendTextMessageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/** A message as the thread shows it. Local sends carry [clientId] until the server confirms them. */
@Immutable
data class ThreadMessage(
    val id: String,
    val clientId: String?,
    val isMine: Boolean,
    val content: MessageContent,
    val sentAt: java.time.Instant,
    val status: DeliveryStatus,
    /** Group chats: who wrote someone else's message. */
    val senderId: String? = null,
    val reactions: List<MessageReaction> = emptyList(),
) {
    /** Only messages the server has stored, and not deleted ones, can carry a reaction. */
    val canReact: Boolean get() = clientId == null && content != MessageContent.Deleted
}

@Immutable
data class ConversationUiState(
    val title: String,
    val otherUserId: String?,
    /** Newest first, to match the reversed list on screen. */
    val messages: List<ThreadMessage> = emptyList(),
    val draft: String = "",
    val isLoading: Boolean = true,
    val loadError: AppError? = null,
    val sendError: AppError? = null,
    val isGroup: Boolean = false,
    /** Group chats: everyone in the group, including the signed-in user. */
    val members: List<UserSummary> = emptyList(),
    val myId: String? = null,
    val isMembersOpen: Boolean = false,
    val isConfirmingLeave: Boolean = false,
    /** The user left the group; the screen goes back. */
    val hasLeft: Boolean = false,
    /** More history exists above the oldest message shown. */
    val hasOlder: Boolean = false,
    val isLoadingOlder: Boolean = false,
) {
    /** First name of a member, for the line above their messages in a group. */
    fun senderName(userId: String?): String? = members.firstOrNull { it.id == userId }?.displayName?.substringBefore(' ')
}

/**
 * One conversation. The newest messages load first and older ones as the user scrolls up; new ones
 * arrive through Realtime. Because Realtime can drop on a flaky Wi-Fi, the screen also calls [refresh]
 * every few seconds while it is visible, which merges the latest page by id, so a message is never
 * shown twice and never missed.
 *
 * Messages are marked read only while the screen is visible ([onVisible]/[onHidden]): "Seen" must
 * mean that the person had the chat open.
 *
 * Sending is optimistic: the bubble appears at once as SENDING, turns SENT when the server stores it,
 * or FAILED with tap-to-retry. A retry reuses the same client id so the server cannot store it twice.
 */
@HiltViewModel
class ConversationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val chatRepository: ChatRepository,
    private val sendTextMessage: SendTextMessageUseCase,
    private val playbackController: PlaybackController,
    private val clock: Clock,
) : ViewModel() {

    /** The song loaded in the player and whether it plays, for the play/pause icon on song bubbles. */
    val activeSong: StateFlow<Pair<String?, Boolean>> = playbackController.state
        .map { it.song?.id to it.isPlaying }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null to false)

    /**
     * Plays a shared song. The queue is every song shared in this thread, oldest first, so next/previous
     * walk through what the two of you shared. Tapping the loaded song pauses or resumes it.
     */
    fun onPlaySong(songId: String) {
        val shared = _uiState.value.messages.asReversed().mapNotNull { (it.content as? MessageContent.SharedSong)?.song }.distinctBy { it.id }
        val index = shared.indexOfFirst { it.id == songId }
        if (index < 0) return
        if (playbackController.state.value.song?.id == songId) playbackController.togglePlayPause() else playbackController.play(shared, index)
    }

    private val conversationId: String = savedStateHandle.get<String>(ARG_CONVERSATION_ID).orEmpty()

    private val _uiState = MutableStateFlow(
        ConversationUiState(
            title = savedStateHandle.get<String>(ARG_TITLE).orEmpty(),
            otherUserId = savedStateHandle.get<String>(ARG_OTHER_USER_ID),
            isGroup = savedStateHandle.get<Boolean>(ARG_IS_GROUP) ?: false,
        ),
    )

    fun onShowMembers() = _uiState.update { it.copy(isMembersOpen = true) }

    fun onHideMembers() = _uiState.update { it.copy(isMembersOpen = false) }

    fun onRequestLeave() = _uiState.update { it.copy(isMembersOpen = false, isConfirmingLeave = true) }

    fun onDismissLeave() = _uiState.update { it.copy(isConfirmingLeave = false) }

    fun onConfirmLeave() {
        _uiState.update { it.copy(isConfirmingLeave = false) }
        viewModelScope.launch {
            when (val result = chatRepository.leave(conversationId)) {
                is AppResult.Success -> _uiState.update { it.copy(hasLeft = true) }
                is AppResult.Failure -> _uiState.update { it.copy(sendError = result.error) }
            }
        }
    }

    private suspend fun loadMembers() {
        chatRepository.getMembers(conversationId).getOrNull()?.let { list -> _uiState.update { it.copy(members = list) } }
    }
    val uiState: StateFlow<ConversationUiState> = _uiState.asStateFlow()

    private var myId: String? = null
    private val mergeMutex = Mutex()

    init {
        viewModelScope.launch {
            myId = authRepository.authState.filterIsInstance<AuthState.SignedIn>().first().userId
            _uiState.update { it.copy(myId = myId) }
            // Group: names above messages and the member list. Direct chat: the photo in the header.
            launch { loadMembers() }
            load()
            chatRepository.observeNewMessages(conversationId).collect { message ->
                merge(listOf(message))
                markNewestRead()
            }
        }
    }

    private var isVisible = false

    /** Server time of the newest message already marked read, so the same one is not sent again. */
    private var markedReadUpTo: Instant? = null

    /** Where the next older page starts. Null before the first load and once the start is reached. */
    private var olderCursor: String? = null
    private var hasLoadedFirstPage = false

    /** The chat is on screen and the app is in the foreground. */
    fun onVisible() {
        isVisible = true
        refresh()
    }

    fun onHidden() {
        isVisible = false
    }

    private suspend fun markNewestRead() {
        if (!isVisible) return
        val newest = _uiState.value.messages.filter { !it.isMine }.maxOfOrNull { it.sentAt } ?: return
        if (markedReadUpTo?.let { newest <= it } == true) return
        if (chatRepository.markRead(conversationId, newest) is AppResult.Success) markedReadUpTo = newest
    }

    /** The user scrolled to the oldest message shown. */
    fun onLoadOlder() {
        val cursor = olderCursor ?: return
        if (_uiState.value.isLoadingOlder) return
        _uiState.update { it.copy(isLoadingOlder = true) }
        viewModelScope.launch {
            val result = chatRepository.getMessages(conversationId, PageRequest(limit = PAGE_SIZE, cursor = cursor))
            // The thread was restarted meanwhile (see load); this page would leave a gap.
            if (result is AppResult.Success && olderCursor == cursor) {
                merge(result.data.items, statusesFromServer = true)
                olderCursor = result.data.nextCursor
            }
            // A failure is quiet: scrolling to the top again retries.
            _uiState.update { it.copy(isLoadingOlder = false, hasOlder = olderCursor != null) }
        }
    }

    // ---- reactions -----------------------------------------------------------------------------------

    /** Messages whose reaction is being saved. A refresh in that moment must not undo what is on screen. */
    private val savingReactions = mutableSetOf<String>()

    /** Sets my reaction, or removes it when I already reacted with [emoji]. */
    fun onReact(messageId: String, emoji: String) {
        val me = myId ?: return
        val message = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        if (!message.canReact || !savingReactions.add(messageId)) return
        val before = message.reactions
        val next = emoji.takeUnless { chosen -> before.any { it.userId == me && it.emoji == chosen } }
        replace(messageId) { it.copy(reactions = before.filterNot { r -> r.userId == me } + listOfNotNull(next?.let { e -> MessageReaction(me, e) })) }
        _uiState.update { it.copy(sendError = null) }
        viewModelScope.launch {
            val result = chatRepository.setReaction(messageId, next)
            savingReactions.remove(messageId)
            if (result is AppResult.Failure) {
                replace(messageId) { it.copy(reactions = before) }
                _uiState.update { it.copy(sendError = result.error) }
            }
        }
    }

    fun refresh() {
        if (myId == null) return
        viewModelScope.launch { load() }
    }

    fun onRetryLoad() {
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        refresh()
    }

    fun onDraftChange(value: String) {
        _uiState.update { it.copy(draft = value, sendError = null) }
    }

    fun onSend() {
        val text = _uiState.value.draft.trim()
        if (text.isEmpty()) return
        if (text.length > SendTextMessageUseCase.MAX_LENGTH) {
            _uiState.update { it.copy(sendError = AppError.Validation(SendTextMessageUseCase.FIELD_BODY, SendTextMessageUseCase.RULE_TOO_LONG)) }
            return
        }
        val clientId = UUID.randomUUID().toString()
        val pending = ThreadMessage(
            id = "local-$clientId",
            clientId = clientId,
            isMine = true,
            content = MessageContent.Text(text),
            sentAt = clock.instant(),
            status = DeliveryStatus.SENDING,
        )
        _uiState.update { it.copy(draft = "", sendError = null, messages = listOf(pending) + it.messages) }
        send(pending, text)
    }

    /** Tap on a FAILED bubble. */
    fun onRetrySend(localId: String) {
        val failed = _uiState.value.messages.firstOrNull { it.id == localId && it.status == DeliveryStatus.FAILED } ?: return
        val text = (failed.content as? MessageContent.Text)?.body ?: return
        replace(localId) { it.copy(status = DeliveryStatus.SENDING) }
        send(failed, text)
    }

    private fun send(local: ThreadMessage, text: String) {
        val clientId = local.clientId ?: return
        viewModelScope.launch {
            when (val result = sendTextMessage(conversationId, text, clientId)) {
                is AppResult.Success -> {
                    // Realtime may have delivered the stored copy already; drop the local one either way.
                    _uiState.update { state -> state.copy(messages = state.messages.filterNot { it.id == local.id }) }
                    merge(listOf(result.data))
                }
                is AppResult.Failure -> {
                    // Sent already by an earlier attempt (unique client id): the next refresh shows it.
                    if (result.error == AppError.Conflict) {
                        _uiState.update { state -> state.copy(messages = state.messages.filterNot { it.id == local.id }) }
                        load()
                    } else {
                        replace(local.id) { it.copy(status = DeliveryStatus.FAILED) }
                        _uiState.update { it.copy(sendError = result.error) }
                    }
                }
            }
        }
    }

    private suspend fun load() {
        when (val result = chatRepository.getMessages(conversationId, PageRequest(limit = PAGE_SIZE))) {
            is AppResult.Success -> {
                val page = result.data
                // More than a page arrived while away: messages between the two are missing. Start
                // again from the newest page; scrolling up loads the rest without a hole.
                val shown = _uiState.value.messages.mapTo(HashSet()) { it.id }
                val hasGap = hasLoadedFirstPage && page.nextCursor != null && page.items.none { it.id in shown }
                if (hasGap) _uiState.update { state -> state.copy(messages = state.messages.filter { it.clientId != null }) }
                if (hasGap || !hasLoadedFirstPage) olderCursor = page.nextCursor
                hasLoadedFirstPage = true
                merge(page.items, statusesFromServer = true)
                _uiState.update { it.copy(isLoading = false, loadError = null, hasOlder = olderCursor != null) }
                markNewestRead()
            }
            is AppResult.Failure -> _uiState.update {
                // A failed background refresh keeps the thread; only an empty thread shows the error.
                if (it.messages.isEmpty()) it.copy(isLoading = false, loadError = result.error) else it.copy(isLoading = false)
            }
        }
    }

    /**
     * Adds server messages by id. A server copy replaces a local SENDING bubble with the same text
     * sent by me. [statusesFromServer]: history carries read ticks, so their status wins.
     */
    private suspend fun merge(incoming: List<Message>, statusesFromServer: Boolean = false) = mergeMutex.withLock {
        _uiState.update { state ->
            val byId = state.messages.associateBy { it.id }.toMutableMap()
            incoming.forEach { message ->
                val existing = byId[message.id]
                val item = message.toThread().let {
                    if (existing != null && message.id in savingReactions) it.copy(reactions = existing.reactions) else it
                }
                byId[message.id] = if (existing != null && !statusesFromServer) existing else item
            }
            // Unsent messages carry the phone's time, so they stay at the bottom until the server dates them.
            state.copy(messages = byId.values.sortedWith(compareByDescending<ThreadMessage> { it.clientId != null }.thenByDescending { it.sentAt }.thenByDescending { it.id }))
        }
    }

    private fun replace(id: String, change: (ThreadMessage) -> ThreadMessage) {
        _uiState.update { state -> state.copy(messages = state.messages.map { if (it.id == id) change(it) else it }) }
    }

    private fun Message.toThread() = ThreadMessage(
        id = id,
        clientId = null,
        isMine = senderId == myId,
        content = content,
        sentAt = sentAt,
        status = status,
        senderId = senderId,
        reactions = reactions,
    )

    companion object {
        /** Match the property names of ConversationRoute, which is how Navigation stores them. */
        const val ARG_CONVERSATION_ID = "conversationId"
        const val ARG_TITLE = "title"
        const val ARG_OTHER_USER_ID = "otherUserId"
        const val ARG_IS_GROUP = "isGroup"
        private const val PAGE_SIZE = 50
    }
}
