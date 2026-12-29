package com.yourcompany.musicsocial.data.auth.repository

import com.yourcompany.musicsocial.core.common.coroutines.ApplicationScope
import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.model.SignUpOutcome
import com.yourcompany.musicsocial.core.domain.repository.AuthRepository
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.result.onFailure
import com.yourcompany.musicsocial.core.domain.result.onSuccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.yourcompany.musicsocial.data.auth.datasource.AuthRemoteDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shares one auth-state subscription across every collector in the app, and replays the latest
 * state to new collectors so screens never flash a signed-out state while a session is restored.
 */
@Singleton
internal class AuthRepositoryImpl @Inject constructor(
    private val remote: AuthRemoteDataSource,
    @ApplicationScope scope: CoroutineScope,
) : AuthRepository {

    /** Set once the session was restored for the first time. */
    @Volatile private var isRestored = false

    /**
     * The client drops back to "initializing" whenever the app goes to the background and reloads the
     * session when it returns. Only the first restore matters to the app; passing the later ones on
     * would make screens reload as if the account had changed.
     */
    override val authState: StateFlow<AuthState> = remote.authState.filter { state ->
        if (state != AuthState.Initializing) isRestored = true
        state != AuthState.Initializing || !isRestored
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = AuthState.Initializing,
    )

    override suspend fun signInWithEmail(email: String, password: String): AppResult<Unit> =
        remote.signInWithEmail(email.trim(), password)

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
        displayName: String,
    ): AppResult<SignUpOutcome> = remote.signUpWithEmail(email.trim(), password, username.trim(), displayName.trim())

    override suspend fun signOut(): AppResult<Unit> = remote.signOut()

    override suspend fun deleteAccount(): AppResult<Unit> = remote.deleteAccount()

    private val _isRecoveringPassword = MutableStateFlow(false)
    override val isRecoveringPassword: StateFlow<Boolean> = _isRecoveringPassword.asStateFlow()

    override suspend fun sendPasswordReset(email: String): AppResult<Unit> = remote.sendPasswordReset(email.trim())

    override suspend fun openPasswordReset(code: String): AppResult<Unit> {
        // Set before the session exists, so the app goes straight to "new password" without flashing Home.
        _isRecoveringPassword.value = true
        return remote.exchangeCode(code).onFailure { _isRecoveringPassword.value = false }
    }

    override suspend fun updatePassword(newPassword: String): AppResult<Unit> =
        remote.updatePassword(newPassword).onSuccess { _isRecoveringPassword.value = false }

    override fun endPasswordRecovery() {
        _isRecoveringPassword.value = false
    }
}
