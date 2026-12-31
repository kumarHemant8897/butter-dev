package com.yourcompany.musicsocial.data.chat.repository

import com.yourcompany.musicsocial.core.database.dao.OutboxDao
import com.yourcompany.musicsocial.core.database.entity.OutboxMessageEntity
import com.yourcompany.musicsocial.core.domain.model.Message
import com.yourcompany.musicsocial.core.domain.model.OutgoingMessage
import com.yourcompany.musicsocial.core.domain.model.UnsentMessage
import com.yourcompany.musicsocial.core.domain.repository.ChatRepository
import com.yourcompany.musicsocial.core.domain.repository.MessageOutbox
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.result.isTemporary
import com.yourcompany.musicsocial.data.chat.datasource.ChatRemoteDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class MessageOutboxImpl @Inject constructor(
    private val dao: OutboxDao,
    private val chats: ChatRepository,
    private val remote: ChatRemoteDataSource,
    private val clock: Clock,
) : MessageOutbox {

    /** One message at a time: they arrive in order, and [send] and [flush] never send the same one. */
    private val sending = Mutex()

    override val hasPending: Flow<Boolean> = dao.observeAll()
        .map { rows -> rows.any { !it.refused && it.userId == remote.currentUserId() } }
        .distinctUntilChanged()

    override fun observe(conversationId: String): Flow<List<UnsentMessage>> = dao.observeAll()
        .map { rows ->
            val me = remote.currentUserId()
            rows.filter { it.userId == me && it.conversationId == conversationId }.map { it.toDomain() }
        }
        .distinctUntilChanged()

    override suspend fun send(conversationId: String, body: String, clientMessageId: String): AppResult<Message?> {
        val me = remote.currentUserId() ?: return AppResult.Failure(AppError.Auth.NotSignedIn)
        // A second try keeps the time, and so the place in the queue, of the first one.
        val writtenAt = dao.getById(clientMessageId)?.writtenAtEpochMs ?: clock.millis()
        dao.upsert(OutboxMessageEntity(clientMessageId, me, conversationId, body, writtenAt, refused = false))
        return sending.withLock {
            // Gone: flush() sent it while this call waited.
            dao.getById(clientMessageId)?.let { deliver(it) } ?: AppResult.Success(null)
        }
    }

    override suspend fun flush() {
        val me = remote.currentUserId() ?: return
        dao.getPending(me).forEach { row ->
            val result = sending.withLock { dao.getById(row.clientId)?.let { deliver(it) } }
            if (result is AppResult.Failure && result.error.isTemporary) return
        }
    }

    private suspend fun deliver(row: OutboxMessageEntity): AppResult<Message?> {
        val result = chats.sendMessage(row.conversationId, OutgoingMessage.Text(row.body), row.clientId)
        return when {
            result is AppResult.Success -> result.also { dao.delete(row.clientId) }
            result is AppResult.Failure && result.error == AppError.Conflict -> {
                // The client id is unique: an earlier try reached the server although its answer was lost.
                dao.delete(row.clientId)
                AppResult.Success(null)
            }
            else -> result.also { if (it is AppResult.Failure && !it.error.isTemporary) dao.markRefused(row.clientId) }
        }
    }

    override suspend fun discard(clientMessageId: String) = dao.delete(clientMessageId)

    override suspend fun clear() = dao.deleteAll()

    private fun OutboxMessageEntity.toDomain() =
        UnsentMessage(clientId, conversationId, body, Instant.ofEpochMilli(writtenAtEpochMs), refused)
}
