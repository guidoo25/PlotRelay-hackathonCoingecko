package com.example.plotrelay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Currency
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

internal fun LazyListScope.walletExplorer(bloc: PanelBloc, allowLookup: Boolean = false) {
    item(key = "wallet") { WalletLookup(bloc, allowLookup) }
}

@Composable
private fun WalletLookup(bloc: PanelBloc, allowLookup: Boolean) {
    val repository = bloc.repository
    val state by bloc.state.collectAsState()
    val sessionWallet = state.profile?.optString("wallet").orEmpty().takeIf(::isValidSolanaAddress)
        ?: state.previewWallet?.takeIf(::isValidSolanaAddress).orEmpty()
    val initialWallet = sessionWallet.ifBlank {
        state.publicWallet?.optString("wallet_address").orEmpty().takeIf(::isValidSolanaAddress).orEmpty()
    }
    var address by rememberSaveable(sessionWallet) { mutableStateOf(initialWallet) }
    var submitted by rememberSaveable(sessionWallet) { mutableStateOf(initialWallet) }
    var request by rememberSaveable(sessionWallet) { mutableIntStateOf(0) }
    var holdings by remember(sessionWallet) { mutableStateOf<JSONObject?>(null) }
    var error by rememberSaveable(sessionWallet) { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var asset by remember { mutableStateOf<JSONObject?>(null) }
    var tradeAsset by remember { mutableStateOf<JSONObject?>(null) }
    var query by rememberSaveable(submitted) { mutableStateOf("") }

    LaunchedEffect(submitted, request) {
        if (submitted.isEmpty()) return@LaunchedEffect
        val existing = state.publicWallet?.takeIf { it.optString("wallet_address") == submitted }
        if (existing != null && request == 0) {
            holdings = existing
            return@LaunchedEffect
        }
        loading = true
        holdings = null
        error = 0
        try {
            holdings = repository.walletData.wallet(submitted).also(bloc::usePublicWallet)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = R.string.wallet_unavailable
        } finally {
            loading = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (allowLookup || sessionWallet.isBlank()) {
            OutlinedTextField(address, { address = it.take(100); error = 0 },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(tr(R.string.wallet_address_hint)) })
            Button(enabled = address.isNotBlank(), onClick = {
                val candidate = address.trim()
                if (isValidSolanaAddress(candidate)) {
                    submitted = candidate
                    request++
                } else {
                    error = R.string.wallet_invalid
                }
            }) { Text(tr(R.string.wallet_lookup)) }
            if (holdings == null && !loading) {
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(PRESET_TEST_WALLETS.size) { idx ->
                        val preset = PRESET_TEST_WALLETS[idx]
                        FilterChip(
                            selected = submitted == preset.address,
                            onClick = {
                                address = preset.address
                                submitted = preset.address
                                request++
                            },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error != 0) {
            Text(tr(error), color = MaterialTheme.colorScheme.error)
            if (sessionWallet.isNotBlank()) TextButton(onClick = { request++ }) {
                Text(tr(R.string.retry_action))
            }
        }
        holdings?.let { wallet ->
            val usd = remember { NumberFormat.getCurrencyInstance().apply { currency = Currency.getInstance("USD") } }
            val totalUsd = wallet.optDouble("total_value_usd").takeIf { it.isFinite() }
            val assets = remember(wallet) {
                wallet.optJSONArray("balances")?.objects().orEmpty()
                    .sortedByDescending { it.optDouble("value_usd", 0.0) }
            }

            Surface(
                color = Color(0xFF161616),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.08f),
                            shape = CircleShape,
                        ) {
                            Text(
                                "SOLANA · ${submitted.take(4)}…${submitted.takeLast(4)}",
                                color = Color(0xFFB8FF8D),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            "${assets.size} tokens",
                            color = Color.White.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (totalUsd != null) {
                        Text(
                            usd.format(totalUsd),
                            color = Color.White,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    assets.firstOrNull { it.walletAssetMint() != null }?.let { first ->
                        Button(
                            onClick = { bloc.createPanelFromWallet(first) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF7552CC),
                                contentColor = Color.White,
                            ),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(tr(R.string.wallet_create_panel), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (assets.isEmpty()) Text(tr(R.string.wallet_empty))
            if (assets.isNotEmpty()) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(100) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    shape = RoundedCornerShape(18.dp), singleLine = true,
                    placeholder = { Text(tr(R.string.wallet_token_search)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, tr(R.string.wallet_clear_query))
                        }
                    },
                )
            }
            val term = query.trim()
            val matches = assets.filter {
                term.isEmpty() || it.optString("symbol").contains(term, ignoreCase = true) ||
                    it.optString("name").contains(term, ignoreCase = true) ||
                    it.walletAssetMint()?.contains(term) == true
            }
            if (matches.isEmpty() && term.isNotEmpty()) Text(tr(R.string.wallet_no_match))
            matches.forEach { holding ->
                val valueUsd = holding.optDouble("value_usd").takeIf { it.isFinite() }
                val amount = holding.optDouble("amount").takeIf { it.isFinite() }
                val sharePct = if (totalUsd != null && totalUsd > 0 && valueUsd != null) {
                    ((valueUsd / totalUsd) * 100).coerceIn(0.0, 100.0)
                } else null

                Surface(
                    onClick = { asset = holding },
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF23242D))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            WalletTokenIcon(repository.walletData, holding)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                holding.optString("symbol").ifEmpty { "TOKEN" },
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = buildString {
                                val name = holding.optString("name")
                                if (name.isNotEmpty()) append(name)
                                if (amount != null && amount > 0) {
                                    if (isNotEmpty()) append(" · ")
                                    append(String.format(java.util.Locale.US, "%.2f", amount))
                                }
                            }
                            if (sub.isNotEmpty()) {
                                Text(
                                    sub,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (valueUsd != null) {
                                Text(
                                    usd.format(valueUsd),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            if (sharePct != null && sharePct >= 0.1) {
                                Text(
                                    String.format(java.util.Locale.US, "%.1f%%", sharePct),
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
            Text("CoinGecko", style = MaterialTheme.typography.labelSmall)
        }
    }
    asset?.let { holding ->
        WalletAssetChart(repository, holding, { asset = null }, bloc::createPanelFromWallet) {
            asset = null
            tradeAsset = holding
        }
    }
    if (tradeAsset != null) {
        TradePreviewSheet(repository, tradeAsset) {
            tradeAsset = null
        }
    }
}

@Composable
private fun WalletAssetChart(
    repository: PanelRepository, asset: JSONObject, dismiss: () -> Unit,
    createPanel: (JSONObject) -> Unit,
    openTrade: () -> Unit,
) {
    val mint = asset.walletAssetMint().orEmpty()
    var prices by remember(mint) { mutableStateOf<List<Double>?>(null) }
    LaunchedEffect(mint) {
        prices = try {
            repository.walletData.tokenCandles(mint).mapNotNull { it.getOrNull(4) }.filter { it.isFinite() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }
    BlackDialog(
        onDismissRequest = dismiss,
        title = asset.optString("symbol"),
        subtitle = asset.optString("name").takeIf { it.isNotBlank() },
    ) {
        BlackModalCard {
            val series = prices
            when {
                series == null -> LinearProgressIndicator(
                    Modifier.fillMaxWidth(),
                    color = Lime,
                    trackColor = BlackBorder,
                )
                series.size < 2 -> Text(tr(R.string.wallet_no_chart), color = BlackMuted, fontSize = 13.sp)
                else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr(R.string.wallet_prices), color = BlackMuted, fontSize = 12.5.sp)
                    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                        val low = series.min()
                        val range = series.max() - low
                        fun point(index: Int) = Offset(
                            size.width * index / series.lastIndex,
                            size.height * if (range == 0.0) .5f else (1 - (series[index] - low) / range).toFloat(),
                        )
                        val line = Path().apply {
                            point(0).let { moveTo(it.x, it.y) }
                            for (index in 1..series.lastIndex) point(index).let { lineTo(it.x, it.y) }
                        }
                        drawPath(line, Lime, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (mint.isNotEmpty()) {
                BlackRobustButton(
                    text = tr(R.string.wallet_create_panel),
                    containerColor = Color.White,
                    contentColor = Ink,
                    onClick = { dismiss(); createPanel(asset) },
                )
            }
            BlackRobustButton(
                text = tr(R.string.trade_open),
                onClick = openTrade,
            )
            BlackSecondaryButton(
                text = tr(R.string.close),
                onClick = dismiss,
            )
        }
    }
}
