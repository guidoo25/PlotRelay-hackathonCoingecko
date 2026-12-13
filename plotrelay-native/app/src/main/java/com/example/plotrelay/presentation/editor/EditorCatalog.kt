package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogSheet(
    kind: String,
    repository: PanelRepository,
    onDismiss: () -> Unit,
    onSelect: (JSONObject) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showPass by remember { mutableStateOf(false) }
    val access = CatalogPermissions.current
    if (showPass && !access.owned && access.ids.isNotEmpty()) {
        CatalogPassDialog(repository) { showPass = false }
    }
    LaunchedEffect(kind, repository) {
        if (kind == "visualizations") CatalogPermissions.refresh(context, repository)
    }
    var rows by remember { mutableStateOf(emptyList<JSONObject>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var category by remember { mutableStateOf("all") }
    LaunchedEffect(kind) {
        runCatching { rows = repository.catalog(kind) }.onFailure { error = it.message }
        loading = false
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        LazyColumn(
            Modifier.padding(20.dp)
                .heightIn(max = 500.dp)
                .navigationBarsPadding()
        ) {
            item {
                Text(
                    when (kind) {
                        "textures" -> tr(R.string.textures)
                        "chart-effects" -> tr(R.string.chart_effects)
                        "visualizations" -> tr(R.string.visualizations_catalog)
                        else -> tr(R.string.stickers)
                    },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                error?.let { Text(it) }
                if (kind == "visualizations") {
                    val vizFilters = listOf(
                        "all" to R.string.visualization_filter_all,
                        "seeker" to R.string.visualization_filter_seeker,
                        "portfolio" to R.string.visualization_filter_portfolio,
                        "pnl" to R.string.visualization_filter_pnl,
                        "order_flow" to R.string.visualization_filter_order_flow,
                        "rwa" to R.string.visualization_filter_rwa,
                        "security" to R.string.visualization_filter_security,
                        "token_pulse" to R.string.visualization_filter_token_pulse,
                        "discovery" to R.string.visualization_filter_discovery,
                        "liquidity" to R.string.visualization_filter_liquidity,
                        "market" to R.string.visualization_filter_market,
                        "news" to R.string.visualization_filter_news,
                        "clock" to R.string.visualization_filter_clock,
                        "chart" to R.string.visualization_filter_chart,
                    )
                    Row(
                        Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        vizFilters.forEach { (key, labelRes) ->
                            FilterChip(
                                selected = category == key,
                                onClick = { category = key },
                                label = { Text(tr(labelRes)) },
                            )
                        }
                        rows.map { it.optString("collection") }.filter { it.isNotBlank() }.distinct().forEach { name ->
                            FilterChip(selected = category == "collection:$name",
                                onClick = { category = "collection:$name" }, label = { Text(name) })
                        }
                    }
                } else if (kind == "stickers")
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("all", "bullish", "bearish", "people", "effects").forEach { key ->
                            FilterChip(
                                selected = category == key,
                                onClick = { category = key },
                                label = { Text(categoryLabel(key)) },
                            )
                        }
                    }
            }
            val filtered =
                rows.filter { item ->
                    category == "all" || category == "collection:" + item.optString("collection") ||
                        (category == "seeker" && item.optString("id").startsWith("seeker-")) ||
                        item.optString("category") == category ||
                        item.optJSONArray("moods")?.let { moods ->
                            (0 until moods.length()).any { moods.optString(it) == category }
                        } == true ||
                        (category == "people" &&
                            item.optString("id") in
                                listOf(
                                    "ronnie-coleman-v1",
                                    "trump-v1",
                                    "jensen-huang-v1",
                                    "luka-doncic-v1",
                                    "biden-v1",
                                ))
                }
            if (loading) {
                item { Text(tr(R.string.catalog_loading), Modifier.padding(vertical = 16.dp)) }
            } else if (filtered.isEmpty() && error == null) {
                item { Text(tr(R.string.catalog_empty)) }
            }
            val columns = if (kind == "visualizations") 2 else 3
            items(filtered.chunked(columns)) { group ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    group.forEach { item ->
                        val id = item.optString("id")
                        val locked = kind == "visualizations" && !id.availableOnDevice()
                        val premium = kind == "visualizations" && access.locked(id)
                        Surface(
                            enabled = !locked,
                            onClick = { if (premium) showPass = true else if (!locked) onSelect(item) },
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF4F0FC),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                Modifier.padding(if (kind == "visualizations") 10.dp else 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (locked) SeekerLockedPreview(id, Modifier.fillMaxWidth().height(116.dp), repository, item.optString("thumbnailUrl"), item.optString("asset"), item.optString("sha256"))
                                else CatalogImage(item, repository, kind)
                                if (premium && !locked) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Lock, null, Modifier.size(14.dp), tint = Color(0xFF563591))
                                        Text(" Premium · " + access.price, fontSize = 11.sp, color = Color(0xFF563591))
                                    }
                                }
                                Text(
                                    catalogLabel(item),
                                    fontSize = if (kind == "visualizations") 12.sp else 10.sp,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun CatalogImage(item: JSONObject, repository: PanelRepository, kind: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val itemId = item.optString("id")
    val thumbnailUrl = item.optString("thumbnailUrl")
    val bundledUrl = if (kind == "visualizations") thumbnailUrl else item.optString("assetUrl")
    val bitmap by produceState<Bitmap?>(null, itemId, bundledUrl, thumbnailUrl, item.optString("asset"), item.optString("sha256")) {
        if (kind == "visualizations" && itemId.isDynamicRive()) {
            value = dynamicThumbnail(repository.base, thumbnailUrl, item.optString("asset"), item.optString("sha256"))
            return@produceState
        }
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val assetName = bundledUrl.substringAfterLast('/').ifBlank { "$itemId.png" }
            val bundled = runCatching {
                context.assets.open(assetName).use(BitmapFactory::decodeStream)
            }.getOrNull()
            bundled ?: runCatching {
                val cacheName = "$itemId.png"
                val cached = if (kind == "visualizations" && File(cacheName).name == cacheName) {
                    BitmapFactory.decodeFile(File(context.cacheDir, "catalog_thumbs/$cacheName").path)
                } else null

                cached ?: thumbnailUrl.takeIf { it.isNotBlank() }?.let { path ->
                    java.net.URL(java.net.URL(repository.base.trimEnd('/') + "/"), path)
                        .openConnection()
                        .apply {
                            connectTimeout = 8000
                            readTimeout = 8000
                        }
                        .getInputStream()
                        .use(BitmapFactory::decodeStream)
                }
            }.getOrNull()
        }
    }
    val image = bitmap
    if (image != null) {
        Image(
            image.asImageBitmap(),
            item.optString("label"),
            modifier = if (kind == "visualizations") {
                Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(10.dp))
            } else {
                Modifier.size(70.dp)
            },
            contentScale = if (kind == "visualizations" && !itemId.isDynamicRive()) androidx.compose.ui.layout.ContentScale.Crop else androidx.compose.ui.layout.ContentScale.Fit,
        )
    } else if (kind == "visualizations") {
        Box(
            Modifier.fillMaxWidth()
                .height(116.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(riveBackgroundColor(item.optString("id"))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.AutoGraph,
                contentDescription = item.optString("label"),
                tint = Lime,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
internal fun catalogLabel(item: JSONObject): String {
    val resource =
        when (item.optString("id")) {
            "flame-v1" -> R.string.asset_fire
            "orbit-v1" -> R.string.asset_orbit
            "cobweb-v1" -> R.string.asset_cobweb
            "rocket-v1" -> R.string.asset_rocket
            "money-bag-v1" -> R.string.asset_money
            "chart-up-v1" -> R.string.asset_bullish
            "chart-down-v1" -> R.string.asset_bearish
            "diamond-v1" -> R.string.asset_diamond
            "wall-street-bull-v1" -> R.string.asset_bull
            "wood-v1" -> R.string.asset_wood
            "leaf-v1" -> R.string.texture_leaf
            "lava-v1" -> R.string.palette_lava
            else -> null
        }
    return resource?.let { tr(it) }
        ?: if (LocalAppLanguage.current == AppLanguage.English)
            item.optString("labelEn", item.optString("label", item.optString("id")))
        else item.optString("label", item.optString("id"))
}

@Composable
internal fun categoryLabel(key: String) =
    tr(
        when (key) {
            "bullish" -> R.string.catalog_bullish
            "bearish" -> R.string.catalog_bearish
            "people" -> R.string.catalog_people
            "effects" -> R.string.catalog_effects
            else -> R.string.catalog_all
        }
    )
