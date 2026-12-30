package com.yourcompany.musicsocial.feature.auth.presentation.state

import androidx.compose.runtime.Immutable
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.usecase.UsernameRule
import com.yourcompany.musicsocial.core.domain.usecase.Validated

enum class AuthMode { SIGN_IN, SIGN_UP, FORGOT_PASSWORD }

enum class AuthNotice { CONFIRM_EMAIL, RESET_EMAIL_SENT }

@Immutable
data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val email: String = "",
    val password: String = "",
    val username: String = "",
    val displayName: String = "",
    /** Butter is for adults only, as the privacy policy says. Asked at sign-up, not stored. */
    val isAdult: Boolean = false,
    val isAdultMissing: Boolean = false,
    val emailError: Validated.Rule? = null,
    val passwordError: Validated.Rule? = null,
    val usernameError: UsernameRule? = null,
    val displayNameError: Validated.Rule? = null,
    val isSubmitting: Boolean = false,
    /** Failure reported by the backend (wrong password, email already used, offline...). */
    val error: AppError? = null,
    val notice: AuthNotice? = null,
)
