package com.example.plotrelay

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.ensureActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletTokensSheet(
    chart: JSONObject,
    repository: PanelRepository,
    wallet: JSONObject? = null,
    walletAddress: String? = null,
    onSearchResult: ((JSONObject) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (JSONArray?) -> Unit,
) {
    val direct = onSearchResult != null
    val id = chart.optString("visualization")
    val cart = id == CART
    val scenario = id == DIP || id == WHAT_IF
    val positions = id.holdingsFilter()
    val stocks = id.rwaSelector()
    val limit = chart.optString("visualization").tokenLimit().coerceAtLeast(1)
    val initial = remember(chart) {
        chart.optJSONArray("customTokens")?.objects().orEmpty().take(limit)
    }
    var customMode by remember { mutableStateOf(!positions) }
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<JSONObject>()) }
    var topPools by remember { mutableStateOf(emptyList<JSONObject>()) }
    var searching by remember { mutableStateOf(false) }
    var loadedWallet by remember(wallet, walletAddress) { mutableStateOf(wallet) }
    var loadingWallet by remember { mutableStateOf(false) }

    LaunchedEffect(wallet, walletAddress, customMode) {
        if (!direct && !customMode && loadedWallet == null && !walletAddress.isNullOrBlank()) {
            loadingWallet = true
            runCatching { loadedWallet = repository.walletData.wallet(walletAddress) }
            loadingWallet = false
        }
    }

    val walletAssets = remember(loadedWallet) {
        loadedWallet?.optJSONArray("balances")?.objects().orEmpty()
            .filter { it.walletAssetMint() != null }
            .sortedByDescending { it.optDouble("value_usd", 0.0) }
    }

    LaunchedEffect(customMode) {
        if (!positions && customMode && topPools.isEmpty()) {
            runCatching {
                topPools = repository
                    .json(if (stocks) "market/rwa-assets" else "market/pools")
                    .getJSONArray("data")
                    .objects()
            }
        }
    }

    LaunchedEffect(query, customMode) {
        if (positions || stocks) return@LaunchedEffect
        results = emptyList()
        searching = customMode && query.trim().length > 1
        if (customMode && query.trim().length > 1) {
            delay(300)
            searching = true
            runCatching {
                val response = repository
                    .json("market/search?q=${PanelRepository.encode(query.trim())}")
                    .getJSONArray("data")
                    .objects()
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                results = response
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            searching = false
        } else {
            results = emptyList()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(when { stocks -> tr(R.string.select_stock); positions -> tr(R.string.select_positions); direct -> tr(R.string.search_any_token); else -> "Tokens" }, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (cart) Text(tr(R.string.cart_help), fontSize = 13.sp)
            if (!cart && !direct && !positions && walletAddress != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !customMode,
                    onClick = { customMode = false },
                    label = { Text("Mi cartera") },
                )
                FilterChip(
                    selected = customMode,
                    onClick = { customMode = true },
                    label = { Text("Elegir tokens") },
                )
            }
            if (!customMode || positions) {
                Text(
                    tr(when {
                        id == DIP -> R.string.dip_hint
                        id == WHAT_IF -> R.string.what_if_hint
                        positions -> R.string.holdings_help
                        else -> R.string.wallet_use_portfolio
                    }),
                    fontSize = 13.sp,
                    color = Color.Gray,
                )
                if (loadingWallet) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (walletAssets.isEmpty()) {
                    Text(
                        tr(R.string.wallet_empty),
                        fontSize = 13.sp,
                        color = Color.Gray,
                    )
                } else {
                    Text(
                        "Tokens en la cartera (${walletAssets.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    walletAssets.forEach { asset ->
                        val sym = asset.optString("symbol").ifBlank { "?" }
                        val mint = asset.walletAssetMint().orEmpty()
                        val valueUsd = asset.optDouble("value_usd", 0.0)
                        val alreadyAdded = selected.any { it.optString("mint") == mint }
                        if (positions && (!valueUsd.isFinite() || valueUsd <= 0)) return@forEach
                        Surface(
                            onClick = {
                                if (positions && alreadyAdded) {
                                    selected = selected.filterNot { it.optString("mint") == mint }
                                } else if (!alreadyAdded && (limit == 1 || selected.size < limit) && mint.isNotBlank()) {
                                    selected = (if (limit == 1) emptyList() else selected) + JSONObject()
                                        .put("symbol", sym.take(24))
                                        .put("mint", mint)
                                        .put("name", asset.optString("name").ifBlank { sym })
                                        .apply {
                                            val img = asset.optString("image_url")
                                            if (img.startsWith("https://")) put("image_url", img)
                                        }
                                    if (!positions) customMode = true
                                }
                            },
                            tonalElevation = 1.dp,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                WalletTokenIcon(repository.walletData, asset)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(sym + " · " + mint.shortMint(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    val subtitle = if (valueUsd > 0.0) String.format(java.util.Locale.US, "$%,.2f", valueUsd)
                                    else asset.optString("name")
                                    if (subtitle.isNotBlank()) {
                                        Text(subtitle, fontSize = 12.sp, color = Color.Gray)
                                    }
                                }
                                Text(
                                    if (positions && alreadyAdded) "✓" else if (alreadyAdded) "Agregado" else if (limit == 1 && selected.isNotEmpty()) "Cambiar" else if (selected.size >= limit) "Máx. $limit" else "+ Seleccionar",
                                    fontSize = 12.sp,
                                    color = if (alreadyAdded) Color.Gray else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            } else {
                if (!stocks) OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(tr(R.string.token_query_hint)) },
                )
                if (searching) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                val showingSuggestions = query.trim().length <= 1
                val displayList = if (showingSuggestions) topPools.take(6) else results.take(5)
                if (!stocks && showingSuggestions && displayList.isNotEmpty()) {
                    Text(tr(R.string.token_suggestions), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.Gray)
                }
                if ((stocks || !showingSuggestions) && !searching && displayList.isEmpty()) Text(tr(R.string.token_no_data))
                displayList.forEach { pool ->
                    val attrs = pool.optJSONObject("attributes") ?: JSONObject()
                    val name = attrs.optString("name").ifBlank { pool.optString("id") }
                    val symbol = name.substringBefore("/").trim().ifBlank { name }
                    val address = pool.baseMint().orEmpty()
                    if (!isValidSolanaAddress(address)) return@forEach
                    if (cart && address == USDC_MINT) return@forEach
                    val imageUrl = attrs.optString("image_url")
                        .ifBlank { attrs.optString("base_token_image_url") }
                    val alreadyAdded = selected.any {
                        it.optString("mint") == address
                    }
                    Surface(
                        onClick = {
                            if (onSearchResult != null) onSearchResult(pool)
                            else if (!alreadyAdded && (limit == 1 || selected.size < limit)) {
                                selected = (if (limit == 1) emptyList() else selected) + JSONObject()
                                    .put("symbol", symbol.take(24))
                                    .put("mint", address)
                                    .put("name", name.take(200))
                                    .apply { if (imageUrl.startsWith("https://")) put("image_url", imageUrl) }
                            }
                        },
                        tonalElevation = 1.dp,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(symbol, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(name + " · " + address.shortMint(), fontSize = 12.sp, color = Color.Gray)
                            }
                            Text(
                                if (direct) tr(R.string.token_select) else if (alreadyAdded) "Agregado" else if (limit == 1 && selected.isNotEmpty()) "Cambiar" else if (selected.size >= limit) "Máx. $limit" else "+ Agregar",
                                fontSize = 12.sp,
                                color = if (alreadyAdded) Color.Gray else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
            if (!direct && (positions || customMode) && selected.isNotEmpty()) {
                Text("Seleccionados (${selected.size}/$limit)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                selected.forEachIndexed { index, item ->
                    val sym = item.optString("symbol")
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${index + 1}. $sym · " + item.optString("mint").shortMint(),
                            modifier = Modifier.weight(1f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    val mutable = selected.toMutableList()
                                    val tmp = mutable[index - 1]
                                    mutable[index - 1] = mutable[index]
                                    mutable[index] = tmp
                                    selected = mutable
                                }
                            },
                            enabled = index > 0,
                        ) {
                            Icon(Icons.Outlined.ArrowUpward, contentDescription = "Subir")
                        }
                        IconButton(
                            onClick = {
                                if (index < selected.lastIndex) {
                                    val mutable = selected.toMutableList()
                                    val tmp = mutable[index + 1]
                                    mutable[index + 1] = mutable[index]
                                    mutable[index] = tmp
                                    selected = mutable
                                }
                            },
                            enabled = index < selected.lastIndex,
                        ) {
                            Icon(Icons.Outlined.ArrowDownward, contentDescription = "Bajar")
                        }
                        IconButton(onClick = {
                            selected = selected.filterIndexed { i, _ -> i != index }
                        }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Quitar")
                        }
                    }
                    if (cart) CartFields(item) { edited ->
                        selected = selected.toMutableList().also { it[index] = edited }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) }
                Spacer(Modifier.width(8.dp))
                if (!direct) Button(enabled = if (cart) selected.isNotEmpty() && selected.all { it.cartValid() } else if (scenario) customMode && selected.isNotEmpty() else positions || !customMode || selected.isNotEmpty(), onClick = {
                    val out = if ((positions || customMode) && selected.isNotEmpty()) {
                        JSONArray().apply { selected.forEach { put(it) } }
                    } else null
                    onSave(out)
                }) {
                    Text("Guardar")
                }
            }
        }
    }
}
