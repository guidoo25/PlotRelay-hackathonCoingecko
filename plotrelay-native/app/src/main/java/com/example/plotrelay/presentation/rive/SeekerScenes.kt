package com.example.plotrelay

import android.os.Build
import java.util.Locale
import org.json.JSONObject

internal const val SEEKER_REACTOR = "seeker-reactor-v1"
internal const val SEEKER_OBSERVATORY = "seeker-observatory-v1"
internal const val SEEKER_LIGHTHOUSE = "seeker-lighthouse-v1"
internal const val SEEKER_CONCH = "seeker-conch-v1"
private const val SKR_MINT = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
private const val SOL_MINT = "So11111111111111111111111111111111111111112"

// Device-level feature visibility, not a proof of token ownership.
internal fun isSeekerPhone(model: String = Build.MODEL): Boolean =
    model.trim().lowercase(Locale.ROOT) in setOf("seeker", "solana seeker", "solana mobile seeker")

internal fun String.availableOnDevice(model: String = Build.MODEL): Boolean =
    !startsWith("seeker-") || isSeekerPhone(model)

// Preserve the public draft when the local device or remote asset is unavailable.
// Normalize both the flat array and nested cells, including split charts.
internal suspend fun adaptGeneratedMosaic(
    draft: JSONObject,
    model: String = Build.MODEL,
    available: suspend (String) -> Boolean,
) {
    val spec = draft.getJSONObject("spec")
    val charts = buildList {
        addAll(spec.optJSONArray("charts")?.objects().orEmpty())
        for (block in spec.optJSONArray("blocks")?.objects().orEmpty()) {
            for (cell in block.optJSONArray("cells")?.objects().orEmpty()) {
                add(cell.optJSONObject("chart") ?: cell)
                cell.optJSONObject("miniChart")?.let { add(it) }
            }
        }
    }
    val variants = mapOf("news-flash-v1" to SEEKER_CONCH, BUY_RADAR_SONAR to SEEKER_LIGHTHOUSE, "hot-pools-marquee-v1" to SEEKER_OBSERVATORY)
    val chosen = mutableMapOf<String, String>()
    for (chart in charts) {
        val id = chart.optString("visualization")
        // Never trust an exclusive id in a server-generated draft.
        require(!id.startsWith("seeker-"))
        val variant = variants[id] ?: continue
        if (!variant.availableOnDevice(model)) continue
        val selected = chosen[id] ?: (if (available(variant)) variant else id).also { chosen[id] = it }
        chart.put("visualization", selected)
    }
}

private fun usd(amount: Double): String {
    val (divisor, suffix) = when {
        amount >= 1e9 -> 1e9 to "B"
        amount >= 1e6 -> 1e6 to "M"
        amount >= 1e4 -> 1e3 to "K"
        else -> 1.0 to ""
    }
    return String.format(Locale.US, "$%,.2f%s", amount / divisor, suffix)
}

internal fun seekerPayload(id: String, snapshot: JSONObject, clock: String): RiveBindPayload? {
    val strings = linkedMapOf("clockText" to clock)
    val numbers = linkedMapOf<String, Float>()
    if (id == SEEKER_CONCH) {
        val title = snapshot.optString("headlineText").trim().ifBlank { "NO FRESH HEADLINES" }
        val split = title.indices.filter { title[it].isWhitespace() }
            .minByOrNull { kotlin.math.abs(title.length - 2 * it) } ?: title.length
        strings["headlineTop"] = title.take(split)
        strings["headlineBottom"] = title.drop(split).trimStart()
        strings["paperTitle"] = snapshot.optString("paperTitle", "SOLANA DAILY")
        strings["sourceText"] = snapshot.optString("sourceText", "—")
        strings["tokenSymbol"] = snapshot.optString("tokenSymbol", "—")
        strings["priceDeltaText"] = snapshot.optString("priceDeltaText", "—")
        numbers["sentimentState"] = snapshot.optInt("sentimentState").coerceIn(0, 2).toFloat()
    } else if (id == SEEKER_REACTOR) {
        val assets = snapshot.optJSONArray("balances")?.objects() ?: return null
        fun position(mint: String): Double? {
            var total = 0.0
            for (asset in assets) {
                val address = if (asset.optString("token_type") == "native") SOL_MINT else asset.optString("address")
                if (address != mint) continue
                total += asset.optDouble("value_usd").takeIf { it.isFinite() && it >= 0 } ?: return null
            }
            return total
        }
        val skr = position(SKR_MINT)
        val sol = position(SOL_MINT)
        val total = if (skr != null && sol != null) skr + sol else null
        strings["headerTitle"] = "SEEKER REACTOR"
        listOf("TOTAL" to total, "SKR" to skr, "SOL" to sol).forEachIndexed { i, (label, value) ->
            strings["label${i+1}"] = label
            strings["metric${i+1}"] = value?.let(::usd) ?: "—"
        }
        numbers["skrPct"] = if (total != null && total > 0) (100 * (skr ?: 0.0) / total).toFloat() else 0f
        numbers["solPct"] = if (total != null && total > 0) 100f - numbers.getValue("skrPct") else 0f
    } else if (id == SEEKER_LIGHTHOUSE) {
        val slots = snapshot.optJSONArray("slots") ?: return null
        val lead = slots.optJSONObject(0)
        strings["headerTitle"] = "SEEKER LIGHTHOUSE"
        strings["symbol"] = lead?.optString("symbol")?.take(12)?.ifBlank { "—" } ?: "NO MATCH"
        strings["priceText"] = lead?.optString("priceText", "—") ?: "—"
        strings["scoreText"] = lead?.optString("scoreText", "—") ?: "NO TARGETS"
        strings["liqText"] = lead?.optString("liqText", "—") ?: "—"
        numbers["signal"] = lead?.optInt("state", 2)?.coerceIn(0, 2)?.toFloat() ?: 3f
    } else {
        val slots = snapshot.optJSONArray("slots")?.objects() ?: return null
        strings["headerTitle"] = "SEEKER • VOL 6H"
        for (index in 1..3) {
            val pool = slots.getOrNull(index - 1)
            strings["label$index"] = pool?.optString("symbol")?.trim()?.take(9)?.ifBlank { "—" } ?: "—"
            strings["metric$index"] = pool?.optDouble("h6VolumeUsd")?.takeIf { it.isFinite() && it >= 0 }?.let(::usd) ?: "—"
        }
        numbers["signal"] = slots.firstOrNull()?.optInt("poolState", 1)?.coerceIn(0, 2)?.toFloat() ?: 1f
    }
    return RiveBindPayload(strings = strings, numbers = numbers)
}
