package com.yourcompany.musicsocial.data.chat.repository

import com.yourcompany.musicsocial.core.database.dao.OutboxDao
import com.yourcompany.musicsocial.core.database.entity.OutboxMessageEntity
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.testing.fake.FakeChatRepository
import com.yourcompany.musicsocial.data.chat.datasource.ChatRemoteDataSource
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class MessageOutboxImplTest {

    private class FakeDao : OutboxDao {
        val rows = MutableStateFlow<List<OutboxMessageEntity>>(emptyList())
        override fun observeAll() = rows
        override suspend fun getPending(userId: String) = rows.value.filter { it.userId == userId && !it.refused }
        override suspend fun getById(clientId: String) = rows.value.firstOrNull { it.clientId == clientId }
        override suspend fun upsert(message: OutboxMessageEntity) {
            rows.value = rows.value.filterNot { it.clientId == message.clientId } + message
        }
        override suspend fun markRefused(clientId: String) {
            rows.value = rows.value.map { if (it.clientId == clientId) it.copy(refused = true) else it }
        }
        override suspend fun delete(clientId: String) {
            rows.value = rows.value.filterNot { it.clientId == clientId }
        }
        override suspend fun deleteAll() {
            rows.value = emptyList()
        }
    }

    private var me: String? = "me"
    private val dao = FakeDao()
    private val chats = FakeChatRepository(meId = "me")
    private val remote = mockk<ChatRemoteDataSource> { every { currentUserId() } answers { me } }
    private val outbox = MessageOutboxImpl(dao, chats, remote, Clock.fixed(Instant.parse("2026-12-31T10:00:00Z"), ZoneOffset.UTC))

    @Test
    fun `a sent message leaves nothing on the phone`() = runTest {
        assertTrue(outbox.send("c1", "hi", "x") is AppResult.Success)
        assertTrue(dao.rows.value.isEmpty())
        assertFalse(outbox.hasPending.first())
    }

    @Test
    fun `without a connection messages wait and later go out in order`() = runTest {
        chats.failWith = AppError.Network.Unavailable
        outbox.send("c1", "one", "a")
        outbox.send("c1", "two", "b")
        assertTrue(outbox.hasPending.first())
        assertEquals(listOf("one", "two"), outbox.observe("c1").first().map { it.body })

        chats.failWith = null
        outbox.flush()

        assertEquals(2, chats.sent.size)
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun `a refused message is kept but not sent again by itself`() = runTest {
        chats.failWith = AppError.Auth.Forbidden
        outbox.send("c1", "hi", "x")
        assertTrue(outbox.observe("c1").first().single().isRefused)

        chats.failWith = null
        outbox.flush()
        assertTrue(chats.sent.isEmpty())

        outbox.send("c1", "hi", "x")
        assertEquals(1, chats.sent.size)
    }

    @Test
    fun `a message the server already has counts as sent`() = runTest {
        chats.failWith = AppError.Conflict
        assertEquals(AppResult.Success(null), outbox.send("c1", "hi", "x"))
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun `another account neither sees nor sends the messages`() = runTest {
        chats.failWith = AppError.Network.Timeout
        outbox.send("c1", "hi", "x")
        chats.failWith = null
        me = "someone-else"

        outbox.flush()

        assertTrue(chats.sent.isEmpty())
        assertTrue(outbox.observe("c1").first().isEmpty())
        assertFalse(outbox.hasPending.first())
    }
}
