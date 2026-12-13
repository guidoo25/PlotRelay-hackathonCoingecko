package com.example.plotrelay

import java.math.BigDecimal
import java.math.RoundingMode
import org.json.JSONObject

internal enum class TradeTab(val key: Int, val label: Int) {
    Move(1, R.string.smart_move), Price(0, R.string.smart_price),
    Safety(2, R.string.smart_safety), Liquidity(3, R.string.smart_liquidity)
}

internal data class TradeInsights(
    val usdcUsd: BigDecimal? = null,
    val reserve: Double? = null,
    val volume: Double? = null,
    val buys: Long? = null,
    val sells: Long? = null,
    val lastTrade: Long? = null,
    val score: Double? = null,
    val topTen: Double? = null,
    val mintActive: Boolean? = null,
    val freezeActive: Boolean? = null,
    val honeypot: Boolean? = null,
    val legacyVolume: Double? = null,
) {
    val piles get() = when {
        reserve == null || reserve <= 0 -> 0
        reserve < 15_000 -> 1
        reserve < 100_000 -> 2
        else -> 3
    }
    val oldTrade get() = lastTrade?.let { System.currentTimeMillis()/1000 - it > 900 } == true

    companion object {
        val example = TradeInsights(BigDecimal.ONE, 245000.0, 83712.0, 341, 284,
            score = 78.0, topTen = 32.5, mintActive = false, freezeActive = false, honeypot = false)

        // Older pulse endpoints report token-wide volume and ambiguous authority flags.
        fun legacy(data: JSONObject) = TradeInsights(
            reserve = data.optDouble("reserveUsd").takeIf { it.isFinite() && it >= 0 },
            legacyVolume = data.optDouble("vol24hUsd").takeIf { it.isFinite() && it >= 0 },
            score = data.optDouble("gtScore").takeIf { it in 0.0..100.0 },
            topTen = data.optDouble("top10Pct").takeIf { it in 0.0..100.0 },
        )

        fun parse(data: JSONObject): TradeInsights {
            fun number(k: String) = data.optDouble(k).takeIf { it.isFinite() && it >= 0 }
            return TradeInsights(
                data.optString("usdcUsd").toBigDecimalOrNull()?.takeIf { it.signum() > 0 },
                number("reserveUsd"), number("volume24hUsd"), number("buys24h")?.toLong(),
                number("sells24h")?.toLong(), number("lastTrade")?.toLong()?.takeIf { it > 0 },
                number("gtScore")?.takeIf { it <= 100 }, number("top10Pct")?.takeIf { it <= 100 },
                data.opt("mintActive") as? Boolean, data.opt("freezeActive") as? Boolean,
                data.opt("honeypot") as? Boolean,
            )
        }
    }
}

internal data class TradeCost(val comparison: TradePriceComparison, val difference: BigDecimal, val worst: BigDecimal?)

internal fun JupiterQuote.cost(reference: BigDecimal?, usdcUsd: BigDecimal?): TradeCost? {
    val ref = reference?.takeIf { it.signum() > 0 } ?: return null
    val units = outAmount?.takeIf { it.signum() > 0 } ?: return null
    val usd = BigDecimal(inAmount).movePointLeft(6) * (usdcUsd ?: BigDecimal.ONE)
    return TradeCost(TradePriceComparison(ref, usd.divide(units, 24, RoundingMode.HALF_UP)),
        usd - units * ref, minOutAmount?.let { usd - it * ref })
}
