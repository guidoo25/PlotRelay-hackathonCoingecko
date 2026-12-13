package com.example.plotrelay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import app.rive.Artboard
import app.rive.Fit
import app.rive.ImageAsset
import app.rive.RiveFile
import app.rive.RiveFileSource
import app.rive.SoftwareRenderBuffer
import app.rive.StateMachine
import app.rive.ViewModelInstance
import app.rive.ViewModelSource
import app.rive.core.CommandQueue
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

internal object WalletWidgetFrames {
    fun key(chart: JSONObject): String {
        val id = chart.optString("visualization")
        val source = if (id == "balance-v1") chart.optString("pool")
            else WalletPanelSource.from(chart)?.path ?: chart.optString("portfolioWallet")
        val customTokens = chart.optJSONArray("customTokens")?.takeIf { id == CART || id in portfolioRiveScenes }
        return "wallet:$id:$source" + (customTokens?.let { ":$it" } ?: "") + chart.targetKey()
    }

    suspend fun load(
            context: Context,
            charts: List<JSONObject>,
            snapshots: JSONObject,
            images: MutableMap<String, Bitmap>,
            icons: WalletSessionData,
            allowIconNetwork: Boolean = true,
            whaleLayouts: Map<String, Set<WhalePanelLayout>> = emptyMap(),
            balanceComparisons: Map<String, JSONObject> = emptyMap(),
    ) {
        val locale = LanguageSettings.current(context).locale
        for (chart in charts.distinctBy(::key)) {
            val id = chart.optString("visualization")
            if (!id.availableOnDevice()) continue
            if (CatalogPermissions.current.locked(id)) {
                images[key(chart)] = messageFrame("PlotRelay Premium")
                continue
            }
            val source = WalletPanelSource.from(chart)
            val needsWalletSnapshot =
                    id in marketGridScenes ||
                            id in pnlScenes ||
                            id == "prism-yield-v1" ||
                            id in portfolioRiveScenes ||
                            id.isDynamicRive() || id in extendedRiveScenes ||
                            id == "news-flash-v1"
            val snapshot =
                    source?.let { snapshots.optJSONObject(it.path) }
                            ?: if (id == CART || id.isDynamicRive() || id == GM_REKT_CLOCK || !needsWalletSnapshot) JSONObject()
                            else {
                                images[key(chart)] = messageFrame(Intl.text(context,
                                    if (source == null) R.string.wallet_source_required else R.string.token_no_data))
                                continue
                            }
            val issue = chart.selectionIssue(snapshot)
            if (issue != null) {
                if (issue == R.string.wallet_empty) {
                    images["${key(chart)}:empty"] = emptyWalletFrame(id, locale)
                } else images[key(chart)] = messageFrame(Intl.text(context, issue))
                continue
            }
            val frame =
                    try {
                        when (id) {
                            "balance-v1" -> {
                                val data = BalanceData.fromAttributes(balanceComparisons[chart.optString("pool")])
                                if (data == null) {
                                    images[key(chart)] = messageFrame(Intl.text(context, R.string.balance_no_data))
                                    continue
                                }
                                renderAdaptive(context, chart, id, "Balanza", "Balance", images, whaleLayouts) { model ->
                                    model.setNumber("motionSeconds", 0f)
                                    model.setNumber("buyShare", data.buyShare)
                                    val symbol = chart.optString("tokenSymbol")
                                    if (symbol.isNotBlank()) model.setString("pairLabel", "$symbol · 24 h")
                                }
                            }
                            in marketGridScenes -> {
                                val grid =
                                        prepareMarketGrid(
                                                id,
                                                snapshot,
                                                icons,
                                                locale,
                                                allowIconNetwork
                                        )
                                val scene = marketGridScenes.getValue(id)
                                if (id.usesMosaicRiveLayout()) {
                                    val key = key(chart)
                                    for (variant in
                                            whaleLayouts[key].orEmpty().ifEmpty {
                                                setOf(WhalePanelLayout.Large)
                                            }) {
                                        images["$key:${variant.artboard}"] =
                                                renderRive(
                                                        context,
                                                        id,
                                                        variant.artboard to scene.machine,
                                                        grid.logos,
                                                        variant
                                                ) { model ->
                                                    grid.labels.forEach(model::setString)
                                                    grid.states.forEach(model::setBoolean)
                                                    if (id == GM_REKT_CLOCK) clockFields(locale).forEach(model::setString)
                                                    grid.hiddenSlots.forEach {
                                                        model.setNumber("slot${it}Visible", 0f)
                                                    }
                                                }
                                    }
                                    continue
                                }
                                renderRive(
                                                context,
                                                id,
                                                scene.artboard to scene.machine,
                                                grid.logos
                                        ) { model ->
                                    grid.labels.forEach(model::setString)
                                    grid.states.forEach(model::setBoolean)
                                    if (id == GM_REKT_CLOCK)
                                            clockFields(locale).forEach(model::setString)
                                    else
                                            grid.hiddenSlots.forEach { index ->
                                                model.setNumber("slot${index}Visible", 0f)
                                            }
                                }
                                        .also { bitmap ->
                                            if (id == GM_REKT_CLOCK)
                                                    drawClockEmptySlots(
                                                            Canvas(bitmap),
                                                            grid.hiddenSlots
                                                    )
                                        }
                            }
                            in pnlScenes -> {
                                val legacyScene = pnlScenes.getValue(id)
                                if (id == XRAY_WALLET) {
                                    val xray = WalletXRayData.from(snapshot) ?: continue
                                    renderAdaptive(context, chart, id, legacyScene.first, legacyScene.second, images, whaleLayouts) { model ->
                                        model.setString("headerTitle", xray.headerTitle)
                                        model.setString("clockText", xray.clockText)
                                        model.setString("liquidValueText", xray.liquidValueText)
                                        model.setString("liquidCountText", xray.liquidCountText)
                                        model.setString("dustCountText", xray.dustCountText)
                                        model.setNumber("cleanRatio", xray.cleanRatio)
                                        model.setBoolean("hasDustOverflow", xray.hasDustOverflow)
                                        for (n in 1..6) {
                                            model.setBoolean(
                                                    "realCoin${n}Visible",
                                                    n <= xray.realVisibleCount
                                            )
                                            model.setBoolean(
                                                    "dustCoin${n}Visible",
                                                    n <= xray.dustVisibleCount
                                            )
                                        }
                                    }
                                } else if (id == WALLET_PROTECTION) {
                                    val prot = WalletProtectionData.from(snapshot) ?: continue
                                    val protLogos = linkedMapOf<String, ByteArray>()
                                    prot.slots.forEachIndexed { idx, slot ->
                                        val bytes =
                                                if (allowIconNetwork &&
                                                                !slot.imageUrl.isNullOrBlank()
                                                ) {
                                                    icons.icon(
                                                            JSONObject()
                                                                    .put("image_url", slot.imageUrl)
                                                    )
                                                } else null
                                        protLogos["slot${idx + 1}Logo"] =
                                                gridLogo(
                                                        bytes,
                                                        slot.ticker,
                                                        size = 18,
                                                        circular = true
                                                )
                                    }
                                    renderAdaptive(context, chart, id, legacyScene.first, legacyScene.second, images, whaleLayouts, protLogos) {
                                            model ->
                                        model.setString("headerTitle", prot.headerTitle)
                                        model.setString("clockText", prot.clockText)
                                        prot.slots.forEachIndexed { idx, slot ->
                                            val n = idx + 1
                                            model.setString("slot${n}Ticker", slot.ticker)
                                            model.setNumber("slot${n}GtScore", slot.gtScore)
                                            model.setString("slot${n}ScoreText", slot.scoreText)
                                            model.setBoolean("slot${n}IsBroken", slot.isBroken)
                                        }
                                    }
                                } else if (id == RWA_SPREAD) {
                                    val rwa = RwaSpreadData.from(snapshot) ?: continue
                                    val rwaLogos = linkedMapOf<String, ByteArray>()
                                    rwa.slots.forEachIndexed { idx, slot ->
                                        val bytes =
                                                if (allowIconNetwork &&
                                                                !slot.imageUrl.isNullOrBlank()
                                                ) {
                                                    icons.icon(
                                                            JSONObject()
                                                                    .put("image_url", slot.imageUrl)
                                                    )
                                                } else null
                                        rwaLogos["slot${idx + 1}Logo"] =
                                                gridLogo(
                                                        bytes,
                                                        slot.ticker,
                                                        size = 32,
                                                        circular = true
                                                )
                                    }
                                    renderAdaptive(context, chart, id, legacyScene.first, legacyScene.second, images, whaleLayouts, rwaLogos) {
                                            model ->
                                        model.setString("clockText", rwa.clockText)
                                        model.setString("marketStatusText", rwa.marketStatusText)
                                        model.setBoolean("isBullishMood", rwa.isBullishMood)
                                        rwa.slots.forEachIndexed { idx, slot ->
                                            val n = idx + 1
                                            model.setString("slot${n}Ticker", slot.ticker)
                                            model.setString("slot${n}Spread", slot.spreadText)
                                            model.setBoolean("slot${n}IsPremium", slot.isPremium)
                                        }
                                    }
                                } else {
                                    val pnl = WalletPnl.from(snapshot) ?: continue
                                    if (id == PNL_HIVE && pnl.profitableTokens == null) continue
                                    if (id == PNL_HARVEST) {
                                        val harvestLogos = linkedMapOf<String, ByteArray>()
                                        pnl.slots.take(12).forEachIndexed { idx, slot ->
                                            val bytes =
                                                    if (allowIconNetwork &&
                                                                    !slot.imageUrl.isNullOrBlank()
                                                    ) {
                                                        icons.icon(
                                                                JSONObject()
                                                                        .put(
                                                                                "image_url",
                                                                                slot.imageUrl
                                                                        )
                                                        )
                                                    } else null
                                            val logoField =
                                                    String.format(
                                                            Locale.US,
                                                            "slotLogo%02d",
                                                            idx + 1
                                                    )
                                            harvestLogos[logoField] =
                                                    gridLogo(
                                                            bytes,
                                                            slot.symbol,
                                                            size = 24,
                                                            circular = true
                                                    )
                                        }
                                        renderAdaptive(context, chart, id, legacyScene.first, legacyScene.second, images, whaleLayouts, harvestLogos) {
                                            model ->
                                            model.setNumber("winCount", pnl.winCount.toFloat())
                                            model.setNumber("lossCount", pnl.lossCount.toFloat())
                                            model.setBoolean("hasStreakBonus", pnl.hasStreakBonus)
                                            model.setString(
                                                    "pnlSummaryText",
                                                    pnl.pnlSummaryText
                                                            ?: "${pnl.winCount}W/${pnl.lossCount}L",
                                            )
                                        }
                                    } else {
                                        renderAdaptive(context, chart, id, legacyScene.first, legacyScene.second, images, whaleLayouts) {
                                            model ->
                                            if (id == PNL_RING || id == PNL_EYE) {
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
                                                model.setNumber("liquidFill", liquidFill)
                                                model.setNumber("realizedArc", winArc)
                                                model.setNumber(
                                                        "waveSpeed",
                                                        if (pnl.hasStreakBonus) 2.0f else 1.1f
                                                )
                                                model.setString("netPnl", walletUsd(pnl.net, locale))
                                            } else {
                                                pnl.labels(id, locale).forEach(model::setString)
                                                if (id == PNL_HIVE) {
                                                    model.setNumber(
                                                            "filledCells",
                                                            pnl.filledCells.toFloat()
                                                    )
                                                    model.setBoolean("isNegative", pnl.net < 0)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            "prism-yield-v1" -> {
                                val stake = WalletStake.from(snapshot)
                                if (stake == null) {
                                    messageFrame(Intl.text(context, R.string.wallet_no_staking))
                                } else {
                                    renderAdaptive(context, chart, id, "PrismaYield", "Prism motion", images, whaleLayouts) { model ->
                                        model.setNumber("progress", stake.progress.toFloat().coerceIn(0f, 100f))
                                        model.setNumber("stakingDays", 0f)
                                        model.setNumber("rewardsSol", (stake.reward ?: 0.0).toFloat())
                                        model.setBoolean("isUnstaking", stake.status == "deactivating")
                                        model.setString("tokenSymbol", "SOL")
                                        model.setString("stakeCaption", stake.caption(locale))
                                        model.setString("rewardCaption", stake.rewardCaption(locale).orEmpty())
                                    }
                                }
                            }
                            "news-flash-v1" -> {
                                val sym = snapshot.optString("tokenSymbol")
                                if (sym.isBlank()) continue
                                val logoUrl = snapshot.optString("tokenLogoUrl")
                                val logoBytes =
                                        if (allowIconNetwork && logoUrl.isNotBlank()) {
                                            icons.icon(JSONObject().put("image_url", logoUrl))
                                        } else null
                                val logos =
                                        mapOf(
                                                "tokenLogo" to
                                                        gridLogo(
                                                                logoBytes,
                                                                sym,
                                                                size = 512,
                                                                circular = true
                                                        )
                                        )
                                val clock =
                                        java.time.LocalTime.now()
                                                .format(
                                                        java.time.format.DateTimeFormatter
                                                                .ofPattern("HH:mm")
                                                )
                                renderAdaptive(
                                        context,
                                        chart,
                                        id,
                                        "Breaking Crypto Newspaper",
                                        "Newspaper Motion",
                                        images,
                                        whaleLayouts,
                                        logos,
                                ) { model ->
                                    model.setString(
                                            "paperTitle",
                                            snapshot.optString("paperTitle", "SOLANA DAILY")
                                    )
                                    model.setString("tokenSymbol", sym)
                                    model.setString(
                                            "priceDeltaText",
                                            snapshot.optString("priceDeltaText", "—")
                                    )
                                    model.setString(
                                            "headlineText",
                                            snapshot.optString("headlineText", "")
                                    )
                                    model.setString(
                                            "sourceText",
                                            snapshot.optString("sourceText", "COINGECKO NEWS")
                                    )
                                    model.setNumber(
                                            "sentimentState",
                                            snapshot.optInt("sentimentState", 0).toFloat()
                                    )
                                    model.setString("clockText", clock)
                                }
                            }
                            in extendedRiveScenes, id.takeIf { it.isDynamicRive() } -> {
                                val dynamic = if (id.isDynamicRive()) DynamicScene.parse(id, snapshot) else null
                                val candidates = dynamic?.let { listOfNotNull(it.asset, it.previous) }
                                val loaded = mutableMapOf<DynamicAsset, ByteArray?>()
                                val spec = extendedRiveScenes[id]
                                val payload =
                                        dynamic?.payload(icons, allowIconNetwork) ?: buildExtendedRivePayload(
                                                id,
                                                snapshot,
                                                icons,
                                                locale,
                                                allowIconNetwork, chart = chart
                                        )
                                                ?: continue
                                if (id.usesMosaicRiveLayout()) {
                                    val key = key(chart)
                                    for (variant in
                                            whaleLayouts[key].orEmpty().ifEmpty {
                                                setOf(WhalePanelLayout.Large)
                                            }) {
                                        val layout = dynamic?.layout(variant) ?: variant
                                        val bound = payload.forPoolLayout(id, layout)
                                        suspend fun render(verified: ByteArray?) =
                                                renderRive(
                                                        context,
                                                        id,
                                                        layout.artboard to (dynamic?.machine ?: checkNotNull(spec).machine),
                                                        payload.logos,
                                                        layout, verified
                                                ) { model ->
                                                    bound.strings.forEach { (k, v) ->
                                                        runCatching { model.setString(k, v) }
                                                    }
                                                    payload.numbers.forEach { (k, v) ->
                                                        runCatching { model.setNumber(k, v) }
                                                    }
                                                    payload.booleans.forEach { (k, v) ->
                                                        runCatching { model.setBoolean(k, v) }
                                                    }
                                                    payload.enums.forEach { (k, v) ->
                                                        runCatching { model.setEnum(k, v) }
                                                    }
                                                    payload.colors.forEach { (k, v) ->
                                                        runCatching { model.setColor(k, v) }
                                                    }
                                                }
                                        val result = if (candidates == null) render(null) else candidates.firstNotNullOfOrNull { asset ->
                                            if (asset !in loaded) loaded[asset] = RiveAssets.verified(context, id, asset)
                                            val bytes = loaded[asset] ?: return@firstNotNullOfOrNull null
                                            try { render(bytes) }
                                            catch (e: CancellationException) { throw e }
                                            catch (_: Exception) { null }
                                        }
                                        if (result != null) images["$key:${variant.artboard}"] = result
                                        else if (id == CART) images["$key:${variant.artboard}"] = cartFallback(variant,payload)
                                        else if (dynamic != null && key !in images && allowIconNetwork) {
                                            dynamicThumbnail(icons.apiBase, dynamic.thumbnail, dynamic.asset.name, dynamic.asset.sha)?.let { images[key] = it }
                                        }
                                    }
                                    continue
                                }
                                renderRive(
                                        context,
                                        id,
                                        checkNotNull(spec).artboard to spec.machine,
                                        payload.logos
                                ) { model ->
                                    payload.strings.forEach { (k, v) ->
                                        runCatching { model.setString(k, v) }
                                    }
                                    payload.numbers.forEach { (k, v) ->
                                        runCatching { model.setNumber(k, v) }
                                    }
                                    payload.booleans.forEach { (k, v) ->
                                        runCatching { model.setBoolean(k, v) }
                                    }
                                    payload.enums.forEach { (k, v) ->
                                        runCatching { model.setEnum(k, v) }
                                    }
                                    payload.colors.forEach { (k, v) ->
                                        runCatching { model.setColor(k, v) }
                                    }
                                }
                            }
                            in portfolioRiveScenes -> {
                                val scene = portfolioRiveScenes.getValue(id)
                                val custom = chart.optJSONArray("customTokens")?.objects().orEmpty()
                                val holdings = portfolioAssets(snapshot, id, custom).toWalletPlanets(icons, allowIconNetwork)
                                if (holdings.isEmpty() || holdings.size < custom.size) {
                                    images[key(chart)] = messageFrame(Intl.text(context,
                                        if (custom.isEmpty()) R.string.wallet_unavailable else R.string.wallet_position_missing))
                                    continue
                                }
                                val payload = portfolioMosaicPayload(id, holdings, locale, assetOrbitTotalUsd(snapshot, id))
                                renderAdaptive(context, chart, id, scene.first, scene.second, images, whaleLayouts, payload.logos) { model ->
                                    payload.strings.forEach(model::setString)
                                    payload.numbers.forEach(model::setNumber)
                                    payload.colors.forEach(model::setColor)
                                }
                            }
                            else ->
                                    if (id.isNotEmpty() && id != "classic") {
                                        renderRive(context, id, null) {}
                                    } else null
                        }
                    } catch (_: TimeoutCancellationException) {
                        null
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        if (id.isDynamicRive() && allowIconNetwork && validDynamicId(id))
                            dynamicThumbnail(icons.apiBase, snapshot.optString("thumbnailUrl", "visualization-assets/$id.png"), snapshot.optString("asset"), snapshot.optString("sha256"))
                        else null
                    }
            if (frame != null) images[key(chart)] = frame
        }
    }

    private fun messageFrame(message: String): Bitmap {
        val bitmap = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888)
        val paint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 25f
                    textAlign = Paint.Align.CENTER
                }
        Canvas(bitmap).apply {
            drawColor(0xFF151124.toInt())
            drawText(message, 240f, 188f, paint)
        }
        return bitmap
    }

    private suspend fun renderAdaptive(
            context: Context,
            chart: JSONObject,
            id: String,
            legacyArtboard: String,
            machine: String,
            images: MutableMap<String, Bitmap>,
            whaleLayouts: Map<String, Set<WhalePanelLayout>>,
            logos: Map<String, ByteArray> = emptyMap(),
            bind: (ViewModelInstance) -> Unit,
    ): Bitmap? {
        if (!id.usesMosaicRiveLayout()) {
            return renderRive(context, id, legacyArtboard to machine, logos, bind = bind)
        }
        val key = key(chart)
        val safeBind: (ViewModelInstance) -> Unit = { model -> runCatching { bind(model) } }
        for (variant in whaleLayouts[key].orEmpty().ifEmpty {
            if (id in portfolioRiveScenes) WhalePanelLayout.entries.toSet() else setOf(WhalePanelLayout.Large)
        }) {
            images["$key:${variant.artboard}"] =
                    renderRive(context, id, variant.artboard to machine, logos, variant, bind = safeBind)
        }
        return null
    }

    @Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
    private suspend fun renderRive(
            context: Context,
            asset: String,
            scene: Pair<String, String>?,
            logos: Map<String, ByteArray> = emptyMap(),
            whaleLayout: WhalePanelLayout? = null,
            verified: ByteArray? = null,
            bind: (ViewModelInstance) -> Unit,
    ): Bitmap {
        val bytes =
                verified ?: RiveAssets.load(context, asset) ?: throw java.io.FileNotFoundException("$asset.riv")
        return withTimeout(6_000) {
            val worker = CommandQueue()
            val imageAssets = mutableListOf<ImageAsset>()
            try {
                RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                    val artboard =
                            when {
                                scene == null -> Artboard.create(file)
                                whaleLayout != null -> Artboard.create(file, scene.first)
                                else -> runCatching { Artboard.create(file, scene.first) }.getOrNull()
                                    ?: Artboard.create(file)
                            }
                    artboard.use { ab ->
                        val machine =
                                if (scene != null && asset.isDynamicRive()) StateMachine.create(ab, scene.second)
                                else if (scene != null) {
                                    runCatching { StateMachine.create(ab, scene.second) }
                                            .getOrNull()
                                            ?: StateMachine.create(ab)
                                } else StateMachine.create(ab)
                        machine.use { sm ->
                            ViewModelInstance.create(
                                            file,
                                            ViewModelSource.DefaultForArtboard(ab).defaultInstance()
                                    )
                                    .use { model ->
                                        sm.bindViewModels(model, emptyMap())
                                        bind(model)
                                        for ((name, bytes) in logos) {
                                            val image = ImageAsset.create(worker, bytes)
                                            imageAssets.add(image)
                                            runCatching { model.setImage(name, image) }
                                        }
                                        // Let the exported startup splash clear before taking
                                        // the static frame.
                                        if (whaleLayout == null)
                                                repeat(240) { sm.advance(16.milliseconds) }
                                        else sm.advance(0.milliseconds)

                                        val artboardSize = whaleLayout?.let { ab.getSize() }
                                        val fillsCell = whaleLayout != null && (asset.isDynamicRive() || asset in recomposedMosaicRives)
                                        val gridScene = marketGridScenes[asset]
                                        val extScene = extendedRiveScenes[asset]
                                        val width =
                                                (if (fillsCell) whaleLayout?.width else artboardSize?.width?.toInt())
                                                        ?: gridScene?.width ?: extScene?.width
                                                                ?: when (asset) {
                                                            "news-flash-v1" -> 880
                                                            WALLET_PROTECTION,
                                                            XRAY_WALLET,
                                                            RWA_SPREAD -> 840
                                                            PNL_TIDE,
                                                            PNL_HARVEST,
                                                            "mirror-aquarium-v1" -> 660
                                                            else -> 480
                                                        }
                                        val height =
                                                (if (fillsCell) whaleLayout?.height else artboardSize?.height?.toInt())
                                                        ?: gridScene?.height ?: extScene?.height
                                                                ?: when (asset) {
                                                            "news-flash-v1" -> 426
                                                            PNL_TIDE -> 352
                                                            PNL_HIVE -> 480
                                                            "mirror-aquarium-v1" -> 490
                                                            else -> 420
                                                        }
                                        SoftwareRenderBuffer(width, height, worker).use { buffer ->
                                            Bitmap.createBitmap(
                                                            width,
                                                            height,
                                                            Bitmap.Config.ARGB_8888
                                                    )
                                                    .also { buffer.renderInto(it, ab, sm, if (fillsCell) Fit.Fill else Fit.Contain()) }
                                        }
                                    }
                        }
                    }
                }
            } finally {
                imageAssets.forEach(ImageAsset::close)
                worker.release("wallet widget frame")
            }
        }
    }
}
