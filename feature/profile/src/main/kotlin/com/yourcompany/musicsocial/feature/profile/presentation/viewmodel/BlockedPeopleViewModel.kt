package com.yourcompany.musicsocial.feature.profile.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourcompany.musicsocial.core.domain.model.UserProfile
import com.yourcompany.musicsocial.core.domain.repository.UserRepository
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.fold
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class BlockedPeopleUiState(
    val isLoading: Boolean = true,
    val people: List<UserProfile> = emptyList(),
    val loadError: AppError? = null,
    /** People being unblocked right now. */
    val unblocking: Set<String> = emptySet(),
    val actionError: AppError? = null,
)

/** People the user blocked. Search hides them, so this list is the way back to them. */
@HiltViewModel
class BlockedPeopleViewModel @Inject constructor(
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BlockedPeopleUiState())
    val uiState: StateFlow<BlockedPeopleUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            userRepository.getBlockedProfiles().fold(
                onSuccess = { people -> _uiState.update { it.copy(isLoading = false, people = people) } },
                onFailure = { error -> _uiState.update { it.copy(isLoading = false, loadError = error) } },
            )
        }
    }

    fun onUnblock(userId: String) {
        if (userId in _uiState.value.unblocking) return
        _uiState.update { it.copy(unblocking = it.unblocking + userId, actionError = null) }
        viewModelScope.launch {
            userRepository.unblock(userId).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(unblocking = state.unblocking - userId, people = state.people.filter { it.id != userId })
                    }
                },
                onFailure = { error -> _uiState.update { it.copy(unblocking = it.unblocking - userId, actionError = error) } },
            )
        }
    }
}
