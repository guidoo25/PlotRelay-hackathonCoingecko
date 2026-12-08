package com.example.plotrelay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun Board(
    spec: JSONObject,
    repository: PanelRepository,
    modifier: Modifier = Modifier,
    single: Boolean = false,
    layoutOverride: JSONArray? = null,
    preview: Boolean = false,
) {
    val savedLayout = remember(spec) { PanelRepository.layout(spec) }
    val chartContent = remember(savedLayout) {
        savedLayout.objects().flatMap { block ->
            block.optJSONArray("cells")?.objects().orEmpty().flatMap { cell ->
                listOfNotNull(cell.optJSONObject("chart"), cell.optJSONObject("miniChart"))
                    .map { it.toString() }
            }
        }
    }
    BoxWithConstraints(modifier) {
        val width = (maxWidth.value * 2).toInt().coerceIn(120, 1600)
        val height =
            if (maxHeight.value.isFinite()) (maxHeight.value * 2).toInt().coerceIn(120, 1600)
            else 520
        val renderer by
            produceState<PlotRelayMosaicRenderer?>(
                null,
                chartContent,
                repository.base,
                preview,
                LocalAppLanguage.current,
            ) {
                value = repository.prepareRenderer(spec, single = true, preview = preview)
            }
        val description = tr(R.string.market_panel)
        val ready = renderer
        if (ready == null) {
            Box(
                Modifier.fillMaxSize().background(Color(0xFF252525)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Violet, modifier = Modifier.size(24.dp))
            }
        } else {
            val slots =
                if (single)
                    listOf(
                        PlotRelayMosaicRenderer.ChartSlot(
                            spec.optJSONArray("charts")?.optJSONObject(0) ?: JSONObject(),
                            android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat()),
                        )
                    )
                else ready.chartSlots(layoutOverride ?: savedLayout, width, height)
            val scaleX = maxWidth.value / width
            val scaleY = (if (maxHeight.value.isFinite()) maxHeight.value else height / 2f) / height
            slots.forEachIndexed { index, slot ->
                key(index, slot.chart.optString("pool"), slot.chart.optString("visualization")) {
                    val visualization = slot.chart.optString("visualization")
                    val isRive = visualization.isNotEmpty() && visualization != "classic"
                    var visible by remember { mutableStateOf(false) }
                    Box(
                        Modifier.offset(
                                (slot.bounds.left * scaleX).dp,
                                (slot.bounds.top * scaleY).dp,
                            )
                            .size(
                                (slot.bounds.width() * scaleX).dp,
                                (slot.bounds.height() * scaleY).dp,
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .then(if (isRive) Modifier.onGloballyPositioned {
                                val bounds = it.boundsInWindow()
                                visible = bounds.width > 0f && bounds.height > 0f
                            } else Modifier)
                    ) {
                        if (visualization in marketGridScenes) {
                            MarketGridPanel(slot.chart, repository, visible)
                        } else if (visualization == "balance-v1") {
                            BalancePanel(ready.balanceData(slot.chart), Modifier.fillMaxSize(), visible)
                        } else if (visualization in pnlScenes ||
                            visualization == "prism-yield-v1" && WalletPanelSource.from(slot.chart) != null) {
                            WalletMetricsRivePanel(slot.chart, repository, visible)
                        } else if (visualization == "prism-yield-v1") {
                            YieldPrismPanel(slot.chart, Modifier.fillMaxSize(), visible)
                        } else if (slot.chart.optString("visualization") in portfolioRiveScenes) {
                            PortfolioRivePanel(visualization, Modifier.fillMaxSize(), visible,
                                slot.chart.optString("portfolioWallet"), repository.walletData,
                                slot.chart.optJSONArray("customTokens")?.objects().orEmpty())
                        } else if (visualization.isNotEmpty() && visualization != "classic") {
                            GenericRivePanel(visualization, Modifier.fillMaxSize(), visible)
                        } else {
                            androidx.compose.ui.viewinterop.AndroidView(
                                factory = { AnimatedChartView(it) },
                                modifier = Modifier.fillMaxSize(),
                                update = { view ->
                                    view.renderer = ready
                                    view.chart = slot.chart
                                    view.description = description
                                    view.invalidate()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GenericRivePanel(id: String, modifier: Modifier = Modifier, playing: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var failure by remember(id) { mutableStateOf(false) }
    val bytes by produceState<ByteArray?>(null, id) {
        value = RiveAssets.load(context, id)
        failure = value == null
    }
    Box(modifier.background(Color(0xFFFBF8FF)), contentAlignment = Alignment.Center) {
        if (failure) {
            androidx.compose.material3.Text(tr(R.string.balance_load_error), color = Color(0xFF6A607E))
        } else {
            val loaded = bytes
            if (loaded == null) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), color = Violet)
            } else {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        app.rive.runtime.kotlin.RiveAnimationView(ctx).apply {
                            setRiveBytes(loaded, autoBind = true, fit = app.rive.runtime.kotlin.core.Fit.CONTAIN)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.stop() },
                    update = { view ->
                        if (playing && android.animation.ValueAnimator.areAnimatorsEnabled()) view.play()
                        else view.pause()
                    },
                )
            }
        }
    }
}
