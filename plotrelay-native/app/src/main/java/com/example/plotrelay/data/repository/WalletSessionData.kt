package com.example.plotrelay

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class WalletSessionData(private val repository: PanelRepository) {
    internal val apiBase get() = repository.base
    private class Entry(val json: JSONObject) {
        private val storedAt = android.os.SystemClock.elapsedRealtime()
        private val ttl = if (json.optBoolean("emptyWallet") ||
            listOf("items", "balances", "slots").any { json.optJSONArray(it)?.length() == 0 }
        ) 30_000L else 60_000L

        fun fresh() = json.takeIf { android.os.SystemClock.elapsedRealtime() - storedAt < ttl }
    }

    private val wallets = LruCache<String, Entry>(12)
    private val sources = LruCache<String, Entry>(24)
    private val sourceLock = Mutex()
    // A slow dynamic provider must not queue legacy panels behind it.
    private val dynamicLocks = Array(16) { Mutex() }
    private val candles = LruCache<String, List<DoubleArray>>(72)
    private val icons = LruCache<String, ByteArray>(120)
    private val walletLock = Mutex()
    private val candleLock = Mutex()
    private val iconLock = Mutex()

    fun clear() {
        wallets.evictAll()
        sources.evictAll()
        candles.evictAll()

    }

    suspend fun wallet(address: String): JSONObject = walletLock.withLock {
        val key = "${repository.base}:$address"
        wallets[key]?.fresh() ?: repository.json("market/wallets/${PanelRepository.encode(address)}")
            .getJSONObject("data").getJSONObject("attributes")
            .also { it.getJSONArray("balances") }
            .put("wallet_address", address).also { wallets.put(key, Entry(it)) }
    }

    // Wait for pending writes before invalidating. Keep downloaded icons and Rive files.
    suspend fun invalidateFeed() {
        walletLock.withLock { wallets.evictAll() }
        sourceLock.withLock { sources.evictAll() }
        candleLock.withLock { candles.evictAll() }
    }

    suspend fun panelSource(source: WalletPanelSource): JSONObject {
        val passthrough =
            source.path.endsWith("/pnl") ||
                source.path.endsWith("/pnl-days") ||
                source.path.endsWith("/staking") ||
                source.path.endsWith("/order-flow") ||
                source.path.endsWith("/whale-lake") ||
                source.path.endsWith("/protection") ||
                source.path.endsWith("/xray") ||
                source.path.contains("/rich") ||
                source.path.startsWith("market/tokens/") ||
                source.path.startsWith("market/rive-v1/") ||
                source.path.startsWith("market/news-flash") ||
                source.path.startsWith("market/opportunities?") ||
                source.path.startsWith("market/rwa-vault") ||
                source.path == "market/pools/hot-marquee" ||
                source.path == "market/pools/buy-radar" ||
                source.path == "market/rwas" ||
                source.path == "market/launchyard" ||
                source.path == "market/departure-board" ||
                source.path == "market/sector-race"
        if (!passthrough) {
            return wallet(android.net.Uri.decode(source.path.substringAfterLast('/')))
        }
        if (source.path.startsWith("market/rive-v1/")) {
            val key = "${repository.base}:${source.path}"
            return dynamicLocks[key.hashCode() and 15].withLock {
                sources[key]?.fresh() ?: repository.json(source.path).also { sources.put(key, Entry(it)) }
            }
        }
        return sourceLock.withLock {
            val key = "${repository.base}:${source.path}"
            sources[key]?.fresh() ?: runCatching { repository.json(source.path) }.getOrElse { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                when {
                    source.path.startsWith("market/tokens/whale-lake") ->
                        repository.json(source.path.replaceFirst("market/tokens/whale-lake", "market/tokens/rich"))
                    source.path.endsWith("/whale-lake") ->
                        repository.json(source.path.removeSuffix("/whale-lake") + "/rich")
                    else -> resolvePoolPulseFallback(source.path) ?: throw err
                }
            }.also { sources.put(key, Entry(it)) }
        }
    }

    private suspend fun resolvePoolPulseFallback(path: String): JSONObject? {
        if (!path.startsWith("market/tokens/") || !path.contains("/pulse")) return null
        val target = path.removePrefix("market/tokens/").substringBefore("/pulse")
        if (target.isBlank() || target.startsWith("whale-lake")) return null
        val compare = runCatching { repository.json("market/compare?addresses=$target") }.getOrNull()
            ?: return null
        val baseId = compare.optJSONArray("data")?.optJSONObject(0)
            ?.optJSONObject("relationships")
            ?.optJSONObject("base_token")
            ?.optJSONObject("data")
            ?.optString("id")
            .orEmpty()
        val mint = baseId.removePrefix("solana_")
        if (mint.isBlank() || mint == target) return null
        val suffix = path.substringAfter("/pulse", "")
        return runCatching { repository.json("market/tokens/${PanelRepository.encode(mint)}/pulse$suffix") }.getOrNull()
    }

    suspend fun tokenCandles(mint: String): List<DoubleArray> = candleLock.withLock {
        val key = "${repository.base}:$mint"
        candles[key] ?: repository.marketCandles("market/tokens/${PanelRepository.encode(mint)}/ohlcv")
            .also { if (it.isNotEmpty()) candles.put(key, it) }
    }

    suspend fun icon(asset: JSONObject): ByteArray? {
        val rawUrl = asset.optString("image_url").ifBlank { asset.optString("imageUrl") }
        val url = runCatching { URL(rawUrl) }.getOrNull() ?: return null
        if (url.protocol != "https" || url.host !in setOf("coin-images.coingecko.com", "assets.coingecko.com", "assets.geckoterminal.com")) return null
        val key = url.toExternalForm()
        return iconLock.withLock {
            val bytes = icons[key] ?: withContext(Dispatchers.IO) {
                runCatching {
                    val connection = url.openConnection() as HttpURLConnection
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 4500
                    connection.readTimeout = 4500
                    try {
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(256 * 1024 + 1)
                            var size = 0
                            while (size < buffer.size) {
                                val read = input.read(buffer, size, buffer.size - size)
                                if (read < 0) break
                                size += read
                            }
                            if (size < buffer.size) buffer.copyOf(size) else ByteArray(0)
                        }
                    } finally {
                        connection.disconnect()
                    }
                }.getOrElse { ByteArray(0) }
            }.also { icons.put(key, it) }
            bytes.takeIf { it.isNotEmpty() }
        }
    }
}

@Composable
internal fun WalletTokenIcon(data: WalletSessionData, asset: JSONObject) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, asset.optString("image_url"), data) {
        value = data.icon(asset)?.let { bytes ->
            withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
        }
    }
    val modifier = Modifier.size(28.dp).clip(CircleShape)
    val image = bitmap
    if (image != null) Image(image.asImageBitmap(), null, modifier)
    else androidx.compose.foundation.layout.Box(modifier)
}
