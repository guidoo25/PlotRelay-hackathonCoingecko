package com.example.plotrelay

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.work.ListenableWorker.Result
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

class PlotRelayPriceWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        CatalogPermissions.initialize(applicationContext)
        WidgetPanels.migrate(applicationContext)
        val requestedId = inputData.getInt(WidgetPanels.ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val cachedOnly = inputData.getBoolean("render_cached", false)
        if (!cachedOnly) runBlocking {
            CatalogPermissions.refresh(applicationContext, PanelRepository(applicationContext))
        }
        val refresher = WidgetRefresher(applicationContext, cachedOnly) { isStopped }
        val ids = WidgetPanels.ids(applicationContext)
        var retry = false
        for (id in ids) {
            if (isStopped) break
            if (requestedId != AppWidgetManager.INVALID_APPWIDGET_ID && requestedId != id) continue
            val result =
                synchronized(refreshLocks[id % refreshLocks.size]) {
                    if (isStopped) Result.success()
                    else
                        runCatching { refresher.refreshWidget(id) }
                            .getOrElse {
                                android.util.Log.w(
                                    "PlotRelayPriceWorker",
                                    "Widget refresh failed for $id",
                                    it,
                                )
                                Result.retry()
                            }
                }
            if (result == Result.retry()) retry = true
        }
        return if (retry) Result.retry() else Result.success()
    }

    private class WidgetRefresher(
        private val applicationContext: Context,
        private val cachedOnly: Boolean,
        private val isStoppedCheck: () -> Boolean,
    ) {
        private val isStopped: Boolean
            get() = isStoppedCheck()

        private val responses = mutableMapOf<String, JSONObject?>()

        fun refreshWidget(id: Int): Result {
            val prefs = WidgetPanels.preferences(applicationContext, id)
            val savedBase = prefs.getString("panel_api_base", null)?.trimEnd('/')
            val defaultBase = BuildConfig.API_URL.trimEnd('/')
            val apiBase = when {
                savedBase.isNullOrBlank() -> defaultBase
                (savedBase.contains("10.0.2.2") || savedBase.contains("localhost")) && !defaultBase.contains("10.0.2.2") -> defaultBase
                else -> savedBase
            }
        val panelId = prefs.getString("panel_id", null)
        var specRaw = prefs.getString("panel_spec", null)

        // Refresh panel spec if available from backend
        if (!cachedOnly && !panelId.isNullOrEmpty() && runCatching { java.util.UUID.fromString(panelId) }.isSuccess) {
            fetchJson("$apiBase/dashboards/$panelId")?.let { panelJson ->
                val freshSpec = panelJson.optJSONObject("spec")
                if (freshSpec != null && freshSpec.has("blocks")) {
                    specRaw = freshSpec.toString()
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
        val tokenMints = charts.mapNotNull { it.optString("tokenMint").takeIf(String::isNotEmpty) }.toSet()
        val textureIds = mutableSetOf<String>()
        val stickerIds = mutableSetOf<String>()

        for (c in charts) {
            val pool = c.optString("pool", "")
            val metric = c.optString("metric", "")
            if (pool.isNotEmpty() && WalletPanelSource.from(c) == null) {
                when (metric) {
                    "base_token_price_usd",
                    "volume_interval_usd" -> ohlcvPools.add(pool)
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

        if (!cachedOnly)
            for (pool in ohlcvPools) {
                val kind = if (pool in tokenMints) "tokens" else "pools"
                val json = fetchJson("$apiBase/market/$kind/$pool/ohlcv")
                val list =
                    json
                        ?.optJSONObject("data")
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
                                )
                            )
                        }
                    }
                    if (rows.size >= 2) ohlcvByPool[pool] = rows
                }
            }

        val compareByPool = mutableMapOf<String, JSONObject>()
        if (!cachedOnly) {
            for (mint in comparePools.intersect(tokenMints)) {
                val data = fetchJson("$apiBase/market/tokens/$mint/balance") ?: continue
                compareByPool[mint] = data
                anyNetworkSuccess = true
            }
            for (batch in (comparePools - tokenMints).sorted().chunked(12)) {
                val addresses = batch.joinToString(",")
                val data =
                    fetchJson("$apiBase/market/compare?addresses=$addresses")?.optJSONArray("data")
                        ?: continue
                for (i in 0 until data.length()) {
                    val attrs = data.optJSONObject(i)?.optJSONObject("attributes") ?: continue
                    val address =
                        attrs.optString("address").ifBlank { batch.singleOrNull().orEmpty() }
                    if (address in batch) {
                        compareByPool[address] = attrs
                        anyNetworkSuccess = true
                    }
                }
            }
        }

        val cached =
            if (prefs.getString("panel_cache_id", null) == panelId)
                runCatching { JSONObject(prefs.getString("panel_market_data", null) ?: "{}") }
                    .getOrNull()
            else null
        if (cached != null) {
            cached.optJSONObject("candles")?.let { stored ->
                stored.keys().forEach { pool ->
                    if (pool !in ohlcvPools || pool in ohlcvByPool) return@forEach
                    val rows = stored.getJSONArray(pool)
                    ohlcvByPool[pool] =
                        (0 until rows.length()).map { index ->
                            val row = rows.getJSONArray(index)
                            DoubleArray(row.length()) { row.getDouble(it) }
                        }
                }
            }
            cached.optJSONObject("comparisons")?.let { stored ->
                stored.keys().forEach { pool ->
                    if (pool in comparePools && pool !in compareByPool) {
                        compareByPool[pool] = stored.getJSONObject(pool)
                    }
                }
            }
        }
        if (
            !anyNetworkSuccess &&
                ohlcvByPool.isEmpty() &&
                compareByPool.isEmpty() &&
                !charts.all { WidgetVisualizations.isSelfContained(it.optString("visualization")) } &&
                charts.none { WalletPanelSource.from(it) != null }
        )
            return Result.success()

        val defaultMoodStickers = mutableMapOf<String, String>()
        if (cachedOnly)
            cached?.optJSONObject("moods")?.let { stored ->
                stored.keys().forEach { key -> defaultMoodStickers[key] = stored.getString(key) }
            }
        val stickerCatalog =
            applicationContext.assets.open("stickers-catalog.json").bufferedReader().use {
                JSONArray(it.readText()).objects()
            }
        for (mood in listOf("bullish", "bearish", "neutral")) {
            val selected =
                defaultMoodStickers[mood]
                    ?: stickerCatalog
                        .filter { entry ->
                            entry.optJSONArray("moods")?.let { moods ->
                                (0 until moods.length()).any { moods.optString(it) == mood }
                            } == true
                        }
                        .randomOrNull()
                        ?.optString("id")
                    ?: PlotRelayMosaicRenderer.defaultStickerIdForMood(mood)
            defaultMoodStickers[mood] = selected
            stickerIds.add(selected)
        }
        for (c in charts) {
            if (c.optString("metric", "") != "pool_delta_summary") continue
            val pool = c.optString("pool", "")
            val analysis = PlotRelayMosaicRenderer.analyzeDelta(ohlcvByPool[pool])
            val customId = c.optJSONObject("moodStickers")?.optString(analysis.mood, "")
            if (!customId.isNullOrEmpty() && customId != "null") continue

            val key = "$pool:${analysis.mood}"
            if (defaultMoodStickers.containsKey(key)) continue
            val seed =
                URLEncoder.encode("$pool:${analysis.closedTimestamp}:${analysis.mood}", "UTF-8")
            val chosen =
                if (cachedOnly) null
                else
                    fetchJson("$apiBase/market/mood-sticker?mood=${analysis.mood}&seed=$seed")
                        ?.optString("id", "")
            val sid =
                if (!chosen.isNullOrEmpty() && chosen != "null") {
                    chosen
                } else {
                    PlotRelayMosaicRenderer.defaultStickerIdForMood(analysis.mood)
                }
            defaultMoodStickers[key] = sid
            stickerIds.add(sid)
        }

        val cacheDir =
            File(applicationContext.filesDir, "plotrelay_widget_cache").apply { mkdirs() }
        val bitmapsByKey = mutableMapOf<String, Bitmap>()
        for (id in textureIds) {
            loadOrDownloadBitmap(cacheDir, "tex_$id.png", "$apiBase/texture-assets/$id.png")?.let {
                bitmapsByKey["tex:$id"] = it
            }
        }
        stickerIds.addAll(listOf("flame-v1", "radioactive-v1", "lightning-v1"))
        for (id in stickerIds) {
            loadOrDownloadBitmap(cacheDir, "stk_$id.png", "$apiBase/sticker-assets/$id.png")?.let {
                bitmapsByKey["stk:$id"] = it
            }
        }

        BalanceFrames.load(applicationContext, charts, compareByPool, bitmapsByKey, apiBase)
        val walletSources = JSONObject()
        for (source in charts.mapNotNull(WalletPanelSource::from).distinct()) {
            val raw = if (cachedOnly) null else fetchJson("$apiBase/${source.path}")
            val fresh = raw?.optJSONObject("data")?.optJSONObject("attributes") ?: raw
            val snapshot = fresh ?: cached?.optJSONObject("walletSources")?.optJSONObject(source.path)
            if (snapshot != null) walletSources.put(source.path, snapshot)
        }
        runBlocking {
            WalletWidgetFrames.load(applicationContext, charts, walletSources, bitmapsByKey,
                PanelRepository(applicationContext).walletData, allowIconNetwork = !cachedOnly,
                whaleLayouts = WhalePanelLayout.usedBy(blocks), balanceComparisons = compareByPool)
        }
        val renderLocale = LanguageSettings.current(applicationContext).locale
        val rendered =
            PlotRelayMosaicRenderer(
                    ohlcvByPool,
                    compareByPool,
                    bitmapsByKey,
                    defaultMoodStickers,
                    locale = renderLocale,
                )
                .render(blocks, width = 900) ?: return Result.success()

        val directory = checkNotNull(WidgetPanels.image(applicationContext, id).parentFile)
        directory.mkdirs()
        val temporaryImage = File.createTempFile("panel_${id}_", ".png", directory)
        try {
            if (isStopped) return Result.success()
            if (renderLocale.language != LanguageSettings.current(applicationContext).tag)
                return Result.retry()

            val candleJson = JSONObject()
            ohlcvByPool.forEach { (pool, rows) ->
                candleJson.put(pool, JSONArray(rows.map { JSONArray(it.toList()) }))
            }
            val compareJson = JSONObject()
            compareByPool.forEach { (pool, attrs) -> compareJson.put(pool, attrs) }
            val marketData =
                JSONObject()
                    .put("candles", candleJson)
                    .put("comparisons", compareJson)
                    .put("moods", JSONObject(defaultMoodStickers as Map<*, *>))
                    .put("walletSources", walletSources)
            FileOutputStream(temporaryImage).use { stream ->
                check(rendered.compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
            if (
                WidgetPanels.saveRefresh(
                    applicationContext,
                    id,
                    panelId,
                    spec.toString(),
                    marketData.toString(),
                    temporaryImage,
                )
            ) {
                triggerWidgetRedraw(applicationContext, intArrayOf(id))
            }
            return Result.success()
        } finally {
            rendered.recycle()
            temporaryImage.delete()
        }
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

    private fun fetchJson(urlString: String): JSONObject? {
        if (!responses.containsKey(urlString)) responses[urlString] = requestJson(urlString)
        return responses[urlString]
    }

    private fun requestJson(urlString: String, allowGuestRetry: Boolean = true): JSONObject? =
        runCatching {
                val prefs = applicationContext.getSharedPreferences("PlotRelaySession", Context.MODE_PRIVATE)
                val isMarket = urlString.contains("/market/")
                var token = prefs.getString("token", null)
                if (isMarket && token.isNullOrBlank()) {
                    token = mintGuestToken(urlString.substringBefore("/market/") + "/auth/guest", prefs, forceRefresh = false)
                }
                val conn =
                    (URL(urlString).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                        requestMethod = "GET"
                        if (urlString.contains("/market/rive-v1/")) {
                            setRequestProperty("X-PlotRelay-Build", BuildConfig.VERSION_CODE.toString())
                        }
                        if (!token.isNullOrBlank()) {
                            setRequestProperty("Authorization", "Bearer $token")
                        }
                    }
                val code = try {
                    val status = conn.responseCode
                    if (status in 200..299) {
                        val text = conn.inputStream.bufferedReader().use { it.readText() }
                        return@runCatching JSONObject(text)
                    }
                    status
                } finally {
                    conn.disconnect()
                }
                if (code == 401 && allowGuestRetry && isMarket) {
                    val refreshed = mintGuestToken(
                        urlString.substringBefore("/market/") + "/auth/guest",
                        prefs,
                        forceRefresh = true,
                    )
                    if (!refreshed.isNullOrBlank()) {
                        return@runCatching requestJson(urlString, allowGuestRetry = false)
                    }
                }
                null
            }
            .getOrNull()

    private fun mintGuestToken(
        guestUrl: String,
        prefs: android.content.SharedPreferences,
        forceRefresh: Boolean,
    ): String? =
        synchronized(authLock) {
            val current = prefs.getString("token", null)
            if (!forceRefresh && !current.isNullOrBlank()) return@synchronized current
            runCatching {
                val conn =
                    (URL(guestUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                        requestMethod = "POST"
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                        outputStream.use { it.write("{}".toByteArray()) }
                    }
                try {
                    if (conn.responseCode in 200..299) {
                        val text = conn.inputStream.bufferedReader().use { it.readText() }
                        val minted = JSONObject(text).optString("token").takeIf { it.isNotBlank() }
                        if (!minted.isNullOrBlank()) {
                            prefs.edit().putString("token", minted).putBoolean("is_guest", true).apply()
                        }
                        minted
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    private fun loadOrDownloadBitmap(cacheDir: File, fileName: String, url: String): Bitmap? {
        val bundled =
            runCatching {
                    applicationContext.assets
                        .open(fileName.removePrefix("tex_").removePrefix("stk_"))
                        .use(BitmapFactory::decodeStream)
                }
                .getOrNull()
        if (bundled != null) return bundled
        val digest =
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(url.toByteArray())
                .joinToString("") { "%02x".format(it) }
        val cached = File(cacheDir, "$digest.png")
        if (cached.exists() && cached.length() > 0) {
            return BitmapFactory.decodeFile(cached.absolutePath)
        }
        return runCatching {
                val conn =
                    (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 4000
                    }
                try {
                    if (conn.responseCode in 200..299) {
                        val bytes = conn.inputStream.readBytes()
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bitmap != null) {
                            val temporary = File.createTempFile("asset_", ".png", cacheDir)
                            try {
                                temporary.writeBytes(bytes)
                                temporary.renameTo(cached)
                            } finally {
                                temporary.delete()
                            }
                        }
                        bitmap
                    } else {
                        null
                    }
                } finally {
                    conn.disconnect()
                }
            }
            .getOrNull()
    }
    }

    companion object {
        private val refreshLocks = Array(16) { Any() }
        private val authLock = Any()

        fun refreshDirect(context: Context, id: Int) {
            val appContext = context.applicationContext
            WidgetPanels.migrate(appContext)
            val ids =
                if (id == AppWidgetManager.INVALID_APPWIDGET_ID) WidgetPanels.ids(appContext)
                else intArrayOf(id)
            val refresher = WidgetRefresher(appContext, cachedOnly = false) { false }
            for (targetId in ids) {
                val result =
                    synchronized(refreshLocks[targetId % refreshLocks.size]) {
                        runCatching { refresher.refreshWidget(targetId) }
                            .getOrElse {
                                android.util.Log.w(
                                    "PlotRelayPriceWorker",
                                    "Direct widget refresh failed for $targetId",
                                    it,
                                )
                                Result.retry()
                            }
                    }
                if (result == Result.retry()) {
                    PlotRelayWidgetProvider.refresh(appContext, targetId)
                }
            }
        }

        fun triggerWidgetRedraw(context: Context, ids: IntArray = WidgetPanels.ids(context)) {
            if (ids.isNotEmpty()) {
                val intent =
                    Intent(context, PlotRelayWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                context.sendBroadcast(intent)
            }
        }
    }
}
