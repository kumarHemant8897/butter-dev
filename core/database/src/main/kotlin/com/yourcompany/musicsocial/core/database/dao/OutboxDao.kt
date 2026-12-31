package com.yourcompany.musicsocial.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.yourcompany.musicsocial.core.database.entity.OutboxMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OutboxDao {

    @Query("SELECT * FROM outbox_messages ORDER BY written_at, client_id")
    fun observeAll(): Flow<List<OutboxMessageEntity>>

    @Query("SELECT * FROM outbox_messages WHERE user_id = :userId AND refused = 0 ORDER BY written_at, client_id")
    suspend fun getPending(userId: String): List<OutboxMessageEntity>

    @Query("SELECT * FROM outbox_messages WHERE client_id = :clientId")
    suspend fun getById(clientId: String): OutboxMessageEntity?

    @Upsert
    suspend fun upsert(message: OutboxMessageEntity)

    @Query("UPDATE outbox_messages SET refused = 1 WHERE client_id = :clientId")
    suspend fun markRefused(clientId: String)

    @Query("DELETE FROM outbox_messages WHERE client_id = :clientId")
    suspend fun delete(clientId: String)

    @Query("DELETE FROM outbox_messages")
    suspend fun deleteAll()
}
