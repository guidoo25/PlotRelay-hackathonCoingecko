package com.example.plotrelay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt
import org.json.JSONObject

object BalanceFrames {
    fun load(
            context: Context,
            charts: List<JSONObject>,
            comparisons: Map<String, JSONObject>,
            images: MutableMap<String, Bitmap>,
            apiBase: String = "",
    ) {
        charts.filter { it.optString("visualization") == "balance-v1" }.forEach { chart ->
            BalanceData.fromAttributes(comparisons[chart.optString("pool")])?.let { data ->
                val key = "viz:balance-v1:${data.frame}"
                if (!images.containsKey(key)) {
                    loadFrame(context, data.frame, apiBase)?.let { images[key] = it }
                }
            }
        }
    }

    private fun loadFrame(context: Context, frame: Int, apiBase: String): Bitmap? {
        val dir = File(context.cacheDir, "balance_frames").apply { mkdirs() }
        val file = File(dir, "$frame.png")
        if (file.exists() && file.length() > 0L) {
            BitmapFactory.decodeFile(file.absolutePath)?.let {
                return it
            }
        }
        val base = apiBase.trimEnd('/')
        val downloaded =
                if (base.isNotEmpty())
                        runCatching {
                                    val conn =
                                            (URL("$base/balance-frames/$frame.png")
                                                            .openConnection() as
                                                            HttpURLConnection)
                                                    .apply {
                                                        connectTimeout = 4000
                                                        readTimeout = 4000
                                                    }
                                    if (conn.responseCode in 200..299) {
                                        conn.inputStream.use { input ->
                                            val bytes = input.readBytes()
                                            file.writeBytes(bytes)
                                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                        }
                                    } else null
                                }
                                .getOrNull()
                else null
        if (downloaded != null) return downloaded
        return runCatching {
                    context.assets
                            .open("balance-frames/$frame.png")
                            .use(BitmapFactory::decodeStream)
                }
                .getOrNull()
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
                    counts.opt(key)?.toString()?.toDoubleOrNull()?.takeIf {
                        it.isFinite() && it >= 0
                    }
            val buys = count("buys") ?: return null
            val sells = count("sells") ?: return null
            if (!(buys + sells).isFinite() || buys + sells <= 0) return null
            return BalanceData(buys, sells)
        }
    }
}
