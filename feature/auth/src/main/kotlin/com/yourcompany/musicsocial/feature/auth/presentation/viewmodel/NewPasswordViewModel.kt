package com.yourcompany.musicsocial.feature.auth.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourcompany.musicsocial.core.domain.repository.AuthRepository
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.fold
import com.yourcompany.musicsocial.core.domain.usecase.ValidatePasswordUseCase
import com.yourcompany.musicsocial.core.domain.usecase.Validated
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class NewPasswordUiState(
    val password: String = "",
    val passwordError: Validated.Rule? = null,
    val isSaving: Boolean = false,
    val error: AppError? = null,
)

/** Choosing a new password after opening the reset email. The app shell leaves this screen when recovery ends. */
@HiltViewModel
class NewPasswordViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val validatePassword: ValidatePasswordUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NewPasswordUiState())
    val uiState: StateFlow<NewPasswordUiState> = _uiState.asStateFlow()

    fun onPasswordChange(value: String) = _uiState.update { it.copy(password = value, passwordError = null, error = null) }

    fun onSubmit() {
        val state = _uiState.value
        if (state.isSaving) return
        val valid = validatePassword(state.password)
        if (valid is Validated.Invalid) {
            _uiState.update { it.copy(passwordError = valid.rule) }
            return
        }
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            authRepository.updatePassword(state.password).fold(
                onSuccess = { _uiState.value = NewPasswordUiState() },
                onFailure = { error -> _uiState.update { it.copy(isSaving = false, error = error) } },
            )
        }
    }

    /** Keeps the old password. The email link already proved who this is, so the user stays signed in. */
    fun onSkip() = authRepository.endPasswordRecovery()
}
