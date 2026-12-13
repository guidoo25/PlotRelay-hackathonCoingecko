package com.example.plotrelay

import org.json.JSONArray
import org.json.JSONObject

internal fun String.isPriceTarget() = this == PRICE_TARGET_ASCENT || this == PRICE_TARGET_DARKROOM

internal fun JSONObject.targetQuote(): Double? {
    if (optBoolean("noData")) return null
    return listOf("referencePriceUsd", "priceUsd", "price_usd", "poolPriceUsd")
        .firstNotNullOfOrNull { optDouble(it).takeIf { price -> price.isFinite() && price > 0 } }
}

internal fun JSONObject.targetKey(): String =
    if (!optString("visualization").isPriceTarget()) ""
    else listOf("entryPriceUsd", "targetPct", "targetDays", "createdAtMs")
        .joinToString(":", prefix = ":") { optString(it) }

internal fun JSONArray.targetCharts() = objects().flatMap { block ->
    block.optJSONArray("cells")?.objects().orEmpty().flatMap { cell ->
        listOfNotNull(cell.optJSONObject("chart"), cell.optJSONObject("miniChart"))
    }
}.filter { it.optString("visualization").isPriceTarget() }

internal fun JSONObject.hasTargetEntry() =
    optDouble("entryPriceUsd").let { it.isFinite() && it > 0 } && optLong("createdAtMs") > 0

// Freeze a real quote once. Both representations of a panel must share the same starting time.
internal suspend fun List<JSONObject>.initializeTargets(data: WalletSessionData): Boolean {
    val quotes = mutableMapOf<WalletPanelSource, Double?>()
    val start = System.currentTimeMillis()
    var changed = false
    for (chart in this) {
        if (!chart.optString("visualization").isPriceTarget()) continue
        if (!chart.hasTargetEntry()) {
            val source = WalletPanelSource.from(chart) ?: continue
            if (!quotes.containsKey(source)) {
                quotes[source] = try {
                    data.panelSource(source).targetQuote()
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
            val quote = quotes[source] ?: continue
            chart.put("entryPriceUsd", quote).put("createdAtMs", start)
            changed = true
        }
        if (!chart.has("targetPct") || chart.optDouble("targetPct") == 0.0) {
            chart.put("targetPct", 10.0)
            changed = true
        }
        if (!chart.has("targetDays")) {
            chart.put("targetDays", 7)
            changed = true
        }
    }
    return changed
}

internal fun targetReached(price: Double, entry: Double, pct: Double): Boolean {
    val target = entry + entry * pct / 100.0
    return if (pct > 0) price >= target else price <= target
}

internal fun targetProgress(id: String, changePct: Double, targetPct: Double): Float {
    // The climber has a belay segment below the start. Darkroom only binds opacity.
    val minimum = if (id == PRICE_TARGET_ASCENT) -25.0 else 0.0
    return (100.0 * changePct / targetPct).coerceIn(minimum, 100.0).toFloat()
}
