package com.example.plotrelay

import java.math.BigDecimal
import java.math.RoundingMode

internal enum class PriceFairness(val scene: Float, val label: Int, val sampleBps: Int) {
    Fair(0f, R.string.trade_price_fair, 2),
    Pricey(1f, R.string.trade_price_pricey, 85),
    Overpriced(2f, R.string.trade_price_overpriced, 275);

    fun example(reference: BigDecimal): TradePriceComparison {
        val multiplier = BigDecimal.ONE + sampleBps.toBigDecimal().movePointLeft(4)
        return TradePriceComparison(reference, reference * multiplier)
    }
}

internal data class TradePriceComparison(val reference: BigDecimal, val poolPrice: BigDecimal) {
    val spreadBps: BigDecimal = (poolPrice - reference).movePointRight(4)
        .divide(reference, 6, RoundingMode.HALF_UP)

    val fairness: PriceFairness
        get() = when {
            poolPrice < reference * BigDecimal("1.003") -> PriceFairness.Fair
            poolPrice <= reference * BigDecimal("1.015") -> PriceFairness.Pricey
            else -> PriceFairness.Overpriced
        }
}

internal data class TradeMarket(val comparison: TradePriceComparison?, val change24h: Double?, val reference: BigDecimal?)

internal suspend fun PanelRepository.tradePriceComparison(mint: String): TradeMarket {
    val data = json("market/tokens/${PanelRepository.encode(mint)}/price-comparison")
    val reference = data.optString("referencePriceUsd").toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val spot = data.optString("poolPriceUsd").toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val comparison = if (reference != null && spot != null) TradePriceComparison(reference, spot) else null
    return TradeMarket(comparison, data.optDouble("change24hPct").takeIf { it.isFinite() && it >= -100 }, reference)
}
