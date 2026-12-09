package com.example.plotrelay

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

@Composable
internal fun WalletMetricsRivePanel(
        chart: JSONObject,
        repository: PanelRepository,
        playing: Boolean,
        placement: MosaicPlacement?,
) {
    val source = WalletPanelSource.from(chart)
    val context = LocalContext.current
    val visualization = chart.optString("visualization")
    val locale = LanguageSettings.current(context).locale
    var failed by remember(source) { mutableStateOf(false) }
    val data by
            produceState<JSONObject?>(null, source, repository) {
                value = null
                failed = false
                if (source != null) {
                    try {
                        value = repository.walletData.panelSource(source)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    }
                }
            }
    val attributes = remember(data, chart) { applyCustomTokens(chart, data) }
    when {
        source == null ->
                androidx.compose.material3.Text(
                        tr(R.string.wallet_source_required),
                        color = androidx.compose.ui.graphics.Color(0xFFE5E0F5),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
        failed ->
                androidx.compose.material3.Text(
                        tr(R.string.wallet_unavailable),
                        color = androidx.compose.ui.graphics.Color(0xFFE5E0F5),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
        attributes == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
        visualization == "prism-yield-v1" -> {
            val stake = WalletStake.from(attributes)
            if (stake == null)
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                                tr(R.string.wallet_no_staking),
                                color = androidx.compose.ui.graphics.Color(0xFFE5E0F5),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
            else
                    YieldPrismPanel(
                            chart.copyJson()
                                    .put("stakingProgress", stake.progress)
                                    .put("stakingDays", 0)
                                    .put("stakingRewardsSol", stake.reward ?: 0)
                                    .put("isUnstaking", stake.status == "deactivating"),
                            Modifier.fillMaxSize(),
                            playing,
                            stakeCaption =
                                    listOfNotNull(
                                                    stake.caption(locale),
                                                    stake.rewardCaption(locale)
                                            )
                                            .joinToString("\n"),
                    )
        }
        else -> {
            val rwa =
                    if (visualization == RWA_SPREAD) RwaSpreadData.from(attributes, locale)
                    else null
            val protection =
                    if (visualization == WALLET_PROTECTION) WalletProtectionData.from(attributes)
                    else null
            val xray =
                    if (visualization == XRAY_WALLET) WalletXRayData.from(attributes, locale)
                    else null
            val pnl =
                    if (visualization == RWA_SPREAD ||
                                    visualization == WALLET_PROTECTION ||
                                    visualization == XRAY_WALLET
                    )
                            null
                    else WalletPnl.from(attributes)
            if (visualization == RWA_SPREAD && rwa != null) {
                WalletRwaRive(visualization, rwa, repository.walletData, playing, placement)
            } else if (visualization == WALLET_PROTECTION && protection != null) {
                WalletProtectionRive(visualization, protection, repository.walletData, playing, placement)
            } else if (visualization == XRAY_WALLET && xray != null) {
                WalletXRayRive(visualization, xray, playing, placement)
            } else if (pnl == null || visualization == PNL_HIVE && pnl.profitableTokens == null) {
                Text(tr(R.string.wallet_unavailable))
            } else {
                WalletPnlRive(visualization, pnl, repository.walletData, locale, playing, placement)
            }
        }
    }
}

@Composable
private fun WalletProtectionRive(
        id: String,
        data: WalletProtectionData,
        icons: WalletSessionData,
        playing: Boolean,
        placement: MosaicPlacement?,
) {
    val context = LocalContext.current
    var failed by remember(id, data) { mutableStateOf(false) }
    val bytes by
            produceState<ByteArray?>(null, id) {
                value = RiveAssets.load(context, id)
                failed = value == null
            }
    val logos by
            produceState<Map<String, ByteArray>>(emptyMap(), id, data, icons) {
                val map = linkedMapOf<String, ByteArray>()
                data.slots.forEachIndexed { idx, slot ->
                    val raw =
                            if (!slot.imageUrl.isNullOrBlank()) {
                                runCatching {
                                            icons.icon(JSONObject().put("image_url", slot.imageUrl))
                                        }
                                        .getOrNull()
                            } else null
                    map["slot${idx + 1}Logo"] =
                            gridLogo(raw, slot.ticker, size = 18, circular = true)
                }
                value = map
            }
    val asset = bytes
    if (failed) Text(tr(R.string.balance_load_error))
    else if (asset != null)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                val usesMosaic = id.usesMosaicRiveLayout()
                val (legacyArtboard, machine) = pnlScenes.getValue(id)
                val artboard =
                        if (usesMosaic) WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value).artboard
                        else legacyArtboard
                val adaptiveFit =
                        if (usesMosaic) app.rive.runtime.kotlin.core.Fit.COVER
                        else riveFitFor(id, maxWidth.value, maxHeight.value)
                key(id, data, logos, artboard) {
                    var riveView by remember { mutableStateOf<RiveAnimationView?>(null) }
                    RiveAmbientMotion(riveView, id, playing)
                    AndroidView(
                            factory = { ctx ->
                                RiveAnimationView(ctx).apply {
                                    riveView = this
                                    try {
                                        setRiveBytes(
                                                asset,
                                                artboardName = artboard,
                                                stateMachineName = machine,
                                                autoplay = false,
                                                autoBind = true,
                                                fit = adaptiveFit
                                        )
                                        val model =
                                                checkNotNull(
                                                        stateMachines.firstOrNull()
                                                                ?.viewModelInstance
                                                )
                                        model.getStringProperty("headerTitle").value =
                                                data.headerTitle
                                        model.getStringProperty("clockText").value = data.clockText
                                        data.slots.forEachIndexed { idx, slot ->
                                            val n = idx + 1
                                            model.getStringProperty("slot${n}Ticker").value =
                                                    slot.ticker
                                            model.getNumberProperty("slot${n}GtScore").value =
                                                    slot.gtScore
                                            model.getStringProperty("slot${n}ScoreText").value =
                                                    slot.scoreText
                                            model.getBooleanProperty("slot${n}IsBroken").value =
                                                    slot.isBroken
                                            logos["slot${n}Logo"]?.let { logoBytes ->
                                                app.rive.runtime.kotlin.core.RiveRenderImage
                                                        .fromEncoded(logoBytes)
                                                        ?.let { img ->
                                                            try {
                                                                runCatching {
                                                                    model.getImageProperty(
                                                                                    "slot${n}Logo"
                                                                            )
                                                                            .set(img)
                                                                }
                                                            } finally {
                                                                img.release()
                                                            }
                                                        }
                                            }
                                        }
                                        setOnClickListener {
                                            model.getTriggerProperty("pulseTrigger").trigger()
                                        }
                                    } catch (_: Exception) {
                                        failed = true
                                    }
                                }
                            },
                            update = { view -> if (playing) view.play() else view.pause() },
                            modifier = Modifier.fillMaxSize(),
                    )
                }
            }
}

@Composable
private fun WalletRwaRive(
        id: String,
        rwa: RwaSpreadData,
        icons: WalletSessionData,
        playing: Boolean,
        placement: MosaicPlacement?,
) {
    val context = LocalContext.current
    var failed by remember(id, rwa) { mutableStateOf(false) }
    val bytes by
            produceState<ByteArray?>(null, id) {
                value = RiveAssets.load(context, id)
                failed = value == null
            }
    val logos by
            produceState<Map<String, ByteArray>>(emptyMap(), id, rwa, icons) {
                val map = linkedMapOf<String, ByteArray>()
                rwa.slots.forEachIndexed { idx, slot ->
                    val raw =
                            if (!slot.imageUrl.isNullOrBlank()) {
                                runCatching {
                                            icons.icon(JSONObject().put("image_url", slot.imageUrl))
                                        }
                                        .getOrNull()
                            } else null
                    map["slot${idx + 1}Logo"] =
                            gridLogo(raw, slot.ticker, size = 32, circular = true)
                }
                value = map
            }
    val asset = bytes
    if (failed) Text(tr(R.string.balance_load_error))
    else if (asset != null)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                val usesMosaic = id.usesMosaicRiveLayout()
                val (legacyArtboard, machine) = pnlScenes.getValue(id)
                val artboard =
                        if (usesMosaic) WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value).artboard
                        else legacyArtboard
                val adaptiveFit =
                        if (usesMosaic) app.rive.runtime.kotlin.core.Fit.COVER
                        else riveFitFor(id, maxWidth.value, maxHeight.value)
                key(id, rwa, logos, artboard) {
                    AndroidView(
                            factory = { ctx ->
                                RiveAnimationView(ctx).apply {
                                    try {
                                        setRiveBytes(
                                                asset,
                                                artboardName = artboard,
                                                stateMachineName = machine,
                                                autoplay = false,
                                                autoBind = true,
                                                fit = adaptiveFit
                                        )
                                        val model =
                                                checkNotNull(
                                                        stateMachines.firstOrNull()
                                                                ?.viewModelInstance
                                                )
                                        model.getStringProperty("clockText").value = rwa.clockText
                                        model.getStringProperty("marketStatusText").value =
                                                rwa.marketStatusText
                                        model.getBooleanProperty("isBullishMood").value =
                                                rwa.isBullishMood
                                        rwa.slots.forEachIndexed { idx, slot ->
                                            val n = idx + 1
                                            model.getStringProperty("slot${n}Ticker").value =
                                                    slot.ticker
                                            model.getStringProperty("slot${n}Spread").value =
                                                    slot.spreadText
                                            model.getBooleanProperty("slot${n}IsPremium").value =
                                                    slot.isPremium
                                            logos["slot${n}Logo"]?.let { logoBytes ->
                                                app.rive.runtime.kotlin.core.RiveRenderImage
                                                        .fromEncoded(logoBytes)
                                                        ?.let { img ->
                                                            try {
                                                                runCatching {
                                                                    model.getImageProperty(
                                                                                    "slot${n}Logo"
                                                                            )
                                                                            .set(img)
                                                                }
                                                            } finally {
                                                                img.release()
                                                            }
                                                        }
                                            }
                                        }
                                    } catch (_: Exception) {
                                        failed = true
                                    }
                                }
                            },
                            update = { view -> if (playing) view.play() else view.pause() },
                            modifier = Modifier.fillMaxSize(),
                    )
                }
            }
}

@Composable
private fun WalletPnlRive(
        id: String,
        pnl: WalletPnl,
        icons: WalletSessionData,
        locale: java.util.Locale,
        playing: Boolean,
        placement: MosaicPlacement?,
) {
    val context = LocalContext.current
    var failed by remember(id, pnl) { mutableStateOf(false) }
    val bytes by
            produceState<ByteArray?>(null, id) {
                value = RiveAssets.load(context, id)
                failed = value == null
            }
    val harvestLogos by
            produceState<Map<String, ByteArray>>(emptyMap(), id, pnl, icons) {
                if (id != PNL_HARVEST || pnl.slots.isEmpty()) return@produceState
                val map = linkedMapOf<String, ByteArray>()
                pnl.slots.take(12).forEachIndexed { idx, slot ->
                    val raw =
                            if (!slot.imageUrl.isNullOrBlank()) {
                                runCatching {
                                            icons.icon(JSONObject().put("image_url", slot.imageUrl))
                                        }
                                        .getOrNull()
                            } else null
                    val key = String.format(java.util.Locale.US, "slotLogo%02d", idx + 1)
                    map[key] = gridLogo(raw, slot.symbol, size = 24, circular = true)
                }
                value = map
            }
    val asset = bytes
    if (failed) Text(tr(R.string.balance_load_error))
    else if (asset != null)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                val usesMosaic = id.usesMosaicRiveLayout()
                val (legacyArtboard, machine) = pnlScenes.getValue(id)
                val artboard =
                        if (usesMosaic) WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value).artboard
                        else legacyArtboard
                val adaptiveFit =
                        if (usesMosaic) app.rive.runtime.kotlin.core.Fit.COVER
                        else riveFitFor(id, maxWidth.value, maxHeight.value)
                key(id, pnl, locale, artboard, harvestLogos) {
                    var riveView by remember { mutableStateOf<RiveAnimationView?>(null) }
                    RiveAmbientMotion(riveView, id, playing)
                    AndroidView(
                            factory = { ctx ->
                                RiveAnimationView(ctx).apply {
                                    riveView = this
                                    try {
                                        setRiveBytes(
                                                asset,
                                                artboardName = artboard,
                                                stateMachineName = machine,
                                                autoplay = false,
                                                autoBind = true,
                                                fit = adaptiveFit
                                        )
                                        val model =
                                                checkNotNull(
                                                        stateMachines.firstOrNull()
                                                                ?.viewModelInstance
                                                )
                                        if (id == PNL_HARVEST) {
                                            model.getNumberProperty("winCount").value =
                                                    pnl.winCount.toFloat()
                                            model.getNumberProperty("lossCount").value =
                                                    pnl.lossCount.toFloat()
                                            model.getBooleanProperty("hasStreakBonus").value =
                                                    pnl.hasStreakBonus
                                            model.getStringProperty("pnlSummaryText").value =
                                                    pnl.localizedSummary(locale)
                                            harvestLogos.forEach { (field, logoBytes) ->
                                                app.rive.runtime.kotlin.core.RiveRenderImage
                                                        .fromEncoded(logoBytes)
                                                        ?.let { img ->
                                                            try {
                                                                runCatching {
                                                                    model.getImageProperty(field)
                                                                            .set(img)
                                                                }
                                                            } finally {
                                                                img.release()
                                                            }
                                                        }
                                            }
                                            setOnClickListener {
                                                model.getTriggerProperty("harvestTrigger").trigger()
                                            }
                                        } else if (id == PNL_RING || id == PNL_EYE) {
                                            val totalTrades =
                                                    (pnl.winCount + pnl.lossCount).coerceAtLeast(1)
                                            val winArc =
                                                    (100f * pnl.winCount / totalTrades).coerceIn(
                                                            0f,
                                                            100f
                                                    )
                                            val liquidFill =
                                                    if (pnl.net >= 0) winArc.coerceIn(45f, 95f)
                                                    else (100f - winArc).coerceIn(10f, 55f)
                                            model.getNumberProperty("liquidFill").value = liquidFill
                                            model.getNumberProperty("realizedArc").value = winArc
                                            model.getNumberProperty("waveSpeed").value =
                                                    if (pnl.hasStreakBonus) 2.0f else 1.1f
                                            model.getStringProperty("netPnl").value =
                                                    walletUsd(pnl.net, locale)
                                        } else {
                                            pnl.labels(id, locale).forEach { (name, value) ->
                                                model.getStringProperty(name).value = value
                                            }
                                            if (id == PNL_HIVE) {
                                                model.getNumberProperty("filledCells").value =
                                                        pnl.filledCells.toFloat()
                                                model.getBooleanProperty("isNegative").value =
                                                        pnl.net < 0
                                                setOnClickListener {
                                                    model.getTriggerProperty("dripTrigger")
                                                            .trigger()
                                                }
                                            }
                                        }
                                        contentDescription =
                                                pnl.labels(id, locale).values.joinToString()
                                    } catch (_: Exception) {
                                        failed = true
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            update = {
                                if (playing && ValueAnimator.areAnimatorsEnabled()) it.play()
                                else it.pause()
                            },
                            onRelease = { it.stop() },
                    )
                }
            }
}

@Composable
private fun WalletXRayRive(
        id: String,
        data: WalletXRayData,
        playing: Boolean,
        placement: MosaicPlacement?,
) {
    val context = LocalContext.current
    var failed by remember(id, data) { mutableStateOf(false) }
    val bytes by
            produceState<ByteArray?>(null, id) {
                value = RiveAssets.load(context, id)
                failed = value == null
            }
    val asset = bytes
    if (failed) Text(tr(R.string.balance_load_error))
    else if (asset != null)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                val usesMosaic = id.usesMosaicRiveLayout()
                val (legacyArtboard, machine) = pnlScenes.getValue(id)
                val artboard =
                        if (usesMosaic) WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value).artboard
                        else legacyArtboard
                val adaptiveFit =
                        if (usesMosaic) app.rive.runtime.kotlin.core.Fit.COVER
                        else riveFitFor(id, maxWidth.value, maxHeight.value)
                key(id, data, artboard) {
                    var riveView by remember { mutableStateOf<RiveAnimationView?>(null) }
                    RiveAmbientMotion(riveView, id, playing)
                    AndroidView(
                            factory = { ctx ->
                                RiveAnimationView(ctx).apply {
                                    riveView = this
                                    try {
                                        setRiveBytes(
                                                asset,
                                                artboardName = artboard,
                                                stateMachineName = machine,
                                                autoplay = false,
                                                autoBind = true,
                                                fit = adaptiveFit
                                        )
                                        val model =
                                                checkNotNull(
                                                        stateMachines.firstOrNull()
                                                                ?.viewModelInstance
                                                )
                                        model.getStringProperty("headerTitle").value =
                                                data.headerTitle
                                        model.getStringProperty("clockText").value = data.clockText
                                        model.getStringProperty("liquidValueText").value =
                                                data.liquidValueText
                                        model.getStringProperty("liquidCountText").value =
                                                data.liquidCountText
                                        model.getStringProperty("dustCountText").value =
                                                data.dustCountText
                                        model.getNumberProperty("cleanRatio").value =
                                                data.cleanRatio
                                        model.getBooleanProperty("hasDustOverflow").value =
                                                data.hasDustOverflow
                                        for (n in 1..6) {
                                            model.getBooleanProperty("realCoin${n}Visible").value =
                                                    n <= data.realVisibleCount
                                            model.getBooleanProperty("dustCoin${n}Visible").value =
                                                    n <= data.dustVisibleCount
                                        }
                                        setOnClickListener {
                                            model.getTriggerProperty("siftTrigger").trigger()
                                        }
                                    } catch (_: Exception) {
                                        failed = true
                                    }
                                }
                            },
                            update = { view -> if (playing) view.play() else view.pause() },
                            modifier = Modifier.fillMaxSize(),
                    )
                }
            }
}

internal fun applyCustomTokens(chart: JSONObject, data: JSONObject?): JSONObject? {
    val custom =
            chart.optJSONArray("customTokens")?.objects()?.takeIf { it.isNotEmpty() } ?: return data
    val copy = if (data != null) JSONObject(data.toString()) else JSONObject()
    val keys = listOf("tokens", "assets", "items")
    val presentKeys = keys.filter { copy.has(it) }.ifEmpty { listOf("tokens", "assets") }
    for (key in presentKeys) {
        val existing = copy.optJSONArray(key)?.objects() ?: continue
        val ordered = org.json.JSONArray()
        for (wanted in custom) {
            val wantedSym = wanted.optString("symbol")
            val wantedMint = wanted.optString("mint")
            val match =
                    existing.firstOrNull { item ->
                        (wantedMint.isNotBlank() &&
                                (item.optString("mint") == wantedMint ||
                                        item.optString("address") == wantedMint)) ||
                                (wantedSym.isNotBlank() &&
                                        item.optString("symbol")
                                                .equals(wantedSym, ignoreCase = true))
                    }
            ordered.put(
                    match
                            ?: JSONObject()
                                    .put("symbol", wantedSym)
                                    .put("mint", wantedMint)
                                    .put("name", wanted.optString("name", wantedSym))
                                    .put("usdValue", 0.0),
            )
        }
        copy.put(key, ordered)
    }
    return copy
}
