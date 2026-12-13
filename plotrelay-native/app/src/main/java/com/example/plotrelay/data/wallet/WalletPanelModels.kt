package com.example.plotrelay

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import org.json.JSONObject

internal fun PanelState.walletSourceAddress(): String? =
        (publicWallet?.optString("wallet_address")
                ?: previewWallet
                ?: profile?.optString("wallet"))?.takeIf {
            it.matches(Regex("[1-9A-HJ-NP-Za-km-z]{32,44}"))
        }

internal const val PNL_TIDE = "pnl-two-layer-tide-v1"
internal const val PNL_HIVE = "pnl-honeycomb-v1"
internal const val PNL_HARVEST = "trade-harvest-v1"
internal const val PNL_RING = "pnl-segmented-ring-v1"
internal const val PNL_EYE = "pnl-tide-eye-v1"
internal const val RWA_SPREAD = "rwa-spread-v1"
internal const val WALLET_PROTECTION = "wallet-protection-v1"
internal const val XRAY_WALLET = "xray-wallet-v1"
internal val pnlScenes =
        mapOf(
                PNL_TIDE to ("Two Layer Tide" to "Tide motion"),
                PNL_HIVE to ("Honeycomb PnL" to "Hive motion"),
                PNL_HARVEST to ("Trade Harvest" to "Harvest motion"),
                PNL_RING to ("SegmentedPnL" to "Wave animation"),
                PNL_EYE to ("TideEye" to "Tide animation"),
                RWA_SPREAD to ("Solana RWA Spread" to "Spread states"),
                WALLET_PROTECTION to ("Wallet Protection Pack" to "Wallet pressure"),
                XRAY_WALLET to ("X-Ray Leather Wallet" to "Wallet sift"),
        )

internal fun String.acceptsWalletSource() =
        isDynamicRive() || this in portfolioRiveScenes ||
                this in pnlScenes ||
                this in marketGridScenes ||
                this in walletRichScenes ||
                this == CONTRACT_PASSPORT_BOARD ||
                this == PNL_MARINA_DAYS ||
                this == PNL_NEIGHBORHOOD_DAYS ||
                this == "news-flash-v1" || this == SEEKER_CONCH ||
                this == "prism-yield-v1"

internal data class WalletPanelSource(val path: String) {
    companion object {
        private const val WSOL_MINT = "So11111111111111111111111111111111111111112"

        fun from(chart: JSONObject): WalletPanelSource? {
            val visualization = chart.optString("visualization")
            if (visualization.isDynamicRive()) return dynamicSource(visualization, chart)
            if (visualization == SEEKER_REACTOR) {
                return chart.optString("portfolioWallet").takeIf { it.isNotBlank() }?.let {
                    WalletPanelSource("market/wallets/${PanelRepository.encode(it)}")
                }
            }
            if (visualization == RWA_SPREAD) return WalletPanelSource("market/rwas")
            if (visualization == PEG_PARITY || visualization == PEG_CALIPER) {
                val address = chart.optString("portfolioWallet")
                return if (address.isNotBlank()) WalletPanelSource("market/wallets/${PanelRepository.encode(address)}")
                else null
            }
            if (visualization == "news-flash-v1" || visualization == SEEKER_CONCH) {
                val wallet = chart.optString("portfolioWallet")
                val customMint = chart.optJSONArray("customTokens")?.optJSONObject(0)?.optString("mint").orEmpty()
                val tokenMint = chart.optString("tokenMint")
                val query =
                    when {
                        customMint.isNotBlank() -> "?mint=${PanelRepository.encode(customMint)}"
                        tokenMint.isNotBlank() -> "?mint=${PanelRepository.encode(tokenMint)}"
                        wallet.isNotBlank() -> "?wallet=${PanelRepository.encode(wallet)}"
                        else -> "?coin_id=solana"
                    }
                return WalletPanelSource("market/news-flash$query")
            }
            if (visualization.usesWhaleLayout()) {
                val mints = chart.optJSONArray("customTokens")?.objects().orEmpty()
                    .map { it.optString("mint") }.filter(String::isNotBlank).distinct().take(6)
                    .ifEmpty { listOf(chart.optString("tokenMint")).filter(String::isNotBlank) }
                val address = chart.optString("portfolioWallet")
                return when {
                    mints.isNotEmpty() -> WalletPanelSource(
                        "market/tokens/whale-lake?mints=${PanelRepository.encode(mints.joinToString(","))}"
                    )
                    address.isNotBlank() -> WalletPanelSource(
                        "market/wallets/${PanelRepository.encode(address)}/whale-lake"
                    )
                    else -> null
                }
            }
            val extended = extendedRiveScenes[visualization]
            if (extended != null) {
                return when (extended.kind) {
                    ExtendedRiveKind.HOT_POOLS -> WalletPanelSource(
                            if (visualization == BUY_RADAR_SONAR || visualization == SEEKER_LIGHTHOUSE) "market/pools/buy-radar" else "market/pools/hot-marquee",
                    )
                    ExtendedRiveKind.TOKEN_PULSE -> {
                        val customMint =
                            chart.optJSONArray("customTokens")?.optJSONObject(0)?.optString("mint")?.takeIf { it.isNotBlank() }
                        val target =
                            customMint
                                ?: chart.optString("tokenMint").takeIf { it.isNotBlank() }
                                ?: chart.optString("pool").takeIf { it.isNotBlank() }
                                ?: WSOL_MINT
                        val route = if (visualization == HOLDERS_STADIUM) "holders" else "pulse"
                        WalletPanelSource("market/tokens/${PanelRepository.encode(target)}/$route")
                    }
                    ExtendedRiveKind.WALLET_RICH -> {
                        val customMints =
                            chart.optJSONArray("customTokens")?.objects()
                                ?.mapNotNull { it.optString("mint").takeIf(String::isNotBlank) }
                                ?.take(15)
                                .orEmpty()
                        val address = chart.optString("portfolioWallet")
                        when {
                            visualization == PORTFOLIO_GAP_BUILDER ->
                                address.takeIf(String::isNotBlank)?.let {
                                    WalletPanelSource("market/opportunities?wallet=${PanelRepository.encode(it)}")
                                }
                            visualization == PNL_SMOKE_TABLE_WEEKLY ->
                                address.takeIf(String::isNotBlank)?.let {
                                    WalletPanelSource("market/wallets/${PanelRepository.encode(it)}/rich?period=7d")
                                }
                            customMints.isNotEmpty() ->
                                WalletPanelSource("market/tokens/rich?mints=${PanelRepository.encode(customMints.joinToString(","))}")
                            address.isNotEmpty() ->
                                WalletPanelSource("market/wallets/${PanelRepository.encode(address)}/rich")
                            else -> null
                        }
                    }
                    ExtendedRiveKind.LAUNCHYARD_SNAPSHOT -> WalletPanelSource("market/launchyard")
                    ExtendedRiveKind.DEPARTURE_BOARD_SNAPSHOT -> WalletPanelSource("market/departure-board")
                    ExtendedRiveKind.RWA_VAULT_INSPECTION -> {
                        val customSym = chart.optJSONArray("customTokens")?.optJSONObject(0)?.optString("symbol").orEmpty()
                        val customMint = chart.optJSONArray("customTokens")?.optJSONObject(0)?.optString("mint").orEmpty()
                        val sym = customSym.ifBlank { chart.optString("tokenSymbol") }
                        val mint = customMint.ifBlank { chart.optString("tokenMint") }
                        val params = buildList {
                            if (sym.isNotBlank()) add("symbol=${PanelRepository.encode(sym)}")
                            if (mint.isNotBlank()) add("mint=${PanelRepository.encode(mint)}")
                        }
                        val suffix = if (params.isEmpty()) "" else "?" + params.joinToString("&")
                        WalletPanelSource("market/rwa-vault$suffix")
                    }
                    ExtendedRiveKind.SECTOR_RACE -> WalletPanelSource("market/sector-race")
                    ExtendedRiveKind.CONTRACT_PASSPORT -> {
                        val address = chart.optString("portfolioWallet")
                        if (address.isNotBlank()) {
                            WalletPanelSource("market/wallets/${PanelRepository.encode(address)}/protection")
                        } else null
                    }
                    ExtendedRiveKind.PNL_DAYS -> {
                        val address = chart.optString("portfolioWallet")
                        if (address.isNotBlank()) {
                            WalletPanelSource("market/wallets/${PanelRepository.encode(address)}/pnl-days")
                        } else null
                    }
                }
            }
            val address = chart.optString("portfolioWallet")
            if (address.isEmpty() || !visualization.acceptsWalletSource()) return null
            val base = "market/wallets/${PanelRepository.encode(address)}"
            return WalletPanelSource(
                    when (visualization) {
                        ORDER_FLOW_GRID -> "$base/order-flow"
                        WALLET_PROTECTION -> "$base/protection"
                        XRAY_WALLET -> "$base/xray"
                        in pnlScenes -> "$base/pnl"
                        "prism-yield-v1" -> "$base/staking"
                        else -> base
                    }
            )
        }
    }
}

internal data class WalletPnlSlot(
        val symbol: String,
        val imageUrl: String?,
)

internal data class WalletPnl(
        val realized: Double,
        val floating: Double,
        val profitableTokens: Int?,
        val winCount: Int = profitableTokens ?: 0,
        val lossCount: Int = 0,
        val hasStreakBonus: Boolean = winCount >= 8,
        val pnlSummaryText: String? = null,
        val slots: List<WalletPnlSlot> = emptyList(),
) {
    val net
        get() = realized + floating

    companion object {
        fun from(json: JSONObject): WalletPnl? {
            val realized = json.optDouble("realizedUsd")
            val floating = json.optDouble("unrealizedUsd")
            val period = json.optString("period")
            if ((period != "all_time" && period != "24h") ||
                            !realized.isFinite() ||
                            !floating.isFinite() ||
                            !(realized + floating).isFinite()
            )
                    return null
            val profitable = json.optInt("profitableRealizedTokens", -1).takeIf { it >= 0 }
            val wins = json.optInt("winCount", profitable ?: 0).coerceAtLeast(0)
            val losses = json.optInt("lossCount", 0).coerceAtLeast(0)
            val bonus = json.optBoolean("hasStreakBonus", wins >= 8)
            val summary = json.optString("pnlSummaryText", "").takeIf { it.isNotEmpty() }
            val slotsArr = json.optJSONArray("slots")
            val slots =
                if (slotsArr != null) {
                    (0 until minOf(12, slotsArr.length())).mapNotNull { i ->
                        val obj = slotsArr.optJSONObject(i) ?: return@mapNotNull null
                        val sym = obj.optString("symbol").ifBlank { return@mapNotNull null }
                        WalletPnlSlot(sym, obj.optString("imageUrl").ifBlank { null })
                    }
                } else emptyList()
            return WalletPnl(realized, floating, profitable, wins, losses, bonus, summary, slots)
        }
    }
}

internal data class RwaSlot(
        val ticker: String,
        val spreadText: String,
        val isPremium: Boolean,
        val imageUrl: String? = null,
)

internal data class RwaSpreadData(
        val clockText: String,
        val marketStatusText: String,
        val isBullishMood: Boolean,
        val slots: List<RwaSlot>,
) {
    companion object {
        fun nyseStatus(
                locale: Locale = Locale.getDefault(),
                now: java.time.ZonedDateTime =
                        java.time.ZonedDateTime.now(java.time.ZoneId.of("America/New_York"))
        ): Pair<String, String> {
            val day = now.dayOfWeek
            val time = now.toLocalTime()
            val isWeekday = day != java.time.DayOfWeek.SATURDAY && day != java.time.DayOfWeek.SUNDAY
            val isOpen =
                    isWeekday &&
                            !time.isBefore(java.time.LocalTime.of(9, 30)) &&
                            time.isBefore(java.time.LocalTime.of(16, 0))
            val status = if (isOpen) "NYSE OPEN" else "NYSE CLOSED"
            val clock = String.format(java.util.Locale.US, "%02d:%02d ET", time.hour, time.minute)
            return clock to status
        }

        fun from(json: JSONObject, locale: Locale = Locale.getDefault()): RwaSpreadData? {
            val items = json.optJSONArray("items") ?: return null
            val slots =
                    (0 until minOf(8, items.length())).mapNotNull { i ->
                        val obj = items.optJSONObject(i) ?: return@mapNotNull null
                        val ticker =
                                obj.optString("ticker", "").ifEmpty {
                                    return@mapNotNull null
                                }
                        val spreadPct = obj.optDouble("spreadPct", 0.0)
                        val isPremium = obj.optBoolean("isPremium", spreadPct >= 0.0)
                        val sign = if (spreadPct >= 0) "+" else ""
                        val spreadText =
                                String.format(java.util.Locale.US, "%s%.2f%%", sign, spreadPct)
                        RwaSlot(ticker, spreadText, isPremium, obj.optString("imageUrl").ifBlank { null })
                    }
            if (slots.isEmpty()) return null
            val (clock, status) = nyseStatus(locale)
            val bullish = slots.count { it.isPremium } >= (slots.size + 1) / 2
            return RwaSpreadData(clock, status, bullish, slots)
        }
    }
}

internal data class WalletProtectionSlot(
        val ticker: String,
        val gtScore: Float,
        val scoreText: String,
        val isBroken: Boolean,
        val imageUrl: String? = null,
)

internal data class WalletProtectionData(
        val headerTitle: String,
        val clockText: String,
        val slots: List<WalletProtectionSlot>,
) {
    companion object {
        fun from(json: JSONObject): WalletProtectionData? {
            val arr = json.optJSONArray("slots") ?: return null
            val slots =
                    (0 until minOf(4, arr.length())).mapNotNull { i ->
                        val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                        val ticker =
                                obj.optString("ticker", "").ifEmpty {
                                    return@mapNotNull null
                                }
                        val gtScore = obj.optDouble("gtScore", 0.0).toFloat().coerceIn(0f, 100f)
                        val scoreText = obj.optString("scoreText", "GT ${gtScore.toInt()}")
                        val isBroken = obj.optBoolean("isBroken", gtScore < 40f)
                        WalletProtectionSlot(ticker, gtScore, scoreText, isBroken, obj.optString("imageUrl").ifBlank { null })
                    }
            if (slots.isEmpty()) return null
            val header = json.optString("headerTitle", "${slots.size}/4 auditados")
            val now = java.time.LocalTime.now()
            val clock = String.format(java.util.Locale.US, "%02d:%02d", now.hour, now.minute)
            return WalletProtectionData(header, clock, slots)
        }
    }
}

internal data class WalletXRayData(
        val headerTitle: String,
        val clockText: String,
        val liquidValueText: String,
        val liquidCountText: String,
        val dustCountText: String,
        val cleanRatio: Float,
        val hasDustOverflow: Boolean,
        val realVisibleCount: Int,
        val dustVisibleCount: Int,
) {
    companion object {
        fun from(json: JSONObject, locale: Locale = Locale.getDefault()): WalletXRayData? {
            if (!json.has("liquidCount")) return null
            val liqVal = json.optDouble("liquidValueUsd", 0.0)
            val liqCount = json.optInt("liquidCount", 0)
            val dustCount = json.optInt("dustCount", 0)
            val cleanRatio = json.optDouble("cleanRatio", 100.0).toFloat().coerceIn(0f, 100f)
            val hasDustOverflow = json.optBoolean("hasDustOverflow", dustCount >= 5)
            val realVisible =
                    (json.optJSONArray("realCoins")?.length() ?: minOf(6, liqCount)).coerceIn(0, 6)
            val dustVisible =
                    (json.optJSONArray("dustCoins")?.length() ?: minOf(6, dustCount)).coerceIn(0, 6)
            val header = json.optString("headerTitle", "$liqCount real · $dustCount dust")
            val liqText =
                    when {
                        liqVal >= 1_000_000 ->
                                String.format(java.util.Locale.US, "$%.2fM", liqVal / 1_000_000)
                        liqVal >= 1_000 ->
                                String.format(java.util.Locale.US, "$%.1fK", liqVal / 1_000)
                        else -> String.format(java.util.Locale.US, "$%.0f", liqVal)
                    }
            val now = java.time.LocalTime.now()
            val clock = String.format(java.util.Locale.US, "%02d:%02d", now.hour, now.minute)
            return WalletXRayData(
                    headerTitle = header,
                    clockText = clock,
                    liquidValueText = liqText,
                    liquidCountText = "$liqCount active",
                    dustCountText = "$dustCount excluded",
                    cleanRatio = cleanRatio,
                    hasDustOverflow = hasDustOverflow,
                    realVisibleCount = realVisible,
                    dustVisibleCount = dustVisible,
            )
        }
    }
}

internal data class WalletStake(
        val amount: Double,
        val status: String,
        val reward: Double?,
        val epoch: Int?
) {
    val progress
        get() = if (status == "delegated") 100.0 else 0.0

    companion object {
        fun from(json: JSONObject): WalletStake? {
            val position = json.optJSONArray("positions")?.optJSONObject(0) ?: return null
            val amount = position.optDouble("stakeSol")
            if (!amount.isFinite()) return null
            return WalletStake(
                    amount,
                    position.optString("status"),
                    position.optDouble("rewardSol").takeIf { it.isFinite() },
                    position.optInt("rewardEpoch", -1).takeIf { it >= 0 }
            )
        }
    }
}

internal fun walletUsd(value: Double, locale: Locale, signed: Boolean = true): String {
    val format =
            NumberFormat.getCurrencyInstance(locale).apply {
                currency = Currency.getInstance("USD")
            }
    return (if (signed && value > 0) "+" else "") + format.format(value)
}

internal val WalletPnl.filledCells
    get() = (profitableTokens ?: 0).coerceIn(0, 19)

internal fun WalletPnl.localizedSummary(locale: Locale): String =
    pnlSummaryText ?: "${winCount}W/${lossCount}L"

internal fun WalletPnl.labels(id: String, locale: Locale): Map<String, String> {
    val spanish = locale.language == "es"
    return if (id == PNL_HIVE)
            mapOf(
                    "mainMetricText" to walletUsd(net, locale),
                    "subLabel" to
                            "$filledCells/19 · " +
                                    if (spanish) "ACTIVOS · REALIZADO +" else "ASSETS · REALIZED +",
            )
    else
            mapOf(
                    "netAmount" to walletUsd(net, locale),
                    "realizedAmount" to walletUsd(realized, locale),
                    "unrealizedAmount" to walletUsd(floating, locale),
                    "periodLabel" to if (spanish) "Acumulado" else "All time",
                    "netLabel" to if (spanish) "PnL neto" else "Net PnL",
                    "realizedLabel" to if (spanish) "Realizado" else "Realized",
                    "unrealizedLabel" to if (spanish) "Flotante" else "Unrealized",
            )
}

internal fun WalletStake.caption(locale: Locale): String {
    val format = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 4 }
    val label =
            when (status) {
                "activating" -> if (locale.language == "es") "Activando" else "Activating"
                "deactivating" -> if (locale.language == "es") "Desactivando" else "Deactivating"
                "inactive" -> if (locale.language == "es") "Inactivo" else "Inactive"
                else -> if (locale.language == "es") "Delegado" else "Delegated"
            }
    return "${format.format(amount)} SOL · $label"
}

internal fun WalletStake.rewardCaption(locale: Locale): String? {
    val amount = reward ?: return null
    val number = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 6 }
    val label = if (locale.language == "es") "Época" else "Epoch"
    return "+${number.format(amount)} SOL · $label $epoch"
}

internal fun portfolioAssets(snapshot: JSONObject, visualization: String): List<JSONObject> {
    val count =
            when (visualization) {
                "orbit-assets-v1" -> 3
                "orbit-multi-v1", "orbit-halo-v1" -> 12
                else -> 5
            }
    return snapshot.optJSONArray("balances")
            ?.objects()
            .orEmpty()
            .filter { it.optDouble("value_usd").let { value -> value.isFinite() && value >= 1.0 } }
            .sortedByDescending { it.optDouble("value_usd") }
            .take(count)
}
