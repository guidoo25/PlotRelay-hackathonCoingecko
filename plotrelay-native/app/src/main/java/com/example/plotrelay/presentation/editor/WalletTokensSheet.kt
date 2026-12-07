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
    onDismiss: () -> Unit,
    onSave: (JSONArray?) -> Unit,
) {
    val initial = remember(chart) {
        chart.optJSONArray("customTokens")?.objects().orEmpty()
    }
    var customMode by remember { mutableStateOf(initial.isNotEmpty()) }
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<JSONObject>()) }
    var topPools by remember { mutableStateOf(emptyList<JSONObject>()) }
    var searching by remember { mutableStateOf(false) }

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
                    val address = attrs.optString("address").ifBlank { pool.optString("id") }
                    val imageUrl = attrs.optString("image_url")
                        .ifBlank { attrs.optString("base_token_image_url") }
                    val alreadyAdded = selected.any {
                        it.optString("symbol").equals(symbol, ignoreCase = true) ||
                            (address.isNotBlank() && it.optString("mint") == address)
                    }
                    Surface(
                        onClick = {
                            if (!alreadyAdded) {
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
                                if (alreadyAdded) "Agregado" else "+ Agregar",
                                fontSize = 12.sp,
                                color = if (alreadyAdded) Color.Gray else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                if (selected.isNotEmpty()) {
                    Text("Seleccionados (${selected.size})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
