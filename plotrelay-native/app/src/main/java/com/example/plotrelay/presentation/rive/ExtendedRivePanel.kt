package com.example.plotrelay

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
import androidx.compose.ui.graphics.asImageBitmap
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
    allowProductTap: Boolean = false,
) {
    if (!id.availableOnDevice()) {
        SeekerLockedPreview(id, modifier, repository)
        return
    }
    val context = LocalContext.current
    val locale = LanguageSettings.current(context).locale
    val dynamic = id.isDynamicRive()
    val source = WalletPanelSource.from(chart)
    val customKey = chart.optJSONArray("customTokens")?.toString().orEmpty() + chart.targetKey()
    var bytesFailure by remember(id) { mutableStateOf(false) }
    var issue by remember(id, source, customKey) { mutableStateOf<Int?>(null) }
    var payloadFailure by remember(id, source, customKey) { mutableStateOf(false) }

    var products by remember(id, source) { mutableStateOf(emptyList<JSONObject>()) }
    var remote by remember(id, source) { mutableStateOf<DynamicScene?>(null) }
    var verifiedBytes by remember(id, source) { mutableStateOf<ByteArray?>(null) }
    var rejected by remember(id, source) { mutableStateOf<String?>(null) }
    var thumbnail by remember(id, source) { mutableStateOf("visualization-assets/$id.png") }
    val bytes by
        produceState<ByteArray?>(null, id) {
            if (dynamic) return@produceState
            bytesFailure = false
            value = RiveAssets.load(context, id)
            if (value == null) {
                delay(1500)
                value = RiveAssets.load(context, id)
            }
            bytesFailure = value == null
        }

    val refresh = (dynamic || id == CART || id.usesWhaleLayout() || id.isPriceTarget()) && playing
    val payload by
        produceState<RiveBindPayload?>(null, id, source, customKey, repository, locale, refresh, rejected) {
            if (!dynamic) value = null
            payloadFailure = false
            if (source == null) return@produceState
            var attempts = 0
            do {
                try {
                    if (dynamic) {
                        val frame = repository.walletData.panelSource(source)
                        if (frame.optBoolean("disabled") || frame.optInt("minVersionCode", 1) > BuildConfig.VERSION_CODE) {
                            value = null
                            verifiedBytes = null
                            remote = null
                            payloadFailure = true
                            if (!refresh) return@produceState
                            delay(60_000)
                            continue
                        }
                        val scene = DynamicScene.parse(id, frame)
                        thumbnail = scene.thumbnail
                        val data = scene.payload(repository.walletData, true)
                        val candidates = listOfNotNull(scene.asset, scene.previous)
                        val selected = candidates.firstNotNullOfOrNull { asset ->
                            if (asset.sha == rejected) null else {
                                val current = verifiedBytes?.takeIf { remote?.sha == asset.sha }
                                (current ?: RiveAssets.verified(context, id, asset))?.let { asset to it }
                            }
                        }
                        if (selected == null) {
                            value = null
                            verifiedBytes = null
                            error("No verified revision")
                        }
                        verifiedBytes = selected.second
                        bytesFailure = false
                        remote = scene.copy(asset = selected.first)
                        products = frame.discoveryProducts()
                        value = data
                    } else {
                        val snapshot = repository.walletData.panelSource(source)
                        issue = chart.selectionIssue(snapshot)
                        value = if (issue == null) buildExtendedRivePayload(id, snapshot, repository.walletData, locale, chart = chart) else null
                        if (value == null && issue == null) issue = R.string.token_no_data
                    }
                    payloadFailure = value == null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (issue == R.string.wallet_empty) issue = null
                    payloadFailure = value == null
                }
                if (issue != null && !refresh) return@produceState
                if (issue == null && payloadFailure && attempts < 2) {
                    attempts += 1
                    delay(1500L * attempts)
                    continue
                }
                if (refresh) delay(remote?.refreshMs ?: 60_000L)
            } while (refresh || (payloadFailure && attempts < 2))
        }

    BoxWithConstraints(
        modifier.background(remote?.let { Color(it.background) } ?: riveBackgroundColor(id)),
        contentAlignment = Alignment.Center,
    ) {
        val requestedLayout = if (id.usesMosaicRiveLayout()) {
            WhalePanelLayout.forVisualization(id, WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value))
        } else null
        val whaleLayout = requestedLayout?.let { remote?.layout(it) ?: it }
        val adaptiveFit = if (whaleLayout != null) whaleLayout.fit(id, maxWidth.value, maxHeight.value) else riveFitFor(id, maxWidth.value, maxHeight.value)
        val loaded = if (dynamic) verifiedBytes else bytes
        val spec = extendedRiveScenes[id]
        val ready = payload?.forPoolLayout(id, whaleLayout)
        when {
            issue == R.string.wallet_empty -> EmptyWalletTile(id)
            issue != null -> Text(tr(issue!!), color = if (id == PRICE_TARGET_ASCENT) Color(0xFF352A25) else Color.White, textAlign = TextAlign.Center)
            id == CART && source == null -> Text(tr(R.string.cart_empty), color = Color.White, textAlign = TextAlign.Center)
            source == null ->
                Text(
                    tr(R.string.wallet_source_required),
                    color = Color(0xFFE5E0F5),
                    textAlign = TextAlign.Center,
                )
            dynamic && (bytesFailure || payloadFailure) ->
                DynamicThumbnail(id, repository, Modifier.fillMaxSize(), thumbnail, remote?.asset?.name.orEmpty(), remote?.asset?.sha.orEmpty())
            id == CART && (bytesFailure || payloadFailure) && whaleLayout != null -> {
                val fallback = remember(chart, ready, whaleLayout) {
                    cartFallback(whaleLayout,ready ?: cartPayload(chart, JSONObject())).asImageBitmap()
                }
                androidx.compose.foundation.Image(fallback,null,Modifier.fillMaxSize())
            }
            bytesFailure || payloadFailure ->
                Text(
                    tr(if (bytesFailure) R.string.balance_load_error else R.string.panel_data_error),
                    color = if (id == PNL_SUSHI_BELT) Color(0xFF232931) else if (id in setOf(CONTRACT_PASSPORT_BOARD, PORTFOLIO_ARRIVALS, DEPTH_COCKPIT_PANEL)) Color.White else Color(0xFF6A607E),
                    textAlign = TextAlign.Center,
                )
            loaded == null || ready == null ->
                PlotRelayLogoLoader(size = 26.dp)
            else ->
                key(id, source, customKey, ready, whaleLayout, remote?.sha, remote?.machine) {
                    var riveView by remember { mutableStateOf<RiveAnimationView?>(null) }
                    val animate by rememberRivePlayback(riveView, id, playing, remote?.motion)
                    if (!dynamic) RiveAmbientMotion(riveView, id, animate)
                    AndroidView(
                        factory = { ctx ->
                            RiveAnimationView(ctx).apply {
                                riveView = this
                                runCatching {
                                    setRiveBytes(
                                        loaded,
                                        artboardName = whaleLayout?.artboard ?: spec?.artboard,
                                        stateMachineName = remote?.machine ?: spec?.machine,
                                        autoplay = false,
                                        autoBind = true,
                                        fit = adaptiveFit,
                                    )
                                    val model = stateMachines.firstOrNull()?.viewModelInstance
                                    if (dynamic) checkNotNull(model)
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
                                        spec?.clickTrigger?.let { trigger ->
                                            setOnClickListener {
                                                runCatching { model.getTriggerProperty(trigger).trigger() }
                                            }
                                        }
                                    }
                                }.onFailure {
                                    bytesFailure = true
                                    if (dynamic && remote?.previous != null && remote?.asset != remote?.previous) {
                                        rejected = remote?.sha
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        onRelease = {
                            it.stop()
                            it.reset()
                        },
                        update = { view ->
                            view.fit = adaptiveFit
                            if (animate) view.play()
                            else view.pause()
                        },
                    )
                }
        }
        if (allowProductTap && id.autoMarket() && ready != null && !payloadFailure && loaded != null)
            DiscoveryTouches(products, placement, repository)
    }
}
