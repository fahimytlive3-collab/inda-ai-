package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.database.ChatMessage
import com.example.data.database.ChatSession
import com.example.data.database.SessionSnapshot
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val repository = ChatRepository(database.chatDao())

    val allSessions: StateFlow<List<ChatSession>> = repository.allSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentSessionId = MutableStateFlow<Int?>(null)

    val currentMessages: StateFlow<List<ChatMessage>> = currentSessionId
        .flatMapLatest { sessionId ->
            if (sessionId != null) {
                repository.getMessagesForSession(sessionId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentSnapshots: StateFlow<List<SessionSnapshot>> = currentSessionId
        .flatMapLatest { sessionId ->
            if (sessionId != null) {
                repository.getSnapshotsForSession(sessionId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchQuery = MutableStateFlow("")

    val allThreadHistory: StateFlow<List<com.example.data.database.ThreadHistoryItem>> = repository.allThreadHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchResults: StateFlow<List<ChatMessage>> = searchQuery
        .debounce(300)
        .flatMapLatest { query ->
            if (query.trim().length >= 2) {
                repository.searchMessages(query.trim())
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchThreadHistoryResults: StateFlow<List<com.example.data.database.ThreadHistoryItem>> = searchQuery
        .debounce(300)
        .flatMapLatest { query ->
            if (query.trim().length >= 2) {
                repository.searchThreadHistory(query.trim())
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isLoading = MutableStateFlow(false)
    val selectedModelId = MutableStateFlow("gemini-3.5-flash") // Default model

    init {
        // Open the most recent session or create an initial playground session
        viewModelScope.launch {
            repository.allSessions.firstOrNull()?.let { list ->
                if (list.isNotEmpty()) {
                    currentSessionId.value = list.first().id
                } else {
                    createNewSession("Research Artifact 1")
                }
            } ?: run {
                createNewSession("Research Artifact 1")
            }
        }
    }

    fun selectSession(sessionId: Int) {
        currentSessionId.value = sessionId
    }

    fun createNewSession(title: String) {
        viewModelScope.launch {
            val newId = repository.createNewSession(title)
            currentSessionId.value = newId
        }
    }

    fun deleteSession(sessionId: Int) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            repository.deleteThreadHistoryForSession(sessionId)
            if (currentSessionId.value == sessionId) {
                val list = repository.allSessions.first()
                currentSessionId.value = list.firstOrNull()?.id
            }
        }
    }

    fun updateSessionTitle(sessionId: Int, title: String) {
        viewModelScope.launch {
            repository.updateSessionTitle(sessionId, title)
        }
    }

    // Submit Prompt (standard input interaction)
    fun sendPrompt(text: String) {
        val sessionId = currentSessionId.value ?: return
        if (text.isBlank()) return

        viewModelScope.launch {
            isLoading.value = true

            // Save user prompt
            val userMsg = ChatMessage(
                sessionId = sessionId,
                role = "user",
                text = text,
                modelId = selectedModelId.value,
                promptVersion = 1,
                originalPromptText = text,
                activeVersion = true
            )
            repository.saveMessage(userMsg)

            // Auto-rename session title if empty or default placeholder
            val currentMsgs = currentMessages.value
            if (currentMsgs.isEmpty()) {
                val briefTitle = if (text.length > 25) text.take(22) + "..." else text
                repository.updateSessionTitle(sessionId, briefTitle)
            }

            // Post REST call
            val responseMsg = repository.queryGeminiWorkspace(
                sessionId = sessionId,
                promptText = text,
                modelId = selectedModelId.value
            )
            repository.saveMessage(responseMsg)

            val sessionTitle = allSessions.value.find { it.id == sessionId }?.title ?: "Research Artifact"
            val threadJson = repository.serializeThreadToJson(sessionTitle, responseMsg.copy(originalPromptText = text))
            repository.saveThreadHistory(
                com.example.data.database.ThreadHistoryItem(
                    sessionId = sessionId,
                    prompt = text,
                    response = responseMsg.text,
                    timestamp = responseMsg.timestamp,
                    threadJson = threadJson
                )
            )

            isLoading.value = false
        }
    }

    // Refinement/Editing (Prompt Versioning)
    fun refinePrompt(oldMessage: ChatMessage, newText: String) {
        val sessionId = currentSessionId.value ?: return
        if (newText.isBlank()) return

        viewModelScope.launch {
            isLoading.value = true

            // Mark old message and all subsequent messages in this thread branch as inactive
            val allMsgs = repository.getMessagesForSessionSync(sessionId)
            allMsgs.filter { it.timestamp >= oldMessage.timestamp }.forEach {
                repository.updateMessage(it.copy(activeVersion = false))
            }

            // Save the new version user prompt
            val newVersionNumber = oldMessage.promptVersion + 1
            val userMsg = ChatMessage(
                sessionId = sessionId,
                role = "user",
                text = newText,
                modelId = selectedModelId.value,
                promptVersion = newVersionNumber,
                originalPromptText = oldMessage.originalPromptText.ifEmpty { oldMessage.text },
                activeVersion = true
            )
            repository.saveMessage(userMsg)

            // Make the REST API call
            val responseMsg = repository.queryGeminiWorkspace(
                sessionId = sessionId,
                promptText = newText,
                modelId = selectedModelId.value,
                promptVersion = newVersionNumber
            )
            repository.saveMessage(responseMsg)

            val sessionTitle = allSessions.value.find { it.id == sessionId }?.title ?: "Research Artifact"
            val threadJson = repository.serializeThreadToJson(sessionTitle, responseMsg.copy(originalPromptText = newText))
            repository.saveThreadHistory(
                com.example.data.database.ThreadHistoryItem(
                    sessionId = sessionId,
                    prompt = newText,
                    response = responseMsg.text,
                    timestamp = responseMsg.timestamp,
                    threadJson = threadJson
                )
            )

            isLoading.value = false
        }
    }

    // Switch Prompt Version in timeline active state
    fun switchPromptVersion(oldMessage: ChatMessage, targetVersion: Int) {
        val sessionId = currentSessionId.value ?: return
        viewModelScope.launch {
            val allMsgs = repository.getMessagesForSessionSync(sessionId)
            val originalPrompt = oldMessage.originalPromptText.ifEmpty { oldMessage.text }

            // Group all message versions related to this edited prompt
            val affectedGroup = allMsgs.filter {
                (it.originalPromptText == originalPrompt || it.text == originalPrompt)
            }

            // Update active state in room database
            allMsgs.forEach { msg ->
                if (msg.originalPromptText == originalPrompt || msg.text == originalPrompt) {
                    val targetActiveState = msg.promptVersion == targetVersion
                    if (msg.activeVersion != targetActiveState) {
                        repository.updateMessage(msg.copy(activeVersion = targetActiveState))
                    }
                }
            }
        }
    }

    // "Actionable Logs": Retry Prompt with a different model
    fun retryWithModel(userPromptMsg: ChatMessage, targetModelId: String) {
        val sessionId = currentSessionId.value ?: return
        viewModelScope.launch {
            isLoading.value = true

            // Locate existing reply generated after this user prompt, and mark it inactive
            val allMsgs = repository.getMessagesForSessionSync(sessionId)
            val indexInDb = allMsgs.indexOfFirst { it.id == userPromptMsg.id }
            if (indexInDb != -1 && indexInDb + 1 < allMsgs.size) {
                val nextMsg = allMsgs[indexInDb + 1]
                if (nextMsg.role == "model") {
                    repository.updateMessage(nextMsg.copy(activeVersion = false))
                }
            }

            // Query using the other model
            val responseMsg = repository.queryGeminiWorkspace(
                sessionId = sessionId,
                promptText = userPromptMsg.text,
                modelId = targetModelId,
                promptVersion = userPromptMsg.promptVersion
            )
            repository.saveMessage(responseMsg)

            val sessionTitle = allSessions.value.find { it.id == sessionId }?.title ?: "Research Artifact"
            val threadJson = repository.serializeThreadToJson(sessionTitle, responseMsg.copy(originalPromptText = userPromptMsg.text))
            repository.saveThreadHistory(
                com.example.data.database.ThreadHistoryItem(
                    sessionId = sessionId,
                    prompt = userPromptMsg.text,
                    response = responseMsg.text,
                    timestamp = responseMsg.timestamp,
                    threadJson = threadJson
                )
            )

            isLoading.value = false
        }
    }

    // Save Point Snapshot
    fun saveSnapshot(name: String) {
        val sessionId = currentSessionId.value ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createSnapshot(sessionId, name)
        }
    }

    // Restore conversation to Save Point Snapshot
    fun restoreSnapshot(snapshot: SessionSnapshot) {
        viewModelScope.launch {
            repository.restoreSnapshot(snapshot)
        }
    }

    // Delete a Snapshot
    fun deleteSnapshot(snapshotId: Int) {
        viewModelScope.launch {
            repository.deleteSnapshot(snapshotId)
        }
    }

    // Delete static database thread history item
    fun deleteThreadHistoryItem(id: Int) {
        viewModelScope.launch {
            repository.deleteThreadHistoryItem(id)
        }
    }
}
