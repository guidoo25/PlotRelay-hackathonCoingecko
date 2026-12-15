package com.example.plotrelay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

fun JSONObject.copyJson() = JSONObject(toString())

class PanelRepository(private val context: Context) {
    internal val walletData = WalletSessionData(this)
    private val prefs = context.getSharedPreferences("PlotRelaySession", Context.MODE_PRIVATE)
    private val guestLock = Mutex()
    var base: String
        get() = prefs.getString("base", BuildConfig.API_URL)!!
        set(value) {
            prefs.edit().putString("base", value.trimEnd('/')).apply()
        }

    var token: String?
        get() = prefs.getString("token", null)
        set(value) {
            if (token != value) {
                prefs.edit().putString("token", value).apply()
                CatalogPermissions.clear(context)
            }
        }

    var isGuest: Boolean
        get() = prefs.getBoolean("is_guest", false)
        set(value) {
            prefs.edit().putBoolean("is_guest", value).apply()
        }

    var demoWallet: String?
        get() = prefs.getString("demo_wallet", null)
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove("demo_wallet")
                else putString("demo_wallet", value)
            }.apply()
        }

    var deviceSecret: String?
        get() = prefs.getString("device_secret", null)
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove("device_secret")
                else putString("device_secret", value)
            }.apply()
        }

    var onboardingSeen: Boolean
        get() = prefs.getBoolean("onboarding_seen", false)
        set(value) {
            prefs.edit().putBoolean("onboarding_seen", value).apply()
        }

    fun getOrCreateDeviceSecret(): String =
        deviceSecret?.takeIf { it.length >= 32 } ?: run {
            val bytes = ByteArray(32)
            java.security.SecureRandom().nextBytes(bytes)
            bytes.joinToString("") { "%02x".format(it) }.also { deviceSecret = it }
        }

    suspend fun ensureDeviceSession(): JSONObject {
        val secret = getOrCreateDeviceSecret()
        val session = request("auth/device", "POST", JSONObject().put("deviceSecret", secret)) as JSONObject
        token = session.getString("token")
        isGuest = true
        return session
    }

    fun clearSession() {
        prefs.edit()
            .remove("token")
            .remove("is_guest")
            .remove("demo_wallet")
            .remove("device_secret")
            .apply()
        CatalogPermissions.clear(context)
        walletData.clear()
    }

    suspend fun ensureGuestSession(forceRefresh: Boolean = false): String? =
        guestLock.withLock {
            val current = token
            if (!forceRefresh && !current.isNullOrBlank()) return@withLock current
            val minted =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val connection = URL("$base/auth/guest").openConnection() as HttpURLConnection
                        try {
                            connection.requestMethod = "POST"
                            connection.connectTimeout = 10000
                            connection.readTimeout = 10000
                            connection.doOutput = true
                            connection.setRequestProperty("Content-Type", "application/json")
                            connection.outputStream.use { it.write("{}".toByteArray()) }
                            if (connection.responseCode in 200..299) {
                                val text = connection.inputStream.bufferedReader().use { it.readText() }
                                JSONObject(text).optString("token").takeIf { it.isNotBlank() }
                            } else null
                        } finally {
                            connection.disconnect()
                        }
                    }.getOrNull()
                }
            if (!minted.isNullOrBlank()) {
                token = minted
                isGuest = true
            }
            minted
        }

    suspend fun request(path: String, method: String = "GET", body: JSONObject? = null): Any? =
        executeRequest(path, method, body, allowGuestRetry = true)

    internal suspend fun quoteJson(path: String, mode: String) =
        executeRequest(path, "GET", null, true, mode) as JSONObject

    private suspend fun executeRequest(
        path: String,
        method: String,
        body: JSONObject?,
        allowGuestRetry: Boolean,
        quoteMode: String? = null,
    ): Any? {
        if (path.startsWith("market/") && token.isNullOrBlank()) {
            ensureGuestSession(forceRefresh = false)
        }
        var shouldRetryGuest = false
        val parsed =
            withContext(Dispatchers.IO) {
                val connection = URL("$base/$path").openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = method
                    if (quoteMode != null) {
                        connection.useCaches = false
                        connection.setRequestProperty("X-PlotRelay-Quote", quoteMode)
                    }
                    if (path.startsWith("visualizations?") || path.startsWith("market/rive-v1/") || path == "ai/mosaic") {
                        connection.setRequestProperty("X-PlotRelay-Build", BuildConfig.VERSION_CODE.toString())
                    }
                    connection.connectTimeout = 12000
                    connection.readTimeout = 15000
                    token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
                    if (body != null) {
                        connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json")
                        connection.outputStream.use { it.write(body.toString().toByteArray()) }
                    }
                    val code = connection.responseCode
                    if (code == 401 && allowGuestRetry && path.startsWith("market/") && (token.isNullOrBlank() || isGuest)) {
                        shouldRetryGuest = true
                        return@withContext null
                    }
                    val text =
                        (if (code in 200..299) connection.inputStream else connection.errorStream)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            .orEmpty()
                    if (quoteMode != null && (code == 422 || code == 429)) throw QuoteDelay(code)
                    check(code in 200..299) { Intl.text(context, R.string.api_error, code) }
                    when {
                        text.startsWith("[") -> JSONArray(text)
                        text.startsWith("{") -> JSONObject(text)
                        else -> Unit
                    }
                } finally {
                    connection.disconnect()
                }
            }
        if (shouldRetryGuest) {
            ensureGuestSession(forceRefresh = true)
            return executeRequest(path, method, body, allowGuestRetry = false, quoteMode = quoteMode)
        }
        return if (parsed === Unit) null else parsed
    }

    internal suspend fun marketCandles(path: String): List<DoubleArray> {
        val raw = json(path).getJSONObject("data").getJSONObject("attributes").getJSONArray("ohlcv_list")
        return (0 until raw.length()).map { index ->
            val row = raw.getJSONArray(index)
            DoubleArray(row.length()) { row.getDouble(it) }
        }.sortedBy { it[0] }
    }

    suspend fun rows(path: String) = (request(path) as? JSONArray)?.objects().orEmpty()

    suspend fun json(path: String) = request(path) as JSONObject

    suspend fun render(
        spec: JSONObject,
        single: Boolean = false,
        width: Int = 640,
        height: Int = 520,
        onWidgetMarketData: ((JSONObject) -> Unit)? = null,
    ): Bitmap? {
        val renderer = prepareRenderer(spec, single, onWidgetMarketData)
        val charts = spec.optJSONArray("charts")?.objects().orEmpty()
        return withContext(Dispatchers.Default) {
            if (single && charts.isNotEmpty())
                renderer.renderCarousel(charts.first(), width, height)
            else renderer.render(layout(spec), 900)
        }
    }

    suspend fun catalog(kind: String): List<JSONObject> =
        withContext(Dispatchers.IO) {
            val bundled = runCatching { bundledCatalog(kind) }.getOrDefault(emptyList())
            val remote = runCatching { rows(if (kind == "visualizations") "visualizations?rive=1" else kind) }.getOrNull()
                ?: return@withContext bundled
            if (kind != "visualizations" || bundled.isEmpty()) return@withContext remote
            val compatible = remote.filter { row ->
                val id = row.optString("id")
                !id.isDynamicRive() || (row.optString("engine") == "rive-dynamic-v1" &&
                    row.optInt("minVersionCode", 1) <= BuildConfig.VERSION_CODE && validDynamicId(id))
            }
            val seen = compatible.mapTo(HashSet()) { it.optString("id") }
            compatible + bundled.filter { it.optString("id") !in seen }
        }

    private fun bundledCatalog(kind: String): List<JSONObject> =
        context.assets.open("$kind-catalog.json").bufferedReader().use {
            JSONArray(it.readText()).objects()
        }

    suspend fun prepareRenderer(
        spec: JSONObject,
        single: Boolean = false,
        onWidgetMarketData: ((JSONObject) -> Unit)? = null,
        preview: Boolean = false,
    ): PlotRelayMosaicRenderer =
        withContext(Dispatchers.IO) {
            val charts = layout(spec).objects().flatMap { block ->
                block.optJSONArray("cells")?.objects().orEmpty().flatMap { cell ->
                    listOfNotNull(cell.optJSONObject("chart"), cell.optJSONObject("miniChart"))
                }
            }
            val candles = mutableMapOf<String, List<DoubleArray>>()
            val comparisons = mutableMapOf<String, JSONObject>()
            val priceCharts = charts.filter { it.optString("visualization") in setOf("", "classic", "balance-v1") }
            val tokenMints = priceCharts.mapNotNull { it.optString("tokenMint").takeIf(String::isNotEmpty) }.toSet()
            for ((pool, group) in priceCharts.groupBy { it.optString("pool") }) {
                if (pool.isBlank()) continue
                if (group.any { it.optString("visualization") != "balance-v1" }) {
                    runCatching {
                        candles[pool] = if (pool in tokenMints) walletData.tokenCandles(pool)
                            else marketCandles("market/pools/$pool/ohlcv?timeframe=hour")
                    }
                }
                if (pool in tokenMints) {
                    if (group.any { it.optString("visualization") == "balance-v1" }) {
                        runCatching { comparisons[pool] = json("market/tokens/$pool/balance") }
                    }
                } else runCatching {
                    val entries = json("market/compare?addresses=$pool").getJSONArray("data")
                    comparisons[pool] = entries.getJSONObject(0).getJSONObject("attributes")
                }
            }
            val stickerCatalog =
                context.assets.open("stickers-catalog.json").bufferedReader().use {
                    JSONArray(it.readText()).objects()
                }
            val automaticStickers =
                listOf("bullish", "bearish", "neutral").associateWith { mood ->
                    stickerCatalog
                        .filter { entry ->
                            entry.optJSONArray("moods")?.let { moods ->
                                (0 until moods.length()).any { moods.optString(it) == mood }
                            } == true
                        }
                        .randomOrNull()
                        ?.optString("id") ?: PlotRelayMosaicRenderer.defaultStickerIdForMood(mood)
                }
            val images = mutableMapOf<String, Bitmap>()
            val stickerIds =
                charts
                    .flatMap { chart ->
                        chart.optJSONArray("stickers")?.objects().orEmpty().map {
                            it.optString("assetId")
                        }
                    }
                    .toSet() +
                    setOf("flame-v1", "radioactive-v1", "lightning-v1") +
                    automaticStickers.values
            for (id in stickerIds) {
                val bundled = runCatching {
                    context.assets.open("$id.png").use(BitmapFactory::decodeStream)
                }.getOrNull()
                val bitmap = bundled ?: runCatching {
                    val cacheDir = java.io.File(context.cacheDir, "stickers").apply { mkdirs() }
                    val file = java.io.File(cacheDir, "$id.png")
                    if (file.exists() && file.length() > 0L) {
                        BitmapFactory.decodeFile(file.absolutePath)
                    } else {
                        val conn = URL("$base/sticker-assets/$id.png").openConnection().apply {
                            connectTimeout = 4000
                            readTimeout = 4000
                        }
                        conn.getInputStream().use { input ->
                            val bytes = input.readBytes()
                            file.writeBytes(bytes)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    }
                }.getOrNull()
                if (bitmap != null) images["stk:$id"] = bitmap
            }
            for (texture in
                charts.map { it.optString("textureId") }.filter { it.isNotEmpty() }.distinct()) {
                val bundled =
                    runCatching {
                            context.assets.open("$texture.png").use(BitmapFactory::decodeStream)
                        }
                        .getOrNull()
                val image =
                    bundled
                        ?: runCatching {
                                URL("$base/texture-assets/$texture.png")
                                    .openConnection()
                                    .apply {
                                        connectTimeout = 8000
                                        readTimeout = 8000
                                    }
                                    .getInputStream()
                                    .use(BitmapFactory::decodeStream)
                            }
                            .getOrNull()
                image?.let { images["tex:$texture"] = it }
            }
            BalanceFrames.load(context, charts, comparisons, images, base)
            if (onWidgetMarketData != null) {
                val walletSources = JSONObject()
                for (source in charts.mapNotNull(WalletPanelSource::from).distinct()) {
                    try {
                        walletSources.put(source.path, walletData.panelSource(source))
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Keep the fallback state when a source is unavailable.
                    }
                }
                WalletWidgetFrames.load(context, charts, walletSources, images, walletData,
                    whaleLayouts = WhalePanelLayout.usedBy(layout(spec)), balanceComparisons = comparisons)
                val candleJson = JSONObject()
                candles.forEach { (pool, rows) ->
                    candleJson.put(pool, JSONArray(rows.map { JSONArray(it.toList()) }))
                }
                val compareJson = JSONObject()
                comparisons.forEach { (pool, attrs) -> compareJson.put(pool, attrs) }
                onWidgetMarketData(
                    JSONObject().put("candles", candleJson).put("comparisons", compareJson)
                        .put("walletSources", walletSources)
                )
            }
            val renderer =
                PlotRelayMosaicRenderer(
                    candles,
                    comparisons,
                    images,
                    defaultMoodStickers = automaticStickers,
                    locale = LanguageSettings.current(context).locale,
                    cardBackground =
                        if (single) android.graphics.Color.parseColor("#252525") else null,
                )
            renderer
        }

    companion object {
        fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

        fun starter() =
            JSONObject(
                """{"charts":[{"pool":"58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2","metric":"base_token_price_usd","preset":"lava-v1","chartType":"area"},{"pool":"HVNwzt7Pxfu76KHCMQPTLuTCLTm6WnQ1esLv4eizseSv","metric":"volume_interval_usd","preset":"static-v1","chartType":"bars"}]}"""
            )

        // Choose once per blank panel. Each group covers a different market signal.
        internal fun discoveryStarter(
            access: CatalogAccess,
            random: kotlin.random.Random = kotlin.random.Random.Default,
        ): JSONObject {
            val groups = listOf(
                listOf(HOT_POOLS_GRILL, HOT_POOLS_POKER, "hot-pools-toaster-v1", "hot-pools-marquee-v1"),
                listOf(LAUNCHYARD, DEPARTURE_BOARD),
                listOf(BUY_RADAR_SONAR),
                listOf(SECTOR_RACE),
                listOf(RWA_SPREAD),
            ).map { group -> group.filterNot(access::locked) }.filter { it.isNotEmpty() }
            val choices = groups.shuffled(random).map { it.random(random) }.take(2)
            // If only one signal is unlocked, prefer two different designs over a duplicate.
            val ids = if (choices.size == 1) groups.single().shuffled(random).take(2) else choices
            val spec = starter()
            val charts = spec.getJSONArray("charts")
            ids.forEachIndexed { index, id ->
                charts.getJSONObject(index).selectVisualization(id, null)
            }
            return spec
        }

        fun draft(raw: String): JSONObject {
            val text = raw.trim()
            val lower = text.lowercase()
            val volume = listOf("volumen", "24h", "volume").any { lower.contains(it) }
            val liquidity =
                listOf("liquidez", "liquidity", "pool", "tvl").any { lower.contains(it) }
            val preset =
                if (listOf("índigo", "indigo", "morado", "violet").any { lower.contains(it) })
                    "static-v1"
                else "lava-v1"
            val charts = mutableListOf<JSONObject>()
            fun chart(
                pool: String,
                metric: String = "base_token_price_usd",
                style: String = preset,
            ) = JSONObject().put("pool", pool).put("metric", metric).put("preset", style)
            if (lower.contains("bonk"))
                charts.add(chart("HVNwzt7Pxfu76KHCMQPTLuTCLTm6WnQ1esLv4eizseSv"))
            if (lower.contains("jup"))
                charts.add(
                    chart(
                        "EYj9xKw6ZszwpyNibHY7JD5o3QgTVrSdcBp1fMJhrR9o",
                        if (volume) "volume_usd.h24" else "base_token_price_usd",
                    )
                )
            if (lower.contains("wif"))
                charts.add(
                    chart("EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKkirfPm5eyMx", style = "static-v1")
                )
            if (charts.isEmpty() || lower.contains("sol"))
                charts.add(0, chart("58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2"))
            if (liquidity && charts.size < 4)
                charts.add(chart(charts.first().getString("pool"), "reserve_in_usd", "static-v1"))
            else if (volume && charts.none { it.getString("metric") == "volume_usd.h24" })
                charts.add(chart(charts.first().getString("pool"), "volume_usd.h24"))
            return JSONObject()
                .put("title", text.ifBlank { "Solana radar · AI draft" })
                .put("spec", JSONObject().put("charts", JSONArray(charts)))
        }

        fun layout(spec: JSONObject): JSONArray {
            spec.optJSONArray("blocks")?.let { if (it.length() > 0) return it }
            val charts = spec.optJSONArray("charts")?.objects().orEmpty()
            return JSONArray().apply {
                charts.chunked(4).forEach { group ->
                    put(
                        JSONObject()
                            .put("id", UUID.randomUUID().toString())
                            .put(
                                "mode",
                                when (group.size) {
                                    1 -> "full1"
                                    2 -> "row2"
                                    3 -> "bentoLeft3"
                                    else -> "mosaic4"
                                },
                            )
                            .put(
                                "cells",
                                JSONArray().apply {
                                    group.forEach { chart ->
                                        put(
                                            JSONObject()
                                                .put("id", UUID.randomUUID().toString())
                                                .put("span", if (group.size == 1) 2 else 1)
                                                .put("split", "none")
                                                .put("chart", chart)
                                        )
                                    }
                                },
                            )
                    )
                }
            }
        }
    }
}
