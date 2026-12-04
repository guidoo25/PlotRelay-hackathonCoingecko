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

    data object Send : AgentChatEvent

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
            AgentChatEvent.Send -> send()
        }
    }

    private fun send() {
        val input = mutable.value
        if (input.busy || input.prompt.isBlank()) return
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val draft = PanelRepository.draft(input.prompt)
                draft.put("title",draft.getString("title").take(120))
                val charts = draft.getJSONObject("spec").getJSONArray("charts")
                if (input.deepSearch) {
                    val ticker =
                        Regex("\\$?\\b[A-Z][A-Z0-9]{1,9}\\b")
                            .findAll(input.prompt)
                            .map { it.value.removePrefix("$") }
                            .firstOrNull { it !in listOf("USD", "USDC", "DEX", "AI", "IA") }
                    val result =
                        repository.json(
                            "market/search?q=${PanelRepository.encode(ticker ?: input.prompt.trim().take(100))}"
                        )
                    val pool =
                        result
                            .optJSONArray("data")
                            ?.optJSONObject(0)
                            ?.optJSONObject("attributes")
                            ?.optString("address")
                    check(!pool.isNullOrBlank()) {
                        Intl.text(getApplication(), R.string.chat_no_pool)
                    }
                    charts.getJSONObject(0).put("pool", pool)
                }
                if (
                    input.think &&
                        charts.objects().none { it.optString("metric") == "pool_delta_summary" } &&
                        charts.length() < 12
                ) {
                    charts.put(
                        charts.getJSONObject(0).copyJson().put("metric", "pool_delta_summary")
                    )
                }
                mutable.update {
                    it.copy(
                        prompt = "",
                        busy = false,
                        messages =
                            it.messages +
                                ChatMessage(prompt = input.prompt) +
                                ChatMessage(draft = draft),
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
