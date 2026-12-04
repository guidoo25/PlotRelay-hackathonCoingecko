package com.example.plotrelay

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.work.Worker
import androidx.work.WorkerParameters
import es.antonborri.home_widget.HomeWidgetPlugin
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class PlotRelayPriceWorker(
    context: Context,
    params: WorkerParameters,
) : Worker(context, params) {

    override fun doWork(): Result {
        val prefs = HomeWidgetPlugin.getData(applicationContext)
        val apiBase = prefs.getString("panel_api_base", null)?.trimEnd('/')
            ?: return Result.success()
        val panelId = prefs.getString("panel_id", null)
        var specRaw = prefs.getString("panel_spec", null)

        // Refresh panel spec if available from backend
        if (!panelId.isNullOrEmpty()) {
            fetchJson("$apiBase/dashboards/$panelId")?.let { panelJson ->
                val freshSpec = panelJson.optJSONObject("spec")
                if (freshSpec != null && freshSpec.has("blocks")) {
                    specRaw = freshSpec.toString()
                    prefs.edit().putString("panel_spec", specRaw).commit()
                }
            }
        }

        if (specRaw.isNullOrEmpty()) return Result.success()

        val spec = runCatching { JSONObject(specRaw) }.getOrNull() ?: return Result.success()
        val blocks = spec.optJSONArray("blocks") ?: return Result.success()

        val charts = collectCharts(blocks)
        if (charts.isEmpty()) return Result.success()

        val ohlcvPools = mutableSetOf<String>()
        val comparePools = mutableSetOf<String>()
        val textureIds = mutableSetOf<String>()
        val stickerIds = mutableSetOf<String>()

        for (c in charts) {
            val pool = c.optString("pool", "")
            val metric = c.optString("metric", "")
            if (pool.isNotEmpty()) {
                when (metric) {
                    "base_token_price_usd", "volume_interval_usd" -> ohlcvPools.add(pool)
                    "pool_delta_summary" -> {
                        ohlcvPools.add(pool)
                        comparePools.add(pool)
                    }
                    else -> comparePools.add(pool)
                }
            }
            val tex = c.optString("textureId", "")
            if (tex.isNotEmpty() && tex != "null") textureIds.add(tex)
            val moodStickers = c.optJSONObject("moodStickers")
            if (moodStickers != null) {
                for (m in listOf("bullish", "bearish", "neutral")) {
                    val mId = moodStickers.optString(m, "")
                    if (mId.isNotEmpty() && mId != "null") stickerIds.add(mId)
                }
            }
            val stickers = c.optJSONArray("stickers")
            if (stickers != null) {
                for (i in 0 until stickers.length()) {
                    val sid = stickers.optJSONObject(i)?.optString("assetId", "") ?: ""
                    if (sid.isNotEmpty()) stickerIds.add(sid)
                }
            }
        }

        val ohlcvByPool = mutableMapOf<String, List<DoubleArray>>()
        var anyNetworkSuccess = false

        for (pool in ohlcvPools) {
            val json = fetchJson("$apiBase/market/pools/$pool/ohlcv")
            val list = json?.optJSONObject("data")
                ?.optJSONObject("attributes")
                ?.optJSONArray("ohlcv_list")
            if (list != null && list.length() >= 2) {
                anyNetworkSuccess = true
                val rows = mutableListOf<DoubleArray>()
                for (i in list.length() - 1 downTo 0) {
                    val arr = list.optJSONArray(i) ?: continue
                    if (arr.length() >= 6) {
                        rows.add(
                            doubleArrayOf(
                                arr.optDouble(0),
                                arr.optDouble(1),
                                arr.optDouble(2),
                                arr.optDouble(3),
                                arr.optDouble(4),
                                arr.optDouble(5),
                            ),
                        )
                    }
                }
                if (rows.size >= 2) ohlcvByPool[pool] = rows
            }
        }

        val compareByPool = mutableMapOf<String, JSONObject>()
        if (comparePools.isNotEmpty()) {
            val addresses = comparePools.joinToString(",")
            val json = fetchJson("$apiBase/market/compare?addresses=$addresses")
            val data = json?.optJSONArray("data")
            if (data != null) {
                anyNetworkSuccess = true
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val attrs = item.optJSONObject("attributes") ?: continue
                    val addr = attrs.optString("address", "")
                    if (addr.isNotEmpty()) compareByPool[addr] = attrs
                    if (i == 0 && comparePools.size == 1) {
                        compareByPool[comparePools.first()] = attrs
                    }
                }
            }
        }

        // Preserve existing Flutter snapshot if backend was unreachable (e.g. demo mode)
        if (!anyNetworkSuccess) {
            return Result.success()
        }

        val defaultMoodStickers = mutableMapOf<String, String>()
        for (c in charts) {
            if (c.optString("metric", "") != "pool_delta_summary") continue
            val pool = c.optString("pool", "")
            val analysis = PlotRelayMosaicRenderer.analyzeDelta(ohlcvByPool[pool])
            val customId = c.optJSONObject("moodStickers")?.optString(analysis.mood, "")
            if (!customId.isNullOrEmpty() && customId != "null") continue

            val key = "$pool:${analysis.mood}"
            if (defaultMoodStickers.containsKey(key)) continue
            val seed = URLEncoder.encode("$pool:${analysis.closedTimestamp}:${analysis.mood}", "UTF-8")
            val chosen = fetchJson("$apiBase/market/mood-sticker?mood=${analysis.mood}&seed=$seed")?.optString("id", "")
            val sid = if (!chosen.isNullOrEmpty() && chosen != "null") {
                chosen
            } else {
                PlotRelayMosaicRenderer.defaultStickerIdForMood(analysis.mood)
            }
            defaultMoodStickers[key] = sid
            stickerIds.add(sid)
        }

        val cacheDir = File(applicationContext.filesDir, "plotrelay_widget_cache").apply { mkdirs() }
        val bitmapsByKey = mutableMapOf<String, Bitmap>()
        for (id in textureIds) {
            loadOrDownloadBitmap(cacheDir, "tex_$id.png", "$apiBase/texture-assets/$id.png")?.let {
                bitmapsByKey["tex:$id"] = it
            }
        }
        for (id in stickerIds) {
            loadOrDownloadBitmap(cacheDir, "stk_$id.png", "$apiBase/sticker-assets/$id.png")?.let {
                bitmapsByKey["stk:$id"] = it
            }
        }

        val rendered = PlotRelayMosaicRenderer(ohlcvByPool, compareByPool, bitmapsByKey, defaultMoodStickers)
            .render(blocks, width = 900) ?: return Result.success()

        val existingPath = prefs.getString("panel_image", null)
        val outFile = if (!existingPath.isNullOrEmpty()) {
            File(existingPath).apply { parentFile?.mkdirs() }
        } else {
            File(File(applicationContext.filesDir, "home_widget").apply { mkdirs() }, "panel_image.png")
        }
        val tmpFile = File(outFile.parentFile, "panel_image.tmp.png")
        FileOutputStream(tmpFile).use { stream ->
            rendered.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        rendered.recycle()
        tmpFile.renameTo(outFile)

        prefs.edit().putString("panel_image", outFile.absolutePath).commit()
        triggerWidgetRedraw(applicationContext)
        return Result.success()
    }

    private fun collectCharts(blocks: JSONArray): List<JSONObject> {
        val list = mutableListOf<JSONObject>()
        for (i in 0 until blocks.length()) {
            val cells = blocks.optJSONObject(i)?.optJSONArray("cells") ?: continue
            for (j in 0 until cells.length()) {
                val cell = cells.optJSONObject(j) ?: continue
                cell.optJSONObject("chart")?.let { list.add(it) }
                cell.optJSONObject("miniChart")?.let { list.add(it) }
            }
        }
        return list
    }

    private fun fetchJson(urlString: String): JSONObject? = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "GET"
        }
        try {
            if (conn.responseCode in 200..299) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(text)
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun loadOrDownloadBitmap(cacheDir: File, fileName: String, url: String): Bitmap? {
        val cached = File(cacheDir, fileName)
        if (cached.exists() && cached.length() > 0) {
            return BitmapFactory.decodeFile(cached.absolutePath)
        }
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
            }
            try {
                if (conn.responseCode in 200..299) {
                    val bytes = conn.inputStream.readBytes()
                    FileOutputStream(cached).use { it.write(bytes) }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    companion object {
        fun triggerWidgetRedraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, PlotRelayWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                val intent = Intent(context, PlotRelayWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
