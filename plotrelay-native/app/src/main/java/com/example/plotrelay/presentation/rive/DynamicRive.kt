package com.example.plotrelay

import androidx.compose.ui.graphics.asImageBitmap
import java.security.MessageDigest
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal fun String.isDynamicRive() = startsWith("dyn-") || startsWith("seeker-dyn-")
private val dynamicId = Regex("(?:seeker-)?dyn-[a-z0-9-]+-v[1-9][0-9]*")
internal fun validDynamicId(id: String) = id.length <= 64 && dynamicId.matches(id)
private val assetName = Regex("[a-z0-9][a-z0-9-]{1,63}[.]riv")
private val thumbnailName = Regex("visualization-assets/[a-z0-9-]{1,64}[.]png")
private val address = Regex("[1-9A-HJ-NP-Za-km-z]{32,44}")
private val property = Regex("[A-Za-z_][A-Za-z0-9_]{0,63}")

internal fun dynamicSource(id: String, chart: JSONObject): WalletPanelSource? {
    if (!id.availableOnDevice() || id.length > 64 || !dynamicId.matches(id)) return null
    if (id.autoMarket()) return WalletPanelSource("market/rive-v1/$id")
    val mints = chart.optJSONArray("customTokens")?.objects().orEmpty()
        .map { it.optString("mint") }.filter(address::matches).distinct().take(6)
    val mint = mints.firstOrNull() ?: chart.optString("tokenMint")
    if (id == DIP || id == WHAT_IF) {
        val selected = mints.ifEmpty { listOf(mint).filter(address::matches) }.take(if (id == DIP) 6 else 1)
        val query = if (selected.isEmpty()) "" else "?mints=" + PanelRepository.encode(selected.joinToString(","))
        return WalletPanelSource("market/rive-v1/$id$query")
    }
    val pool = chart.optString("pool").takeUnless { id == "dyn-market-heartbeat-v1" && it == mint }.orEmpty()
    val params = listOf("wallet" to chart.optString("portfolioWallet"), "mint" to mint,
        "pool" to pool).filter { address.matches(it.second) }
        .map { (k, v) -> "$k=$v" }
        .plus(if (mints.isNotEmpty()) listOf("mints=" + PanelRepository.encode(mints.joinToString(","))) else emptyList())
        .joinToString("&")
    return WalletPanelSource("market/rive-v1/$id" + if (params.isEmpty()) "" else "?$params")
}

internal data class DynamicAsset(val name: String, val sha: String) {
    init {
        require(assetName.matches(name) && sha.matches(Regex("[0-9a-f]{64}")))
    }
}

internal data class DynamicScene(
    val asset: DynamicAsset,
    val previous: DynamicAsset?,
    val thumbnail: String,
    val layouts: Set<WhalePanelLayout>,
    val recommended: WhalePanelLayout,
    val machine: String,
    val background: Int,
    val motion: String,
    val refreshMs: Long,
    val bindings: JSONObject,
) {
    val sha get() = asset.sha
    fun layout(target: WhalePanelLayout) = if (target in layouts) target else recommended

    companion object {
        fun parse(id: String, data: JSONObject): DynamicScene {
            require(data.getString("id") == id && data.getInt("version") == 1 && !data.optBoolean("disabled"))
            require(validDynamicId(id) && data.optInt("minVersionCode", 1) in 1..BuildConfig.VERSION_CODE)
            val asset = DynamicAsset(data.optString("asset", "$id.riv"), data.getString("sha256"))
            val previous = data.optJSONObject("previous")?.let { DynamicAsset(it.getString("asset"), it.getString("sha256")) }
            val thumbnail = data.optString("thumbnailUrl", "visualization-assets/$id.png")
            require(thumbnailName.matches(thumbnail))
            val sizes = data.optJSONArray("supportedSizes")
            val layouts = if (sizes == null) WhalePanelLayout.entries.toSet() else {
                require(sizes.length() in 1..5)
                (0 until sizes.length()).map { i ->
                    WhalePanelLayout.entries.first { it.artboard == "Card_" + sizes.getString(i) }
                }.toSet()
            }
            val recommended = layouts.first { it.artboard == "Card_" + data.optString("recommendedSize", "4x2") }
            val machine = data.getString("machine")
            val bg = data.getString("background")
            require(machine.isNotBlank() && machine.length <= 96)
            require(bg.matches(Regex("#[0-9a-fA-F]{6}")))
            val motion = data.getString("motion")
            require(motion in setOf("static", "brief", "ambient", "continuous"))
            return DynamicScene(asset, previous, thumbnail, layouts, recommended, machine, android.graphics.Color.parseColor(bg), motion,
                data.optLong("refreshSeconds", 900).coerceIn(60, 86400) * 1000, data.getJSONObject("bindings"))
        }
    }

    suspend fun payload(icons: WalletSessionData, network: Boolean): RiveBindPayload = withContext(Dispatchers.IO) {
        fun <T> fields(name: String, convert: (Any) -> T): Map<String,T> {
            val group = bindings.optJSONObject(name) ?: return emptyMap()
            require(group.length() <= if (name == "images") 8 else 64)
            return group.keys().asSequence().associate { key ->
                require(property.matches(key))
                key to convert(group.get(key))
            }
        }
        val strings = fields("strings") { (it as String).take(256) }.toMutableMap()
        strings.putIfAbsent("clockText", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
        val images = fields("images") { it as String }.mapValues { (key, url) ->
            require(url.isEmpty() || (url.startsWith("https://") && url.length <= 2048))
            loadSlotLogo("", icons, url, strings[key.removeSuffix("Logo")+"Symbol"].orEmpty(), network)
        }
        RiveBindPayload(strings, fields("numbers") { (it as Number).toFloat().also { n -> require(n.isFinite()) } },
            fields("booleans") { it as Boolean }, fields("colors") { (it as Number).toInt() },
            images, fields("enums") { (it as String).take(96) })
    }
}

internal fun ByteArray.matchesRiveDigest(sha: String): Boolean {
    val digest = MessageDigest.getInstance("SHA-256").digest(this)
    return sha.length == 64 && digest.indices.all { i ->
        (digest[i].toInt() and 255) == sha.substring(i*2, i*2+2).toInt(16)
    }
}

private val previewCache = object : android.util.LruCache<String, android.graphics.Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: android.graphics.Bitmap) = value.byteCount
}

internal fun previewUrl(asset: String): String? {
    val origin = BuildConfig.RIVE_ASSETS_BASE_URL.trimEnd('/')
    if (!assetName.matches(asset) || !origin.startsWith("https://")) return null
    return "$origin/previews/" + asset.removeSuffix(".riv") + ".png"
}

internal suspend fun dynamicThumbnail(base: String, path: String, asset: String = "", sha: String = ""): android.graphics.Bitmap? =
    withContext(Dispatchers.IO) {
        if (!thumbnailName.matches(path)) return@withContext null
        val remote = previewUrl(asset)
        val key = if (remote != null && sha.matches(Regex("[a-f0-9]{64}"))) "$remote#$sha" else null
        if (key != null) previewCache.get(key)?.let { return@withContext it }
        fun read(url: String) = runCatching {
            val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 4000
                connection.readTimeout = 4000
                require(connection.responseCode == 200 && connection.contentLength <= 2_097_152)
                val bytes = connection.inputStream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        require(output.size() + count <= 2_097_152)
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                require(bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(
                    byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)))
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                require(bounds.outWidth in 1..2048 && bounds.outHeight in 1..2048)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } finally { connection.disconnect() }
        }.getOrNull()
        remote?.let { read(it) }?.also { if (key != null) previewCache.put(key, it) }
            ?: read(base.trimEnd('/') + "/" + path)
    }

@androidx.compose.runtime.Composable
internal fun DynamicThumbnail(id: String, repository: PanelRepository, modifier: androidx.compose.ui.Modifier,
    path: String = "visualization-assets/$id.png", asset: String = "", sha: String = "") {
    val bitmap = androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, id, path, asset, sha) {
        if (validDynamicId(id)) value = dynamicThumbnail(repository.base, path, asset, sha)
    }.value
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        if (bitmap == null) androidx.compose.material3.Text(tr(R.string.panel_data_error))
        else androidx.compose.foundation.Image(bitmap.asImageBitmap(), null, modifier)
    }
}
