package com.example.plotrelay

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditChartSheet(
    cell: JSONObject,
    editField: String,
    changeCell: ((JSONObject) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onCatalog: (String) -> Unit,
    onSplit: (String) -> Unit,
    onWallet: (() -> Unit)? = null,
    onTokens: (() -> Unit)? = null,
) {
    var showStickerPosition by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp)
                .navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(tr(R.string.edit_chart), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            val chart = cell.getJSONObject(editField)
            if (onWallet != null) TextButton(onClick = onWallet) {
                val isPortfolio = chart.optString("visualization").acceptsWalletSource()
                val source = if (isPortfolio) chart.optString("portfolioWallet").takeIf(String::isNotEmpty)
                    ?.let { it.take(6) + "…" + it.takeLast(6) }.orEmpty()
                else chart.optString("tokenSymbol")
                val walletLabel = if (isPortfolio) R.string.wallet_use_portfolio else R.string.wallet_choose_asset
                Text(listOf(tr(walletLabel), source).filter { it.isNotBlank() }.joinToString(" · "))
            }
            val activeViz = chart.optString("visualization", "classic")
            if (activeViz == DIP || activeViz == WHAT_IF) {
                Text(tr(if (activeViz == DIP) R.string.dip_hint else R.string.what_if_hint), color = Ink, fontSize = 12.sp)
                if (activeViz == DIP && chart.has("customTokens")) {
                    TextButton(onClick = { changeCell { it.getJSONObject(editField).resetSelection() } }) {
                        Text(tr(R.string.dip_auto))
                    }
                }
            }
            if (activeViz == CART && onTokens != null) {
                TextButton(onClick = onTokens) { Text(tr(R.string.cart_edit, chart.cartItems().size)) }
            } else if (onTokens != null && activeViz.tokenLimit() == 0) {
                TextButton(onClick = onTokens) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr(if (activeViz.rwaSelector()) R.string.select_stock else R.string.search_any_token))
                }
            } else if (onTokens != null && activeViz.acceptsWalletSource()) {
                val customCount = chart.optJSONArray("customTokens")?.length() ?: 0
                val tokensSummary = if (customCount > 0) {
                    plural(R.plurals.editor_selected_tokens, customCount)
                } else tr(R.string.editor_my_wallet)
                TextButton(onClick = onTokens) {
                    Text(when {
                        activeViz.holdingsFilter() -> tr(R.string.select_positions)
                        customCount == 0 -> tr(R.string.search_any_token)
                        else -> tr(R.string.editor_token_summary, tokensSummary)
                    })
                }
            }
            if (activeViz.discoveryOnly()) {
                val explanation = when (activeViz) {
                    HARBOR -> R.string.harbor_hint
                    BAKERY -> R.string.bakery_hint
                    RWA_SPREAD -> R.string.discover_spreads
                    LAUNCHYARD, DEPARTURE_BOARD -> R.string.discover_launches
                    SECTOR_RACE -> R.string.discover_sectors
                    BUY_RADAR_SONAR, SEEKER_LIGHTHOUSE -> R.string.discover_pressure
                    else -> R.string.discover_hot
                }
                Text(tr(explanation), color = Ink)
            }
            if (activeViz.isBlank() || activeViz == "classic") Picker(
                if (chart.has("tokenMint")) listOf("base_token_price_usd") else metrics.keys.toList(),
                chart.optString("metric"),
                { metrics[it]?.let { id -> tr(id) } ?: it },
                Modifier.fillMaxWidth(),
            ) { value ->
                changeCell {
                    it.getJSONObject(editField).put("metric", value)
                    if (value != "transactions.h24")
                        it.getJSONObject(editField).remove("visualization")
                    if (value == "volume_interval_usd")
                        it.getJSONObject(editField).put("chartType", "bars")
                }
            }
            if (activeViz.isPriceTarget()) {
                val currentTarget = chart.optDouble("targetPct", 10.0)
                val currentDays = chart.optInt("targetDays", 7)
                Text(
                    tr(R.string.editor_target_pct),
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink,
                )
                for (direction in listOf(1, -1)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 25, 50).forEach { step ->
                            val pct = step * direction
                            FilterChip(
                                selected = currentTarget == pct.toDouble(),
                                onClick = { changeCell { it.getJSONObject(editField).put("targetPct", pct) } },
                                label = { Text((if (pct > 0) "+" else "") + "$pct%") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                if (chart.hasTargetEntry()) {
                    val entry = chart.getDouble("entryPriceUsd")
                    Text(tr(R.string.target_prices, formatPriceCompact(entry),
                        formatPriceCompact(entry * (1 + currentTarget / 100))), color = Ink, fontSize = 13.sp)
                }
                Text(
                    tr(R.string.editor_timeframe),
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 3, 7, 14).forEach { days ->
                        FilterChip(
                            selected = currentDays == days,
                            onClick = {
                                changeCell { cell ->
                                    cell.getJSONObject(editField).apply {
                                        put("targetDays", days)
                                        if (hasTargetEntry()) put("createdAtMs", System.currentTimeMillis())
                                    }
                                }
                            },
                            label = { Text(tr(R.string.editor_days_short, days)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (activeViz == "classic") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    for ((type, label, icon) in listOf(
                        Triple("line", R.string.mosaic_type_line, Icons.Outlined.ShowChart),
                        Triple("area", R.string.mosaic_type_area, Icons.Outlined.AreaChart),
                        Triple("bars", R.string.mosaic_type_bars, Icons.Outlined.BarChart),
                    )) {
                        FilledTonalIconToggleButton(
                            checked = chart.optString("chartType", "area") == type,
                            onCheckedChange = {
                                changeCell { cell -> cell.getJSONObject(editField).put("chartType", type) }
                            },
                        ) {
                            Icon(icon, tr(label))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Picker(
                    listOf("plain", "leaf", "crystal", "pearl", "stitch"),
                    chart.optString("texture", "plain"),
                    {
                        when (it) {
                            "plain" -> tr(R.string.texture_plain)
                            "leaf" -> tr(R.string.texture_leaf)
                            "crystal" -> tr(R.string.texture_crystal)
                            "pearl" -> tr(R.string.texture_pearl)
                            else -> tr(R.string.texture_stitch)
                        }
                    },
                    Modifier.weight(1f),
                ) { value ->
                    changeCell { it.getJSONObject(editField).put("texture", value) }
                }
                Picker(
                    linePalettes.keys.toList(),
                    linePalettes.entries
                        .firstOrNull {
                            JSONArray(it.value).toString() ==
                                chart.optJSONArray("colors")?.toString()
                        }
                        ?.key ?: "palette",
                    { paletteName(it) },
                    Modifier.weight(1f),
                ) { name ->
                    changeCell {
                        it.getJSONObject(editField)
                            .put("colors", JSONArray(linePalettes.getValue(name)))
                    }
                }
                Picker(
                    listOf("2", "4", "6", "8"),
                    "width",
                    { if (it == "width") tr(R.string.line_width) else "$it px" },
                    Modifier.weight(1f),
                ) { value ->
                    changeCell {
                        it.getJSONObject(editField).put("lineWidth", value.toInt())
                    }
                }
            }
            TextButton(
                onClick = { onCatalog("visualizations") },
                modifier = Modifier.align(Alignment.CenterHorizontally).height(48.dp),
            ) {
                Icon(Icons.Outlined.AutoGraph, null, Modifier.size(17.dp), tint = Ink)
                Text(tr(R.string.visualizations_catalog), color = Ink, fontSize = 14.sp)
            }
            TextButton(
                onClick = { onCatalog("textures") },
                modifier = Modifier.align(Alignment.CenterHorizontally).height(40.dp),
            ) {
                Icon(Icons.Outlined.Texture, null, Modifier.size(17.dp), tint = Ink)
                Text(tr(R.string.textures_catalog), color = Ink, fontSize = 14.sp)
            }
            TextButton(
                onClick = { onCatalog("stickers") },
                modifier = Modifier.align(Alignment.CenterHorizontally).height(40.dp),
            ) {
                Icon(Icons.Outlined.StickyNote2, null, Modifier.size(17.dp), tint = Ink)
                Text(tr(R.string.stickers_catalog), color = Ink, fontSize = 14.sp)
            }
            TextButton(
                onClick = { onCatalog("chart-effects") },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(17.dp), tint = Ink)
                Text(tr(R.string.chart_effects), color = Ink, fontSize = 14.sp)
            }
            if (chart.has("effects"))
                TextButton(
                    onClick = {
                        changeCell { it.getJSONObject(editField).remove("effects") }
                    }
                ) {
                    Text(tr(R.string.remove_effects))
                }
            if (!cell.has("miniChart"))
                listOf(
                        "vertical" to tr(R.string.split_vertical),
                        "horizontal" to tr(R.string.split_horizontal),
                    )
                    .forEach { (axis, label) ->
                        TextButton(
                            onClick = { onSplit(axis) },
                            modifier =
                                Modifier.align(Alignment.CenterHorizontally)
                                    .height(40.dp)
                                    .height(40.dp),
                        ) {
                            Text(label, color = Ink, fontSize = 14.sp)
                        }
                    }
            if (cell.has("miniChart")) {
                Text(tr(R.string.split_orientation), fontSize = 12.sp)
                Row {
                    listOf(
                            "vertical" to tr(R.string.vertical),
                            "horizontal" to tr(R.string.horizontal),
                        )
                        .forEach { (axis, label) ->
                            TextButton(onClick = { changeCell { it.put("split", axis) } }) {
                                Text(label)
                            }
                        }
                }
                Slider(
                    cell.optInt("splitRatio", 50).toFloat(),
                    { ratio -> changeCell { it.put("splitRatio", ratio.toInt()) } },
                    valueRange = 25f..75f,
                )
            }
            if (cell.has("miniChart"))
                TextButton(
                    onClick = {
                        changeCell {
                            it.remove("miniChart")
                            it.put("split", "none")
                        }
                        onDismiss()
                    }
                ) {
                    Text(tr(R.string.remove_split))
                }
            TextButton(
                onClick = { changeCell { it.getJSONObject(editField).remove("stickers") } }
            ) {
                Text(tr(R.string.random_stickers))
            }
            if ((chart.optJSONArray("stickers")?.length() ?: 0) > 0)
                TextButton(
                    onClick = {
                        changeCell {
                            it.getJSONObject(editField).put("stickers", JSONArray())
                        }
                    }
                ) {
                    Text(tr(R.string.remove_stickers))
                }
            if (chart.has("textureId"))
                TextButton(
                    onClick = {
                        changeCell {
                            it.getJSONObject(editField).remove("textureId")
                            it.getJSONObject(editField).remove("textureMode")
                        }
                    }
                ) {
                    Text(tr(R.string.remove_texture))
                }
            if ((chart.optJSONArray("stickers")?.length() ?: 0) > 0)
                TextButton(onClick = { showStickerPosition = !showStickerPosition }) {
                    Text(tr(R.string.sticker_position))
                }
            if (
                showStickerPosition && (chart.optJSONArray("stickers")?.length() ?: 0) > 0
            ) {
                val stickerIndex = chart.getJSONArray("stickers").length() - 1
                val sticker = chart.getJSONArray("stickers").getJSONObject(stickerIndex)
                Text(tr(R.string.sticker_position), fontSize = 12.sp)
                Picker(
                    listOf("free", "high", "low", "latest"),
                    sticker.optString("anchor", "free"),
                    { anchorLabel(it) },
                ) { anchor ->
                    changeCell {
                        it.getJSONObject(editField)
                            .getJSONArray("stickers")
                            .getJSONObject(stickerIndex)
                            .put("anchor", anchor)
                    }
                }
                Text(tr(R.string.sticker_size), fontSize = 12.sp)
                Slider(
                    sticker.optDouble("scale", 1.0).toFloat(),
                    { size ->
                        changeCell {
                            it.getJSONObject(editField)
                                .getJSONArray("stickers")
                                .getJSONObject(stickerIndex)
                                .put("scale", size.toDouble())
                        }
                    },
                    valueRange = .5f..3f,
                )
                Slider(
                    sticker.optDouble("x", .8).toFloat(),
                    { value ->
                        changeCell {
                            it.getJSONObject(editField)
                                .getJSONArray("stickers")
                                .getJSONObject(stickerIndex)
                                .put("anchor", "free")
                                .put("x", value.toDouble())
                        }
                    },
                    valueRange = 0f..1f,
                )
                Slider(
                    sticker.optDouble("y", .25).toFloat(),
                    { value ->
                        changeCell {
                            it.getJSONObject(editField)
                                .getJSONArray("stickers")
                                .getJSONObject(stickerIndex)
                                .put("anchor", "free")
                                .put("y", value.toDouble())
                        }
                    },
                    valueRange = 0f..1f,
                )
            }
            Row(
                Modifier.fillMaxWidth().height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.ChevronLeft, tr(R.string.close))
                }
                Text(tr(R.string.reuse_panel), Modifier.weight(1f), fontSize = 14.sp)
                FilledIconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Ink),
                ) {
                    Icon(Icons.Outlined.Check, tr(R.string.apply), tint = Color.White)
                }
            }
        }
    }
}
