package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.data.ai.ChatbotMessage
import com.example.data.ai.ChatbotRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "chatbot_conversations")
data class ChatbotConversationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)

@Entity(
    tableName = "chatbot_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatbotConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId", "orderIndex"])]
)
data class ChatbotMessageEntity(
    @PrimaryKey
    val id: String,
    val conversationId: Long,
    val role: String,
    val text: String,
    val orderIndex: Long,
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatbotConversationSummary(
    val id: Long,
    val title: String,
    val updatedAt: Long,
    val isPinned: Boolean = false
)

@Dao
interface ChatbotDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: ChatbotConversationEntity): Long

    @Query("SELECT * FROM chatbot_conversations ORDER BY isPinned DESC, updatedAt DESC, id DESC")
    fun observeConversations(): Flow<List<ChatbotConversationEntity>>

    @Query("SELECT * FROM chatbot_conversations ORDER BY updatedAt DESC, id DESC LIMIT 1")
    suspend fun getLatestConversation(): ChatbotConversationEntity?

    @Query("UPDATE chatbot_conversations SET title = :title, updatedAt = :updatedAt WHERE id = :conversationId")
    suspend fun updateConversationHeader(conversationId: Long, title: String, updatedAt: Long)

    @Query("UPDATE chatbot_conversations SET updatedAt = :updatedAt WHERE id = :conversationId")
    suspend fun touchConversation(conversationId: Long, updatedAt: Long)

    @Query("UPDATE chatbot_conversations SET isPinned = :isPinned WHERE id = :conversationId")
    suspend fun setConversationPinned(conversationId: Long, isPinned: Boolean)

    @Query("UPDATE chatbot_conversations SET title = :title WHERE id = :conversationId")
    suspend fun renameConversation(conversationId: Long, title: String)

    @Query("SELECT * FROM chatbot_conversations ORDER BY isPinned DESC, updatedAt DESC, id DESC")
    suspend fun getAllConversationsOnce(): List<ChatbotConversationEntity>

    @Query("SELECT * FROM chatbot_conversations WHERE id = :conversationId LIMIT 1")
    suspend fun getConversationByIdOnce(conversationId: Long): ChatbotConversationEntity?

    @Query("UPDATE chatbot_conversations SET title = :title, isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :conversationId")
    suspend fun updateConversationFromCloud(
        conversationId: Long,
        title: String,
        isPinned: Boolean,
        updatedAt: Long
    )

    @Query("DELETE FROM chatbot_conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: Long)

    @Query("DELETE FROM chatbot_conversations")
    suspend fun clearAllConversations()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatbotMessageEntity)

    @Query("SELECT * FROM chatbot_messages WHERE conversationId = :conversationId ORDER BY orderIndex ASC, createdAt ASC")
    suspend fun getMessagesForConversation(conversationId: Long): List<ChatbotMessageEntity>

    @Query("SELECT * FROM chatbot_messages WHERE conversationId = :conversationId ORDER BY orderIndex ASC, createdAt ASC")
    fun observeMessagesForConversation(conversationId: Long): Flow<List<ChatbotMessageEntity>>

    @Query("SELECT COALESCE(MAX(orderIndex), -1) FROM chatbot_messages WHERE conversationId = :conversationId")
    suspend fun getMaxOrderIndex(conversationId: Long): Long

    @Query("DELETE FROM chatbot_messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: String)

    @Query("DELETE FROM chatbot_messages WHERE conversationId = :conversationId AND orderIndex > :afterOrderIndex")
    suspend fun deleteMessagesAfterOrder(conversationId: Long, afterOrderIndex: Long)

    @Query("DELETE FROM chatbot_messages")
    suspend fun clearAllMessages()
}

class ChatbotHistoryRepository(private val dao: ChatbotDao) {

    fun observeConversations(): Flow<List<ChatbotConversationSummary>> =
        dao.observeConversations().map { list ->
            list.map {
                ChatbotConversationSummary(
                    id = it.id,
                    title = it.title,
                    updatedAt = it.updatedAt,
                    isPinned = it.isPinned
                )
            }
        }

    suspend fun getLatestConversationId(): Long? = dao.getLatestConversation()?.id

    suspend fun getOrCreateLatestConversationId(defaultTitle: String = "Nova conversa"): Long {
        val existing = dao.getLatestConversation()
        if (existing != null) return existing.id
        val now = System.currentTimeMillis()
        return dao.insertConversation(
            ChatbotConversationEntity(
                title = defaultTitle,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun createConversation(title: String = "Nova conversa"): Long {
        val now = System.currentTimeMillis()
        return dao.insertConversation(
            ChatbotConversationEntity(
                title = title.take(80).ifBlank { "Nova conversa" },
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun loadMessages(conversationId: Long): List<ChatbotMessage> {
        return dao.getMessagesForConversation(conversationId).map { entity ->
            ChatbotMessage(
                id = entity.id,
                role = if (entity.role == ChatbotRole.USER.name) ChatbotRole.USER else ChatbotRole.ASSISTANT,
                text = entity.text,
                isStreaming = false
            )
        }
    }

    suspend fun saveMessage(
        conversationId: Long,
        message: ChatbotMessage,
        updateTitleIfFirstUserTurn: Boolean = false
    ) {
        val cleanText = message.text.trim()
        if (cleanText.isBlank()) return
        val existingList = dao.getMessagesForConversation(conversationId)
        val existing = existingList.firstOrNull { it.id == message.id }
        val orderIndex = existing?.orderIndex ?: (dao.getMaxOrderIndex(conversationId) + 1L)
        val now = System.currentTimeMillis()
        dao.upsertMessage(
            ChatbotMessageEntity(
                id = message.id,
                conversationId = conversationId,
                role = message.role.name,
                text = cleanText,
                orderIndex = orderIndex,
                createdAt = existing?.createdAt ?: now
            )
        )
        if (updateTitleIfFirstUserTurn && message.role == ChatbotRole.USER && orderIndex == 0L) {
            val derivedTitle = cleanText.lineSequence().firstOrNull()?.trim()?.take(48).orEmpty()
                .ifBlank { "Nova conversa" }
            dao.updateConversationHeader(conversationId, derivedTitle, now)
        } else {
            dao.touchConversation(conversationId, now)
        }
    }

    suspend fun truncateAfterMessage(conversationId: Long, anchorMessageId: String) {
        val anchor = dao.getMessagesForConversation(conversationId)
            .firstOrNull { it.id == anchorMessageId } ?: return
        dao.deleteMessagesAfterOrder(conversationId, anchor.orderIndex)
    }

    suspend fun deleteMessage(messageId: String) {
        dao.deleteMessageById(messageId)
    }

    suspend fun setConversationPinned(conversationId: Long, isPinned: Boolean) {
        dao.setConversationPinned(conversationId, isPinned)
    }

    suspend fun renameConversation(conversationId: Long, newTitle: String) {
        val clean = newTitle.trim().take(80)
        if (clean.isBlank()) return
        dao.renameConversation(conversationId, clean)
    }

    suspend fun deleteConversation(conversationId: Long) {
        dao.deleteConversation(conversationId)
    }

    suspend fun clearAll() {
        dao.clearAllMessages()
        dao.clearAllConversations()
    }

    suspend fun getAllConversationsOnce(): List<ChatbotConversationEntity> =
        dao.getAllConversationsOnce()

    suspend fun getConversationByIdOnce(conversationId: Long): ChatbotConversationEntity? =
        dao.getConversationByIdOnce(conversationId)

    suspend fun getMessageEntitiesOnce(conversationId: Long): List<ChatbotMessageEntity> =
        dao.getMessagesForConversation(conversationId)

    suspend fun upsertConversationFromCloud(
        existingLocalId: Long?,
        title: String,
        isPinned: Boolean,
        createdAtMs: Long,
        updatedAtMs: Long
    ): Long {
        val cleanTitle = title.trim().take(80).ifBlank { "Nova conversa" }
        val existing = existingLocalId?.let { dao.getConversationByIdOnce(it) }
        if (existing != null) {
            if (existing.title != cleanTitle || existing.isPinned != isPinned || existing.updatedAt < updatedAtMs) {
                dao.updateConversationFromCloud(
                    conversationId = existing.id,
                    title = cleanTitle,
                    isPinned = isPinned,
                    updatedAt = maxOf(existing.updatedAt, updatedAtMs)
                )
            }
            return existing.id
        }
        val now = System.currentTimeMillis()
        val safeCreated = createdAtMs.takeIf { it > 0L } ?: now
        val safeUpdated = updatedAtMs.takeIf { it > 0L } ?: safeCreated
        return dao.insertConversation(
            ChatbotConversationEntity(
                title = cleanTitle,
                createdAt = safeCreated,
                updatedAt = safeUpdated,
                isPinned = isPinned
            )
        )
    }

    suspend fun reconcileMessagesFromCloud(
        conversationId: Long,
        remoteMessages: List<ChatbotMessageEntity>
    ) {
        val localMessages = dao.getMessagesForConversation(conversationId)
        val remoteIds = remoteMessages.map { it.id }.toSet()
        remoteMessages.forEach { remote ->
            val current = localMessages.firstOrNull { it.id == remote.id }
            if (current == null || current.text != remote.text || current.orderIndex != remote.orderIndex || current.role != remote.role) {
                dao.upsertMessage(remote.copy(conversationId = conversationId))
            }
        }
        localMessages.forEach { local ->
            if (!remoteIds.contains(local.id)) {
                dao.deleteMessageById(local.id)
            }
        }
    }
}
