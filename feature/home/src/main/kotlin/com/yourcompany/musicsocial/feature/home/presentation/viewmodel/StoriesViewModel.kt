package com.yourcompany.musicsocial.feature.home.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.model.DailySong
import com.yourcompany.musicsocial.core.domain.model.StoryViewer
import com.yourcompany.musicsocial.core.domain.model.UserSummary
import com.yourcompany.musicsocial.core.domain.playback.PlaybackController
import com.yourcompany.musicsocial.core.domain.playback.PlaybackState
import com.yourcompany.musicsocial.core.domain.repository.AuthRepository
import com.yourcompany.musicsocial.core.domain.repository.DailySongRepository
import com.yourcompany.musicsocial.core.domain.repository.UserRepository
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.fold
import com.yourcompany.musicsocial.core.domain.result.getOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class StoriesUiState(
    /** The signed-in user, for the "Your story" circle. The row is hidden until this is known. */
    val me: UserSummary? = null,
    val mine: DailySong? = null,
    /** Unseen stories first, then the seen ones; newest first within each. */
    val friends: List<DailySong> = emptyList(),
    /** The open story, or null. */
    val player: StoryPlayerState? = null,
)

@Immutable
data class StoryPlayerState(
    /** Fixed when opened, so the order does not jump while stories turn into seen ones. */
    val stories: List<DailySong>,
    val index: Int,
    val isMine: Boolean,
    /** A finger is down, the app is in the background or the viewer list is open. */
    val isHeld: Boolean = false,
    /** The preview is still loading; the time bar waits for it. */
    val isBuffering: Boolean = false,
    /** The time ran out; the story waits for a tap. */
    val isFinished: Boolean = false,
    /** Goes up each time a story starts, so starting the same one again restarts the time bar. */
    val startCount: Int = 0,
    val isViewerListOpen: Boolean = false,
    /** Null while loading. */
    val viewers: List<StoryViewer>? = null,
    val error: AppError? = null,
    val isRemoving: Boolean = false,
) {
    val story: DailySong get() = stories[index]
    val isRunning: Boolean get() = !isHeld && !isBuffering && !isViewerListOpen && !isFinished
}

/** Songs of the day as stories: the row on Home and the full-screen story. */
@HiltViewModel
class StoriesViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val dailySongRepository: DailySongRepository,
    private val playbackController: PlaybackController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StoriesUiState())
    val uiState: StateFlow<StoriesUiState> = _uiState.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            playbackController.state.collect { playback ->
                updatePlayer { it.copy(isBuffering = playback.song?.id == it.story.song.id && playback.isLoading) }
            }
        }
    }

    /** Failures are quiet: what was shown before stays, or the row stays hidden until the next visit. */
    fun refresh() {
        viewModelScope.launch {
            val myId = (authRepository.authState.first { it != AuthState.Initializing } as? AuthState.SignedIn)?.userId ?: return@launch
            userRepository.getProfile(myId).getOrNull()?.let { profile ->
                _uiState.update { it.copy(me = UserSummary(profile.id, profile.username, profile.displayName, profile.avatarUrl)) }
            }
            dailySongRepository.getFeed().getOrNull()?.let { feed ->
                _uiState.update { state ->
                    // The list can arrive before the server knows about a story watched a moment ago.
                    val watched = state.friends.filter { it.isSeen }.map { it.key }.toSet()
                    state.copy(
                        mine = feed.firstOrNull { it.user.id == myId },
                        friends = feed.filter { it.user.id != myId }.map { if (it.key in watched) it.copy(isSeen = true) else it }.unseenFirst(),
                    )
                }
            }
        }
    }

    fun onOpenMine() {
        val mine = _uiState.value.mine ?: return
        open(listOf(mine), index = 0, isMine = true)
    }

    fun onOpenFriend(userId: String) {
        val friends = _uiState.value.friends
        val index = friends.indexOfFirst { it.user.id == userId }
        if (index >= 0) open(friends, index, isMine = false)
    }

    /** The next preview never starts by itself: Apple's terms allow previews to promote a song, not as a stream. */
    fun onTimeUp() {
        updatePlayer { it.copy(isFinished = true) }
        syncSound()
    }

    /** The right side was tapped. After the last story the player closes. */
    fun onNext() {
        val player = _uiState.value.player ?: return
        if (player.index < player.stories.lastIndex) show(player.index + 1) else onClose()
    }

    fun onPrevious() {
        val player = _uiState.value.player ?: return
        show((player.index - 1).coerceAtLeast(0))
    }

    fun onHold(held: Boolean) {
        val player = _uiState.value.player ?: return
        if (player.isHeld == held) return
        updatePlayer { it.copy(isHeld = held) }
        syncSound()
    }

    fun onClose() {
        if (_uiState.value.player == null) return
        _uiState.update { it.copy(player = null) }
        playbackController.pause()
    }

    fun onOpenViewers() {
        if (_uiState.value.player?.isMine != true) return
        updatePlayer { it.copy(isViewerListOpen = true, error = null) }
        syncSound()
        viewModelScope.launch {
            dailySongRepository.getMyViewers().fold(
                onSuccess = { viewers ->
                    updatePlayer { it.copy(viewers = viewers) }
                    _uiState.update { state -> state.copy(mine = state.mine?.copy(viewCount = viewers.size)) }
                },
                onFailure = { error -> updatePlayer { it.copy(error = error) } },
            )
        }
    }

    fun onCloseViewers() {
        updatePlayer { it.copy(isViewerListOpen = false, error = null) }
        syncSound()
    }

    fun onRemoveMine() {
        val player = _uiState.value.player?.takeIf { it.isMine && !it.isRemoving } ?: return
        updatePlayer { it.copy(isRemoving = true, error = null) }
        viewModelScope.launch {
            dailySongRepository.removePick(player.story.song.id).fold(
                onSuccess = {
                    onClose()
                    _uiState.update { it.copy(mine = null) }
                },
                onFailure = { error -> updatePlayer { it.copy(isRemoving = false, error = error) } },
            )
        }
    }

    private fun open(stories: List<DailySong>, index: Int, isMine: Boolean) {
        _uiState.update { it.copy(player = StoryPlayerState(stories, index, isMine)) }
        show(index)
    }

    private fun show(index: Int) {
        updatePlayer { it.copy(index = index, isHeld = false, isFinished = false, startCount = it.startCount + 1) }
        val player = _uiState.value.player ?: return
        // One song, not the whole row: the story decides when the next one starts.
        playbackController.play(listOf(player.story.song), 0)
        if (!player.isMine) markSeen(player.story)
    }

    private fun markSeen(story: DailySong) {
        if (_uiState.value.friends.any { it.key == story.key && it.isSeen }) return
        _uiState.update { state -> state.copy(friends = state.friends.map { if (it.key == story.key) it.copy(isSeen = true) else it }.unseenFirst()) }
        viewModelScope.launch { dailySongRepository.markSeen(story) }
    }

    /** Sound follows the time bar: both stop while the story is held. */
    private fun syncSound() {
        val player = _uiState.value.player ?: return
        val playback = playbackController.state.value
        if (playback.song?.id != player.story.song.id) return
        val shouldPlay = !player.isHeld && !player.isViewerListOpen && !player.isFinished
        if (!shouldPlay) playbackController.pause() else if (playback.status == PlaybackState.Status.PAUSED) playbackController.togglePlayPause()
    }

    private inline fun updatePlayer(crossinline change: (StoryPlayerState) -> StoryPlayerState) =
        _uiState.update { state -> state.player?.let { state.copy(player = change(it)) } ?: state }

    private companion object {
        /** A new song from the same person is a new story. */
        val DailySong.key: String get() = "${user.id}/${song.id}/$pickedAt"

        fun List<DailySong>.unseenFirst(): List<DailySong> = sortedBy { it.isSeen }
    }
}
