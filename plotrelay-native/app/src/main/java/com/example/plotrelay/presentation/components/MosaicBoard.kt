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
import androidx.compose.ui.platform.LocalView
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
    val chartContent =
            remember(savedLayout) {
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
                ) { value = repository.prepareRenderer(spec, single = true, preview = preview) }
        val description = tr(R.string.market_panel)
        val ready = renderer
        if (ready == null) {
            Box(
                    Modifier.fillMaxSize().background(Color(0xFFF3EFFA)),
                    contentAlignment = Alignment.Center,
            ) { PlotRelayLogoLoader(size = 28.dp) }
        } else {
            val slots =
                    if (single)
                            listOf(
                                    PlotRelayMosaicRenderer.ChartSlot(
                                            spec.optJSONArray("charts")?.optJSONObject(0)
                                                    ?: JSONObject(),
                                            android.graphics.RectF(
                                                    0f,
                                                    0f,
                                                    width.toFloat(),
                                                    height.toFloat()
                                            ),
                                    )
                            )
                    else ready.chartSlots(layoutOverride ?: savedLayout, width, height)
            val hostView = LocalView.current
            val scaleX = maxWidth.value / width
            val scaleY = (if (maxHeight.value.isFinite()) maxHeight.value else height / 2f) / height
            slots.forEachIndexed { index, slot ->
                key(
                    index,
                    slot.chart.optString("pool"),
                    slot.chart.optString("visualization"),
                    slot.chart.optString("tokenMint"),
                    slot.chart.optString("portfolioWallet"),
                    slot.placement,
                ) {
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
                                    .then(
                                            if (isRive)
                                                    Modifier.background(
                                                            riveBackgroundColor(visualization)
                                                    )
                                            else Modifier
                                    )
                                    .then(
                                            if (isRive)
                                                    Modifier.onGloballyPositioned {
                                                        val bounds = it.boundsInWindow()
                                                        val viewW = hostView.width.toFloat()
                                                        val viewH = hostView.height.toFloat()
                                                        visible =
                                                                bounds.width > 0f &&
                                                                        bounds.height > 0f &&
                                                                        viewW > 0f &&
                                                                        viewH > 0f &&
                                                                        bounds.bottom > 0f &&
                                                                        bounds.top < viewH &&
                                                                        bounds.right > 0f &&
                                                                        bounds.left < viewW
                                                    }
                                            else Modifier
                                    )
                    ) {
                        if (CatalogPermissions.current.locked(visualization) && visualization.availableOnDevice()) {
                            Box(Modifier.fillMaxSize().background(Color(0xFFF4F0FC)), contentAlignment = Alignment.Center) {
                                Text("PlotRelay Premium", color = Color(0xFF493477))
                            }
                        } else if (visualization in marketGridScenes) {
                            MarketGridPanel(slot.chart, repository, visible, slot.placement)
                        } else if (visualization == "balance-v1") {
                            BalancePanel(
                                    ready.balanceData(slot.chart),
                                    Modifier.fillMaxSize(),
                                    visible,
                                    slot.placement,
                            )
                        } else if (visualization in pnlScenes ||
                                        visualization == "prism-yield-v1" &&
                                                WalletPanelSource.from(slot.chart) != null
                        ) {
                            WalletMetricsRivePanel(slot.chart, repository, visible, slot.placement)
                        } else if (visualization == "prism-yield-v1") {
                            YieldPrismPanel(
                                    slot.chart,
                                    Modifier.fillMaxSize(),
                                    visible,
                                    placement = slot.placement,
                            )
                        } else if (slot.chart.optString("visualization") in portfolioRiveScenes) {
                            PortfolioRivePanel(
                                    visualization,
                                    Modifier.fillMaxSize(),
                                    visible,
                                    slot.chart.optString("portfolioWallet"),
                                    repository.walletData,
                                    slot.chart.optJSONArray("customTokens")?.objects().orEmpty(),
                                    slot.placement,
                            )
                        } else if (visualization in extendedRiveScenes || visualization.isDynamicRive()) {
                            ExtendedRivePanel(
                                    visualization,
                                    slot.chart,
                                    repository,
                                    Modifier.fillMaxSize(),
                                    visible,
                                    slot.placement,
                            )
                        } else if (visualization.isNotEmpty() && visualization != "classic") {
                            GenericRivePanel(
                                    visualization,
                                    slot.chart,
                                    repository,
                                    Modifier.fillMaxSize(),
                                    visible,
                                    slot.placement,
                            )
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
private fun GenericRivePanel(
        id: String,
        chart: JSONObject,
        repository: PanelRepository,
        modifier: Modifier = Modifier,
        playing: Boolean,
        placement: MosaicPlacement? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var failure by remember(id) { mutableStateOf(false) }
    val bytes by
            produceState<ByteArray?>(null, id) {
                value = RiveAssets.load(context, id)
                failure = value == null
            }
    val wallet = chart.optString("portfolioWallet")
    val customMint =
            chart.optJSONArray("customTokens")?.optJSONObject(0)?.optString("mint").orEmpty()
    val tokenMint = chart.optString("tokenMint")
    val pool = chart.optString("pool")
    val news by
            produceState<JSONObject?>(null, id, wallet, customMint, tokenMint, pool) {
                if (id != "news-flash-v1") return@produceState
                val q =
                        when {
                            customMint.isNotBlank() -> "?mint=${PanelRepository.encode(customMint)}"
                            tokenMint.isNotBlank() -> "?mint=${PanelRepository.encode(tokenMint)}"
                            wallet.isNotBlank() -> "?wallet=${PanelRepository.encode(wallet)}"
                            else -> "?coin_id=solana"
                        }
                value = runCatching { repository.json("market/news-flash$q") }.getOrNull()
            }
    val newsLogo by
            produceState<ByteArray?>(null, news?.optString("tokenLogoUrl")) {
                val url = news?.optString("tokenLogoUrl").orEmpty()
                if (url.startsWith("https://")) {
                    value =
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching {
                                            java.net
                                                    .URL(url)
                                                    .openConnection()
                                                    .apply {
                                                        connectTimeout = 4000
                                                        readTimeout = 4000
                                                    }
                                                    .getInputStream()
                                                    .use { it.readBytes() }
                                        }
                                        .getOrNull()
                            }
                }
            }
    BoxWithConstraints(
            modifier.background(riveBackgroundColor(id)),
            contentAlignment = Alignment.Center
    ) {
        val adaptiveLayout =
            if (id.usesMosaicRiveLayout()) {
                WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value)
            } else null
        val adaptiveFit =
            if (adaptiveLayout != null) adaptiveLayout.fit(id, maxWidth.value, maxHeight.value)
            else riveFitFor(id, maxWidth.value, maxHeight.value)
        if (failure) {
            androidx.compose.material3.Text(
                    tr(R.string.balance_load_error),
                    color = Color(0xFF6A607E)
            )
        } else {
            val loaded = bytes
            if (loaded == null) {
                PlotRelayLogoLoader(size = 24.dp)
            } else {
                key(id, news?.optString("headlineText"), newsLogo?.size, adaptiveLayout) {
                    var riveView by remember {
                        mutableStateOf<app.rive.runtime.kotlin.RiveAnimationView?>(null)
                    }
                    val animate by rememberRivePlayback(riveView, id, playing)
                    RiveAmbientMotion(riveView, id, animate)
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { ctx ->
                            app.rive.runtime.kotlin.RiveAnimationView(ctx).apply {
                                setRiveBytes(
                                    loaded,
                                    artboardName = adaptiveLayout?.artboard,
                                    autoBind = true,
                                    autoplay = false,
                                    fit = adaptiveFit,
                                )
                                riveView = this
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        onRelease = {
                            it.stop()
                            it.reset()
                        },
                        update = { view ->
                            news?.let { payload ->
                                runCatching {
                                    val model = view.stateMachines.firstOrNull()?.viewModelInstance
                                    if (model != null) {
                                        model.getStringProperty("paperTitle").value =
                                            payload.optString("paperTitle", "SOLANA DAILY")
                                        model.getStringProperty("tokenSymbol").value =
                                            payload.optString("tokenSymbol", "SOL")
                                        model.getStringProperty("priceDeltaText").value =
                                            payload.optString("priceDeltaText", "+0.0%")
                                        model.getStringProperty("headlineText").value =
                                            payload.optString("headlineText", "")
                                        model.getStringProperty("sourceText").value =
                                            payload.optString("sourceText", "COINGECKO NEWS")
                                        model.getNumberProperty("sentimentState").value =
                                            payload.optInt("sentimentState", 0).toFloat()
                                        val time = java.time.LocalTime.now()
                                            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                                        model.getStringProperty("clockText").value = time
                                        newsLogo?.let { logoBytes ->
                                            val resized =
                                                gridLogo(
                                                    logoBytes,
                                                    payload.optString("tokenSymbol", "SOL"),
                                                    size = 512,
                                                    circular = true,
                                                )
                                            app.rive.runtime.kotlin.core.RiveRenderImage.fromEncoded(resized)?.let { img ->
                                                try {
                                                    model.getImageProperty("tokenLogo").set(img)
                                                } finally {
                                                    img.release()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (animate) {
                                view.play()
                            } else {
                                view.pause()
                            }
                        },
                    )
                }
            }
        }
    }
}
        