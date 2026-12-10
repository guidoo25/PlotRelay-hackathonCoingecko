package com.example.plotrelay

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.RiveRenderImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject

@Composable
internal fun ExtendedRivePanel(
    id: String,
    chart: JSONObject,
    repository: PanelRepository,
    modifier: Modifier = Modifier,
    playing: Boolean,
    placement: MosaicPlacement? = null,
) {
    val context = LocalContext.current
    val locale = LanguageSettings.current(context).locale
    val spec = extendedRiveScenes.getValue(id)
    val source = WalletPanelSource.from(chart)
    val customKey = chart.optJSONArray("customTokens")?.toString().orEmpty()
    var failure by remember(id, source, customKey) { mutableStateOf(false) }

    val bytes by
        produceState<ByteArray?>(null, id) {
            value = RiveAssets.load(context, id)
            if (value == null) failure = true
        }

    val refresh = id.usesWhaleLayout() && playing
    val payload by
        produceState<RiveBindPayload?>(null, id, source, customKey, repository, locale, refresh) {
            value = null
            failure = false
            if (source == null) return@produceState
            do {
                try {
                    val snapshot = repository.walletData.panelSource(source)
                    val next = buildExtendedRivePayload(id, snapshot, repository.walletData, locale)
                    if (next != null) value = next
                    failure = value == null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failure = value == null
                }
                if (refresh) delay(60_000)
            } while (refresh)
        }

    BoxWithConstraints(
        modifier.background(riveBackgroundColor(id)),
        contentAlignment = Alignment.Center,
    ) {
        val whaleLayout = if (id.usesMosaicRiveLayout()) {
            WhalePanelLayout.forVisualization(id, WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value))
        } else null
        val adaptiveFit = if (whaleLayout != null) whaleLayout.fit(id, maxWidth.value, maxHeight.value) else riveFitFor(id, maxWidth.value, maxHeight.value)
        val loaded = bytes
        val ready = payload
        when {
            source == null ->
                Text(
                    tr(R.string.wallet_source_required),
                    color = Color(0xFFE5E0F5),
                    textAlign = TextAlign.Center,
                )
            failure ->
                Text(
                    tr(R.string.balance_load_error),
                    color = Color(0xFF6A607E),
                    textAlign = TextAlign.Center,
                )
            loaded == null || ready == null ->
                CircularProgressIndicator(Modifier.size(22.dp), color = Violet)
            else ->
                key(id, source, customKey, ready, whaleLayout) {
                    var riveView by remember { mutableStateOf<RiveAnimationView?>(null) }
                    RiveAmbientMotion(riveView, id, playing)
                    AndroidView(
                        factory = { ctx ->
                            RiveAnimationView(ctx).apply {
                                riveView = this
                                runCatching {
                                    setRiveBytes(
                                        loaded,
                                        artboardName = whaleLayout?.artboard ?: spec.artboard,
                                        stateMachineName = spec.machine,
                                        autoplay = false,
                                        autoBind = true,
                                        fit = adaptiveFit,
                                    )
                                    val model = stateMachines.firstOrNull()?.viewModelInstance
                                    if (model != null) {
                                        ready.strings.forEach { (k, v) ->
                                            runCatching { model.getStringProperty(k).value = v }
                                        }
                                        ready.numbers.forEach { (k, v) ->
                                            runCatching { model.getNumberProperty(k).value = v }
                                        }
                                        ready.booleans.forEach { (k, v) ->
                                            runCatching { model.getBooleanProperty(k).value = v }
                                        }
                                        ready.enums.forEach { (k, v) ->
                                            runCatching { model.getEnumProperty(k).value = v }
                                        }
                                        ready.colors.forEach { (k, v) ->
                                            runCatching { model.getColorProperty(k).value = v }
                                        }
                                        ready.logos.forEach { (k, logoBytes) ->
                                            RiveRenderImage.fromEncoded(logoBytes)?.let { img ->
                                                try {
                                                    runCatching { model.getImageProperty(k).set(img) }
                                                } finally {
                                                    img.release()
                                                }
                                            }
                                        }
                                        spec.clickTrigger?.let { trigger ->
                                            setOnClickListener {
                                                runCatching { model.getTriggerProperty(trigger).trigger() }
                                            }
                                        }
                                    }
                                }.onFailure { failure = true }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        onRelease = { it.stop() },
                        update = { view ->
                            view.fit = adaptiveFit
                            if (playing && ValueAnimator.areAnimatorsEnabled()) view.play()
                            else view.pause()
                        },
                    )
                }
        }
    }
}
