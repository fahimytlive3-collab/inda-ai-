package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_sessions")
data class ChatSession(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sessionId: Int,
    val role: String, // "user" or "model"
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    
    // Machine-readable Structured Metadata
    val promptHash: String = "",
    val modelId: String = "",
    val tokensUsed: Int = 0,
    val citationsJson: String = "[]", // JSON representation of web sources
    
    // Feature 1: "Thought Trails"
    val thoughtTrail: String = "", // Internal reasoning or cross-referenced sources
    
    // Feature 2: Prompt Versioning
    val promptVersion: Int = 1, // e.g., 1 for initial prompt text, 2 for edit, etc.
    val originalPromptText: String = "", 
    val activeVersion: Boolean = true // Active prompt and response pair in current timeline
)

@Entity(tableName = "session_snapshots")
data class SessionSnapshot(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sessionId: Int,
    val snapshotName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val messageIdsJson: String // JSON array of current message IDs at this save point
)

@Entity(tableName = "thread_history")
data class ThreadHistoryItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sessionId: Int,
    val prompt: String,
    val response: String,
    val timestamp: Long = System.currentTimeMillis(),
    val threadJson: String // Structured JSON containing: timestamp, prompt, response
)

data class ConversationThreadData(
    val sessionId: Int,
    val sessionTitle: String,
    val timestamp: Long,
    val prompt: String,
    val response: String,
    val modelId: String
)
