package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import app.rive.Artboard
import app.rive.RiveFile
import app.rive.RiveFileSource
import app.rive.SoftwareRenderBuffer
import app.rive.StateMachine
import app.rive.ViewModelInstance
import app.rive.ViewModelSource
import app.rive.core.CommandQueue
import java.io.File
import java.io.FileOutputStream
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogSheet(
    kind: String,
    repository: PanelRepository,
    onDismiss: () -> Unit,
    onSelect: (JSONObject) -> Unit,
) {
    var rows by remember { mutableStateOf(emptyList<JSONObject>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var category by remember { mutableStateOf("all") }
    LaunchedEffect(kind) {
        runCatching { rows = repository.catalog(kind) }.onFailure { error = it.message }
        loading = false
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(
            Modifier.padding(20.dp)
                .heightIn(max = 500.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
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
                    "all" to "Todo",
                    "portfolio" to "Portafolio",
                    "pnl" to "PnL",
                    "order_flow" to "Order Flow",
                    "rwa" to "RWA",
                    "security" to "Seguridad",
                    "token_pulse" to "Pulso",
                    "discovery" to "Pools",
                    "news" to "Noticias",
                    "clock" to "Reloj",
                    "chart" to "Clásico",
                )
                Row(
                    Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    vizFilters.forEach { (key, label) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(label) },
                        )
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
            val filtered =
                rows.filter { item ->
                    category == "all" ||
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
            if (loading) Text(tr(R.string.catalog_loading), Modifier.padding(vertical = 16.dp))
            else if (filtered.isEmpty() && error == null) Text(tr(R.string.catalog_empty))
            val columns = if (kind == "visualizations") 2 else 3
            filtered.chunked(columns).forEach { group ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    group.forEach { item ->
                        Surface(
                            onClick = { onSelect(item) },
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF4F0FC),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                Modifier.padding(if (kind == "visualizations") 10.dp else 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CatalogImage(item, repository, kind)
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
    val bitmap by
        produceState<Bitmap?>(null, itemId) {
            value =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                            val assetName =
                                item
                                    .optString(
                                        if (kind == "visualizations") "thumbnailUrl" else "assetUrl"
                                    )
                                    .substringAfterLast('/')
                                    .ifBlank { "$itemId.png" }
                            val bundled =
                                runCatching {
                                        context.assets
                                            .open(assetName)
                                            .use(BitmapFactory::decodeStream)
                                    }
                                    .getOrNull()
                            bundled
                                ?: runCatching {
                                        java.net
                                            .URL(
                                                java.net.URL(repository.base.trimEnd('/') + "/"),
                                                item.getString("thumbnailUrl"),
                                            )
                                            .openConnection()
                                            .apply {
                                                connectTimeout = 8000
                                                readTimeout = 8000
                                            }
                                            .getInputStream()
                                            .use(BitmapFactory::decodeStream)
                                    }
                                    .getOrNull()
                                ?: if (kind == "visualizations" && item.optString("engine") == "rive") {
                                    renderCatalogRiveThumbnail(context, itemId)
                                } else null
                        }
                        .getOrNull()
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
            contentScale = if (kind == "visualizations") androidx.compose.ui.layout.ContentScale.Crop else androidx.compose.ui.layout.ContentScale.Fit,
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

@Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
private suspend fun renderCatalogRiveThumbnail(context: android.content.Context, id: String): Bitmap? {
    val cacheDir = File(context.cacheDir, "catalog_thumbs").apply { mkdirs() }
    val cachedFile = File(cacheDir, "$id.png")
    if (cachedFile.exists() && cachedFile.length() > 0L) {
        BitmapFactory.decodeFile(cachedFile.absolutePath)?.let { return it }
    }
    val bytes = RiveAssets.load(context, id) ?: return null
    val rendered =
        withTimeout(4_000) {
            val worker = CommandQueue()
            try {
                RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                    val artboard =
                        runCatching { Artboard.create(file, "Card_2x1") }.getOrNull()
                            ?: runCatching { Artboard.create(file, "Card_4x2") }.getOrNull()
                            ?: Artboard.create(file)
                    artboard.use { ab ->
                        StateMachine.create(ab).use { sm ->
                            runCatching {
                                ViewModelInstance.create(
                                    file,
                                    ViewModelSource.DefaultForArtboard(ab).defaultInstance(),
                                )
                            }.getOrNull()?.use { model ->
                                sm.bindViewModels(model, emptyMap())
                            }
                            sm.advance(0.milliseconds)
                            val w = 440
                            val h = 235
                            SoftwareRenderBuffer(w, h, worker).use { buffer ->
                                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                                    buffer.renderInto(it, ab, sm)
                                }
                            }
                        }
                    }
                }
            } finally {
                worker.release("catalog thumb")
            }
        }
    runCatching {
        FileOutputStream(cachedFile).use { rendered.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
    return rendered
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
