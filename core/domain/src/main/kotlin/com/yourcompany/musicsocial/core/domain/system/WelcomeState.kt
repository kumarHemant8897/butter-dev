package com.yourcompany.musicsocial.core.domain.system

import kotlinx.coroutines.flow.Flow

/** Whether the short introduction still has to be shown: set by signing up, cleared once it was seen. */
interface WelcomeState {
    val isPending: Flow<Boolean>

    suspend fun setPending(pending: Boolean)
}
