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
                if (id == PEG_PARITY)
                        buildPegParityPayload(snapshot, icons, locale, nowClock, allowIconNetwork)
                else buildWalletRichPayload(id, snapshot, icons, locale, nowClock, allowIconNetwork)
    }
}

private fun targetLogoSize(id: String): Int =
        when (id) {
            "token-pulse-reactor-v1" -> 32
            "safety-shield-v1" -> 47
            "hot-pools-marquee-v1",
            "hot-pools-toaster-v1",
            "wallet-dna-v1" -> 96
            WHALE_LAKE, "mirror-aquarium-v1", "alchemist-potion-shelf-v1" -> 32
            "whale-share-v1" -> 28
            "wallet-clock-v1" -> 48
            "lantern-pulse-v1", "liquidity-garden-v1" -> 24
            WHALE_BRIDGE -> 27
            PEG_PARITY -> 48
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

    strings["headerTitle"] = if (locale.language == "es") "Reserva y paridad" else "Reserve & parity"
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
                loadSlotLogo(PEG_PARITY, icons, asset.optString("image_url"), sym, allowNetwork)
        numbers["slot${n}Visible"] = 1f
    }

    return RiveBindPayload(strings = strings, numbers = numbers, colors = colors, logos = logos)
}
