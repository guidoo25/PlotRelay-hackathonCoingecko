package com.example.plotrelay

import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.controllers.RiveFileController
import app.rive.runtime.kotlin.core.Fit
import app.rive.runtime.kotlin.core.RiveEvent

internal data class BuyHeroReadout(
    val token: String,
    val delta: String,
    val status: String,
    val comparison: String,
    val color: Int,
)

@Composable
internal fun BuyHeroRive(
    readout: BuyHeroReadout,
    showPool: Boolean,
    fairness: PriceFairness?,
    demo: Boolean,
    onModeChanged: (Boolean) -> Unit,
    onScenarioSelected: (PriceFairness) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bytes = produceState<ByteArray?>(null, context) {
        value = RiveAssets.load(context, "buy-hero-panel-v1")
    }.value
    if (bytes == null) return
    val poolLabel = tr(R.string.trade_pool_tab)
    val moveLabel = tr(R.string.trade_market_tab)
    val scenarioLabels = PriceFairness.entries.map { tr(it.label) }
    val footer = tr(R.string.trade_pool_attribution)
    val description = listOf(readout.token, if (showPool) poolLabel else moveLabel,
        readout.delta, readout.status, readout.comparison).filter(String::isNotBlank).joinToString(". ")
    val actions = buildList {
        add(CustomAccessibilityAction(poolLabel) { onModeChanged(true); true })
        add(CustomAccessibilityAction(moveLabel) { onModeChanged(false); true })
        if (demo) PriceFairness.entries.forEachIndexed { index, item ->
            add(CustomAccessibilityAction(scenarioLabels[index]) { onScenarioSelected(item); true })
        }
    }
    Box(modifier.semantics {
        contentDescription = description
        customActions = actions
    }) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = { ctx ->
                BuyHeroView(ctx).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    setRiveBytes(bytes, artboardName = "Buy Hero Panel", stateMachineName = "Buy Terminal",
                        fit = Fit.CONTAIN, autoBind = true, autoplay = true)
                    addEventListener(listener)
                }
            },
            update = { view ->
                view.onModeChanged = onModeChanged
                view.onScenarioSelected = if (demo) onScenarioSelected else null
                view.stateMachines.firstOrNull()?.viewModelInstance?.apply {
                    getNumberProperty("modeTab").value = if (showPool) 0f else 1f
                    getNumberProperty("priceFairnessState").value = fairness?.scene ?: -1f
                    getNumberProperty("demoEnabled").value = if (demo) 1f else 0f
                    getStringProperty("tokenSymbol").value = readout.token
                    getStringProperty("deltaText").value = readout.delta
                    getStringProperty("statusText").value = readout.status
                    getStringProperty("compareText").value = readout.comparison
                    getColorProperty("deltaColor").value = readout.color
                    getStringProperty("poolLabel").value = poolLabel
                    getStringProperty("moveLabel").value = moveLabel
                    getStringProperty("fairLabel").value = scenarioLabels[0]
                    getStringProperty("priceyLabel").value = scenarioLabels[1]
                    getStringProperty("overpricedLabel").value = scenarioLabels[2]
                    getStringProperty("footerText").value = footer
                }
            },
            onRelease = { view ->
                view.removeEventListener(view.listener)
                view.onModeChanged = null
                view.onScenarioSelected = null
                view.stop()
            },
        )
    }
}

private class BuyHeroView(context: Context) : RiveAnimationView(context) {
    var onModeChanged: ((Boolean) -> Unit)? = null
    var onScenarioSelected: ((PriceFairness) -> Unit)? = null

    val listener = object : RiveFileController.RiveEventListener {
        override fun notifyEvent(event: RiveEvent) {
            when (event.name) {
                "onModeChanged" -> {
                    val mode = (event.properties["modeTab"] as? Number)?.toInt() ?: return
                    post { onModeChanged?.invoke(mode == 0) }
                }
                "onScenarioSelected" -> {
                    val scene = (event.properties["priceFairnessState"] as? Number)?.toFloat() ?: return
                    val scenario = PriceFairness.entries.firstOrNull { it.scene == scene } ?: return
                    post { onScenarioSelected?.invoke(scenario) }
                }
            }
        }
    }
}
