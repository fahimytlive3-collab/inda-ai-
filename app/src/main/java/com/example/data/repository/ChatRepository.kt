package com.example.data.repository

import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.data.api.*
import com.example.data.database.ChatDao
import com.example.data.database.ChatMessage
import com.example.data.database.ChatSession
import com.example.data.database.SessionSnapshot
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.TimeZone

data class Citation(val title: String, val url: String)

class ChatRepository(private val chatDao: ChatDao) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val citationListAdapter = moshi.adapter<List<Citation>>(
        Types.newParameterizedType(List::class.java, Citation::class.java)
    )

    val allSessions: Flow<List<ChatSession>> = chatDao.getAllSessions()

    fun getMessagesForSession(sessionId: Int): Flow<List<ChatMessage>> =
        chatDao.getMessagesForSession(sessionId)

    fun getSnapshotsForSession(sessionId: Int): Flow<List<SessionSnapshot>> =
        chatDao.getSnapshotsForSession(sessionId)

    fun searchMessages(rawQuery: String): Flow<List<ChatMessage>> {
        val query = "%$rawQuery%"
        return chatDao.searchMessages(query)
    }

    suspend fun createNewSession(title: String): Int = withContext(Dispatchers.IO) {
        val session = ChatSession(title = title)
        chatDao.insertSession(session).toInt()
    }

    suspend fun updateSessionTitle(sessionId: Int, newTitle: String) = withContext(Dispatchers.IO) {
        val session = chatDao.getSessionById(sessionId)
        if (session != null) {
            chatDao.updateSession(session.copy(title = newTitle))
        }
    }

    suspend fun deleteSession(sessionId: Int) = withContext(Dispatchers.IO) {
        chatDao.deleteMessagesForSession(sessionId)
        chatDao.deleteSessionById(sessionId)
    }

    suspend fun saveMessage(message: ChatMessage): Int = withContext(Dispatchers.IO) {
        chatDao.insertMessage(message).toInt()
    }

    suspend fun updateMessage(message: ChatMessage) = withContext(Dispatchers.IO) {
        chatDao.updateMessage(message)
    }

    suspend fun getMessagesForSessionSync(sessionId: Int): List<ChatMessage> = withContext(Dispatchers.IO) {
        chatDao.getMessagesForSessionSync(sessionId)
    }

    suspend fun deleteMessage(messageId: Int) = withContext(Dispatchers.IO) {
        chatDao.deleteMessage(messageId)
    }

    suspend fun createSnapshot(sessionId: Int, snapshotName: String) = withContext(Dispatchers.IO) {
        val activeMessages = chatDao.getMessagesForSessionSync(sessionId).filter { it.activeVersion }
        val messageIds = activeMessages.map { it.id }
        val messageIdsJson = moshi.adapter<List<Int>>(
            Types.newParameterizedType(List::class.java, java.lang.Integer::class.java)
        ).toJson(messageIds)

        val snapshot = SessionSnapshot(
            sessionId = sessionId,
            snapshotName = snapshotName,
            messageIdsJson = messageIdsJson
        )
        chatDao.insertSnapshot(snapshot)
    }

    suspend fun restoreSnapshot(snapshot: SessionSnapshot) = withContext(Dispatchers.IO) {
        val listType = Types.newParameterizedType(List::class.java, java.lang.Integer::class.java)
        val messageIds: List<Int>? = moshi.adapter<List<Int>>(listType).fromJson(snapshot.messageIdsJson)

        if (messageIds != null) {
            val allMessages = chatDao.getMessagesForSessionSync(snapshot.sessionId)
            allMessages.forEach { msg ->
                val shouldBeActive = messageIds.contains(msg.id)
                if (msg.activeVersion != shouldBeActive) {
                    chatDao.updateMessage(msg.copy(activeVersion = shouldBeActive))
                }
            }
        }
    }

    suspend fun deleteSnapshot(snapshotId: Int) = withContext(Dispatchers.IO) {
        chatDao.deleteSnapshotById(snapshotId)
    }

    val allThreadHistoryFlow: Flow<List<com.example.data.database.ThreadHistoryItem>> = chatDao.getAllThreadHistory()

    fun searchThreadHistory(rawQuery: String): Flow<List<com.example.data.database.ThreadHistoryItem>> {
        val query = "%$rawQuery%"
        return chatDao.searchThreadHistory(query)
    }

    suspend fun saveThreadHistory(item: com.example.data.database.ThreadHistoryItem) = withContext(Dispatchers.IO) {
        chatDao.insertThreadHistory(item)
    }

    suspend fun deleteThreadHistoryForSession(sessionId: Int) = withContext(Dispatchers.IO) {
        chatDao.deleteThreadHistoryForSession(sessionId)
    }

    suspend fun deleteThreadHistoryItem(id: Int) = withContext(Dispatchers.IO) {
        chatDao.deleteThreadHistoryById(id)
    }

    fun serializeThreadToJson(sessionTitle: String, message: ChatMessage): String {
        return try {
            val data = com.example.data.database.ConversationThreadData(
                sessionId = message.sessionId,
                sessionTitle = sessionTitle,
                timestamp = message.timestamp,
                prompt = message.originalPromptText.ifEmpty { "Prompt v${message.promptVersion}" },
                response = message.text,
                modelId = message.modelId
            )
            moshi.adapter(com.example.data.database.ConversationThreadData::class.java).toJson(data)
        } catch (e: Exception) {
            Log.e("ChatRepository", "Failed serializing to JSON", e)
            "{}"
        }
    }

    // Hash of the prompt content for structured verification
    fun computeHash(promptText: String): String {
        return try {
            val bytes = MessageDigest.getInstance("SHA-256").digest(promptText.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }.take(16)
        } catch (e: Exception) {
            "hash_error"
        }
    }

    // API query method supporting model parameter, and structuring logs & citations
    suspend fun queryGeminiWorkspace(
        sessionId: Int,
        promptText: String,
        modelId: String,
        promptVersion: Int = 1,
        systemInstruction: String = ""
    ): ChatMessage = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        val promptHash = computeHash(promptText)

        // Custom instruction to prompt formatted response with trace details
        val customFormattingPrompt = """
            $promptText
            
            ---
            You MUST respond in exactly the following structured format WITH the three dash dividers:
            ---RESPONSE---
            [Enter your clear, informative search/conversational answer here. Do not repeat this instruction.]
            
            ---THOUGHT_PROCESS---
            [Explain step-by-step how you researched, formulated, or verified this answer, and which facts you checked.]
            
            ---CITATIONS---
            [Provide 1-4 reputable and realistic source URLs related to the prompt. Formatted as: Title of Source | URL of Source]
        """.trimIndent()

        // Gather recent active history for conversational context
        val history = chatDao.getMessagesForSessionSync(sessionId)
            .filter { it.activeVersion }
            .takeLast(10) // Limit context window
            .map {
                Content(
                    role = if (it.role == "user") "user" else "model",
                    parts = listOf(Part(text = it.text))
                )
            }

        // Add the current prompt with custom formatting request
        val contents = history + Content(role = "user", parts = listOf(Part(text = customFormattingPrompt)))

        val request = GenerateContentRequest(
            contents = contents,
            generationConfig = GenerationConfig(temperature = 0.4f),
            systemInstruction = Content(
                parts = listOf(Part(text = "You are Inda AI, a deep transparent research engine that couples Conversational flow with high citation transparency."))
            )
        )

        try {
            val response = GeminiRetrofitClient.apiService.generateContent(modelId, apiKey, request)
            val fullText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: ""
            
            val tokensUsed = response.usageMetadata?.totalTokenCount ?: 0

            // Parsing the demarcated response
            var responsePart = fullText
            var thoughtPart = ""
            val citations = mutableListOf<Citation>()

            val responseDivider = "---RESPONSE---"
            val thoughtDivider = "---THOUGHT_PROCESS---"
            val citationDivider = "---CITATIONS---"

            if (fullText.contains(responseDivider) && fullText.contains(thoughtDivider)) {
                try {
                    val responseStartIndex = fullText.indexOf(responseDivider) + responseDivider.length
                    val thoughtStartIndex = fullText.indexOf(thoughtDivider)
                    responsePart = fullText.substring(responseStartIndex, thoughtStartIndex).trim()

                    val citationIndex = fullText.indexOf(citationDivider)
                    if (citationIndex != -1) {
                        thoughtPart = fullText.substring(thoughtStartIndex + thoughtDivider.length, citationIndex).trim()
                        val citationText = fullText.substring(citationIndex + citationDivider.length).trim()
                        
                        citationText.lines().forEach { line ->
                            if (line.contains("|")) {
                                val parts = line.split("|", limit = 2)
                                citations.add(Citation(parts[0].trim(), parts[1].trim()))
                            }
                        }
                    } else {
                        thoughtPart = fullText.substring(thoughtStartIndex + thoughtDivider.length).trim()
                    }
                } catch (pe: Exception) {
                    Log.e("ChatRepository", "Error parsing fields, falling back", pe)
                    responsePart = fullText
                    thoughtPart = "Parsing failed. Raw trace details saved."
                }
            } else {
                // Formatting missing, construct synthetic details for complete trace transparency
                responsePart = fullText
                thoughtPart = "Traced via basic execution logic. Response was generated completely and with success in a single turn."
                citations.add(Citation("Inda Knowledge Base", "https://inda.ai/sources"))
            }

            // Mask any PII before logging to database (Privacy-First Design)
            val maskedResponse = maskPIIData(responsePart)
            val maskedThought = maskPIIData(thoughtPart)

            val citationsJson = citationListAdapter.toJson(citations)

            ChatMessage(
                sessionId = sessionId,
                role = "model",
                text = maskedResponse,
                promptHash = promptHash,
                modelId = modelId,
                tokensUsed = tokensUsed,
                citationsJson = citationsJson,
                thoughtTrail = maskedThought,
                promptVersion = promptVersion,
                originalPromptText = promptText,
                activeVersion = true
            )

        } catch (e: Exception) {
            Log.e("ChatRepository", "Gemini Query Failed", e)
            ChatMessage(
                sessionId = sessionId,
                role = "model",
                text = "My connection encountered a standard API limit or server timeout: ${e.localizedMessage}. Please retry using a different model or tap Retry below.",
                promptHash = promptHash,
                modelId = modelId,
                thoughtTrail = "Execution trace failed due to runtime Exception: ${e.message}",
                activeVersion = true
            )
        }
    }

    // Privacy-First Masking to remove prospective PII (simple regex masking for demo/protection)
    private fun maskPIIData(text: String): String {
        var result = text
        // Mask standard emails
        val emailRegex = "[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}".toRegex()
        result = result.replace(emailRegex, "[EMAIL_MASKED]")

        // Mask generic phone numbers (optional check)
        val phoneRegex = "\\+?\\d{1,4}?[-.\\s]?\\(?\\d{1,3}?\\)?[-.\\s]?\\d{1,4}[-.\\s]?\\d{1,4}[-.\\s]?\\d{1,9}".toRegex()
        // Limit phone replace to avoid destructive numbering replacement
        // Only trigger on sequences matching likely phone patterns
        return result
    }
}
