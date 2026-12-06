package com.example.plotrelay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Currency
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

private const val LongtailWallet = "4gtnFprfzM2CRtRZeh8BuscNFTKvkvF4Cfzb1uneuAJs"

internal fun LazyListScope.walletExplorer(bloc: PanelBloc) {
    item(key = "wallet") { WalletLookup(bloc) }
}

@Composable
private fun WalletLookup(bloc: PanelBloc) {
    val repository = bloc.repository
    var address by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var request by rememberSaveable { mutableIntStateOf(0) }
    var holdings by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var asset by remember { mutableStateOf<JSONObject?>(null) }

    LaunchedEffect(submitted, request) {
        if (submitted.isEmpty()) return@LaunchedEffect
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
        OutlinedTextField(address, { address = it.take(100); error = 0 },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(tr(R.string.wallet_address_hint)) })
        Button(enabled = address.isNotBlank(), onClick = {
            val candidate = address.trim()
            val valid = candidate.matches(Regex("[1-9A-HJ-NP-Za-km-z]{32,44}"))
            if (valid) {
                submitted = candidate
                request++
            } else {
                error = R.string.wallet_invalid
            }
        }) { Text(tr(R.string.wallet_lookup)) }
        if (holdings == null && !loading) {
            TextButton(onClick = {
                address = LongtailWallet
                submitted = LongtailWallet
                request++
            }) {
                Text(tr(R.string.wallet_try_longtail))
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error != 0) Text(tr(error), color = MaterialTheme.colorScheme.error)
        holdings?.let { wallet ->
            Text(submitted.take(6) + "…" + submitted.takeLast(6), style = MaterialTheme.typography.labelMedium)
            val usd = remember { NumberFormat.getCurrencyInstance().apply { currency = Currency.getInstance("USD") } }
            wallet.optDouble("total_value_usd").takeIf { it.isFinite() }?.let {
                Text(usd.format(it), style = MaterialTheme.typography.headlineMedium)
            }
            val assets = remember(wallet) {
                wallet.optJSONArray("balances")?.objects().orEmpty()
                    .sortedByDescending { it.optDouble("value_usd", 0.0) }
            }
            if (assets.isEmpty()) Text(tr(R.string.wallet_empty))
            assets.firstOrNull { it.walletAssetMint() != null }?.let { first ->
                Button(onClick = { bloc.createPanelFromWallet(first) }) {
                    Text(tr(R.string.wallet_create_panel))
                }
            }
            assets.forEach { holding ->
                Card(onClick = { asset = holding }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WalletTokenIcon(repository.walletData, holding)
                        Column(Modifier.weight(1f)) {
                            Text(holding.optString("symbol"), style = MaterialTheme.typography.titleSmall)
                            Text(holding.optString("name"), style = MaterialTheme.typography.bodySmall)
                        }
                        holding.optDouble("value_usd").takeIf { it.isFinite() }?.let { Text(usd.format(it)) }
                    }
                }
            }
            Text("CoinGecko", style = MaterialTheme.typography.labelSmall)
        }
    }
    asset?.let { holding -> WalletAssetChart(repository, holding, { asset = null }, bloc::createPanelFromWallet) }
}

@Composable
private fun WalletAssetChart(
    repository: PanelRepository, asset: JSONObject, dismiss: () -> Unit,
    createPanel: (JSONObject) -> Unit,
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
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(asset.optString("symbol")) },
        text = {
            val series = prices
            when {
                series == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                series.size < 2 -> Text(tr(R.string.wallet_no_chart))
                else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr(R.string.wallet_prices))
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
                        drawPath(line, Violet, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    }
                }
            }
        },
        confirmButton = {
            if (mint.isNotEmpty()) TextButton(onClick = { dismiss(); createPanel(asset) }) {
                Text(tr(R.string.wallet_create_panel))
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr(R.string.close)) } },
    )
}
