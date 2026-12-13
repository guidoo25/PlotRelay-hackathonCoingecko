package com.example.plotrelay

import java.text.NumberFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import org.json.JSONObject

internal const val PEG_PARITY = "peg-parity-v1"

internal enum class ExtendedRiveKind {
    WALLET_RICH,
    TOKEN_PULSE,
    HOT_POOLS,
    LAUNCHYARD_SNAPSHOT,
    DEPARTURE_BOARD_SNAPSHOT,
    RWA_VAULT_INSPECTION,
    SECTOR_RACE,
    CONTRACT_PASSPORT,
    PNL_DAYS,
}

internal data class ExtendedRiveSpec(
        val artboard: String,
        val machine: String,
        val kind: ExtendedRiveKind,
        val width: Int,
        val height: Int,
        val clickTrigger: String? = null,
)

internal val extendedRiveScenes =
        mapOf(
                SEEKER_CONCH to ExtendedRiveSpec("Card_4x2", "Seeker Conch", ExtendedRiveKind.HOT_POOLS, 900, 480),
                SEEKER_LIGHTHOUSE to ExtendedRiveSpec("Card_4x2", "Seeker Lighthouse", ExtendedRiveKind.HOT_POOLS, 900, 480),
                SEEKER_REACTOR to ExtendedRiveSpec("Card_4x2", "Seeker Reactor", ExtendedRiveKind.WALLET_RICH, 900, 480),
                SEEKER_OBSERVATORY to ExtendedRiveSpec("Card_4x2", "Seeker Observatory", ExtendedRiveKind.HOT_POOLS, 900, 480),
                "alchemist-potion-shelf-v1" to
                        ExtendedRiveSpec(
                                "Alchemist Potion Shelf",
                                "Potion Shelf Motion",
                                ExtendedRiveKind.WALLET_RICH,
                                800,
                                397
                        ),
                "lantern-pulse-v1" to
                        ExtendedRiveSpec(
                                "Lantern Pulse",
                                "Lantern Motion",
                                ExtendedRiveKind.WALLET_RICH,
                                890,
                                548
                        ),
                "liquidity-garden-v1" to
                        ExtendedRiveSpec(
                                "Liquidity Garden",
                                "Garden Motion",
                                ExtendedRiveKind.WALLET_RICH,
                                690,
                                774,
                                "breezeTrigger"
                        ),
                "mirror-aquarium-v1" to
                        ExtendedRiveSpec(
                                "Mirror Aquarium",
                                "Aquarium motion",
                                ExtendedRiveKind.WALLET_RICH,
                                660,
                                490,
                                "swimTrigger"
                        ),
                "wallet-clock-v1" to
                        ExtendedRiveSpec(
                                "Wallet Clock",
                                "Wallet direction",
                                ExtendedRiveKind.WALLET_RICH,
                                680,
                                374
                        ),
                "wallet-dna-v1" to
                        ExtendedRiveSpec(
                                "Portfolio Health and Category Split",
                                "Portfolio Health Motion",
                                ExtendedRiveKind.WALLET_RICH,
                                840,
                                437
                        ),
                WHALE_BRIDGE to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Whale Bridge Motion",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                490,
                                "bridgeSwayTrigger"
                        ),
                WHALE_LAKE to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Whale Lake Motion",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                490,
                                "waterRippleTrigger"
                        ),
                "whale-share-v1" to
                        ExtendedRiveSpec(
                                "Whale Share",
                                "Whale motion",
                                ExtendedRiveKind.WALLET_RICH,
                                650,
                                423
                        ),
                "hot-pools-marquee-v1" to
                        ExtendedRiveSpec(
                                "Hot Pools Marquee",
                                "Marquee Motion",
                                ExtendedRiveKind.HOT_POOLS,
                                880,
                                431,
                                "popTrigger"
                        ),
                "hot-pools-toaster-v1" to
                        ExtendedRiveSpec(
                                "Hot Pools Toaster",
                                "Toaster Motion",
                                ExtendedRiveKind.HOT_POOLS,
                                920,
                                432
                        ),
                "buy-fairness-v1" to
                        ExtendedRiveSpec(
                                "Vintage Register",
                                "Price Fairness",
                                ExtendedRiveKind.TOKEN_PULSE,
                                300,
                                225
                        ),
                "buy-hero-panel-v1" to
                        ExtendedRiveSpec(
                                "Buy Hero Panel",
                                "Buy Terminal",
                                ExtendedRiveKind.TOKEN_PULSE,
                                400,
                                260
                        ),
                "crowd-hype-v1" to
                        ExtendedRiveSpec(
                                "Crowd Hype and Abandonment",
                                "Crowd States",
                                ExtendedRiveKind.TOKEN_PULSE,
                                840,
                                425
                        ),
                "price-fairness-v1" to
                        ExtendedRiveSpec(
                                "Fairness Cashier",
                                "Price Fairness",
                                ExtendedRiveKind.TOKEN_PULSE,
                                240,
                                196
                        ),
                "safety-shield-v1" to
                        ExtendedRiveSpec(
                                "Crypto Protection Bar",
                                "Pressure states",
                                ExtendedRiveKind.TOKEN_PULSE,
                                760,
                                340,
                                "burstTrigger"
                        ),
                "token-pulse-reactor-v1" to
                        ExtendedRiveSpec(
                                "Token Pulse Reactor",
                                "Reactor Motion",
                                ExtendedRiveKind.TOKEN_PULSE,
                                820,
                                395
                        ),
                "token-pulse-tug-of-war-v1" to
                        ExtendedRiveSpec(
                                "Token Pulse Tug-of-War",
                                "Tug-of-War Motion",
                                ExtendedRiveKind.TOKEN_PULSE,
                                840,
                                482
                        ),
                "token-sentiment-stage-v1" to
                        ExtendedRiveSpec(
                                "Token Sentiment Stage",
                                "Crowd Reaction",
                                ExtendedRiveKind.TOKEN_PULSE,
                                840,
                                455
                        ),
                "trade-desk-v1" to
                        ExtendedRiveSpec(
                                "Trade Desk",
                                "Market Mood",
                                ExtendedRiveKind.TOKEN_PULSE,
                                240,
                                210
                        ),
                PEG_PARITY to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Peg parity",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                480
                        ),
                PEG_CALIPER to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Peg parity",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                480
                        ),
                LAUNCHYARD to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Launchyard",
                                ExtendedRiveKind.LAUNCHYARD_SNAPSHOT,
                                900,
                                480
                        ),
                DEPARTURE_BOARD to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Departure board",
                                ExtendedRiveKind.DEPARTURE_BOARD_SNAPSHOT,
                                900,
                                480
                        ),
                RWA_GECKO_VAULT to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Gecko inspection",
                                ExtendedRiveKind.RWA_VAULT_INSPECTION,
                                900,
                                490
                        ),
                DEPTH_COCKPIT_PANEL to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Depth Cockpit Panel",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                490
                        ),
                RWA_TICKER_RELAY to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "RWA Ticker Relay",
                                ExtendedRiveKind.RWA_VAULT_INSPECTION,
                                900,
                                490
                        ),
                RWA_VU_CONSOLE to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "RWA VU Console",
                                ExtendedRiveKind.RWA_VAULT_INSPECTION,
                                900,
                                490
                        ),
                CONTRACT_BREAKER to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Contract Breaker",
                                ExtendedRiveKind.TOKEN_PULSE,
                                900,
                                490
                        ),
                CONTRACT_PASSPORT_BOARD to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Contract Passport Board",
                                ExtendedRiveKind.CONTRACT_PASSPORT,
                                900,
                                490
                        ),
                CONTRACT_PRINTER to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Contract Printer",
                                ExtendedRiveKind.TOKEN_PULSE,
                                900,
                                490
                        ),
                HOT_POOLS_GRILL to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Hot Pools Grill",
                                ExtendedRiveKind.HOT_POOLS,
                                900,
                                490
                        ),
                BUY_RADAR_SONAR to ExtendedRiveSpec("Card_4x2", "Buy Radar Sonar", ExtendedRiveKind.HOT_POOLS, 900, 490),
                HOT_POOLS_POKER to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Hot Pools Poker",
                                ExtendedRiveKind.HOT_POOLS,
                                900,
                                490
                        ),
                PNL_SMOKE_TABLE to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "PNL Smoke Table",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                480
                        ),
                PNL_SMOKE_TABLE_WEEKLY to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "PNL Smoke Table",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                480
                        ),
                PNL_BANQUET to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "PnL Banquet",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                480
                        ),
                PNL_MARINA_DAYS to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Marina",
                                ExtendedRiveKind.PNL_DAYS,
                                900,
                                490
                        ),
                PNL_NEIGHBORHOOD_DAYS to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Neighborhood",
                                ExtendedRiveKind.PNL_DAYS,
                                900,
                                490
                        ),
                PNL_RANCH to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Ranch",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                490
                        ),
                PNL_SUSHI_BELT to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Sushi Belt",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                480
                        ),
                PORTFOLIO_ARRIVALS to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Portfolio Arrivals",
                                ExtendedRiveKind.WALLET_RICH,
                                900,
                                490
                        ),
                SECTOR_RACE to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Sector Race",
                                ExtendedRiveKind.SECTOR_RACE,
                                900,
                                490
                        ),
                PORTFOLIO_GAP_BUILDER to ExtendedRiveSpec("Card_4x2", "Gap Builder", ExtendedRiveKind.WALLET_RICH, 900, 490),
                HOLDERS_STADIUM to ExtendedRiveSpec("Card_4x2", "Holders Stadium", ExtendedRiveKind.TOKEN_PULSE, 900, 480),
                CART to ExtendedRiveSpec("Card_4x2", "Shopping Cart", ExtendedRiveKind.TOKEN_PULSE, 900, 480),
                PRICE_TARGET_ASCENT to ExtendedRiveSpec("Card_4x2", "Price Target", ExtendedRiveKind.TOKEN_PULSE, 900, 480),
                PRICE_TARGET_DARKROOM to ExtendedRiveSpec("Card_4x2", "Price Target", ExtendedRiveKind.TOKEN_PULSE, 900, 480),
                TOKEN_PET to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Token Pet",
                                ExtendedRiveKind.TOKEN_PULSE,
                                900,
                                490
                        ),
                TOKEN_LIQUIDITY_DIVER to
                        ExtendedRiveSpec(
                                "Card_4x2",
                                "Liquidity Diver",
                                ExtendedRiveKind.TOKEN_PULSE,
                                900,
                                480
                        ),
        )

internal val walletRichScenes =
        extendedRiveScenes.filterValues { it.kind == ExtendedRiveKind.WALLET_RICH }.keys

internal data class RiveBindPayload(
        val strings: Map<String, String> = emptyMap(),
        val numbers: Map<String, Float> = emptyMap(),
        val booleans: Map<String, Boolean> = emptyMap(),
        val colors: Map<String, Int> = emptyMap(),
        val logos: Map<String, ByteArray> = emptyMap(),
        val enums: Map<String, String> = emptyMap(),
)

internal suspend fun buildExtendedRivePayload(
        id: String,
        snapshot: JSONObject,
        icons: WalletSessionData,
        locale: Locale,
        allowIconNetwork: Boolean = true,
        chart: JSONObject = JSONObject(),
): RiveBindPayload? {
    if (id == CART) return cartPayload(chart, snapshot)
    val spec = extendedRiveScenes[id] ?: return null
    val nowClock = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    if (id == SEEKER_REACTOR || id == SEEKER_OBSERVATORY || id == SEEKER_LIGHTHOUSE || id == SEEKER_CONCH) return seekerPayload(id, snapshot, nowClock)
    return when (spec.kind) {
        ExtendedRiveKind.HOT_POOLS ->
                if (id == BUY_RADAR_SONAR) buildBuyRadarPayload(snapshot, icons, nowClock, allowIconNetwork)
                else buildHotPoolsPayload(id, snapshot, icons, nowClock, allowIconNetwork)
        ExtendedRiveKind.TOKEN_PULSE ->
                when (id) {
                    HOLDERS_STADIUM -> buildHoldersStadiumPayload(snapshot, icons, nowClock, allowIconNetwork)
                    PRICE_TARGET_ASCENT, PRICE_TARGET_DARKROOM ->
                        buildPriceTargetPayload(id, snapshot, chart, icons, nowClock, allowIconNetwork)
                    else -> buildTokenPulsePayload(id, snapshot, icons, nowClock, allowIconNetwork)
                }
        ExtendedRiveKind.WALLET_RICH ->
                when (id) {
                    PEG_PARITY, PEG_CALIPER ->
                            buildPegParityPayload(id, snapshot, icons, locale, nowClock, allowIconNetwork)
                    DEPTH_COCKPIT_PANEL ->
                            buildDepthCockpitPayload(snapshot, icons, nowClock, allowIconNetwork)
                    PNL_SMOKE_TABLE, PNL_SMOKE_TABLE_WEEKLY ->
                            buildPnlSmokeTablePayload(snapshot, icons, nowClock, allowIconNetwork, id == PNL_SMOKE_TABLE_WEEKLY)
                    PNL_RANCH ->
                            buildPnlRanchPayload(snapshot, icons, nowClock, allowIconNetwork)
                    PNL_SUSHI_BELT ->
                            buildPnlSushiBeltPayload(snapshot, icons, nowClock, allowIconNetwork)
                    PNL_BANQUET ->
                            buildPnlBanquetPayload(snapshot, icons, nowClock, allowIconNetwork)
                    PORTFOLIO_GAP_BUILDER ->
                            buildPortfolioGapPayload(snapshot, icons, nowClock, allowIconNetwork)
                    PORTFOLIO_ARRIVALS ->
                            buildPortfolioArrivalsPayload(snapshot, icons, nowClock, allowIconNetwork)
                    else -> buildWalletRichPayload(id, snapshot, icons, locale, nowClock, allowIconNetwork)
                }
        ExtendedRiveKind.LAUNCHYARD_SNAPSHOT -> buildLaunchyardPayload(snapshot)
        ExtendedRiveKind.DEPARTURE_BOARD_SNAPSHOT -> buildDepartureBoardPayload(snapshot)
        ExtendedRiveKind.RWA_VAULT_INSPECTION ->
                when (id) {
                    RWA_TICKER_RELAY ->
                            buildRwaTickerRelayPayload(snapshot, icons, allowIconNetwork)
                    RWA_VU_CONSOLE ->
                            buildRwaVuConsolePayload(snapshot, icons, allowIconNetwork)
                    else -> buildRwaGeckoVaultPayload(snapshot, icons, allowIconNetwork)
                }
        ExtendedRiveKind.SECTOR_RACE -> buildSectorRacePayload(snapshot)
        ExtendedRiveKind.CONTRACT_PASSPORT ->
                buildContractPassportPayload(snapshot, icons, nowClock, allowIconNetwork)
        ExtendedRiveKind.PNL_DAYS ->
                buildPnlDaysPayload(id, snapshot, icons, nowClock, allowIconNetwork)
    }
}

private fun targetLogoSize(id: String): Int =
        when (id) {
            "token-pulse-reactor-v1" -> 32
            "safety-shield-v1" -> 47
            "hot-pools-marquee-v1",
            "hot-pools-toaster-v1",
            "wallet-dna-v1" -> 96
            WHALE_LAKE,
            "mirror-aquarium-v1",
            "alchemist-potion-shelf-v1",
            DEPTH_COCKPIT_PANEL,
            RWA_TICKER_RELAY,
            RWA_VU_CONSOLE,
            CONTRACT_BREAKER,
            CONTRACT_PASSPORT_BOARD,
            CONTRACT_PRINTER,
            HOT_POOLS_GRILL,
            HOT_POOLS_POKER,
            PNL_SMOKE_TABLE,
            PNL_SMOKE_TABLE_WEEKLY,
            PNL_MARINA_DAYS,
            PNL_NEIGHBORHOOD_DAYS,
            PNL_RANCH,
            PNL_SUSHI_BELT,
            PNL_BANQUET,
            PORTFOLIO_ARRIVALS,
            TOKEN_PET, PORTFOLIO_GAP_BUILDER, BUY_RADAR_SONAR, TOKEN_LIQUIDITY_DIVER -> 32
            "whale-share-v1" -> 28
            "wallet-clock-v1" -> 48
            "lantern-pulse-v1", "liquidity-garden-v1" -> 24
            WHALE_BRIDGE -> 27
            PEG_PARITY, PEG_CALIPER, RWA_GECKO_VAULT, PRICE_TARGET_ASCENT, PRICE_TARGET_DARKROOM -> 48
            "crowd-hype-v1", "token-sentiment-stage-v1" -> 128
            else -> 18
        }

internal suspend fun loadSlotLogo(
        id: String,
        icons: WalletSessionData,
        url: String,
        symbol: String,
        allowNetwork: Boolean,
): ByteArray {
    val raw =
            if (allowNetwork && url.isNotBlank()) {
                icons.icon(JSONObject().put("image_url", url))
            } else null
    return gridLogo(raw, symbol, size = targetLogoSize(id), circular = true)
}

private suspend fun buildBuyRadarPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload {
    val slots = snapshot.optJSONArray("slots")?.objects().orEmpty().take(4)
    val strings = linkedMapOf(
            "headerTitle" to snapshot.optString("headerTitle", "SOLANA BUY RADAR"),
            "clockText" to nowClock,
            "summaryText" to snapshot.optString("summaryText", "NO VERIFIED TARGETS"),
            "sourceText" to "CoinGecko",
    )
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()
    for (index in 0..3) {
        val prefix = "slot${index + 1}"
        val slot = slots.getOrNull(index)
        numbers[prefix + "Visible"] = if (slot == null) 0f else 1f
        if (slot == null) continue
        val symbol = slot.optString("symbol")
        strings[prefix + "Symbol"] = symbol
        strings[prefix + "PriceText"] = slot.optString("priceText")
        strings[prefix + "ScoreText"] = slot.optString("scoreText")
        strings[prefix + "LiqText"] = slot.optString("liqText")
        numbers[prefix + "State"] = slot.optInt("state", 2).coerceIn(0, 2).toFloat()
        logos[prefix + "Logo"] = loadSlotLogo(
                BUY_RADAR_SONAR, icons, slot.optString("imageUrl"), symbol, allowNetwork,
        )
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

internal fun RiveBindPayload.forPoolLayout(id: String, layout: WhalePanelLayout?): RiveBindPayload {
    if (id != HOT_POOLS_GRILL && id != HOT_POOLS_POKER) return this
    val limit = when (layout) {
        WhalePanelLayout.Small -> 1
        WhalePanelLayout.Wide -> 2
        else -> 4
    }
    val visible = (1..limit).filter { numbers["slot${it}Visible"] == 1f }
    val hot = visible.count { numbers["slot${it}State"] == 0f }
    val noun = if (visible.size == 1) "POOL" else "POOLS"
    return copy(strings = strings + ("summaryText" to "$hot HOT · ${visible.size} $noun"))
}

private suspend fun buildHotPoolsPayload(
        id: String,
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val slots = snapshot.optJSONArray("slots")?.objects().orEmpty()
    if (slots.isEmpty()) return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val booleans = linkedMapOf<String, Boolean>()
    val logos = linkedMapOf<String, ByteArray>()
    fun state(slot: JSONObject) = slot.optInt("poolState", if (slot.optBoolean("isPopping")) 0 else 1)
    val poppingCount = slots.take(6).count { state(it) == 0 }
    strings["clockText"] = nowClock
    if (id == HOT_POOLS_GRILL || id == HOT_POOLS_POKER) {
        strings["headerTitle"] =
                if (id == HOT_POOLS_GRILL) "HOT POOLS GRILL" else "HOT POOLS POKER"
        strings["sourceText"] = "GeckoTerminal"
        for (n in 1..4) {
            val slot = slots.getOrNull(n - 1)
            if (slot == null) {
                numbers["slot${n}Visible"] = 0f
                continue
            }
            val sym = slot.optString("symbol", "SOL").take(10)
            strings["slot${n}Symbol"] = sym
            strings["slot${n}VolText"] = slot.optString("volText", "—")
            strings["slot${n}LiqText"] = slot.optString("liqText", "—")
            strings["slot${n}ChangeText"] = slot.optString("changeText", "—")
            numbers["slot${n}State"] = state(slot).toFloat()
            numbers["slot${n}Visible"] = 1f
            logos["slot${n}Logo"] =
                    loadSlotLogo(id, icons, slot.optString("imageUrl"), sym, allowNetwork)
        }
        return RiveBindPayload(strings = strings, numbers = numbers, booleans = booleans, logos = logos)
    }
    if (id == "hot-pools-marquee-v1") {
        strings["marqueeTitle"] = snapshot.optString("marqueeTitle", "HOT POOLS · NOW SHOWING")
        strings["hotCountText"] = "$poppingCount POPPING"
    } else {
        strings["headerTitle"] = "HOT POOLS · $poppingCount POPPED"
    }
    for (n in 1..6) {
        val slot = slots.getOrNull(n - 1)
        if (slot == null) {
            booleans["slot${n}HasPool"] = false
            continue
        }
        val sym = slot.optString("symbol", "SOL").take(10)
        val popping = state(slot) == 0
        strings["slot${n}Symbol"] = sym
        strings["slot${n}Metric"] = slot.optString("metric", "—")
        booleans["slot${n}HasPool"] = true
        if (id == "hot-pools-marquee-v1") booleans["slot${n}IsPopping"] = popping
        else booleans["slot${n}IsHot"] = popping
        logos["slot${n}Logo"] =
                loadSlotLogo(id, icons, slot.optString("imageUrl"), sym, allowNetwork)
    }
    return RiveBindPayload(strings = strings, booleans = booleans, logos = logos)
}

internal fun formatPriceCompact(value: Double): String =
    when {
        value <= 0.0 -> "$0.00"
        value >= 100.0 -> String.format(Locale.US, "$%,.2f", value)
        value >= 1.0 -> String.format(Locale.US, "$%.2f", value)
        value >= 0.01 -> String.format(Locale.US, "$%.4f", value)
        value < 0.00001 -> String.format(Locale.US, "$%.3g", value)
        else -> String.format(Locale.US, "$%.6f", value)
    }

private suspend fun buildPriceTargetPayload(
        id: String,
        snapshot: JSONObject,
        chart: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    val symbol = snapshot.optString("tokenSymbol").ifBlank { chart.optString("tokenSymbol", "—") }.take(10)
    val logoUrl = snapshot.optString("imageUrl").ifBlank { snapshot.optString("tokenLogoUrl") }
    val currentPrice = snapshot.targetQuote() ?: return null
    val entryPrice = chart.optDouble("entryPriceUsd", 0.0)
        .takeIf { it.isFinite() && it > 0.0 }
        ?: currentPrice
    val targetPct = chart.optDouble("targetPct", 10.0)
        .takeIf { it.isFinite() && it != 0.0 }
        ?: 10.0
    val targetDays = chart.optInt("targetDays", 7).coerceIn(1, 365)
    val createdAtMs = chart.optLong("createdAtMs", 0L)
    val nowMs = System.currentTimeMillis()
    val expiresAtMs = if (createdAtMs > 0L) createdAtMs + targetDays * 86_400_000L else 0L

    val changePct = if (entryPrice > 0.0 && currentPrice > 0.0) {
        ((currentPrice - entryPrice) / entryPrice) * 100.0
    } else 0.0
    val progressPct = targetProgress(id, changePct, targetPct)
    val targetPrice = if (entryPrice > 0.0) entryPrice * (1.0 + targetPct / 100.0) else 0.0

    val expired = expiresAtMs > 0L && nowMs >= expiresAtMs
    val hit = !expired && targetReached(currentPrice, entryPrice, targetPct)
    val targetState = when {
        hit -> 1f
        expired -> 2f
        else -> 0f
    }
    val statusText = when {
        hit -> "TARGET HIT"
        expired -> "EXPIRED"
        expiresAtMs > 0L -> {
            val remHours = ((expiresAtMs - nowMs) / 3_600_000L).coerceAtLeast(1L)
            if (remHours >= 24L) "${(remHours + 23L) / 24L}D LEFT" else "${remHours}H LEFT"
        }
        else -> "${targetDays}D LEFT"
    }

    strings["tokenSymbol"] = symbol
    strings["changeText"] = String.format(Locale.US, "%+.1f%%", changePct)
    strings["entryPriceText"] = formatPriceCompact(entryPrice)
    strings["currentPriceText"] = formatPriceCompact(currentPrice)
    strings["targetPriceText"] = formatPriceCompact(targetPrice)
    strings["targetPctText"] = String.format(Locale.US, "%+.0f%%", targetPct)
    strings["statusText"] = statusText
    strings["clockText"] = nowClock

    numbers["progressPct"] = progressPct
    numbers["targetState"] = targetState
    logos["tokenLogo"] = loadSlotLogo(id, icons, logoUrl, symbol, allowNetwork)

    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private suspend fun buildHoldersStadiumPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val text = snapshot.optJSONObject("strings") ?: return null
    val metrics = snapshot.optJSONObject("numbers") ?: return null
    val strings = text.keys().asSequence().associateWith { text.optString(it) } + ("clockText" to nowClock)
    val numbers = metrics.keys().asSequence().mapNotNull { key ->
        metrics.optDouble(key).takeIf(Double::isFinite)?.let { key to it.toFloat() }
    }.toMap()
    val logo = loadSlotLogo(HOLDERS_STADIUM, icons, snapshot.optString("imageUrl"),
            strings["tokenSymbol"].orEmpty(), allowNetwork)
    return RiveBindPayload(
            strings = strings,
            numbers = numbers,
            booleans = mapOf("hasData" to snapshot.optBoolean("hasData")),
            logos = mapOf("tokenLogo" to logo),
    )
}

private suspend fun buildTokenPulsePayload(
        id: String,
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val symbol =
            snapshot.optString("tokenSymbol").ifBlank {
                return null
            }
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val booleans = linkedMapOf<String, Boolean>()
    val colors = linkedMapOf<String, Int>()
    val logos = linkedMapOf<String, ByteArray>()
    val logoUrl = snapshot.optString("imageUrl")

    val gt = snapshot.optInt("gtScore", -1).takeIf { it in 0..100 } ?: -1
    val mint = snapshot.opt("mintActive") as? Boolean
    val freeze = snapshot.opt("freezeActive") as? Boolean
    val top10 = snapshot.optDouble("top10Pct")
    val liqRatio = snapshot.optDouble("liquidityRatioPct")
    val limited = gt < 0 || mint == null || freeze == null || top10 !in 0.0..100.0
    val missingPool = snapshot.isNull("reserveUsd") || !snapshot.optBoolean("hasLiquidityRatio") || !liqRatio.isFinite()
    val fairState = snapshot.optInt("priceFairnessState", -1).takeIf {
        it in 0..2 && snapshot.optDouble("poolPriceUsd") > 0 &&
            snapshot.optDouble("referencePriceUsd") > 0 && !snapshot.isNull("spreadBps")
    }
    val scoreText = if (gt >= 0) "GT $gt" else "GT —"
    val mintText = when (mint) { true -> "ACTIVE"; false -> "REVOKED"; null -> "—" }
    val freezeText = when (freeze) { true -> "ACTIVE"; false -> "REVOKED"; null -> "—" }
    val topText = if (top10 in 0.0..100.0) String.format(Locale.US, "%.0f%%", top10) else "—"

    when (id) {
        "buy-fairness-v1", "price-fairness-v1" -> {
            numbers["priceFairnessState"] = (fairState ?: return null).toFloat()
        }
        "trade-desk-v1" -> {
            numbers["marketMood"] = snapshot.optInt("marketMood", 0).toFloat()
        }
        "buy-hero-panel-v1" -> {
            val h24 = snapshot.optDouble("h24ChangePct", Double.NaN)
            val status =
                    when (fairState) {
                        null -> "NO DATA"
                        2 -> "OVERPRICED"
                        1 -> "PRICEY"
                        else -> "FAIR"
                    }
            val spot = snapshot.optDouble("poolPriceUsd", Double.NaN)
            val ref = snapshot.optDouble("referencePriceUsd", Double.NaN)
            val bps = snapshot.optInt("spreadBps", 0)
            strings["tokenSymbol"] = symbol
            strings["deltaText"] =
                    if (h24.isFinite()) String.format(Locale.US, "%+.2f%%", h24) else "—"
            strings["statusText"] = status
            strings["compareText"] =
                    if (fairState != null && spot.isFinite() && ref.isFinite()) "$bps bps vs ref"
                    else snapshot.optString("liquidityText", "SOLANA DEX")
            strings["poolLabel"] = "POOL"
            strings["moveLabel"] = "24H"
            strings["fairLabel"] = if (fairState == null) "—" else "FAIR"
            strings["priceyLabel"] = "PRICEY"
            strings["overpricedLabel"] = "HIGH"
            strings["footerText"] = "CoinGecko spot · ${snapshot.optString("buysText", "DEX")}"
            numbers["modeTab"] = 0f
            numbers["priceFairnessState"] = fairState?.toFloat() ?: -1f
            numbers["demoEnabled"] = 0f
            numbers["pressedKey"] = 0f
            colors["deltaColor"] =
                    if (!h24.isFinite() || h24 >= 0) 0xFF40C8A2.toInt() else 0xFFF0788A.toInt()
        }
        "safety-shield-v1" -> {
            numbers["gtScore"] = gt.coerceAtLeast(0).toFloat()
            booleans["hasMintRisk"] = snapshot.optBoolean("hasMintRisk", false)
            booleans["hasFreezeRisk"] = snapshot.optBoolean("hasFreezeRisk", false)
            booleans["hasConcentrationRisk"] = snapshot.optBoolean("hasConcentrationRisk", false)
            booleans["isHoneypot"] = snapshot.optBoolean("isHoneypot", false)
            strings["scoreHeaderText"] =
                    snapshot.optString("scoreHeaderText", "$symbol · $scoreText")
            strings["statusBadgeText"] = snapshot.optString("statusBadgeText", "LIMITED DATA")
            strings["mintStatusText"] = snapshot.optString("mintStatusText", "MINT · —")
            strings["freezeStatusText"] =
                    snapshot.optString("freezeStatusText", "FREEZE · —")
            strings["whalePctText"] = snapshot.optString("whalePctText", "-- TOP10")
            logos["tokenLogo"] = loadSlotLogo(id, icons, logoUrl, symbol, allowNetwork)
        }
        "crowd-hype-v1" -> {
            strings["tokenSymbol"] = symbol
            strings["watchlistText"] = snapshot.optString("watchlistText", "SOLANA DEX")
            strings["clockText"] = nowClock
            strings["sentimentText"] = snapshot.optString("sentimentText", "NEUTRAL")
            numbers["sentimentPct"] = snapshot.optInt("sentimentPct", 50).toFloat()
            numbers["crowdState"] = snapshot.optInt("crowdState", 1).toFloat()
            logos["tokenLogo"] = loadSlotLogo(id, icons, logoUrl, symbol, allowNetwork)
        }
        "token-sentiment-stage-v1" -> {
            strings["tokenSymbol"] = symbol
            strings["watchlistText"] = snapshot.optString("watchlistText", "SOLANA DEX")
            strings["clockText"] = nowClock
            strings["sentimentText"] = snapshot.optString("sentimentText", "NEUTRAL")
            strings["trendingText"] = snapshot.optString("trendingText", "SOLANA DEX")
            numbers["sentimentPct"] = snapshot.optInt("sentimentPct", 50).toFloat()
            booleans["isBullish"] = snapshot.optBoolean("isBullish", false)
            booleans["isBearish"] = snapshot.optBoolean("isBearish", false)
            logos["tokenLogo"] = loadSlotLogo(id, icons, logoUrl, symbol, allowNetwork)
        }
        "token-pulse-reactor-v1", "token-pulse-tug-of-war-v1" -> {
            strings["tokenSymbol"] = symbol
            strings["gtScoreText"] = snapshot.optString("gtScoreText", "GT —")
            strings["timeframeText"] = snapshot.optString("timeframeText", "1H")
            strings["clockText"] = nowClock
            strings["liquidityText"] = snapshot.optString("liquidityText", "— LIQ")
            strings["mcapRatioText"] = snapshot.optString("mcapRatioText", "— MCAP")
            strings["buysText"] = snapshot.optString("buysText", "— BUYS")
            strings["sellsText"] = snapshot.optString("sellsText", "— SELLS")
            numbers["liquidityRatioPct"] = snapshot.optDouble("liquidityRatioPct", 0.0).toFloat()
            numbers["buyPressurePct"] = snapshot.optDouble("buyPressurePct", 50.0).toFloat()
            booleans["isLowLiquidity"] = snapshot.optBoolean("isLowLiquidity", false)
            booleans["isHeavyDump"] = snapshot.optBoolean("isHeavyDump", false)
            logos["tokenLogo"] = loadSlotLogo(id, icons, logoUrl, symbol, allowNetwork)
        }
        CONTRACT_BREAKER -> {
            val mintRisk = snapshot.optBoolean("hasMintRisk", false)
            val freezeRisk = snapshot.optBoolean("hasFreezeRisk", false)
            val concRisk = snapshot.optBoolean("hasConcentrationRisk", false)
            val lowLiq = snapshot.optBoolean("isLowLiquidity", false)
            val master =
                    when {
                        snapshot.optBoolean("isHoneypot", false) || gt in 0..39 || (mintRisk && freezeRisk) -> 2
                        mintRisk || freezeRisk || concRisk || lowLiq || limited || missingPool || gt < 70 -> 1
                        else -> 0
                    }
            strings["headerTitle"] = "CONTRACT BREAKER"
            strings["tokenSymbol"] = symbol.take(10)
            strings["clockText"] = nowClock
            strings["sourceText"] = "GeckoTerminal"
            strings["gtScoreText"] = scoreText
            numbers["masterState"] = master.toFloat()
            strings["breaker1Label"] = "MINT"
            strings["breaker1Value"] = mintText
            numbers["breaker1State"] = if (mintRisk) 2f else if (mint == null) 1f else 0f
            strings["breaker2Label"] = "FREEZE"
            strings["breaker2Value"] = freezeText
            numbers["breaker2State"] = if (freezeRisk) 2f else if (freeze == null) 1f else 0f
            strings["breaker3Label"] = "TOP 10"
            strings["breaker3Value"] = topText
            numbers["breaker3State"] = when {
                topText == "—" -> 1f
                top10 >= 50.0 -> 2f
                top10 >= 30.0 -> 1f
                else -> 0f
            }
            strings["breaker4Label"] = "LP RATIO"
            strings["breaker4Value"] = if (missingPool) "—" else String.format(Locale.US, "%.1f%%", liqRatio)
            numbers["breaker4State"] = if (lowLiq) 2f else if (missingPool) 1f else 0f
            logos["tokenLogo"] = loadSlotLogo(id, icons, logoUrl, symbol, allowNetwork)
        }
        TOKEN_LIQUIDITY_DIVER -> {
            val reserveUsd = snapshot.optDouble("reserveUsd", Double.NaN)
            val vol24hUsd = snapshot.optDouble("vol24hUsd", Double.NaN)
            val lowLiq = snapshot.optBoolean("isLowLiquidity", false)
            val liqLevel =
                    if (reserveUsd.isFinite() && reserveUsd > 0.0) {
                        ((kotlin.math.log10(maxOf(reserveUsd, 1000.0)) - 3.0) / 4.0 * 100.0)
                                .toFloat()
                                .coerceIn(5f, 100f)
                    } else if (lowLiq) 22f else 55f
            val state =
                    when {
                        reserveUsd.isFinite() && reserveUsd in 1.0..10_000.0 -> 3
                        lowLiq || liqLevel < 38f -> 2
                        liqLevel < 68f -> 1
                        else -> 0
                    }
            strings["headerTitle"] = "LIQUIDITY DIVER"
            strings["clockText"] = nowClock
            strings["tokenSymbol"] = symbol.take(10)
            strings["liqUsdText"] = snapshot.optString("liquidityText", "— LIQ")
            strings["volLiqText"] =
                    if (reserveUsd.isFinite() && reserveUsd > 0.0 && vol24hUsd.isFinite() && vol24hUsd >= 0.0) {
                        String.format(Locale.US, "%.1fx VOL/LIQ", vol24hUsd / reserveUsd)
                    } else {
                        snapshot.optString("mcapRatioText", "— MCAP")
                    }
            strings["exitRiskText"] =
                    when (state) {
                        0 -> "DEEP EXIT"
                        1 -> "NORMAL DEPTH"
                        2 -> "THIN POOL"
                        else -> "CRITICAL LIQ"
                    }
            strings["sourceText"] = "GeckoTerminal"
            numbers["liqLevel"] = liqLevel
            numbers["positionLevel"] = 0f
            numbers["overallState"] = state.toFloat()
            logos["tokenLogo"] = loadSlotLogo(id, icons, logoUrl, symbol, allowNetwork)
        }
        CONTRACT_PRINTER -> {
            val mintRisk = snapshot.optBoolean("hasMintRisk", false)
            val freezeRisk = snapshot.optBoolean("hasFreezeRisk", false)
            val concRisk = snapshot.optBoolean("hasConcentrationRisk", false)
            val lowLiq = snapshot.optBoolean("isLowLiquidity", false)
            val overall =
                    when {
                        snapshot.optBoolean("isHoneypot", false) || gt in 0..39 -> 2
                        mintRisk || freezeRisk || concRisk || lowLiq || limited || missingPool || gt < 70 -> 1
                        else -> 0
                    }
            strings["headerTitle"] = "CONTRACT PRINTER"
            strings["tokenSymbol"] = symbol.take(10)
            strings["gtScoreText"] = scoreText
            strings["verdictText"] =
                    when (overall) {
                        2 -> "HIGH RISK"
                        1 -> if (limited || missingPool) "UNVERIFIED" else "CAUTION"
                        else -> "CLEAN"
                    }
            strings["sourceText"] = "GeckoTerminal"
            numbers["overallState"] = overall.toFloat()
            numbers["top10Pct"] = if (topText == "—") 0f else top10.toFloat()
            strings["item1Value"] = mintText
            numbers["item1State"] = if (mintRisk) 2f else if (mint == null) 1f else 0f
            strings["item2Value"] = freezeText
            numbers["item2State"] = if (freezeRisk) 2f else if (freeze == null) 1f else 0f
            strings["item3Value"] = topText
            numbers["item3State"] = when {
                topText == "—" -> 1f
                top10 >= 50.0 -> 2f
                top10 >= 30.0 -> 1f
                else -> 0f
            }
            strings["item4Value"] = if (lowLiq) "THIN LP" else if (missingPool) "—" else "LP RATIO OK"
            numbers["item4State"] = if (lowLiq) 2f else if (missingPool) 1f else 0f
            logos["tokenLogo"] = loadSlotLogo(id, icons, logoUrl, symbol, allowNetwork)
        }
        TOKEN_PET -> {
            val price = snapshot.optDouble("poolPriceUsd", snapshot.optDouble("priceUsd"))
            val h24 = snapshot.optDouble("h24ChangePct")
            val lowLiq = snapshot.optBoolean("isLowLiquidity", false)
            val heavyDump = snapshot.optBoolean("isHeavyDump", false)
            val overall =
                    when {
                        heavyDump || h24 <= -12.0 || gt in 0..39 -> 2
                        limited || missingPool || !h24.isFinite() || lowLiq || h24 < -2.0 || gt < 65 -> 1
                        else -> 0
                    }
            strings["tokenSymbol"] = symbol.take(10)
            strings["priceText"] =
                    when {
                        !price.isFinite() -> "—"
                        price >= 1.0 -> String.format(Locale.US, "$%.2f", price)
                        price >= 0.01 -> String.format(Locale.US, "$%.4f", price)
                        else -> String.format(Locale.US, "$%.6f", price)
                    }
            strings["change24hText"] = moveLabel(h24)
            strings["verdictText"] =
                    when (overall) {
                        2 -> "SICK"
                        1 -> if (limited || missingPool || !h24.isFinite()) "NO DATA" else "SLEEPY"
                        else -> "THRIVING"
                    }
            val weekly = snapshot.optDouble("weeklyChangePct")
            val fromAth = snapshot.optDouble("athChangePct")
            strings["trend7dText"] = moveLabel(weekly)
            strings["poolLiqText"] = snapshot.optString("liquidityText", "LIQ —")
            strings["athDistText"] = moveLabel(fromAth)
            strings["safetyText"] = scoreText
            strings["sourceText"] = "GeckoTerminal"
            numbers["overallState"] = overall.toFloat()
            numbers["metric1State"] = if (!weekly.isFinite()) 1f else if (weekly >= 0) 0f else if (weekly > -8.0) 1f else 2f
            numbers["metric2State"] = if (lowLiq) 2f else if (missingPool) 1f else 0f
            numbers["metric3State"] = if (!fromAth.isFinite()) 1f else if (fromAth < -50) 2f else if (fromAth < -10) 1f else 0f
            numbers["metric4State"] = if (gt in 0..44) 2f else if (limited || gt < 70) 1f else 0f
            logos["tokenLogo"] = loadSlotLogo(id, icons, logoUrl, symbol, allowNetwork)
        }
    }
    return RiveBindPayload(strings, numbers, booleans, colors, logos)
}

private fun JSONObject.dailyMove() = optDouble("h24").takeIf {
    !optBoolean("placeholder") && it.isFinite() && it >= -100
}

private fun JSONObject.healthScore(): Int? {
    if (optBoolean("placeholder") || (has("liquidityUsd") && isNull("liquidityUsd"))) return null
    return optInt("liquidityHealth", -1).takeIf { it in 0..100 }
}

internal fun moveLabel(value: Double?, digits: Int = 1): String {
    if (value == null || !value.isFinite()) return "—"
    if (value == 0.0) return "0%"
    val magnitude = abs(value)
    val sign = if (value > 0) "+" else "−"
    val label = when {
        magnitude >= 1e9 -> String.format(Locale.US, "%.1fB", magnitude / 1e9)
        magnitude >= 1e6 -> String.format(Locale.US, "%.1fM", magnitude / 1e6)
        magnitude >= 1e3 -> String.format(Locale.US, "%.1fK", magnitude / 1e3)
        magnitude < 0.05 -> "<0.1"
        magnitude < 1 -> String.format(Locale.US, "%.1f", magnitude)
        else -> String.format(Locale.US, "%.${digits}f", magnitude)
    }
    return "$sign$label%"
}

private suspend fun buildWalletRichPayload(
        id: String,
        snapshot: JSONObject,
        icons: WalletSessionData,
        locale: Locale,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val items = snapshot.optJSONArray("items")?.objects().orEmpty()
    if (items.isEmpty()) return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val booleans = linkedMapOf<String, Boolean>()
    val logos = linkedMapOf<String, ByteArray>()

    when (id) {
        "alchemist-potion-shelf-v1" -> {
            strings["headerTitle"] = "PORTFOLIO POTIONS · ${minOf(12, items.size)} ASSETS"
            strings["clockText"] = nowClock
            for (n in 1..12) {
                val item = items.getOrNull(n - 1)
                if (item == null) {
                    numbers["slot${n}FillPct"] = 0f
                    strings["slot${n}Tag"] = "—"
                    booleans["slot${n}IsBroken"] = false
                    continue
                }
                val sym = item.optString("symbol", "SOL")
                val score = item.optInt("gtScore", -1)
                val fill = if (score >= 0) score else item.healthScore()
                numbers["slot${n}FillPct"] = fill?.coerceIn(0, 100)?.toFloat() ?: 0f
                strings["slot${n}Tag"] = if (score >= 0) "GT $score" else fill?.let { "LIQ $it" } ?: "—"
                booleans["slot${n}IsBroken"] = item.optBoolean("isBroken", false)
                logos["slot${n}Logo"] =
                        loadSlotLogo(id, icons, item.optString("imageUrl"), sym, allowNetwork)
            }
        }
        "lantern-pulse-v1" -> {
            strings["headerTitle"] = "${minOf(15, items.size)} ASSETS · 24H PULSE"
            strings["clockText"] = nowClock
            for (n in 1..15) {
                val item = items.getOrNull(n - 1)
                if (item == null) {
                    strings["slot${n}Pct"] = "—"
                    booleans["slot${n}IsRising"] = false
                    continue
                }
                val sym = item.optString("symbol", "SOL")
                val h24 = item.dailyMove()
                val up = h24 != null && h24 > 0
                strings["slot${n}Pct"] =
                        moveLabel(h24, 0)
                booleans["slot${n}IsRising"] = up
                logos["slot${n}Logo"] =
                        loadSlotLogo(id, icons, item.optString("imageUrl"), sym, allowNetwork)
            }
        }
        "liquidity-garden-v1" -> {
            val top12 = items.take(12)
            val scores = top12.mapNotNull { it.healthScore() }
            val lush = scores.count { it >= 40 }
            val dry = scores.size - lush
            strings["headerTitle"] = "LIQUIDITY GARDEN · $lush LUSH / $dry DRY"
            strings["clockText"] = nowClock
            for (n in 1..12) {
                val item = top12.getOrNull(n - 1)
                if (item == null) {
                    strings["slot${n}Value"] = "—"
                    numbers["slot${n}Health"] = 0f
                    booleans["slot${n}IsWilted"] = false
                    continue
                }
                val sym = item.optString("symbol", "SOL")
                val health = item.healthScore()
                strings["slot${n}Value"] = health?.toString() ?: "—"
                numbers["slot${n}Health"] = health?.toFloat() ?: 0f
                booleans["slot${n}IsWilted"] = health != null && health < 40
                logos["slot${n}Logo"] =
                        loadSlotLogo(id, icons, item.optString("imageUrl"), sym, allowNetwork)
            }
        }
        "mirror-aquarium-v1" -> {
            val top6 = items.take(6)
            var big = 0
            var med = 0
            var fish = 0
            for (n in 1..6) {
                val item = top6.getOrNull(n - 1)
                if (item == null) {
                    numbers["slot${n}BackingPercent"] = 0f
                    strings["slot${n}Metric"] = "—"
                    booleans["slot${n}IsPositive"] = false
                    booleans["slot${n}IsWhale"] = false
                    continue
                }
                val sym = item.optString("symbol", "SOL")
                val weight = item.optDouble("weightPct", 0.0).coerceIn(0.0, 100.0)
                val h24 = item.dailyMove()
                val isWhale = weight >= 22.0
                if (isWhale) big++ else if (weight >= 10.0) med++ else fish++
                numbers["slot${n}BackingPercent"] = weight.toFloat()
                strings["slot${n}Metric"] = moveLabel(h24)
                booleans["slot${n}IsPositive"] = h24 != null && h24 > 0
                booleans["slot${n}IsWhale"] = isWhale
                logos["slot${n}Logo"] =
                        loadSlotLogo(id, icons, item.optString("imageUrl"), sym, allowNetwork)
            }
            strings["footerText"] = "$big BIG · $med MEDIUM · $fish FISH"
        }
        "wallet-clock-v1" -> {
            val total = snapshot.optDouble("totalUsd", 0.0)
            val usd =
                    NumberFormat.getCurrencyInstance(Locale.US).apply {
                        currency = Currency.getInstance("USD")
                        maximumFractionDigits = 0
                    }
            strings["clockText"] = nowClock
            strings["totalValueText"] = usd.format(total)
            for (n in 1..4) {
                val item = items.getOrNull(n - 1)
                if (item == null) {
                    strings["slot${n}Symbol"] = "—"
                    strings["slot${n}Change"] = "—"
                    booleans["slot${n}IsUp"] = false
                    continue
                }
                val sym = item.optString("symbol", "SOL").take(8)
                val h24 = item.dailyMove()
                val up = h24 != null && h24 > 0
                strings["slot${n}Symbol"] = sym
                strings["slot${n}Change"] =
                        moveLabel(h24)
                booleans["slot${n}IsUp"] = up
                logos["slot${n}Logo"] =
                        loadSlotLogo(id, icons, item.optString("imageUrl"), sym, allowNetwork)
            }
        }
        "wallet-dna-v1" -> {
            val dna = snapshot.optJSONObject("dna") ?: return null
            strings["headerTitle"] = dna.optString("headerTitle", "—")
            strings["clockText"] = nowClock
            strings["gainerText"] = dna.optString("gainerText", "—")
            strings["loserText"] = dna.optString("loserText", "—")
            numbers["walletState"] = dna.optInt("walletState", 0).toFloat()
            logos["gainerLogo"] =
                    loadSlotLogo(id, icons, dna.optString("gainerLogo"), "WIN", allowNetwork)
            logos["loserLogo"] =
                    loadSlotLogo(id, icons, dna.optString("loserLogo"), "LOW", allowNetwork)
        }
        WHALE_LAKE, WHALE_BRIDGE -> {
            val spanish = locale.language == "es"
            strings["headerTitle"] =
                    when {
                        id == WHALE_BRIDGE && spanish -> "PUENTE DE BALLENAS · TOP 10"
                        id == WHALE_BRIDGE -> "WHALE BRIDGE · TOP 10"
                        spanish -> "LAGO DE BALLENAS · TOP 10"
                        else -> "WHALE LAKE · TOP 10"
                    }
            strings["clockText"] = nowClock
            for (n in 1..6) {
                val item = items.getOrNull(n - 1)
                val symbol = item?.optString("symbol")?.takeIf(String::isNotBlank)?.take(8) ?: "—"
                val pct = item?.optDouble("top10Pct")?.takeIf { it.isFinite() && it in 0.0..100.0 }
                val state =
                        item?.optInt("state", -1)?.takeIf { it in 0..3 }
                                ?: when {
                                    pct == null -> 3
                                    pct > 55.0 -> 2
                                    pct >= 35.0 -> 1
                                    else -> 0
                                }
                val signal =
                        when (item?.optString("signal")) {
                            "liquidity" -> if (spanish) "RETIRO" else "LP OUT"
                            "sell" -> if (spanish) "VENTAS" else "SELL"
                            "buy" -> if (spanish) "COMPRAS" else "BUY"
                            else -> if (state == 2) if (spanish) "ALTO" else "HIGH" else null
                        }
                strings["slot${n}Symbol"] = symbol
                strings["slot${n}PctText"] =
                        listOfNotNull(pct?.let { "${it.roundToInt()}%" } ?: "—", signal)
                                .joinToString(" · ")
                numbers["slot${n}State"] = state.toFloat()
                logos["slot${n}Logo"] =
                        loadSlotLogo(
                                id,
                                icons,
                                item?.optString("imageUrl").orEmpty(),
                                symbol,
                                allowNetwork,
                        )
            }
        }
        "whale-share-v1" -> {
            strings["headerTitle"] = "WHALE CONCENTRATION · TOP 10"
            strings["clockText"] = nowClock
            for (n in 1..6) {
                val item = items.getOrNull(n - 1)
                if (item == null) {
                    numbers["slot${n}WhalePct"] = 0f
                    strings["slot${n}PctText"] = "—"
                    booleans["slot${n}IsDanger"] = false
                    continue
                }
                val sym = item.optString("symbol", "SOL").take(8)
                val pct =
                        item.optInt("top10Pct", -1).takeIf { it in 0..100 } ?: -1
                numbers["slot${n}WhalePct"] = pct.coerceAtLeast(0).toFloat()
                strings["slot${n}PctText"] = if (pct < 0) "—" else "$pct%"
                booleans["slot${n}IsDanger"] = pct >= 50
                logos["slot${n}Logo"] =
                        loadSlotLogo(id, icons, item.optString("imageUrl"), sym, allowNetwork)
            }
        }
    }
    return RiveBindPayload(strings, numbers, booleans, logos = logos)
}

private val COVERED_STABLES = setOf("USDC", "USDT", "PYUSD", "USDG", "USDS", "FDUSD", "UXD", "DAI")

private suspend fun buildPegParityPayload(
        id: String,
        snapshot: JSONObject,
        icons: WalletSessionData,
        locale: Locale,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload {
    val balances = snapshot.optJSONArray("balances")?.objects().orEmpty()
    val stables =
            balances
                    .mapNotNull { asset ->
                        val sym = asset.optString("symbol").trim().uppercase()
                        if (sym !in COVERED_STABLES) return@mapNotNull null
                        val amount = asset.optDouble("balance").takeIf { it.isFinite() && it > 0.0 }
                                ?: asset.optDouble("amount").takeIf { it.isFinite() && it > 0.0 }
                                ?: return@mapNotNull null
                        val price = asset.optDouble("price_usd").takeIf { it.isFinite() && it > 0.0 }
                                ?: asset.optDouble("value_usd").takeIf { it.isFinite() && it > 0.0 }?.div(amount)
                        val valueUsd = asset.optDouble("value_usd").takeIf { it.isFinite() && it >= 0.0 }
                                ?: price?.times(amount)
                                ?: 0.0
                        Triple(asset, sym, doubleArrayOf(amount, price ?: Double.NaN, valueUsd))
                    }
                    .sortedByDescending { it.third[2] }

    var stableTotal = 0.0
    var pegLoss = 0.0
    var worstState = 0
    var worstBps = 0f
    var worstAbsBps = -1f
    for ((_, _, nums) in stables) {
        val amount = nums[0]
        val price = nums[1]
        if (!price.isFinite()) continue
        stableTotal += amount * price
        val impact = amount * (price - 1.0)
        if (impact < 0.0) pegLoss += impact
        val state =
                when {
                    price < 0.990 || price > 1.010 -> 2
                    price < 0.999 || price > 1.001 -> 1
                    else -> 0
                }
        val bps = ((price - 1.0) * 10_000.0).toFloat()
        if (state > worstState || (state == worstState && abs(bps) > worstAbsBps)) {
            worstState = state
            worstBps = bps
            worstAbsBps = abs(bps)
        }
    }

    val usd =
            NumberFormat.getCurrencyInstance(Locale.US).apply {
                currency = Currency.getInstance("USD")
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val colors = linkedMapOf<String, Int>()
    val logos = linkedMapOf<String, ByteArray>()

    strings["headerTitle"] =
            when {
                id == PEG_CALIPER && locale.language == "es" -> "Calibre de paridad"
                id == PEG_CALIPER -> "Parity Caliper"
                locale.language == "es" -> "Reserva y paridad"
                else -> "Reserve & parity"
            }
    strings["clockText"] = nowClock
    val complete = stables.isNotEmpty() && stables.all { it.third[1].isFinite() }
    strings["stableTotalText"] = if (complete) usd.format(stableTotal) else "—"
    strings["pegLossText"] = if (!complete) "—" else if (pegLoss < -0.005) "−" + usd.format(abs(pegLoss)) else "$0.00"
    numbers["pegState"] = if (!complete && worstState == 0) 1f else worstState.toFloat()
    numbers["pegDeviationBps"] = if (worstState == 0) 0f else worstBps

    val qtyFmt = NumberFormat.getNumberInstance(Locale.US)
    for (n in 1..4) {
        val entry = stables.getOrNull(n - 1)
        if (entry == null) {
            numbers["slot${n}Visible"] = 0f
            continue
        }
        val (asset, sym, nums) = entry
        val amount = nums[0]
        val price = nums[1]
        qtyFmt.maximumFractionDigits = if (amount >= 100.0) 0 else 2
        strings["slot${n}Symbol"] = sym.take(8)
        strings["slot${n}BalanceText"] = qtyFmt.format(amount)
        if (price.isFinite()) {
            val impact = amount * (price - 1.0)
            strings["slot${n}PriceText"] = "$" + String.format(Locale.US, "%.3f", price)
            strings["slot${n}ImpactText"] =
                    when {
                        impact < -0.005 -> "−" + usd.format(abs(impact))
                        impact > 0.005 -> "+" + usd.format(impact)
                        else -> "$0.00"
                    }
            colors["slot${n}ImpactColor"] =
                    if (impact < -0.005) 0xFF9B2526.toInt() else 0xFF136D4D.toInt()
        } else {
            strings["slot${n}PriceText"] = "—"
            strings["slot${n}ImpactText"] = "—"
            colors["slot${n}ImpactColor"] = 0xFF5D534A.toInt()
        }
        logos["slot${n}Logo"] =
                loadSlotLogo(id, icons, asset.optString("image_url"), sym, allowNetwork)
        numbers["slot${n}Visible"] = 1f
    }

    return RiveBindPayload(strings = strings, numbers = numbers, colors = colors, logos = logos)
}

private fun buildLaunchyardPayload(snapshot: JSONObject): RiveBindPayload? {
    val lanes = snapshot.optJSONArray("lanes") ?: return null
    val pads = snapshot.optJSONArray("pads") ?: return null
    val strings = linkedMapOf<String, String>()
    strings["headerTitle"] = snapshot.optString("headerTitle", "Launchyard")
    strings["cohortText"] = snapshot.optString("cohortText", "—")
    strings["updatedText"] = snapshot.optString("updatedText", "—")
    strings["weekText"] = snapshot.optString("weekText", "—")
    for (n in 1..4) {
        strings["lane${n}CountText"] = lanes.optString(n - 1, "0")
    }
    for (n in 1..5) {
        val pad = pads.optJSONObject(n - 1) ?: continue
        strings["pad${n}Name"] = pad.optString("name", "—")
        strings["pad${n}DayText"] = pad.optString("dayText", "—")
        strings["pad${n}WeekText"] = pad.optString("weekText", "—")
        strings["pad${n}MonthText"] = pad.optString("monthText", "—")
    }
    return RiveBindPayload(strings = strings)
}

private fun buildDepartureBoardPayload(snapshot: JSONObject): RiveBindPayload? {
    val slots = snapshot.optJSONArray("slots") ?: return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    strings["headerTitle"] = snapshot.optString("headerTitle", "DEPARTURES")
    strings["sourceText"] = snapshot.optString("sourceText", "COINGECKO DATA")
    strings["sourceTimeText"] = snapshot.optString("sourceTimeText", "—")
    numbers["timelineDay"] = snapshot.optDouble("timelineDay", 0.0).toFloat()
    numbers["scrubX"] = 0f
    for (n in 1..6) {
        val slot = slots.optJSONObject(n - 1)
        if (slot == null) {
            numbers["slot${n}Visible"] = 0f
            continue
        }
        strings["slot${n}Symbol"] = slot.optString("symbol", "—")
        strings["slot${n}StatusText"] = slot.optString("statusText", "AIRBORNE")
        strings["slot${n}WarningText"] = slot.optString("warningText", "")
        strings["slot${n}PoolText"] = slot.optString("poolText", "—")
        strings["slot${n}VolumeText"] = slot.optString("volumeText", "—")
        strings["slot${n}SpreadText"] = slot.optString("spreadText", "—")
        numbers["slot${n}Alert"] = slot.optDouble("alert", 0.0).toFloat()
        numbers["slot${n}CancelDay"] = slot.optDouble("cancelDay", 8.0).toFloat()
        numbers["slot${n}Visible"] = 1f
    }
    return RiveBindPayload(strings = strings, numbers = numbers)
}

private suspend fun buildRwaGeckoVaultPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val slots = snapshot.optJSONArray("slots") ?: return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    strings["headerTitle"] = snapshot.optString("headerTitle", "Gecko Vault")
    strings["clockText"] = snapshot.optString("clockText", "LIVE")
    strings["underlyingSymbol"] = snapshot.optString("underlyingSymbol", "NVDA")
    strings["sourceText"] = snapshot.optString("sourceText", "CoinGecko")
    strings["contextText"] = snapshot.optString("contextText", "POOL SNAPSHOT")
    strings["primaryMetricText"] = snapshot.optString("primaryMetricText", "—")
    strings["heldPriceLabel"] = snapshot.optString("heldPriceLabel", "PRICE")
    strings["secondaryMetricText"] = snapshot.optString("secondaryMetricText", "—")
    strings["comparisonLabel"] = snapshot.optString("comparisonLabel", "VS PEER MEDIAN")

    numbers["rwaState"] = snapshot.optDouble("rwaState", 0.0).toFloat()
    numbers["geckoIdleTrigger"] = 0f

    for (n in 1..4) {
        val slot = slots.optJSONObject(n - 1)
        if (slot == null) {
            numbers["slot${n}Visible"] = 0f
            continue
        }
        val symLabel = slot.optString("symbolLabel", "—")
        strings["slot${n}Symbol"] = symLabel
        strings["slot${n}PriceText"] = slot.optString("priceText", "—")
        strings["slot${n}LiquidityText"] = slot.optString("liquidityText", "—")
        numbers["slot${n}State"] = slot.optDouble("state", 0.0).toFloat()
        numbers["slot${n}Visible"] = 1f
        logos["slot${n}Logo"] =
                loadSlotLogo(
                        RWA_GECKO_VAULT,
                        icons,
                        slot.optString("imageUrl"),
                        symLabel.substringBefore(' '),
                        allowNetwork,
                )
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private fun compactUsdShort(value: Double): String {
    if (!value.isFinite() || value < 0) return "—"
    return when {
        value >= 1_000_000 -> String.format(Locale.US, "$%.2fM", value / 1_000_000.0)
        value >= 1_000 -> String.format(Locale.US, "$%.0fK", value / 1_000.0)
        else -> String.format(Locale.US, "$%,.0f", value)
    }
}

private suspend fun buildDepthCockpitPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val raw = snapshot.optJSONArray("items") ?: return null
    // Legacy server rows only exist to keep older APKs rendering.
    val items = raw.objects().filterNot { it.optBoolean("placeholder") }
    if (raw.length() > 0 && items.isEmpty() && !snapshot.optBoolean("emptyWallet")) return null

    data class CockpitSlot(
            val symbol: String,
            val imageUrl: String,
            val valueUsd: Double,
            val liquidityUsd: Double,
            val volume24hUsd: Double,
            val sharePct: Double?,
            val state: Int,
    )

    val mapped =
            items.map { item ->
                val valueUsd = item.optDouble("valueUsd", 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0
                val liq = item.optDouble("liquidityUsd", -1.0).takeIf { it.isFinite() && it > 0 } ?: 0.0
                val vol = item.optDouble("volume24hUsd", -1.0).takeIf { it.isFinite() && it >= 0 } ?: -1.0
                val share = if (liq > 0.0) (100.0 * valueUsd / liq) else null
                val state =
                        when {
                            share == null -> 1
                            share > 10.0 -> 2
                            share >= 2.0 -> 1
                            else -> 0
                        }
                CockpitSlot(
                        symbol = item.optString("symbol", "SOL").take(8),
                        imageUrl = item.optString("imageUrl"),
                        valueUsd = valueUsd,
                        liquidityUsd = liq,
                        volume24hUsd = vol,
                        sharePct = share,
                        state = state,
                )
            }
                    .sortedWith(
                            compareByDescending<CockpitSlot> { it.sharePct ?: -1.0 }
                                    .thenByDescending { it.valueUsd }
                    )
                    .take(4)

    val measured = mapped.filter { it.sharePct != null }
    val highRiskCount = measured.count { it.state == 2 }
    val cautionCount = measured.count { it.state == 1 }
    val masterState = maxOf(mapped.maxOfOrNull { it.state } ?: 1, if (measured.size < items.size) 1 else 0)
    val worstShare = measured.maxOfOrNull { it.sharePct ?: 0.0 } ?: 0.0
    val horizonRoll = ((worstShare / 15.0).coerceIn(0.0, 1.0) * 25.0).toFloat()

    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    strings["headerTitle"] = "POSITION VS POOL"
    strings["clockText"] = nowClock
    strings["dataSourceText"] = ""
    strings["summaryText"] =
            when {
                mapped.isEmpty() -> "NO POSITIONS"
                measured.isEmpty() -> "POOL LIQUIDITY UNAVAILABLE"
                highRiskCount > 0 -> "$highRiskCount HIGH-RISK POSITION${if (highRiskCount > 1) "S" else ""}"
                cautionCount > 0 -> "$cautionCount CAUTION POSITION${if (cautionCount > 1) "S" else ""}"
                measured.size < items.size -> "PARTIAL COVERAGE"
                else -> "ALL POSITIONS CLEAR"
            }
    numbers["horizonRollAngle"] = horizonRoll
    numbers["masterState"] = masterState.toFloat()

    for (n in 1..4) {
        val slot = mapped.getOrNull(n - 1)
        if (slot == null) {
            numbers["slot${n}Visible"] = 0f
            continue
        }
        strings["slot${n}Symbol"] = slot.symbol
        strings["slot${n}RatioText"] =
                if (slot.liquidityUsd > 0.0)
                        "${compactUsdShort(slot.valueUsd)} / ${compactUsdShort(slot.liquidityUsd)}"
                else "${compactUsdShort(slot.valueUsd)} / —"
        strings["slot${n}PctText"] =
                slot.sharePct?.let { pct ->
                    if (pct >= 1.0) String.format(Locale.US, "%.1f%% POOL", pct)
                    else String.format(Locale.US, "%.2f%% POOL", pct)
                } ?: "— POOL"
        strings["slot${n}VolText"] =
                if (slot.volume24hUsd >= 0.0) "VOL ${compactUsdShort(slot.volume24hUsd)}" else "VOL —"
        numbers["slot${n}State"] = slot.state.toFloat()
        numbers["slot${n}Visible"] = 1f
        logos["slot${n}Logo"] =
                loadSlotLogo(DEPTH_COCKPIT_PANEL, icons, slot.imageUrl, slot.symbol, allowNetwork)
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private suspend fun buildRwaTickerRelayPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val slots = snapshot.optJSONArray("slots") ?: return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    strings["headerTitle"] = snapshot.optString("relayHeaderTitle", "NVDA · RWA ISSUERS")
    strings["consensusText"] = snapshot.optString("consensusText", "REF —")
    strings["clockText"] = snapshot.optString("clockText", "LIVE")

    for (n in 1..4) {
        val slot = slots.optJSONObject(n - 1) ?: continue
        val symLabel = slot.optString("symbolLabel", "—")
        strings["slot${n}Symbol"] = symLabel
        strings["slot${n}StatusText"] = slot.optString("relayStatusText", "SYNCED")
        strings["slot${n}PriceText"] = slot.optString("priceOnlyText", "—")
        strings["slot${n}LiqText"] = slot.optString("liquidityText", "—")
        strings["slot${n}DeltaText"] = slot.optString("deltaText", "—")
        numbers["slot${n}State"] = slot.optDouble("relayState", 0.0).toFloat()
        logos["slot${n}Logo"] =
                loadSlotLogo(
                        RWA_TICKER_RELAY,
                        icons,
                        slot.optString("imageUrl"),
                        symLabel.substringBefore(' '),
                        allowNetwork,
                )
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private suspend fun buildRwaVuConsolePayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val slots = snapshot.optJSONArray("slots") ?: return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    strings["headerTitle"] = snapshot.optString("relayHeaderTitle", "NVDA · RWA ISSUERS")
    strings["clockText"] = snapshot.optString("clockText", "LIVE")
    strings["consensusText"] = snapshot.optString("consensusText", "REF —")
    numbers["consoleHumTrigger"] = 0f

    for (n in 1..4) {
        val slot = slots.optJSONObject(n - 1) ?: continue
        val symLabel = slot.optString("symbolLabel", "—")
        strings["slot${n}Symbol"] = symLabel
        strings["slot${n}PriceText"] = slot.optString("priceOnlyText", "—")
        strings["slot${n}LiqText"] = slot.optString("liquidityText", "—")
        strings["slot${n}DeltaText"] = slot.optString("deltaText", "—")
        strings["slot${n}StatusText"] = slot.optString("relayStatusText", "SYNCED")
        numbers["slot${n}State"] = slot.optDouble("relayState", 0.0).toFloat()
        numbers["slot${n}NeedleAngle"] = slot.optDouble("needleAngle", 17.0).toFloat()
        logos["slot${n}Logo"] =
                loadSlotLogo(
                        RWA_VU_CONSOLE,
                        icons,
                        slot.optString("imageUrl"),
                        symLabel.substringBefore(' '),
                        allowNetwork,
                )
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

// Override embedded preview logos without a network lookup.
private val blankTokenLogo by lazy {
    android.util.Base64.decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNgYAAAAAMAASsJTYQAAAAASUVORK5CYII=",
        android.util.Base64.DEFAULT,
    )
}

private suspend fun buildContractPassportPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val raw = snapshot.optJSONArray("slots") ?: return null
    val slots = raw.objects().take(4)
    if (raw.length() > 0 && slots.isEmpty()) return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    strings["headerTitle"] = snapshot.optString("headerTitle", "CONTRACT PASSPORT")
    strings["clockText"] = nowClock
    strings["sourceBadge"] = "GeckoTerminal"
    val avgGt =
            slots.mapNotNull { slot -> slot.optInt("gtScore", -1).takeIf { it >= 0 } }.average()
    strings["gtScoreText"] =
            if (avgGt.isFinite()) "AVG GT ${avgGt.roundToInt()}" else "${slots.size} TOKENS"

    for (n in 1..4) {
        val slot = slots.getOrNull(n - 1)
        if (slot == null) {
            strings["row${n}Symbol"] = "—"
            strings["row${n}VerdictText"] = "—"
            numbers["row${n}State"] = 1f
            for (field in listOf("Mint", "Freeze", "Top10", "Lp")) {
                strings["row${n}${field}Text"] = "—"
                numbers["row${n}${field}State"] = 1f
            }
            logos["row${n}Logo"] = blankTokenLogo
            continue
        }
        val sym = slot.optString("ticker", "SOL").take(8)
        val gt = slot.optInt("gtScore", -1)
        val broken = slot.optBoolean("isBroken", false)
        val mintAuth = slot.optBoolean("hasMintAuth", false)
        val freezeAuth = slot.optBoolean("hasFreezeAuth", false)
        val top10 = slot.optDouble("top10Pct")
        val verified = slot.optBoolean("verified") && gt in 0..100 && top10 in 0.0..100.0
        val mintKnown = slot.has("verified") && !slot.isNull("hasMintAuth")
        val freezeKnown = slot.has("verified") && !slot.isNull("hasFreezeAuth")
        val rowState =
                when {
                    broken || gt in 0..39 || (mintAuth && freezeAuth) -> 2
                    !verified || mintAuth || freezeAuth || top10 >= 40.0 || gt < 70 -> 1
                    else -> 0
                }
        strings["row${n}Symbol"] = sym
        numbers["row${n}State"] = rowState.toFloat()
        strings["row${n}VerdictText"] =
                when (rowState) {
                    2 -> "RISK"
                    1 -> if (!verified) "N/A" else "WARN"
                    else -> "PASS"
                }
        strings["row${n}MintText"] = if (!mintKnown) "MINT —" else if (mintAuth) "MINT ON" else "MINT OFF"
        numbers["row${n}MintState"] = if (!mintKnown) 1f else if (mintAuth) 2f else 0f
        strings["row${n}FreezeText"] = if (!freezeKnown) "FRZ —" else if (freezeAuth) "FRZ ON" else "FRZ OFF"
        numbers["row${n}FreezeState"] = if (!freezeKnown) 1f else if (freezeAuth) 2f else 0f
        strings["row${n}Top10Text"] = if (!top10.isFinite()) "T10 —" else String.format(Locale.US, "T10 %.0f%%", top10)
        numbers["row${n}Top10State"] = when {
            !top10.isFinite() -> 1f
            top10 >= 50.0 -> 2f
            top10 >= 30.0 -> 1f
            else -> 0f
        }
        strings["row${n}LpText"] = if (gt < 0) "GT —" else "GT $gt"
        numbers["row${n}LpState"] = if (gt < 0) 1f else if (broken || gt < 50) 2f else 0f
        logos["row${n}Logo"] =
                loadSlotLogo(
                        CONTRACT_PASSPORT_BOARD,
                        icons,
                        slot.optString("imageUrl"),
                        sym,
                        allowNetwork,
                )
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private suspend fun buildPnlSmokeTablePayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
        weekly: Boolean,
): RiveBindPayload? {
    val items = snapshot.optJSONArray("items")?.objects()?.filterNot { it.optBoolean("placeholder") } ?: return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    var netUsd = 0.0
    var covered = 0
    val catHoldings = IntArray(3)
    val catCovered = IntArray(3)
    val catPnl = doubleArrayOf(0.0, 0.0, 0.0)
    val catStartValue = DoubleArray(3)
    val catWeight = doubleArrayOf(0.0, 0.0, 0.0)

    var bestItem: JSONObject? = null
    var bestAbsPnl = 0.0
    var bestCatIdx = 0
    var moverPnl = 0.0

    for (item in items) {
        val valueUsd = item.optDouble("valueUsd", 0.0)
        val catIdx =
                when (item.optString("category").lowercase(Locale.US)) {
                    "xstocks", "rwa" -> 0
                    "memes", "meme" -> 1
                    else -> 2
                }
        catHoldings[catIdx]++
        catWeight[catIdx] += item.optDouble("weightPct", 0.0)
        val change = item.optDouble(if (weekly) "d7" else "h24")
        if (!change.isFinite() || change <= -100.0 || valueUsd <= 0) continue
        covered++
        catCovered[catIdx]++
        val pnlUsd = valueUsd * change / (100.0 + change)
        netUsd += pnlUsd
        catPnl[catIdx] += pnlUsd
        catStartValue[catIdx] += valueUsd - pnlUsd
        if (abs(pnlUsd) > bestAbsPnl) {
            bestAbsPnl = abs(pnlUsd)
            bestItem = item
            bestCatIdx = catIdx
            moverPnl = pnlUsd
        }
    }

    val moverSym = bestItem?.optString("symbol")?.take(8) ?: "—"
    val flatThreshold = if (weekly) 3.0 else 1.0
    val severeLoss = if (weekly) -300.0 else -100.0

    fun fmtSignedUsd(v: Double): String {
        val absV = abs(v)
        val sign = if (v >= 0) "+" else "-"
        return when {
            absV >= 1_000_000.0 -> String.format(Locale.US, "%s$%.1fM", sign, absV / 1_000_000.0)
            absV >= 1_000.0 -> String.format(Locale.US, "%s$%.1fK", sign, absV / 1_000.0)
            else -> String.format(Locale.US, "%s$%.0f", sign, absV)
        }
    }

    strings["headerTitle"] = if (weekly) "7D PNL BY GROUP" else "24H PNL BY GROUP"
    strings["clockText"] = nowClock
    strings["netPnlText"] = when {
        covered == 0 -> "NO DATA"
        covered < items.size -> "PARTIAL"
        else -> "≈" + fmtSignedUsd(netUsd)
    }
    strings["moverSymbol"] = moverSym
    strings["moverPnlText"] = if (bestItem == null) "—" else fmtSignedUsd(moverPnl)
    strings["sourceText"] = if (covered < items.size) "CoinGecko · $covered/${items.size}" else "CoinGecko"
    numbers["netState"] = if (covered < items.size || covered == 0) 1f else if (netUsd >= 0) 0f else if (netUsd > severeLoss) 1f else 2f
    numbers["moverState"] = if (moverPnl >= 0) 0f else 2f
    numbers["moverCategoryIndex"] = (bestCatIdx + 1).toFloat()
    numbers["lossCount"] = catPnl.count { it < -flatThreshold }.toFloat()
    logos["moverLogo"] = if (bestItem == null) blankTokenLogo else
            loadSlotLogo(
                    PNL_SMOKE_TABLE,
                    icons,
                    bestItem?.optString("imageUrl").orEmpty(),
                    moverSym,
                    allowNetwork,
            )

    val catNames = arrayOf("XSTOCKS", "MEMES", "OTHER")
    val maxCatAbs = catPnl.maxOf { abs(it) }.coerceAtLeast(1.0)
    for (i in 0..2) {
        val n = i + 1
        val pnl = catPnl[i]
        strings["cat${n}Name"] = catNames[i]
        strings["cat${n}PnlText"] = if (catCovered[i] < catHoldings[i] || catCovered[i] == 0) "—" else fmtSignedUsd(pnl)
        strings["cat${n}PctText"] = when {
            !weekly -> String.format(Locale.US, "%.0f%%", catWeight[i])
            catCovered[i] < catHoldings[i] -> "—"
            catStartValue[i] > 0.0 -> String.format(Locale.US, "%+.1f%%", 100.0 * pnl / catStartValue[i])
            else -> "—"
        }
        numbers["cat${n}Value"] = ((pnl / maxCatAbs) * 100.0).toFloat().coerceIn(-100f, 100f)
        numbers["cat${n}State"] = if (pnl > flatThreshold) 0f else if (pnl < -flatThreshold) 2f else 1f
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private suspend fun buildPortfolioGapPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload {
    val slots = snapshot.optJSONArray("slots")?.objects().orEmpty().take(4)
    val strings = linkedMapOf(
            "headerTitle" to snapshot.optString("headerTitle", "PORTFOLIO GAP BUILDER"),
            "clockText" to nowClock,
            "gapAlertText" to snapshot.optString("gapAlertText", "PORTFOLIO UNAVAILABLE"),
            "sourceText" to "CoinGecko",
    )
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()
    for (index in 0..3) {
        val prefix = "slot${index + 1}"
        val slot = slots.getOrNull(index)
        numbers[prefix + "Visible"] = if (slot == null) 0f else 1f
        if (slot == null) continue
        val symbol = slot.optString("symbol")
        strings[prefix + "Symbol"] = symbol
        strings[prefix + "RoleText"] = slot.optString("role")
        strings[prefix + "MetricText"] = slot.optString("metricText")
        strings[prefix + "ActionText"] = slot.optString("actionText")
        numbers[prefix + "State"] = slot.optInt("state", 2).coerceIn(0, 2).toFloat()
        logos[prefix + "Logo"] = loadSlotLogo(
                PORTFOLIO_GAP_BUILDER, icons, slot.optString("imageUrl"), symbol, allowNetwork,
        )
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private suspend fun buildPortfolioArrivalsPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val raw = snapshot.optJSONArray("items") ?: return null
    // Legacy server rows only exist to keep older APKs rendering.
    val items = raw.objects().filterNot { it.optBoolean("placeholder") }
    if (raw.length() > 0 && items.isEmpty() && !snapshot.optBoolean("emptyWallet")) return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    val totalUsd = snapshot.optDouble("totalUsd")
    var netPnl = 0.0
    var startUsd = 0.0
    var covered = 0
    var majors = 0.0
    var stables = 0.0
    var xstocks = 0.0
    var memes = 0.0
    for (item in items) {
        val valUsd = item.optDouble("valueUsd", 0.0)
        val h24 = item.dailyMove()
        val w = item.optDouble("weightPct", 0.0)
        if (h24 != null && h24 > -100 && valUsd > 0) {
            val start = valUsd / (1 + h24 / 100.0)
            startUsd += start
            netPnl += valUsd - start
            covered++
        }
        when (item.optString("category").lowercase(Locale.US)) {
            "stables", "stable" -> stables += w
            "xstocks", "rwa" -> xstocks += w
            "memes", "meme" -> memes += w
            else -> majors += w
        }
    }
    val netPct = if (startUsd > 0 && covered == items.size) netPnl / startUsd * 100 else null
    strings["headerTitle"] = "PORTFOLIO ARRIVALS"
    strings["clockText"] = nowClock
    strings["totalBalanceText"] =
            when {
                !totalUsd.isFinite() -> "—"
                totalUsd >= 1_000_000.0 -> String.format(Locale.US, "$%.2fM", totalUsd / 1_000_000.0)
                totalUsd >= 1_000.0 -> String.format(Locale.US, "$%.1fK", totalUsd / 1_000.0)
                else -> String.format(Locale.US, "$%.0f", totalUsd)
            }
    strings["netChangeText"] = moveLabel(netPct) + " 24H EST."
    strings["sourceText"] = "CoinGecko"
    numbers["majorsPct"] = majors.toFloat().coerceIn(0f, 100f)
    numbers["stablesPct"] = stables.toFloat().coerceIn(0f, 100f)
    numbers["xstocksPct"] = xstocks.toFloat().coerceIn(0f, 100f)
    numbers["memesPct"] = memes.toFloat().coerceIn(0f, 100f)

    for (n in 1..4) {
        val item = items.getOrNull(n - 1)
        if (item == null) {
            numbers["slot${n}Visible"] = 0f
            continue
        }
        val sym = item.optString("symbol", "SOL").take(8)
        val w = item.optDouble("weightPct", 0.0)
        val valUsd = item.optDouble("valueUsd", 0.0)
        val h24 = item.dailyMove()
        strings["slot${n}Symbol"] = sym
        strings["slot${n}WeightText"] = String.format(Locale.US, "%.0f%%", w)
        strings["slot${n}UsdText"] =
                when {
                    valUsd >= 1_000_000.0 -> String.format(Locale.US, "$%.1fM", valUsd / 1_000_000.0)
                    valUsd >= 1_000.0 -> String.format(Locale.US, "$%.1fK", valUsd / 1_000.0)
                    else -> String.format(Locale.US, "$%.0f", valUsd)
                }
        strings["slot${n}ChangeText"] = moveLabel(h24)
        numbers["slot${n}WeightPct"] = w.toFloat().coerceIn(0f, 100f)
        numbers["slot${n}State"] = if (h24 == null) 1f else if (h24 >= 0) 0f else if (h24 > -8.0) 1f else 2f
        numbers["slot${n}Visible"] = 1f
        logos["slot${n}Logo"] =
                loadSlotLogo(
                        PORTFOLIO_ARRIVALS,
                        icons,
                        item.optString("imageUrl"),
                        sym,
                        allowNetwork,
                )
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private fun buildSectorRacePayload(snapshot: JSONObject): RiveBindPayload? {
    val slots = snapshot.optJSONArray("slots")?.objects().orEmpty()
    if (slots.isEmpty()) return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()

    strings["headerTitle"] = snapshot.optString("headerTitle", "SECTOR RACE · 24H")
    strings["leaderText"] = snapshot.optString("leaderText", "RWA LEADS")
    strings["sourceText"] = snapshot.optString("sourceText", "CoinGecko")
    numbers["alignmentState"] = snapshot.optInt("alignmentState", 0).toFloat()
    numbers["leaderSlot"] = snapshot.optInt("leaderSlot", 1).toFloat()

    for (n in 1..4) {
        val slot = slots.getOrNull(n - 1) ?: continue
        strings["slot${n}Symbol"] = slot.optString("symbol", "SECTOR")
        strings["slot${n}PctText"] = slot.optString("pctText", "0.0%")
        strings["slot${n}TopToken"] = slot.optString("topToken", "—")
        numbers["slot${n}Progress"] = slot.optDouble("progress", 50.0).toFloat().coerceIn(0f, 100f)
        numbers["slot${n}State"] = slot.optInt("state", 0).toFloat()
    }
    return RiveBindPayload(strings = strings, numbers = numbers)
}

private fun formatCompactSignedUsd(v: Double): String {
    val absV = abs(v)
    val sign = if (v >= 0) "+" else "-"
    return when {
        absV >= 1_000_000.0 -> String.format(Locale.US, "%s$%.1fM", sign, absV / 1_000_000.0)
        absV >= 1_000.0 -> String.format(Locale.US, "%s$%.1fK", sign, absV / 1_000.0)
        else -> String.format(Locale.US, "%s$%.0f", sign, absV)
    }
}

private suspend fun buildPnlRanchPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val items = snapshot.optJSONArray("items")?.objects()?.filterNot { it.optBoolean("placeholder") } ?: return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    var netUsd = 0.0
    var wins = 0
    var losses = 0
    val catPnl = doubleArrayOf(0.0, 0.0, 0.0)
    val covered = IntArray(3)
    val holdings = IntArray(3)
    val catWeight = doubleArrayOf(0.0, 0.0, 0.0)
    val catTopItem = arrayOfNulls<JSONObject>(3)
    val catTopUsd = doubleArrayOf(-1.0, -1.0, -1.0)

    var bestItem: JSONObject? = null
    var bestAbsPnl = 0.0
    var bestCatIdx = 0
    var moverPnl = 0.0

    for (item in items) {
        val valueUsd = item.optDouble("valueUsd", 0.0)
        val catIdx =
                when (item.optString("category").lowercase(Locale.US)) {
                    "xstocks", "rwa" -> 0
                    "memes", "meme" -> 1
                    else -> 2
                }
        holdings[catIdx]++
        catWeight[catIdx] += item.optDouble("weightPct", 0.0)
        if (valueUsd > catTopUsd[catIdx]) {
            catTopUsd[catIdx] = valueUsd
            catTopItem[catIdx] = item
        }
        val h24 = item.optDouble("h24")
        if (!h24.isFinite() || h24 <= -100.0 || valueUsd <= 0.0) continue
        covered[catIdx]++
        val pnlUsd = valueUsd * h24 / (100.0 + h24)
        netUsd += pnlUsd
        catPnl[catIdx] += pnlUsd
        if (pnlUsd > 0.0) wins++ else if (pnlUsd < 0) losses++
        if (abs(pnlUsd) > bestAbsPnl) {
            bestAbsPnl = abs(pnlUsd)
            bestItem = item
            bestCatIdx = catIdx
            moverPnl = pnlUsd
        }
    }

    val moverSym = bestItem?.optString("symbol")?.take(8) ?: "—"
    strings["headerTitle"] = "24H PNL RANCH"
    strings["clockText"] = nowClock
    strings["netPnlText"] = when (covered.sum()) {
        0 -> "NO DATA"
        items.size -> "≈" + formatCompactSignedUsd(netUsd)
        else -> "PARTIAL"
    }
    strings["moverSymbol"] = moverSym
    strings["moverPnlText"] = if (bestItem == null) "—" else formatCompactSignedUsd(moverPnl)
    strings["previewText"] = ""
    strings["winLossText"] = if (covered.sum() == 0) "—" else "${wins}W · ${losses}L"
    numbers["netState"] = if (covered.sum() == 0 || covered.sum() < items.size) 1f else if (netUsd >= 1.0) 0f else if (netUsd > -100.0) 1f else 2f
    numbers["moverCategoryIndex"] = (bestCatIdx + 1).toFloat()
    numbers["moverState"] = if (moverPnl >= 0.0) 0f else 2f

    val moverLogoBytes = if (bestItem == null) blankTokenLogo else
            loadSlotLogo(
                    PNL_RANCH,
                    icons,
                    bestItem?.optString("imageUrl").orEmpty(),
                    moverSym,
                    allowNetwork,
            )
    logos["moverLogo"] = moverLogoBytes

    val catNames = arrayOf("XSTOCKS", "MEMES", "OTHER")
    val maxCatAbs = catPnl.maxOf { abs(it) }.coerceAtLeast(1.0)
    for (i in 0..2) {
        val n = i + 1
        val pnl = catPnl[i]
        strings["cat${n}Name"] = catNames[i]
        strings["cat${n}PnlText"] = if (covered[i] == 0 || covered[i] < holdings[i]) "—" else formatCompactSignedUsd(pnl)
        strings["cat${n}PctText"] = String.format(Locale.US, "%.0f%%", catWeight[i])
        numbers["cat${n}Value"] = ((pnl / maxCatAbs) * 100.0).toFloat().coerceIn(-100f, 100f)
        numbers["cat${n}State"] =
                when {
                    pnl >= 50.0 -> 0f
                    pnl >= 0.0 -> 1f
                    pnl > -50.0 -> 2f
                    else -> 3f
                }
        val catItem = catTopItem[i]
        val catSym = catItem?.optString("symbol")?.take(8) ?: catNames[i]
        logos["cat${n}Logo"] =
                if (catItem != null) {
                    loadSlotLogo(PNL_RANCH, icons, catItem.optString("imageUrl"), catSym, allowNetwork)
                } else {
                    moverLogoBytes
                }
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private suspend fun buildPnlSushiBeltPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val raw = snapshot.optJSONArray("items") ?: return null
    // Legacy server rows only exist to keep older APKs rendering.
    val items = raw.objects().filterNot { it.optBoolean("placeholder") }
    if (raw.length() > 0 && items.isEmpty() && !snapshot.optBoolean("emptyWallet")) return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    var netUsd = 0.0
    val catPnl = doubleArrayOf(0.0, 0.0, 0.0)
    val covered = IntArray(3)
    val holdings = IntArray(3)
    val catWeight = doubleArrayOf(0.0, 0.0, 0.0)
    var bestItem: JSONObject? = null
    var bestAbsPnl = 0.0
    var bestCatIdx = 0
    var moverPnl = 0.0

    for (item in items) {
        val valueUsd = item.optDouble("valueUsd", 0.0)
        val catIdx =
                when (item.optString("category").lowercase(Locale.US)) {
                    "xstocks", "rwa" -> 0
                    "memes", "meme" -> 1
                    else -> 2
                }
        holdings[catIdx]++
        catWeight[catIdx] += item.optDouble("weightPct", 0.0)
        val h24 = item.optDouble("h24")
        if (!h24.isFinite() || h24 <= -100.0 || valueUsd <= 0.0) continue
        covered[catIdx]++
        val pnlUsd = valueUsd * h24 / (100.0 + h24)
        netUsd += pnlUsd
        catPnl[catIdx] += pnlUsd
        if (abs(pnlUsd) > bestAbsPnl) {
            bestAbsPnl = abs(pnlUsd)
            bestItem = item
            bestCatIdx = catIdx
            moverPnl = pnlUsd
        }
    }

    val moverSym = bestItem?.optString("symbol")?.take(8) ?: "—"
    strings["headerTitle"] = "24H SUSHI BELT"
    strings["clockText"] = nowClock
    strings["netPnlText"] = when (covered.sum()) {
        0 -> "NO DATA"
        items.size -> "≈" + formatCompactSignedUsd(netUsd)
        else -> "PARTIAL"
    }
    strings["moverSymbol"] = moverSym
    strings["moverPnlText"] = if (bestItem == null) "—" else formatCompactSignedUsd(moverPnl)
    strings["sourceText"] = "CoinGecko"
    numbers["netState"] = if (covered.sum() == 0 || covered.sum() < items.size) 1f else if (netUsd >= 1.0) 0f else if (netUsd > -100.0) 1f else 2f
    numbers["moverCategoryIndex"] = (bestCatIdx + 1).toFloat()
    logos["moverLogo"] = if (bestItem == null) blankTokenLogo else
            loadSlotLogo(
                    PNL_SUSHI_BELT,
                    icons,
                    bestItem?.optString("imageUrl").orEmpty(),
                    moverSym,
                    allowNetwork,
            )

    val catNames = arrayOf("XSTOCKS", "MEMES", "OTHER")
    val maxCatAbs = catPnl.maxOf { abs(it) }.coerceAtLeast(1.0)
    for (i in 0..2) {
        val n = i + 1
        val pnl = catPnl[i]
        strings["cat${n}Name"] = catNames[i]
        strings["cat${n}PnlText"] = if (covered[i] == 0 || covered[i] < holdings[i]) "—" else formatCompactSignedUsd(pnl)
        strings["cat${n}PctText"] = String.format(Locale.US, "%.0f%%", catWeight[i])
        numbers["cat${n}Value"] = ((pnl / maxCatAbs) * 100.0).toFloat().coerceIn(-100f, 100f)
        numbers["cat${n}State"] = if (pnl > 1.0) 0f else if (pnl < -1.0) 2f else 1f
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}

private suspend fun buildPnlDaysPayload(
        id: String,
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val days = snapshot.optJSONArray("days")?.objects().orEmpty()
    if (days.isEmpty()) return null
    val isMarina = id == PNL_MARINA_DAYS
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val enums = linkedMapOf<String, String>()
    val logos = linkedMapOf<String, ByteArray>()

    val netPnlUsd = snapshot.optDouble("netPnlUsd")
    val coveredDays = snapshot.optInt("coveredDays", 0)
    val complete = snapshot.optBoolean("complete")
    val hasMover = coveredDays > 0 && !snapshot.isNull("moverSymbol")
    val winCount = snapshot.optInt("winCount", 0)
    val lossCount = snapshot.optInt("lossCount", 0)
    val streak = snapshot.optInt("streak", 0)
    val bestDay = snapshot.optInt("bestDayIndex", 0).coerceIn(0, 15)
    val worstDay = snapshot.optInt("worstDayIndex", 0).coerceIn(0, 15)
    val moverDay = snapshot.optInt("moverDayIndex", 0).coerceIn(0, 15)
    val moverSym = if (hasMover) snapshot.optString("moverSymbol").take(8) else "—"
    val moverPnlUsd = snapshot.optDouble("moverPnlUsd", 0.0)

    strings["headerTitle"] = if (isMarina) "MARINA PNL · 15D" else "NEIGHBORHOOD PNL · 15D"
    strings["clockText"] = nowClock
    strings["periodText"] = "15D"
    strings["netPnlText"] = when {
        !netPnlUsd.isFinite() || coveredDays == 0 -> "NO DATA"
        !complete -> "PARTIAL"
        else -> "≈" + formatCompactSignedUsd(netPnlUsd)
    }
    strings["winLossText"] = if (!complete) "$coveredDays/15 DAYS" else "${winCount}W · ${lossCount}L"
    val streakPrefix = if (isMarina) "STREAK" else "RACHA"
    strings["streakText"] = if (!complete) "—" else "$streakPrefix ${if (streak >= 0) "+$streak" else "$streak"}"
    strings["moverSymbol"] = moverSym
    strings["moverPnlText"] = if (hasMover) formatCompactSignedUsd(moverPnlUsd) else "—"
    strings["previewText"] = ""

    numbers["periodDays"] = days.size.coerceAtMost(15).toFloat()
    numbers["bestDayIndex"] = bestDay.toFloat()
    numbers["worstDayIndex"] = worstDay.toFloat()
    numbers["moverDayIndex"] = moverDay.toFloat()

    enums["netState"] = when {
        netPnlUsd > 5.0 -> "gain"
        netPnlUsd < -5.0 -> "loss"
        else -> "flat"
    }
    enums["moverState"] = if (moverPnlUsd >= 0.0) "gain" else "loss"
    logos["moverLogo"] = if (!hasMover) blankTokenLogo else
            loadSlotLogo(
                    id,
                    icons,
                    snapshot.optString("moverLogo"),
                    moverSym,
                    allowNetwork,
            )

    for (n in 1..15) {
        val day = days.getOrNull(n - 1)
        val pnlUsd = day?.optDouble("pnlUsd") ?: Double.NaN
        val value = day?.optDouble("value", 0.0)?.toFloat()?.coerceIn(-100f, 100f) ?: 0f
        strings["day${n}Label"] = day?.optString("label", "D$n") ?: "D$n"
        strings["day${n}PnlText"] = if (!pnlUsd.isFinite() || day?.optBoolean("partial") == true || coveredDays == 0) "—" else formatCompactSignedUsd(pnlUsd)
        numbers["day${n}Value"] = value
        enums["day${n}Tier"] =
                if (isMarina) {
                    when {
                        value >= 55f -> "megayacht"
                        value >= 15f -> "sailboat"
                        value >= -10f -> "motorboat"
                        value >= -55f -> "brokenBoat"
                        else -> "wreck"
                    }
                } else {
                    when {
                        value >= 55f -> "mansion"
                        value >= 15f -> "niceHouse"
                        value >= -10f -> "modestHouse"
                        value >= -55f -> "trailer"
                        else -> "cardboard"
                    }
                }
    }
    return RiveBindPayload(strings = strings, numbers = numbers, enums = enums, logos = logos)
}

private suspend fun buildPnlBanquetPayload(
        snapshot: JSONObject,
        icons: WalletSessionData,
        nowClock: String,
        allowNetwork: Boolean,
): RiveBindPayload? {
    val items = snapshot.optJSONArray("items")?.objects()?.filterNot { it.optBoolean("placeholder") } ?: return null
    val strings = linkedMapOf<String, String>()
    val numbers = linkedMapOf<String, Float>()
    val logos = linkedMapOf<String, ByteArray>()

    var netUsd = 0.0
    val catPnl = doubleArrayOf(0.0, 0.0, 0.0)
    val covered = IntArray(3)
    val holdings = IntArray(3)
    val catWeight = doubleArrayOf(0.0, 0.0, 0.0)
    val catTopItem = arrayOfNulls<JSONObject>(3)
    val catTopUsd = doubleArrayOf(-1.0, -1.0, -1.0)
    var bestItem: JSONObject? = null
    var bestAbsPnl = 0.0
    var moverPnl = 0.0

    for (item in items) {
        val valueUsd = item.optDouble("valueUsd", 0.0)
        val catIdx =
                when (item.optString("category").lowercase(Locale.US)) {
                    "xstocks", "rwa" -> 0
                    "memes", "meme" -> 1
                    else -> 2
                }
        holdings[catIdx]++
        catWeight[catIdx] += item.optDouble("weightPct", 0.0)
        if (valueUsd > catTopUsd[catIdx]) {
            catTopUsd[catIdx] = valueUsd
            catTopItem[catIdx] = item
        }
        val h24 = item.optDouble("h24")
        if (!h24.isFinite() || h24 <= -100.0 || valueUsd <= 0.0) continue
        covered[catIdx]++
        val pnlUsd = valueUsd * h24 / (100.0 + h24)
        netUsd += pnlUsd
        catPnl[catIdx] += pnlUsd
        if (abs(pnlUsd) > bestAbsPnl) {
            bestAbsPnl = abs(pnlUsd)
            bestItem = item
            moverPnl = pnlUsd
        }
    }

    fun banquetState(usd: Double): Float =
            when {
                usd > 300.0 -> 0f
                usd > 40.0 -> 1f
                usd >= -40.0 -> 2f
                usd >= -300.0 -> 3f
                else -> 4f
            }

    val moverSym = bestItem?.optString("symbol")?.take(8) ?: "—"
    strings["headerTitle"] = "24H PNL BANQUET"
    strings["clockText"] = nowClock
    strings["netPnlText"] = when (covered.sum()) {
        0 -> "NO DATA"
        items.size -> "≈" + formatCompactSignedUsd(netUsd)
        else -> "PARTIAL"
    }
    strings["sourceText"] = "CoinGecko"
    strings["topMoverSymbol"] = moverSym
    strings["topMoverDollarText"] = if (bestItem == null) "—" else formatCompactSignedUsd(moverPnl)
    strings["topMoverTagText"] = if (bestItem == null) "—" else if (moverPnl >= 0.0) "TOP GAINER" else "TOP LOSER"
    numbers["masterState"] = if (covered.sum() == 0 || covered.sum() < items.size) 2f else banquetState(netUsd)
    val moverLogoBytes = if (bestItem == null) blankTokenLogo else
            loadSlotLogo(
                    PNL_BANQUET,
                    icons,
                    bestItem?.optString("imageUrl").orEmpty(),
                    moverSym,
                    allowNetwork,
            )
    logos["topMoverLogo"] = moverLogoBytes

    val catNames = arrayOf("XSTOCKS", "MEMES", "OTHER")
    for (i in 0..2) {
        val n = i + 1
        val pnl = catPnl[i]
        strings["bucket${n}Label"] = catNames[i]
        strings["bucket${n}DollarText"] = if (covered[i] == 0 || covered[i] < holdings[i]) "—" else formatCompactSignedUsd(pnl)
        strings["bucket${n}PctText"] = String.format(Locale.US, "%.0f%%", catWeight[i])
        numbers["bucket${n}State"] = banquetState(pnl)
        val catItem = catTopItem[i]
        val catSym = catItem?.optString("symbol")?.take(8) ?: catNames[i]
        logos["bucket${n}Logo"] =
                if (catItem != null) {
                    loadSlotLogo(PNL_BANQUET, icons, catItem.optString("imageUrl"), catSym, allowNetwork)
                } else {
                    moverLogoBytes
                }
    }
    return RiveBindPayload(strings = strings, numbers = numbers, logos = logos)
}
