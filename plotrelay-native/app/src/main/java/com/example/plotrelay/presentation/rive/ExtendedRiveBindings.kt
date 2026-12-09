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
        )

internal val walletRichScenes =
        extendedRiveScenes.filterValues { it.kind == ExtendedRiveKind.WALLET_RICH }.keys

internal data class RiveBindPayload(
        val strings: Map<String, String> = emptyMap(),
        val numbers: Map<String, Float> = emptyMap(),
        val booleans: Map<String, Boolean> = emptyMap(),
        val colors: Map<String, Int> = emptyMap(),
        val logos: Map<String, ByteArray> = emptyMap(),
)

internal suspend fun buildExtendedRivePayload(
        id: String,
        snapshot: JSONObject,
        icons: WalletSessionData,
        locale: Locale,
        allowIconNetwork: Boolean = true,
): RiveBindPayload? {
    val spec = extendedRiveScenes[id] ?: return null
    val nowClock = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    return when (spec.kind) {
        ExtendedRiveKind.HOT_POOLS ->
                buildHotPoolsPayload(id, snapshot, icons, nowClock, allowIconNetwork)
        ExtendedRiveKind.TOKEN_PULSE ->
                buildTokenPulsePayload(id, snapshot, icons, nowClock, allowIconNetwork)
        ExtendedRiveKind.WALLET_RICH ->
                when (id) {
                    PEG_PARITY, PEG_CALIPER ->
                            buildPegParityPayload(id, snapshot, icons, locale, nowClock, allowIconNetwork)
                    DEPTH_COCKPIT_PANEL ->
                            buildDepthCockpitPayload(snapshot, icons, nowClock, allowIconNetwork)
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
    }
}

private fun targetLogoSize(id: String): Int =
        when (id) {
            "token-pulse-reactor-v1" -> 32
            "safety-shield-v1" -> 47
            "hot-pools-marquee-v1",
            "hot-pools-toaster-v1",
            "wallet-dna-v1" -> 96
            WHALE_LAKE, "mirror-aquarium-v1", "alchemist-potion-shelf-v1", DEPTH_COCKPIT_PANEL, RWA_TICKER_RELAY, RWA_VU_CONSOLE -> 32
            "whale-share-v1" -> 28
            "wallet-clock-v1" -> 48
            "lantern-pulse-v1", "liquidity-garden-v1" -> 24
            WHALE_BRIDGE -> 27
            PEG_PARITY, PEG_CALIPER, RWA_GECKO_VAULT -> 48
            "crowd-hype-v1", "token-sentiment-stage-v1" -> 128
            else -> 18
        }

private suspend fun loadSlotLogo(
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
    val booleans = linkedMapOf<String, Boolean>()
    val logos = linkedMapOf<String, ByteArray>()
    val poppingCount = slots.count { it.optBoolean("isPopping", false) }
    val clock = snapshot.optString("clockText", nowClock).ifBlank { nowClock }
    strings["clockText"] = clock
    if (id == "hot-pools-marquee-v1") {
        strings["marqueeTitle"] = snapshot.optString("marqueeTitle", "HOT POOLS · NOW SHOWING")
        strings["hotCountText"] = snapshot.optString("hotCountText", "$poppingCount POPPING")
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
        val popping = slot.optBoolean("isPopping", false)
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

    when (id) {
        "buy-fairness-v1", "price-fairness-v1" -> {
            numbers["priceFairnessState"] = snapshot.optInt("priceFairnessState", 0).toFloat()
        }
        "trade-desk-v1" -> {
            numbers["marketMood"] = snapshot.optInt("marketMood", 0).toFloat()
        }
        "buy-hero-panel-v1" -> {
            val h24 = snapshot.optDouble("h24ChangePct", Double.NaN)
            val fairState = snapshot.optInt("priceFairnessState", 0)
            val status =
                    when (fairState) {
                        2 -> "OVERPRICED"
                        1 -> "PRICEY"
                        else -> "FAIR"
                    }
            val spot = snapshot.optDouble("poolPriceUsd", Double.NaN)
            val ref = snapshot.optDouble("referencePriceUsd", Double.NaN)
            val bps = snapshot.optInt("spreadBps", 0)
            strings["tokenSymbol"] = symbol
            strings["deltaText"] =
                    if (h24.isFinite()) String.format(Locale.US, "%+.2f%%", h24) else "${bps} bps"
            strings["statusText"] = status
            strings["compareText"] =
                    if (spot.isFinite() && ref.isFinite()) "$bps bps vs ref"
                    else snapshot.optString("liquidityText", "SOLANA DEX")
            strings["poolLabel"] = "POOL"
            strings["moveLabel"] = "24H"
            strings["fairLabel"] = "FAIR"
            strings["priceyLabel"] = "PRICEY"
            strings["overpricedLabel"] = "HIGH"
            strings["footerText"] = "CoinGecko spot · ${snapshot.optString("buysText", "DEX")}"
            numbers["modeTab"] = 0f
            numbers["priceFairnessState"] = fairState.toFloat()
            numbers["demoEnabled"] = 0f
            numbers["pressedKey"] = 0f
            colors["deltaColor"] =
                    if (!h24.isFinite() || h24 >= 0) 0xFF40C8A2.toInt() else 0xFFF0788A.toInt()
        }
        "safety-shield-v1" -> {
            val gt = snapshot.optInt("gtScore", 60).toFloat().coerceIn(0f, 100f)
            numbers["gtScore"] = gt
            booleans["hasMintRisk"] = snapshot.optBoolean("hasMintRisk", false)
            booleans["hasFreezeRisk"] = snapshot.optBoolean("hasFreezeRisk", false)
            booleans["hasConcentrationRisk"] = snapshot.optBoolean("hasConcentrationRisk", false)
            booleans["isHoneypot"] = snapshot.optBoolean("isHoneypot", false)
            strings["scoreHeaderText"] =
                    snapshot.optString("scoreHeaderText", "$symbol · GT ${gt.toInt()}/100")
            strings["statusBadgeText"] = snapshot.optString("statusBadgeText", "GT ${gt.toInt()}")
            strings["mintStatusText"] = snapshot.optString("mintStatusText", "MINT · INACTIVE")
            strings["freezeStatusText"] =
                    snapshot.optString("freezeStatusText", "FREEZE · INACTIVE")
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
    }
    return RiveBindPayload(strings, numbers, booleans, colors, logos)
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
                val fill = if (score >= 0) score else item.optInt("liquidityHealth", 50)
                numbers["slot${n}FillPct"] = fill.coerceIn(5, 100).toFloat()
                strings["slot${n}Tag"] = if (score >= 0) "GT $score" else "LIQ $fill"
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
                val h24 = item.optDouble("h24", 0.0)
                val up = h24 >= 0
                strings["slot${n}Pct"] =
                        String.format(Locale.US, "%s%.0f%%", if (up) "+" else "", h24)
                booleans["slot${n}IsRising"] = up
                logos["slot${n}Logo"] =
                        loadSlotLogo(id, icons, item.optString("imageUrl"), sym, allowNetwork)
            }
        }
        "liquidity-garden-v1" -> {
            val top12 = items.take(12)
            val lush = top12.count { it.optInt("liquidityHealth", 50) >= 40 }
            val dry = top12.size - lush
            strings["headerTitle"] = "LIQUIDITY GARDEN · $lush LUSH / $dry DRY"
            strings["clockText"] = nowClock
            for (n in 1..12) {
                val item = top12.getOrNull(n - 1)
                if (item == null) {
                    strings["slot${n}Value"] = "0"
                    numbers["slot${n}Health"] = 0f
                    booleans["slot${n}IsWilted"] = true
                    continue
                }
                val sym = item.optString("symbol", "SOL")
                val health = item.optInt("liquidityHealth", 50).coerceIn(0, 100)
                strings["slot${n}Value"] = health.toString()
                numbers["slot${n}Health"] = health.toFloat()
                booleans["slot${n}IsWilted"] = health < 40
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
                    booleans["slot${n}IsPositive"] = true
                    booleans["slot${n}IsWhale"] = false
                    continue
                }
                val sym = item.optString("symbol", "SOL")
                val weight = item.optDouble("weightPct", 0.0).coerceIn(5.0, 100.0)
                val h24 = item.optDouble("h24", 0.0)
                val isWhale = weight >= 22.0
                if (isWhale) big++ else if (weight >= 10.0) med++ else fish++
                numbers["slot${n}BackingPercent"] = weight.toFloat()
                strings["slot${n}Metric"] = String.format(Locale.US, "%+.1f%%", h24)
                booleans["slot${n}IsPositive"] = h24 >= 0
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
                    booleans["slot${n}IsUp"] = true
                    continue
                }
                val sym = item.optString("symbol", "SOL").take(8)
                val h24 = item.optDouble("h24", 0.0)
                val up = h24 >= 0
                strings["slot${n}Symbol"] = sym
                strings["slot${n}Change"] =
                        (if (up) "+" else "−") + String.format(Locale.US, "%.1f%%", abs(h24))
                booleans["slot${n}IsUp"] = up
                logos["slot${n}Logo"] =
                        loadSlotLogo(id, icons, item.optString("imageUrl"), sym, allowNetwork)
            }
        }
        "wallet-dna-v1" -> {
            val dna = snapshot.optJSONObject("dna") ?: return null
            strings["headerTitle"] = dna.optString("headerTitle", "100% SOLANA")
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
                        item.optInt("top10Pct", item.optDouble("weightPct", 0.0).roundToInt())
                                .coerceIn(0, 100)
                numbers["slot${n}WhalePct"] = pct.toFloat()
                strings["slot${n}PctText"] = "$pct%"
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
    strings["stableTotalText"] = usd.format(stableTotal)
    strings["pegLossText"] = if (pegLoss < -0.005) "−" + usd.format(abs(pegLoss)) else "$0.00"
    numbers["pegState"] = worstState.toFloat()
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
    val items = snapshot.optJSONArray("items")?.objects().orEmpty()
    if (items.isEmpty()) return null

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
                            share == null -> 0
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
    val masterState = measured.maxOfOrNull { it.state } ?: 0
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
                measured.isEmpty() -> "POOL LIQUIDITY UNAVAILABLE"
                highRiskCount > 0 -> "$highRiskCount HIGH-RISK POSITION${if (highRiskCount > 1) "S" else ""}"
                cautionCount > 0 -> "$cautionCount CAUTION POSITION${if (cautionCount > 1) "S" else ""}"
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
