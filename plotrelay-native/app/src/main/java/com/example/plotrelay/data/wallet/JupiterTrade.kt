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
    val refreshMs: Long = 30_000L,
)

internal const val USDC_MINT = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"

internal suspend fun PanelRepository.jupiterQuote(
    outputMint: String,
    usdcAmount: BigDecimal,
    slippageBps: Int = 50,
    mode: String = "preview",
): JupiterQuote? {
    val rawAmount = usdcAmount.movePointRight(6).setScale(0, RoundingMode.DOWN)
    if (rawAmount.signum() <= 0) return null
    val data = quoteJson(
        "market/jupiter/quote?outputMint=${PanelRepository.encode(outputMint)}" +
            "&amount=${rawAmount.toPlainString()}&slippageBps=$slippageBps", mode,
    )
    return parseJupiterQuote(data, outputMint, rawAmount.toPlainString(), slippageBps)
}

internal fun parseJupiterQuote(data: JSONObject, outputMint: String, inputRaw: String, slippageBps: Int): JupiterQuote? {
    val quoteResponse = data.optJSONObject("quoteResponse") ?: return null
    for (response in listOf(data, quoteResponse)) {
        if (response.optString("inputMint") != USDC_MINT || response.optString("outputMint") != outputMint ||
            response.optString("inAmount") != inputRaw || response.optInt("slippageBps", -1) != slippageBps ||
            response.optString("outAmount") != data.optString("outAmount") ||
            response.optString("otherAmountThreshold") != data.optString("otherAmountThreshold")) return null
    }
    val decimals = data.optInt("outputDecimals", -1).takeIf { it in 0..18 } ?: return null
    val outRaw = data.optString("outAmount").toBigIntegerOrNull()?.takeIf { it.signum() > 0 } ?: return null
    val minRaw = data.optString("otherAmountThreshold").toBigIntegerOrNull()
        ?.takeIf { it.signum() > 0 && it <= outRaw } ?: return null
    val outAmount = BigDecimal(outRaw, decimals)
    val minOutAmount = BigDecimal(minRaw, decimals)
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
        refreshMs = (data.optLong("refreshSeconds").takeIf { it in 30L..300L } ?: 30L) * 1000L,
    )
}

internal class QuoteDelay(val status: Int) : Exception()

internal fun JupiterQuote.protects(previous: JupiterQuote): Boolean =
    inputMint == previous.inputMint && outputMint == previous.outputMint && inAmount == previous.inAmount &&
        outputDecimals == previous.outputDecimals && slippageBps == previous.slippageBps &&
        outAmount != null && previous.outAmount != null && outAmount >= previous.outAmount &&
        minOutAmount != null && previous.minOutAmount != null && minOutAmount >= previous.minOutAmount
