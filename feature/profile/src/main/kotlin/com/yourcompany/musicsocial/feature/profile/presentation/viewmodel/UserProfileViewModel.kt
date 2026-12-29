package com.yourcompany.musicsocial.feature.profile.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourcompany.musicsocial.core.domain.model.FollowStatus
import com.yourcompany.musicsocial.core.domain.model.LibraryKind
import com.yourcompany.musicsocial.core.domain.model.Relationship
import com.yourcompany.musicsocial.core.domain.model.ReportReason
import com.yourcompany.musicsocial.feature.profile.presentation.state.ProfileDialog
import com.yourcompany.musicsocial.core.domain.playback.PlaybackController
import com.yourcompany.musicsocial.core.domain.repository.ChatRepository
import com.yourcompany.musicsocial.core.domain.repository.LibraryRepository
import com.yourcompany.musicsocial.core.domain.repository.PlaylistRepository
import com.yourcompany.musicsocial.core.domain.repository.UserRepository
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.result.errorOrNull
import com.yourcompany.musicsocial.core.domain.result.getOrNull
import com.yourcompany.musicsocial.core.navigation.ConversationRoute
import com.yourcompany.musicsocial.feature.profile.presentation.components.LibraryLists
import com.yourcompany.musicsocial.feature.profile.presentation.state.UserProfileUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Another person's profile. Name, photo, bio and counts are public; liked and saved songs load only
 * once the signed-in user is an approved follower. The follow button walks through
 * Follow -> Requested (tap to cancel) -> Following (tap to unfollow), and Message opens the direct
 * chat once either person follows the other.
 */
@HiltViewModel
class UserProfileViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val userRepository: UserRepository,
    private val libraryRepository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val chatRepository: ChatRepository,
    private val playbackController: PlaybackController,
) : ViewModel() {

    private val userId: String = savedStateHandle.get<String>(ARG_USER_ID).orEmpty()

    private val _uiState = MutableStateFlow<UserProfileUiState>(UserProfileUiState.Loading)
    val uiState: StateFlow<UserProfileUiState> = _uiState.asStateFlow()

    init {
        load(showLoading = true)
        viewModelScope.launch {
            playbackController.activeSong().collect { active -> updateContent { it.copy(library = it.library.withActive(active)) } }
        }
    }

    fun onRetry() = load(showLoading = true)

    /** Screen became visible again: the other person may have accepted the request meanwhile. */
    fun refresh() {
        if (_uiState.value is UserProfileUiState.Content) load(showLoading = false)
    }

    fun onFollowClick() {
        val content = _uiState.value as? UserProfileUiState.Content ?: return
        if (content.isUpdating) return
        followChanges++
        val before = content.relationship
        val after = when (before.status) {
            FollowStatus.NONE -> FollowStatus.REQUESTED
            FollowStatus.REQUESTED, FollowStatus.FOLLOWING -> FollowStatus.NONE
        }
        // Optimistic: the button changes at once and goes back if the backend refuses.
        updateContent {
            it.copy(
                relationship = before.copy(status = after),
                isUpdating = true,
                actionError = null,
                // Unfollowing hides their library straight away, as the database will.
                library = if (after == FollowStatus.NONE) LibraryLists().withActive(it.library.activeSongId to it.library.isActiveSongPlaying) else it.library,
                tasteMatch = it.tasteMatch.takeIf { after != FollowStatus.NONE },
                profile = if (before.status == FollowStatus.FOLLOWING) it.profile.copy(followerCount = (it.profile.followerCount - 1).coerceAtLeast(0)) else it.profile,
            )
        }
        viewModelScope.launch {
            val result = when (before.status) {
                FollowStatus.NONE -> userRepository.requestFollow(userId)
                FollowStatus.REQUESTED -> userRepository.cancelFollowRequest(userId)
                FollowStatus.FOLLOWING -> userRepository.unfollow(userId)
            }
            if (result is AppResult.Failure) {
                // Put the button, the count and the songs back exactly as they were. No reload: the
                // network that just failed would most likely fail again.
                updateContent {
                    it.copy(
                        relationship = before,
                        profile = content.profile,
                        tasteMatch = content.tasteMatch,
                        library = content.library.copy(activeSongId = it.library.activeSongId, isActiveSongPlaying = it.library.isActiveSongPlaying),
                        isUpdating = false,
                        actionError = result.error,
                    )
                }
            } else {
                updateContent { it.copy(isUpdating = false) }
            }
        }
    }

    fun onMessageClick() {
        val content = _uiState.value as? UserProfileUiState.Content ?: return
        if (content.isOpeningChat || !content.relationship.canMessage) return
        updateContent { it.copy(isOpeningChat = true, actionError = null) }
        viewModelScope.launch {
            when (val result = chatRepository.openDirectConversation(userId)) {
                is AppResult.Success -> updateContent {
                    it.copy(isOpeningChat = false, openConversation = ConversationRoute(result.data, it.profile.displayName, userId))
                }
                is AppResult.Failure -> updateContent { it.copy(isOpeningChat = false, actionError = result.error) }
            }
        }
    }

    fun onConversationOpened() = updateContent { it.copy(openConversation = null) }

    // ---- block and report -------------------------------------------------------------------------

    fun onShowDialog(dialog: ProfileDialog) = updateContent { it.copy(dialog = dialog, actionError = null, reportSent = false) }

    fun onDismissDialog() = updateContent { it.copy(dialog = null) }

    /** Blocking ends the follow both ways, so their songs and the Message button go away at once. */
    fun onConfirmBlock() {
        val content = _uiState.value as? UserProfileUiState.Content ?: return
        updateContent { it.copy(dialog = null, isUpdating = true) }
        viewModelScope.launch {
            when (val result = userRepository.block(userId)) {
                is AppResult.Success -> {
                    updateContent { it.copy(isUpdating = false) }
                    // Counts change on both sides; reload them from the database.
                    load(showLoading = false)
                }
                is AppResult.Failure -> updateContent { it.copy(isUpdating = false, actionError = result.error, relationship = content.relationship) }
            }
        }
    }

    fun onConfirmUnblock() {
        updateContent { it.copy(dialog = null, isUpdating = true) }
        viewModelScope.launch {
            when (val result = userRepository.unblock(userId)) {
                is AppResult.Success -> {
                    updateContent { it.copy(isUpdating = false) }
                    load(showLoading = false)
                }
                is AppResult.Failure -> updateContent { it.copy(isUpdating = false, actionError = result.error) }
            }
        }
    }

    fun onSendReport(reason: ReportReason, details: String) {
        val content = _uiState.value as? UserProfileUiState.Content ?: return
        if (content.isReporting) return
        updateContent { it.copy(isReporting = true) }
        viewModelScope.launch {
            when (val result = userRepository.report(userId, reason, details)) {
                is AppResult.Success -> updateContent { it.copy(isReporting = false, dialog = null, reportSent = true) }
                is AppResult.Failure -> updateContent { it.copy(isReporting = false, actionError = result.error) }
            }
        }
    }

    fun onSongClick(kind: LibraryKind, index: Int) {
        val content = _uiState.value as? UserProfileUiState.Content ?: return
        playbackController.playOrToggle(content.library.songs(kind), index)
    }

    /** Counts taps on the follow button, so a refresh that started before a tap does not undo it. */
    private var followChanges = 0

    private fun load(showLoading: Boolean) {
        if (!showLoading && (_uiState.value as? UserProfileUiState.Content)?.isUpdating == true) return
        val changesAtStart = followChanges
        viewModelScope.launch {
            if (showLoading) _uiState.value = UserProfileUiState.Loading
            val profileCall = async { userRepository.getProfile(userId) }
            val relationshipCall = async { userRepository.getRelationship(userId) }
            var profile = profileCall.await()
            val relationship = relationshipCall.await()
            val justAccepted = (_uiState.value as? UserProfileUiState.Content)?.relationship?.status == FollowStatus.REQUESTED &&
                (relationship as? AppResult.Success)?.data?.status == FollowStatus.FOLLOWING
            // The two were read at the same moment, so the count may be from just before the accept.
            if (justAccepted) (userRepository.getProfile(userId) as? AppResult.Success)?.let { profile = it }
            if (followChanges != changesAtStart) return@launch
            if (profile is AppResult.Failure || relationship is AppResult.Failure) {
                val error = profile.errorOrNull() ?: relationship.errorOrNull() ?: AppError.Unknown
                if (showLoading || _uiState.value !is UserProfileUiState.Content) _uiState.value = UserProfileUiState.Error(error)
                return@launch
            }
            val loadedRelationship = (relationship as AppResult.Success).data
            val loadedProfile = (profile as AppResult.Success).data
            val previous = _uiState.value as? UserProfileUiState.Content
            val active = playbackController.state.value.let { it.song?.id to it.isPlaying }
            // copy: this also runs every few seconds while a request waits, and must not close a
            // dialog the user has open (a half-written report) or forget a chat that is opening.
            _uiState.value = (previous ?: UserProfileUiState.Content(loadedProfile, loadedRelationship)).copy(
                profile = loadedProfile,
                relationship = loadedRelationship,
                library = if (loadedRelationship.canSeeLibrary) previous?.library ?: LibraryLists().withActive(active) else LibraryLists().withActive(active),
                isLibraryLoading = loadedRelationship.canSeeLibrary,
                tasteMatch = previous?.tasteMatch?.takeIf { loadedRelationship.canSeeLibrary },
            )
            if (loadedRelationship.canSeeLibrary) {
                launch {
                    val match = libraryRepository.getTasteMatch(userId)
                    if (match is AppResult.Success) updateContent { if (it.relationship.canSeeLibrary) it.copy(tasteMatch = match.data) else it }
                }
                loadLibrary(active)
            }
        }
    }

    private suspend fun loadLibrary(active: Pair<String?, Boolean>) {
        val liked = viewModelScope.async { libraryRepository.getSongs(userId, LibraryKind.LIKED, LIBRARY_LIMIT).getOrNull() }
        val saved = viewModelScope.async { libraryRepository.getSongs(userId, LibraryKind.SAVED, LIBRARY_LIMIT).getOrNull() }
        // Only their public playlists come back (database rule).
        val playlists = viewModelScope.async { playlistRepository.getPlaylists(userId).getOrNull() }
        val likedSongs = liked.await()
        val savedSongs = saved.await()
        val playlistList = playlists.await()
        updateContent {
            it.copy(
                isLibraryLoading = false,
                // A list that failed to load keeps what was shown before; the next visit tries again.
                library = LibraryLists(
                    liked = likedSongs ?: it.library.liked,
                    saved = savedSongs ?: it.library.saved,
                    playlists = playlistList ?: it.library.playlists,
                ).withActive(active),
            )
        }
    }

    private inline fun updateContent(crossinline change: (UserProfileUiState.Content) -> UserProfileUiState.Content) {
        _uiState.update { state -> (state as? UserProfileUiState.Content)?.let(change) ?: state }
    }

    companion object {
        /** Matches the property name of UserProfileRoute, which is how Navigation stores it. */
        const val ARG_USER_ID = "userId"
        private const val LIBRARY_LIMIT = 50

        /** Label to show on the follow button. */
        fun followLabel(relationship: Relationship): FollowLabel = when (relationship.status) {
            FollowStatus.FOLLOWING -> FollowLabel.FOLLOWING
            FollowStatus.REQUESTED -> FollowLabel.REQUESTED
            FollowStatus.NONE -> if (relationship.followsMe) FollowLabel.FOLLOW_BACK else FollowLabel.FOLLOW
        }
    }

    enum class FollowLabel { FOLLOW, FOLLOW_BACK, REQUESTED, FOLLOWING }
}
