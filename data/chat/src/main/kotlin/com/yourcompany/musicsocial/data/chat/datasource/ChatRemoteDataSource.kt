package com.yourcompany.musicsocial.data.chat.datasource

import com.yourcompany.musicsocial.core.domain.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Remote contract for chat.
 *
 * - The chat list comes from the `my_conversations` RPC (one call, RLS-scoped to the caller).
 * - History is read with keyset pagination on (created_at, id), newest first.
 * - New messages arrive through Supabase Realtime postgres_changes on `messages`,
 *   filtered by conversation_id; RLS ensures only members receive them.
 * - Direct conversations are created through `create_direct_conversation`, which also enforces
 *   that the two people are connected by an accepted follow.
 */
interface ChatRemoteDataSource {
    suspend fun getConversations(): AppResult<List<ConversationRowDto>>

    suspend fun createDirectConversation(otherUserId: String): AppResult<String>

    suspend fun getMessages(conversationId: String, before: MessageCursor?, limit: Int): AppResult<List<MessageDto>>

    /** Read cursors of the other members, for "seen" ticks. */
    suspend fun getOtherMembersLastReadAt(conversationId: String): AppResult<List<String?>>

    fun observeInsertedMessages(conversationId: String): Flow<MessageDto>

    suspend fun insertMessage(message: NewMessageDto): AppResult<MessageDto>

    /** Stores a song message and its song together (`send_song_message`); returns the message id. */
    suspend fun sendSongMessage(conversationId: String, clientId: String, comment: String?, song: MessageSongDto): AppResult<String>

    /** One message with its song, or null when it is not visible. */
    suspend fun getMessage(messageId: String): AppResult<MessageDto?>

    /** Moves the caller's read cursor forward (never back); drives "read" ticks for other members. */
    suspend fun markRead(conversationId: String, upToCreatedAt: String): AppResult<Unit>

    /** Inserts or replaces the caller's reaction. */
    suspend fun upsertReaction(messageId: String, emoji: String): AppResult<Unit>

    suspend fun deleteReaction(messageId: String): AppResult<Unit>

    fun currentUserId(): String?

    suspend fun createGroup(title: String, memberIds: List<String>): AppResult<String>

    suspend fun getMembers(conversationId: String): AppResult<List<MemberDto>>

    suspend fun leave(conversationId: String): AppResult<Unit>

    /** Null when the caller is not in the conversation. */
    suspend fun getGroup(conversationId: String): AppResult<GroupDto?>

    /** `add_group_members`; returns how many people joined. */
    suspend fun addMembers(conversationId: String, memberIds: List<String>): AppResult<Int>

    /** False when the caller may not rename the group (the row rules skip it without an error). */
    suspend fun renameGroup(conversationId: String, title: String): AppResult<Boolean>
}

@Serializable
data class GroupDto(val title: String? = null, val members: List<GroupRoleDto> = emptyList())

@Serializable
data class GroupRoleDto(@SerialName("user_id") val userId: String, val role: String)

/** A conversation member with their profile embedded. */
@Serializable
data class MemberDto(
    @SerialName("user_id") val userId: String,
    val person: MemberPersonDto? = null,
)

@Serializable
data class MemberPersonDto(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

data class MessageCursor(val createdAt: String, val id: String)

/** One row of `my_conversations()`. */
@Serializable
data class ConversationRowDto(
    val id: String,
    val type: String,
    val title: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String? = null,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("other_user_id") val otherUserId: String? = null,
    @SerialName("other_username") val otherUsername: String? = null,
    @SerialName("other_display_name") val otherDisplayName: String? = null,
    @SerialName("other_avatar_url") val otherAvatarUrl: String? = null,
    @SerialName("last_sender_id") val lastSenderId: String? = null,
    @SerialName("last_kind") val lastKind: String? = null,
    @SerialName("last_body") val lastBody: String? = null,
    @SerialName("last_deleted") val lastDeleted: Boolean? = null,
    @SerialName("last_song_title") val lastSongTitle: String? = null,
    @SerialName("last_sender_name") val lastSenderName: String? = null,
    @SerialName("member_count") val memberCount: Int = 2,
    @SerialName("unread_count") val unreadCount: Int = 0,
)

/** Row of `public.messages` with its optional share embedded (`message_shares`). */
@Serializable
data class MessageDto(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("client_id") val clientId: String,
    val kind: String,
    val body: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("edited_at") val editedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    /** Present for kind "song". Realtime inserts arrive without it; the repository fetches it. */
    val song: MessageSongDto? = null,
    val reactions: List<ReactionDto> = emptyList(),
)

/** Row of `public.message_reactions`. */
@Serializable
data class ReactionDto(@SerialName("user_id") val userId: String, val emoji: String)

/** Row of `public.message_songs`: the shared catalogue song's display data (no preview address). */
@Serializable
data class MessageSongDto(
    @SerialName("song_id") val songId: String,
    val title: String,
    @SerialName("artist_names") val artistNames: String,
    @SerialName("album_title") val albumTitle: String? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("external_url") val externalUrl: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0,
)

@Serializable
data class NewMessageDto(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("client_id") val clientId: String,
    val kind: String,
    val body: String? = null,
)
