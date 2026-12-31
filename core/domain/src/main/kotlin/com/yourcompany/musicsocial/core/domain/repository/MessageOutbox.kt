package com.yourcompany.musicsocial.core.domain.repository

import com.yourcompany.musicsocial.core.domain.model.Message
import com.yourcompany.musicsocial.core.domain.model.UnsentMessage
import com.yourcompany.musicsocial.core.domain.result.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * Text messages on their way to the server. A message is stored on the phone before it is sent and
 * removed once the server has it, so it survives a lost connection and closing the app. Nothing is
 * sent while the app is closed; [flush] runs the next time it is open.
 */
interface MessageOutbox {
    /** True while a message of the signed-in user waits to be sent. */
    val hasPending: Flow<Boolean>

    /** The signed-in user's unsent messages in a conversation, oldest first. */
    fun observe(conversationId: String): Flow<List<UnsentMessage>>

    /**
     * Stores and sends a message. After a temporary failure (see `AppError.isTemporary`) it stays
     * waiting; after any other failure it stays as refused. Null: the server already had it.
     */
    suspend fun send(conversationId: String, body: String, clientMessageId: String): AppResult<Message?>

    /** Sends everything that waits, oldest first. Stops at the first temporary failure. */
    suspend fun flush()

    suspend fun discard(clientMessageId: String)

    /** Forgets every unsent message, when an account leaves the phone. */
    suspend fun clear()
}
