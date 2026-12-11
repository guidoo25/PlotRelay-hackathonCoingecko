package com.example.plotrelay

import java.math.BigDecimal
import java.math.RoundingMode
import org.json.JSONObject

internal data class JupiterQuote(
    val inputMint: String,
    val outputMint: String,
    val inAmount: String,
    val outAmount: BigDecimal?,
    val minOutAmount: BigDecimal?,
    val outputDecimals: Int?,
    val slippageBps: Int,
    val priceImpactPct: Double?,
    val routes: List<String>,
    val quoteResponse: JSONObject,
) {
    fun effectiveUnitPriceUsd(spendUsd: BigDecimal): BigDecimal? =
        outAmount?.takeIf { it.signum() > 0 }?.let {
            spendUsd.divide(it, 12, RoundingMode.HALF_UP)
        }
}

internal suspend fun PanelRepository.jupiterQuote(
    outputMint: String,
    usdcAmount: BigDecimal,
    slippageBps: Int = 50,
): JupiterQuote? {
    val rawAmount = usdcAmount.movePointRight(6).setScale(0, RoundingMode.DOWN)
    if (rawAmount.signum() <= 0) return null
    val data = json(
        "market/jupiter/quote?outputMint=${PanelRepository.encode(outputMint)}" +
            "&amount=${rawAmount.toPlainString()}&slippageBps=$slippageBps",
    )
    val quoteResponse = data.optJSONObject("quoteResponse") ?: return null
    val decimals = if (data.isNull("outputDecimals")) null else data.optInt("outputDecimals", -1).takeIf { it in 0..18 }
    val outRaw = data.optString("outAmount").toBigDecimalOrNull()
    val minRaw = data.optString("otherAmountThreshold").toBigDecimalOrNull()
    val outAmount = if (outRaw != null && decimals != null) outRaw.movePointLeft(decimals) else null
    val minOutAmount = if (minRaw != null && decimals != null) minRaw.movePointLeft(decimals) else null
    val routesJson = data.optJSONArray("routes")
    val routes = buildList {
        if (routesJson != null) {
            for (i in 0 until routesJson.length()) {
                routesJson.optString(i).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }
    val impact = if (data.isNull("priceImpactPct")) null else data.optDouble("priceImpactPct").takeIf(Double::isFinite)
    return JupiterQuote(
        inputMint = data.optString("inputMint"),
        outputMint = data.optString("outputMint"),
        inAmount = data.optString("inAmount"),
        outAmount = outAmount,
        minOutAmount = minOutAmount,
        outputDecimals = decimals,
        slippageBps = data.optInt("slippageBps", slippageBps),
        priceImpactPct = impact,
        routes = routes,
        quoteResponse = quoteResponse,
    )
}
