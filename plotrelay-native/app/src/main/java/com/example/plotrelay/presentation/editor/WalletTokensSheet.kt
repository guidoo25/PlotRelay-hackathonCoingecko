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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletTokensSheet(
    chart: JSONObject,
    repository: PanelRepository,
    wallet: JSONObject? = null,
    walletAddress: String? = null,
    onDismiss: () -> Unit,
    onSave: (JSONArray?) -> Unit,
) {
    val limit = if (chart.optString("visualization").isDynamicRive()) 6 else 12
    val initial = remember(chart) {
        chart.optJSONArray("customTokens")?.objects().orEmpty().take(limit)
    }
    var customMode by remember { mutableStateOf(initial.isNotEmpty()) }
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<JSONObject>()) }
    var topPools by remember { mutableStateOf(emptyList<JSONObject>()) }
    var searching by remember { mutableStateOf(false) }
    var loadedWallet by remember(wallet, walletAddress) { mutableStateOf(wallet) }
    var loadingWallet by remember { mutableStateOf(false) }

    LaunchedEffect(wallet, walletAddress) {
        if (loadedWallet == null && !walletAddress.isNullOrBlank()) {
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
        if (customMode && topPools.isEmpty()) {
            runCatching {
                topPools = repository
                    .json("market/pools")
                    .getJSONArray("data")
                    .objects()
            }
        }
    }

    LaunchedEffect(query, customMode) {
        if (customMode && query.trim().length > 1) {
            delay(300)
            searching = true
            runCatching {
                results = repository
                    .json("market/search?q=${PanelRepository.encode(query.trim())}")
                    .getJSONArray("data")
                    .objects()
            }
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
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Tokens", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            if (!customMode) {
                Text(
                    "Usa automáticamente los activos de la wallet seleccionada según las reglas del panel.",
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
                    walletAssets.take(15).forEach { asset ->
                        val sym = asset.optString("symbol").ifBlank { "?" }
                        val mint = asset.walletAssetMint().orEmpty()
                        val valueUsd = asset.optDouble("value_usd", 0.0)
                        val alreadyAdded = selected.any { it.optString("mint") == mint }
                        Surface(
                            onClick = {
                                if (!alreadyAdded && selected.size < limit && mint.isNotBlank()) {
                                    selected = selected + JSONObject()
                                        .put("symbol", sym)
                                        .put("mint", mint)
                                        .put("name", asset.optString("name").ifBlank { sym })
                                        .apply {
                                            val img = asset.optString("image_url")
                                            if (img.isNotBlank()) put("image_url", img)
                                        }
                                    customMode = true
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
                                    Text(sym, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    val subtitle = if (valueUsd > 0.0) String.format(java.util.Locale.US, "$%,.2f", valueUsd)
                                    else asset.optString("name")
                                    if (subtitle.isNotBlank()) {
                                        Text(subtitle, fontSize = 12.sp, color = Color.Gray)
                                    }
                                }
                                Text(
                                    if (alreadyAdded) "Agregado" else if (selected.size >= limit) "Máx. $limit" else "+ Seleccionar",
                                    fontSize = 12.sp,
                                    color = if (alreadyAdded) Color.Gray else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Buscar por símbolo o dirección") },
                )
                if (searching) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                val showingSuggestions = query.trim().length <= 1
                val displayList = if (showingSuggestions) topPools.take(6) else results.take(5)
                if (showingSuggestions && displayList.isNotEmpty()) {
                    Text("Sugerencias top", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.Gray)
                }
                displayList.forEach { pool ->
                    val attrs = pool.optJSONObject("attributes") ?: JSONObject()
                    val name = attrs.optString("name").ifBlank { pool.optString("id") }
                    val symbol = name.substringBefore("/").trim().ifBlank { name }
                    val address = pool.optJSONObject("relationships")?.optJSONObject("base_token")
                        ?.optJSONObject("data")?.optString("id")?.removePrefix("solana_").orEmpty()
                    if (!isValidSolanaAddress(address)) return@forEach
                    val imageUrl = attrs.optString("image_url")
                        .ifBlank { attrs.optString("base_token_image_url") }
                    val alreadyAdded = selected.any {
                        it.optString("symbol").equals(symbol, ignoreCase = true) ||
                            (address.isNotBlank() && it.optString("mint") == address)
                    }
                    Surface(
                        onClick = {
                            if (!alreadyAdded && selected.size < limit) {
                                selected = selected + JSONObject()
                                    .put("symbol", symbol)
                                    .put("mint", address)
                                    .put("name", name)
                                    .apply { if (imageUrl.isNotBlank()) put("image_url", imageUrl) }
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
                                Text(name, fontSize = 12.sp, color = Color.Gray)
                            }
                            Text(
                                if (alreadyAdded) "Agregado" else if (selected.size >= limit) "Máx. $limit" else "+ Agregar",
                                fontSize = 12.sp,
                                color = if (alreadyAdded) Color.Gray else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                if (selected.isNotEmpty()) {
                    Text("Seleccionados (${selected.size}/$limit)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    selected.forEachIndexed { index, item ->
                        val sym = item.optString("symbol")
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${index + 1}. $sym",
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
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val out = if (customMode && selected.isNotEmpty()) {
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
