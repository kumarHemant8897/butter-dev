package com.yourcompany.musicsocial.feature.profile.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourcompany.musicsocial.core.domain.link.PrivacyPolicy
import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.repository.AuthRepository
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.result.fold
import com.yourcompany.musicsocial.core.domain.usecase.ValidatePasswordUseCase
import com.yourcompany.musicsocial.core.domain.usecase.Validated
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SettingsDialog { CHANGE_PASSWORD, DELETE_ACCOUNT }

@Immutable
data class SettingsUiState(
    val dialog: SettingsDialog? = null,
    /** The open dialog's action is running; it cannot be closed meanwhile. */
    val isWorking: Boolean = false,
    /** Shown inside the open dialog. */
    val dialogError: AppError? = null,
    val newPasswordError: Validated.Rule? = null,
    val passwordChanged: Boolean = false,
    val isSigningOut: Boolean = false,
    val signOutError: AppError? = null,
)

/** Account settings of the signed-in user. After sign-out or deletion the app shell leaves this screen. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val validatePassword: ValidatePasswordUseCase,
    privacyPolicy: PrivacyPolicy,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    /** Null until the policy is hosted; the screen then shows no link. */
    val privacyPolicyUrl: String? = privacyPolicy.url

    fun onOpenDialog(dialog: SettingsDialog) = _uiState.update {
        it.copy(dialog = dialog, dialogError = null, newPasswordError = null, passwordChanged = false)
    }

    fun onDismissDialog() = _uiState.update { if (it.isWorking) it else it.copy(dialog = null) }

    /** Asks for the current password, so someone holding an unlocked phone cannot take over the account. */
    fun onChangePassword(current: String, new: String) {
        if (_uiState.value.isWorking) return
        val valid = validatePassword(new)
        if (valid is Validated.Invalid) {
            _uiState.update { it.copy(newPasswordError = valid.rule, dialogError = null) }
            return
        }
        _uiState.update { it.copy(isWorking = true, dialogError = null, newPasswordError = null) }
        viewModelScope.launch {
            val email = (authRepository.authState.first { it != AuthState.Initializing } as? AuthState.SignedIn)?.email
            val checked = if (email == null) AppResult.Failure(AppError.Auth.NotSignedIn) else authRepository.signInWithEmail(email, current)
            val result = if (checked is AppResult.Failure) checked else authRepository.updatePassword(new)
            result.fold(
                onSuccess = { _uiState.update { it.copy(isWorking = false, dialog = null, passwordChanged = true) } },
                onFailure = { error -> _uiState.update { it.copy(isWorking = false, dialogError = error) } },
            )
        }
    }

    fun onDeleteAccount() {
        if (_uiState.value.isWorking) return
        _uiState.update { it.copy(isWorking = true, dialogError = null) }
        viewModelScope.launch {
            authRepository.deleteAccount().fold(
                onSuccess = {},
                onFailure = { error -> _uiState.update { it.copy(isWorking = false, dialogError = error) } },
            )
        }
    }

    fun onSignOut() {
        if (_uiState.value.isSigningOut) return
        _uiState.update { it.copy(isSigningOut = true, signOutError = null) }
        viewModelScope.launch {
            authRepository.signOut().fold(
                onSuccess = {},
                onFailure = { error -> _uiState.update { it.copy(isSigningOut = false, signOutError = error) } },
            )
        }
    }
}
