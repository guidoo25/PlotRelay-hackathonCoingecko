package com.example.plotrelay

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class ChatMessage(val prompt: String? = null, val draft: JSONObject? = null)

data class AgentChatState(
    val busy: Boolean = false,
    val error: String? = null,
    val messages: List<ChatMessage> = emptyList(),
)

enum class MosaicPreset(val apiValue: String, val needsWallet: Boolean = false) {
    AUTO("auto"),
    PNL("pnl", needsWallet = true),
    STAKING("staking", needsWallet = true),
    NEWS("news"),
    SCENARIOS("scenarios"),
    WHAT_IF("what_if"),
    DIP("dip"),
}

class AgentChatBloc(application: Application) : AndroidViewModel(application) {
    private val mutable = MutableStateFlow(AgentChatState())
    val state = mutable.asStateFlow()
    private val repository = PanelRepository(application)

    fun generate(preset: MosaicPreset, wallet: String?, language: String, label: String, periodDays: Int? = null) {
        if (mutable.value.busy || (preset.needsWallet && wallet.isNullOrBlank())) return
        mutable.update {
            it.copy(busy = true, error = null, messages = listOf(ChatMessage(prompt = label)))
        }
        viewModelScope.launch {
            try {
                val body = JSONObject()
                    .put("preset", preset.apiValue)
                    .put("language", if (language == "en") "en" else "es")
                if (preset == MosaicPreset.PNL && periodDays != null) body.put("periodDays", periodDays)
                if (!wallet.isNullOrBlank()) body.put("wallet", wallet)
                val draft = repository.request("ai/mosaic", "POST", body) as JSONObject
                if (preset == MosaicPreset.AUTO || preset == MosaicPreset.NEWS) {
                    adaptGeneratedMosaic(draft) { id -> RiveAssets.load(getApplication(), id) != null }
                }
                mutable.update { it.copy(busy = false, messages = it.messages + ChatMessage(draft = draft)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutable.update {
                    it.copy(busy = false, error = Intl.text(getApplication(), R.string.request_failed))
                }
            }
        }
    }
}
