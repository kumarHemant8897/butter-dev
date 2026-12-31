package com.yourcompany.musicsocial.core.domain.repository

import com.yourcompany.musicsocial.core.domain.model.GroupInfo
import com.yourcompany.musicsocial.core.domain.model.ConversationSummary
import com.yourcompany.musicsocial.core.domain.model.Message
import com.yourcompany.musicsocial.core.domain.model.OutgoingMessage
import com.yourcompany.musicsocial.core.domain.model.Page
import com.yourcompany.musicsocial.core.domain.model.PageRequest
import com.yourcompany.musicsocial.core.domain.model.UserSummary
import com.yourcompany.musicsocial.core.domain.result.AppResult
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface ChatRepository {
    /** Conversations of the signed-in user, most recently active first. */
    suspend fun getConversations(): AppResult<List<ConversationSummary>>

    /**
     * The direct conversation with [userId], created on first use. Fails with AppError.Auth.Forbidden
     * unless one of the two follows the other (an accepted follow request).
     */
    suspend fun openDirectConversation(userId: String): AppResult<String>

    /** Message history, newest first, for infinite scroll upwards. */
    suspend fun getMessages(conversationId: String, page: PageRequest): AppResult<Page<Message>>

    /** Messages inserted after subscription, delivered through Supabase Realtime. */
    fun observeNewMessages(conversationId: String): Flow<Message>

    /**
     * Sends a message. [clientMessageId] is generated once per user action and reused on retry,
     * so the backend can deduplicate (unique constraint on sender_id + client_id).
     */
    suspend fun sendMessage(
        conversationId: String,
        message: OutgoingMessage,
        clientMessageId: String,
    ): AppResult<Message>

    /**
     * Marks messages up to [upTo] as read by the signed-in user. Pass the time of the newest message
     * on screen (server time), never the phone's clock, which may be wrong. Never moves backwards.
     */
    suspend fun markRead(conversationId: String, upTo: Instant): AppResult<Unit>

    /** Sets the signed-in user's reaction to a message, replacing an earlier one. Null removes it. */
    suspend fun setReaction(messageId: String, emoji: String?): AppResult<Unit>

    /**
     * Creates a group with [title] (1 to 80 characters) and [memberIds]. Only people the signed-in user
     * is connected with (a follow either way, no block) are added; the database skips anyone else.
     */
    suspend fun createGroup(title: String, memberIds: List<String>): AppResult<String>

    /** Everyone in the conversation, including the signed-in user. */
    suspend fun getMembers(conversationId: String): AppResult<List<UserSummary>>

    /** Fails with AppError.NotFound when the signed-in user is not in the group. */
    suspend fun getGroup(conversationId: String): AppResult<GroupInfo>

    /** Adds connected people to a group (see [createGroup]). They do not see earlier messages. */
    suspend fun addMembers(conversationId: String, memberIds: List<String>): AppResult<Unit>

    /** Owner only. [title] is trimmed; 1 to 80 characters. */
    suspend fun renameGroup(conversationId: String, title: String): AppResult<Unit>

    /** The signed-in user leaves the conversation; it disappears from their chat list. */
    suspend fun leave(conversationId: String): AppResult<Unit>

    companion object {
        /** Matches the conversations.title CHECK constraint. */
        const val GROUP_TITLE_MAX_LENGTH = 80

        /** Everyone in the group, including the signed-in user. Matches the database functions. */
        const val GROUP_MAX_MEMBERS = 50
    }
}
