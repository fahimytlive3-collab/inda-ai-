package com.example.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY createdAt DESC")
    fun getAllSessions(): Flow<List<ChatSession>>

    @Query("SELECT * FROM chat_sessions WHERE id = :id")
    suspend fun getSessionById(id: Int): ChatSession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSession): Long

    @Update
    suspend fun updateSession(session: ChatSession)

    @Query("DELETE FROM chat_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Int)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getMessagesForSession(sessionId: Int): Flow<List<ChatMessage>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getMessagesForSessionSync(sessionId: Int): List<ChatMessage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessage): Long

    @Update
    suspend fun updateMessage(message: ChatMessage)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteMessage(id: Int)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun deleteMessagesForSession(sessionId: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: SessionSnapshot): Long

    @Query("SELECT * FROM session_snapshots WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun getSnapshotsForSession(sessionId: Int): Flow<List<SessionSnapshot>>

    @Query("DELETE FROM session_snapshots WHERE id = :id")
    suspend fun deleteSnapshotById(id: Int)

    // Local Search: Finds messages containing the query string
    @Query("SELECT * FROM chat_messages WHERE text LIKE :query ORDER BY timestamp DESC")
    fun searchMessages(query: String): Flow<List<ChatMessage>>

    @Query("SELECT * FROM thread_history ORDER BY timestamp DESC")
    fun getAllThreadHistory(): Flow<List<ThreadHistoryItem>>

    @Query("SELECT * FROM thread_history WHERE prompt LIKE :query OR response LIKE :query ORDER BY timestamp DESC")
    fun searchThreadHistory(query: String): Flow<List<ThreadHistoryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThreadHistory(item: ThreadHistoryItem): Long

    @Query("DELETE FROM thread_history WHERE sessionId = :sessionId")
    suspend fun deleteThreadHistoryForSession(sessionId: Int)

    @Query("DELETE FROM thread_history WHERE id = :id")
    suspend fun deleteThreadHistoryById(id: Int)
}
