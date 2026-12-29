package com.yourcompany.musicsocial.core.domain.repository

import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.model.SignUpOutcome
import com.yourcompany.musicsocial.core.domain.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    /** Hot stream of the current authentication state. Emits [AuthState.Initializing] first. */
    val authState: Flow<AuthState>

    suspend fun signInWithEmail(email: String, password: String): AppResult<Unit>

    /**
     * Creates the account. [username] and [displayName] travel as sign-up metadata and become the
     * profile through a database trigger. If [username] is already taken the profile gets a
     * placeholder username that the user can change in Edit profile.
     */
    suspend fun signUpWithEmail(
        email: String,
        password: String,
        username: String,
        displayName: String,
    ): AppResult<SignUpOutcome>

    suspend fun signOut(): AppResult<Unit>

    /** Permanently deletes the signed-in user's account with everything in it, and signs out. */
    suspend fun deleteAccount(): AppResult<Unit>

    /** True from opening a valid reset link until a new password is saved or skipped. */
    val isRecoveringPassword: StateFlow<Boolean>

    /** Emails a reset link. Succeeds for unknown addresses too, so it never reveals who has an account. */
    suspend fun sendPasswordReset(email: String): AppResult<Unit>

    /** Signs in with the [code] from the reset link and starts recovery. Must run on the phone that asked for the email. */
    suspend fun openPasswordReset(code: String): AppResult<Unit>

    /** Changes the signed-in user's password and ends recovery. */
    suspend fun updatePassword(newPassword: String): AppResult<Unit>

    fun endPasswordRecovery()
}
