package com.example.plotrelay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlin.math.roundToInt
import org.json.JSONObject

object BalanceFrames {
    fun load(
        context: Context,
        charts: List<JSONObject>,
        comparisons: Map<String, JSONObject>,
        images: MutableMap<String, Bitmap>,
    ) {
        charts
            .filter { it.optString("visualization") == "balance-v1" }
            .forEach { chart ->
                BalanceData.fromAttributes(comparisons[chart.optString("pool")])?.let { data ->
                    val key = "viz:balance-v1:${data.frame}"
                    if (!images.containsKey(key))
                        runCatching {
                            context.assets
                                .open("balance-frames/${data.frame}.png")
                                .use(BitmapFactory::decodeStream)
                                ?.let { images[key] = it }
                        }
                }
            }
    }
}

data class BalanceData(val buys: Double, val sells: Double) {
    val buyShare: Float
        get() = (100.0 * (buys / (buys + sells))).toFloat()

    val frame: Int
        get() = buyShare.roundToInt().coerceIn(0, 100)

    companion object {
        fun fromAttributes(attributes: JSONObject?): BalanceData? {
            val counts =
                attributes?.optJSONObject("transactions")?.optJSONObject("h24") ?: return null
            fun count(key: String): Double? =
                counts.opt(key)?.toString()?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
            val buys = count("buys") ?: return null
            val sells = count("sells") ?: return null
            if (!(buys + sells).isFinite() || buys + sells <= 0) return null
            return BalanceData(buys, sells)
        }
    }
}
