package com.example.plotrelay

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class ChatMessage(val prompt: String? = null, val draft: JSONObject? = null)

data class AgentChatState(
    val prompt: String = "",
    val think: Boolean = false,
    val deepSearch: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val messages: List<ChatMessage> = emptyList(),
)

sealed interface AgentChatEvent {
    data class Prompt(val value: String) : AgentChatEvent

    data object ToggleThink : AgentChatEvent

    data object ToggleSearch : AgentChatEvent

    data class Send(val wallet: String? = null, val language: String = "es") : AgentChatEvent

    data class GenerateForWallet(
        val wallet: String?,
        val language: String,
        val label: String,
    ) : AgentChatEvent

    data class Attach(val uri: Uri) : AgentChatEvent
}

class AgentChatBloc(application: Application) : AndroidViewModel(application) {
    private val mutable = MutableStateFlow(AgentChatState())
    val state = mutable.asStateFlow()
    private val repository = PanelRepository(application)

    fun dispatch(event: AgentChatEvent) {
        when (event) {
            is AgentChatEvent.Prompt ->
                mutable.update { it.copy(prompt = event.value.take(4000), error = null) }
            AgentChatEvent.ToggleThink -> mutable.update { it.copy(think = !it.think) }
            AgentChatEvent.ToggleSearch -> mutable.update { it.copy(deepSearch = !it.deepSearch) }
            is AgentChatEvent.Attach ->
                viewModelScope.launch {
                    try {
                        val text =
                            withContext(Dispatchers.IO) {
                                getApplication<Application>()
                                    .contentResolver
                                    .openInputStream(event.uri)
                                    ?.use { input ->
                                        val bytes = ByteArray(16385)
                                        var size = 0
                                        while (size < bytes.size) {
                                            val read = input.read(bytes, size, bytes.size - size)
                                            if (read < 0) break
                                            size += read
                                        }
                                        check(size <= 16384) {
                                            Intl.text(getApplication(), R.string.chat_file_large)
                                        }
                                        String(bytes, 0, size, Charsets.UTF_8)
                                    } ?: error(Intl.text(getApplication(), R.string.request_failed))
                            }
                        mutable.update {
                            it.copy(
                                prompt = (it.prompt + "\n" + text).trim().take(4000),
                                error = null,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        mutable.update { it.copy(error = e.message) }
                    }
                }
            is AgentChatEvent.Send -> send(event.wallet, event.language, null)
            is AgentChatEvent.GenerateForWallet -> send(event.wallet, event.language, event.label)
        }
    }

    private fun send(wallet: String?, language: String, quickPrompt: String?) {
        val input = mutable.value
        val promptText = (quickPrompt ?: input.prompt).trim()
        if (input.busy || promptText.isBlank()) return
        mutable.update {
            it.copy(
                prompt = if (quickPrompt == null) "" else it.prompt,
                busy = true,
                error = null,
                messages = it.messages + ChatMessage(prompt = promptText),
            )
        }
        viewModelScope.launch {
            try {
                val draft =
                    runCatching {
                        val body =
                            JSONObject().apply {
                                if (!wallet.isNullOrBlank()) put("wallet", wallet)
                                put("prompt", promptText.take(1500))
                                put("language", if (language == "en") "en" else "es")
                            }
                        repository.request("ai/mosaic", "POST", body) as JSONObject
                    }.getOrElse {
                        PanelRepository.draft(promptText).apply {
                            put("title", getString("title").take(120))
                        }
                    }
                mutable.update {
                    it.copy(
                        busy = false,
                        messages = it.messages + ChatMessage(draft = draft),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.update {
                    it.copy(
                        busy = false,
                        error = e.message ?: Intl.text(getApplication(), R.string.request_failed),
                    )
                }
            }
        }
    }
}
