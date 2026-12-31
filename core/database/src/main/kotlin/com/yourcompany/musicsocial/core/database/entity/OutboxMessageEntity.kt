package com.yourcompany.musicsocial.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A text message the server has not stored yet. Unlike the caches, it exists only on this phone. */
@Entity(tableName = "outbox_messages", indices = [Index("user_id", "conversation_id")])
data class OutboxMessageEntity(
    /** Sent along, so the server never stores the message twice. */
    @PrimaryKey @ColumnInfo(name = "client_id") val clientId: String,
    /** The account that wrote it. */
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    val body: String,
    @ColumnInfo(name = "written_at") val writtenAtEpochMs: Long,
    /** The server refused it: kept for the user to see, not sent again by itself. */
    val refused: Boolean,
)
