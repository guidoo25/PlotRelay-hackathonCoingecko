package com.example.plotrelay

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Fit
import app.rive.runtime.kotlin.core.RiveRenderImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject

@Composable
internal fun MarketGridPanel(chart: JSONObject, repository: PanelRepository, visible: Boolean, placement: MosaicPlacement?) {
    val context = LocalContext.current
    val locale = LanguageSettings.current(context).locale
    val id = chart.optString("visualization")
    val scene = marketGridScenes.getValue(id)
    val source = WalletPanelSource.from(chart)
    val customKey = chart.optJSONArray("customTokens")?.toString().orEmpty()
    var failed by remember(id, source, customKey) { mutableStateOf(false) }
    val grid by produceState<MarketGridData?>(null, id, source, customKey, repository, locale) {
        value = null
        failed = false
        if (source == null && customKey.isEmpty() && id != GM_REKT_CLOCK) return@produceState
        try {
            val raw = source?.let { repository.walletData.panelSource(it) } ?: JSONObject()
            val snapshot = applyCustomTokens(chart, raw) ?: raw
            value = prepareMarketGrid(id, snapshot, repository.walletData, locale)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (id == GM_REKT_CLOCK) value = prepareMarketGrid(id, JSONObject(), repository.walletData, locale)
            else failed = true
        }
    }
    val bytes by produceState<ByteArray?>(null, id) {
        value = RiveAssets.load(context, id)
        if (value == null) failed = true
    }
    val clock by produceState(emptyMap<String, String>(), id, visible, locale) {
        if (id == GM_REKT_CLOCK) {
            do {
                value = clockFields(locale)
                if (visible) delay(60_000 - System.currentTimeMillis() % 60_000)
            } while (visible)
        }
    }
    val snapshot = grid
    val asset = bytes
    when {
        source == null && id != GM_REKT_CLOCK -> Text(tr(R.string.wallet_source_required))
        failed -> Text(tr(R.string.wallet_unavailable))
        snapshot == null || asset == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        else -> key(id, source, snapshot, placement) {
            var riveView by remember { mutableStateOf<RiveAnimationView?>(null) }
            RiveAmbientMotion(riveView, id, visible)
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val layout = if (id.usesMosaicRiveLayout()) WhalePanelLayout.from(placement) else null
                val adaptiveFit = if (layout != null) app.rive.runtime.kotlin.core.Fit.COVER
                    else riveFitFor(id, maxWidth.value, maxHeight.value)
                AndroidView(
                    factory = { ctx ->
                        RiveAnimationView(ctx).apply {
                            riveView = this
                            try {
                                setRiveBytes(asset, artboardName = layout?.artboard ?: scene.artboard, stateMachineName = scene.machine,
                                    autoplay = false, autoBind = true, fit = adaptiveFit)
                                val model = checkNotNull(stateMachines.firstOrNull()?.viewModelInstance)
                                (snapshot.labels + clock).forEach { (name, value) -> model.getStringProperty(name).value = value }
                                snapshot.states.forEach { (name, value) -> model.getBooleanProperty(name).value = value }
                                if (id == ORDER_FLOW_GRID) snapshot.hiddenSlots.forEach { index ->
                                    model.getNumberProperty("slot${index}Visible").value = 0f
                                }
                                snapshot.logos.forEach { (name, bytes) ->
                                    val image = RiveRenderImage.fromEncoded(bytes)
                                    try { model.getImageProperty(name).set(image) } finally { image.release() }
                                }
                                setOnClickListener { model.getTriggerProperty("pulseTrigger").trigger() }
                            } catch (_: Exception) {
                                failed = true
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = {
                        if (id == GM_REKT_CLOCK) {
                            it.stateMachines.firstOrNull()?.viewModelInstance?.let { model ->
                                clock.forEach { (name, value) -> model.getStringProperty(name).value = value }
                            }
                        }
                        if (visible && ValueAnimator.areAnimatorsEnabled()) it.play() else it.pause()
                    },
                    onRelease = { it.stop() },
                )
                if (id == GM_REKT_CLOCK && snapshot.hiddenSlots.isNotEmpty()) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawIntoCanvas { output ->
                            val canvas = output.nativeCanvas
                            val restore = canvas.save()
                            val scale = if (layout == null) 1f else maxOf(size.width / layout.width, size.height / layout.height)
                            if (layout == null) {
                                canvas.fitOriginalArtboard(size.width, size.height, scene.width, scene.height)
                            } else {
                                canvas.translate((size.width - layout.width * scale) / 2, (size.height - layout.height * scale) / 2)
                                canvas.scale(scale, scale)
                                canvas.fitOriginalArtboard(layout.width.toFloat(), layout.height.toFloat(), scene.width, scene.height)
                            }
                            drawClockEmptySlots(canvas, snapshot.hiddenSlots)
                            canvas.restoreToCount(restore)
                        }
                    }
                }
            }
        }
    }
}
