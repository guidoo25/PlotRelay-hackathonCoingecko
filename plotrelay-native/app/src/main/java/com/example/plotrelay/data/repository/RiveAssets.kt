package com.example.plotrelay

import android.content.Context
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object RiveAssets {
    private const val maxBytes = 16 * 1024 * 1024
    private const val cacheDurationMs = 15 * 60 * 1000L
    private const val retryDelayMs = 60 * 1000L
    private val ids = Regex("[a-z0-9][a-z0-9-]{1,63}")
    private val origin = BuildConfig.RIVE_ASSETS_BASE_URL
    private val cacheDirectory by lazy {
        MessageDigest.getInstance("SHA-256").digest(origin.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val failedAt = ConcurrentHashMap<String, Long>()

    suspend fun load(context: Context, id: String): ByteArray? = withContext(Dispatchers.IO) {
        CatalogPermissions.initialize(context)
        if (CatalogPermissions.current.locked(id)) return@withContext null
        val assetId = if (id == PNL_SMOKE_TABLE_WEEKLY) PNL_SMOKE_TABLE else id
        if (id.isDynamicRive() || !id.availableOnDevice() || !ids.matches(id)) return@withContext null
        if (origin.isEmpty()) return@withContext bundled(context, assetId)

        // The recomposed portfolio cards have an extended ViewModel contract.
        // A separate object key keeps older APKs on the artboards they were built for.
        val objectId = if (assetId in recomposedMosaicRives) "$assetId-mosaic-v2" else assetId
        locks.getOrPut(assetId, ::Mutex).withLock {
            val cache = AtomicFile(File(context.cacheDir, "rive/$cacheDirectory/$objectId.riv"))
            val now = System.currentTimeMillis()
            val cached = try {
                cache.openRead().use { it.readRive() }
            } catch (_: IOException) {
                null
            }
            if (cached != null && now - cache.baseFile.lastModified() in 0 until cacheDurationMs) {
                return@withLock cached
            }
            val recentFailure = failedAt[assetId]?.let { now - it in 0 until retryDelayMs } == true
            if (!recentFailure) {
                val remote = fetch(objectId)
                if (remote != null) {
                    failedAt.remove(assetId)
                    cache.save(remote)
                    return@withLock remote
                }
                failedAt[assetId] = System.currentTimeMillis()
            }
            cached ?: bundled(context, assetId)
        }
    }

    // Content-addressed files preserve the previous verified revision across upgrades.
    suspend fun verified(context: Context, id: String, asset: DynamicAsset): ByteArray? =
        withContext(Dispatchers.IO) {
            CatalogPermissions.initialize(context)
            if (CatalogPermissions.current.locked(id)) return@withContext null
            if (!validDynamicId(id) || !id.availableOnDevice() || origin.isEmpty()) return@withContext null
            locks.getOrPut(id, ::Mutex).withLock {
                val directory = File(context.cacheDir, "rive/$cacheDirectory")
                val cache = AtomicFile(File(directory, "$id-${asset.sha}.riv"))
                fun read(file: AtomicFile) = try {
                    file.openRead().use { it.readRive() }?.takeIf { it.matchesRiveDigest(asset.sha) }
                } catch (_: IOException) { null }
                read(cache) ?: (read(AtomicFile(File(directory, "$id.riv")))
                    ?: fetch(asset.name.removeSuffix(".riv"))?.takeIf { it.matchesRiveDigest(asset.sha) })
                    ?.also { cache.save(it) }
            }
        }

    private fun fetch(id: String): ByteArray? {
        val connection = URL("$origin/$id.riv").openConnection() as HttpURLConnection
        return try {
            connection.instanceFollowRedirects = false
            val access = CatalogPermissions.current
            if (access.owned) connection.setRequestProperty("X-PlotRelay-Pass", access.ticket)
            connection.connectTimeout = 6000
            connection.readTimeout = 10000
            if (BuildConfig.RIVE_ASSETS_CLIENT_TOKEN.isNotEmpty()) {
                connection.setRequestProperty("X-PlotRelay-Client", BuildConfig.RIVE_ASSETS_CLIENT_TOKEN)
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK ||
                connection.contentLength > maxBytes) return null
            connection.inputStream.use { it.readRive() }
        } catch (_: IOException) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun bundled(context: Context, id: String) = try {
        context.assets.open("$id.riv").use { it.readRive() }
    } catch (_: IOException) {
        null
    }

    private fun AtomicFile.save(bytes: ByteArray) {
        val output = try {
            startWrite()
        } catch (_: IOException) {
            return
        }
        try {
            output.write(bytes)
            finishWrite(output)
        } catch (_: IOException) {
            failWrite(output)
        }
    }

    private fun InputStream.readRive(): ByteArray? {
        val header = ByteArray(4)
        var offset = 0
        while (offset < header.size) {
            val count = read(header, offset, header.size - offset)
            if (count == -1) return null
            offset += count
        }
        if (!header.contentEquals(byteArrayOf(0x52, 0x49, 0x56, 0x45))) return null
        val result = ByteArrayOutputStream().apply { write(header) }
        val buffer = ByteArray(8192)
        while (true) {
            val count = read(buffer)
            if (count == -1) return result.toByteArray()
            if (result.size() + count > maxBytes) return null
            result.write(buffer, 0, count)
        }
    }
}
