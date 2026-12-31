package com.yourcompany.musicsocial.core.domain.model

import java.time.Instant

enum class ConversationType { DIRECT, GROUP }

data class Conversation(
    val id: String,
    val type: ConversationType,
    /** Group title. Null for direct conversations, where the UI shows the other member's name. */
    val title: String?,
    val avatarUrl: String?,
    val members: List<UserSummary>,
    val lastMessage: Message?,
    val unreadCount: Int,
    val updatedAt: Instant,
)

data class Message(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val content: MessageContent,
    val sentAt: Instant,
    val editedAt: Instant?,
    val status: DeliveryStatus,
    /** At most one per member. */
    val reactions: List<MessageReaction> = emptyList(),
)

data class MessageReaction(val userId: String, val emoji: String) {
    companion object {
        /** What the picker offers. Matches the message_reactions.emoji CHECK constraint. */
        val CHOICES = listOf("❤️", "🔥", "😂", "😮", "😢", "👏")
    }
}

sealed interface MessageContent {
    data class Text(val body: String) : MessageContent
    /** A catalogue song with display data; it plays through a fresh preview lookup. */
    data class SharedSong(val song: Song, val comment: String?) : MessageContent
    data class SharedPlaylist(val playlistId: String, val comment: String?) : MessageContent

    /** A message that was deleted by its sender. Kept so the timeline does not shift. */
    data object Deleted : MessageContent
}

/**
 * Delivery state from the sender's point of view.
 * SENDING, QUEUED (waits for a connection) and FAILED are local-only; the others are derived from members' read/delivery cursors.
 */
enum class DeliveryStatus { SENDING, QUEUED, SENT, DELIVERED, READ, FAILED }

/** What a member can see and do about a group, besides its members. */
data class GroupInfo(
    val title: String,
    /** Only the owner renames a group. */
    val isOwner: Boolean,
)

/** A text message that is kept on the phone because the server has not stored it yet. */
data class UnsentMessage(
    val clientId: String,
    val conversationId: String,
    val body: String,
    val writtenAt: Instant,
    /** The server refused it, so it is not sent again unless the user asks. */
    val isRefused: Boolean,
)

/** What the user is sending. Kept separate from [MessageContent] because a send cannot be "Deleted". */
sealed interface OutgoingMessage {
    data class Text(val body: String) : OutgoingMessage
    data class SongShare(val song: Song, val comment: String?) : OutgoingMessage
    data class PlaylistShare(val playlistId: String, val comment: String?) : OutgoingMessage
}
