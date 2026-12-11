package com.example.plotrelay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val USDC_MINT = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"

private val sheetColor = Color(0xFF201C17)
private val panelColor = Color(0xFF2B241B)
private val edgeColor = Color(0xFF6C5740)
private val quiet = Color(0xFFDCD0BE)
private val brass = Color(0xFFE9C98D)
private val amountPattern = Regex("[0-9]{0,8}([.,][0-9]{0,2})?")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TradePreviewSheet(repository: PanelRepository, asset: JSONObject?, onDismiss: () -> Unit) {
    val locale = LocalAppLanguage.current.locale
    val context = LocalContext.current
    val sender = LocalActivityResultSender.current
    val scope = rememberCoroutineScope()
    val symbol = asset?.optString("symbol")?.takeIf { it.isNotBlank() }?.take(16) ?: "SOL"
    val demo = asset == null
    val unitPrice = if (demo) BigDecimal("120.50")
        else asset?.optString("price_usd")?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val marketChange = if (demo) 4.28
        else asset?.optDouble("h24_price_change_percentage")?.takeIf(Double::isFinite)
    var demoFairness by rememberSaveable { mutableStateOf(PriceFairness.Fair) }
    var showPool by rememberSaveable { mutableStateOf(true) }
    val mintAddress = asset?.walletAssetMint()
    val liveComparison by produceState<TradePriceComparison?>(null, mintAddress, repository.base) {
        value = null
        if (mintAddress != null) {
            value = try {
                repository.tradePriceComparison(mintAddress)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }
    var amount by rememberSaveable { mutableStateOf("50") }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    val spend = amount.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    var jupiterQuote by remember(mintAddress) { mutableStateOf<JupiterQuote?>(null) }
    var quoteLoading by remember(mintAddress) { mutableStateOf(false) }
    var quoteError by remember(mintAddress) { mutableStateOf<String?>(null) }
    var swapping by remember(mintAddress) { mutableStateOf(false) }
    var swapError by remember(mintAddress) { mutableStateOf<String?>(null) }
    var txSignature by remember(mintAddress) { mutableStateOf<String?>(null) }
    val unavailableText = tr(R.string.trade_unavailable)
    LaunchedEffect(demo, mintAddress, spend, repository.base) {
        jupiterQuote = null
        quoteError = null
        if (demo || mintAddress == null || mintAddress == USDC_MINT || spend == null) {
            quoteLoading = false
            return@LaunchedEffect
        }
        quoteLoading = true
        delay(250)
        try {
            jupiterQuote = repository.jupiterQuote(mintAddress, spend)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            quoteError = error.message ?: unavailableText
        } finally {
            quoteLoading = false
        }
    }
    val comparison = when {
        demo && unitPrice != null -> demoFairness.example(unitPrice)
        jupiterQuote != null && spend != null -> {
            val effective = jupiterQuote?.effectiveUnitPriceUsd(spend)
            val reference = liveComparison?.reference ?: unitPrice
            if (effective != null && reference != null) TradePriceComparison(reference, effective)
            else liveComparison
        }
        else -> liveComparison
    }
    val rate = comparison?.poolPrice ?: unitPrice
    val fallbackReceive = if (spend != null && rate != null) spend.divide(rate, 8, RoundingMode.DOWN) else null
    val receive = jupiterQuote?.outAmount ?: fallbackReceive
    val usd = remember(locale) {
        NumberFormat.getCurrencyInstance(locale).apply { currency = java.util.Currency.getInstance("USD") }
    }
    val quantity = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 8 }
    }
    val smallPrice = remember(locale) {
        NumberFormat.getCurrencyInstance(locale).apply {
            currency = java.util.Currency.getInstance("USD")
            maximumFractionDigits = 12
        }
    }
    val readout = when {
        !showPool -> {
            val color = when {
                marketChange == null -> 0xFF544B40.toInt()
                marketChange <= -0.5 -> 0xFF9B3339.toInt()
                marketChange >= 0.5 -> 0xFF315C3F.toInt()
                else -> 0xFF484B57.toInt()
            }
            val change = marketChange?.let { String.format(locale, "%+.2f%%", it) } ?: "—"
            val trend = when {
                marketChange == null -> R.string.trade_unavailable
                marketChange <= -0.5 -> R.string.trade_drop
                marketChange >= 0.5 -> R.string.trade_rally
                else -> R.string.trade_steady
            }
            BuyHeroReadout(symbol, tr(R.string.trade_change, change), tr(trend),
                unitPrice?.let(smallPrice::format).orEmpty(), color)
        }
        comparison == null -> BuyHeroReadout(symbol, "—", tr(R.string.trade_unavailable),
            tr(R.string.trade_pool_no_comparison), 0xFF544B40.toInt())
        else -> {
            val bps = comparison.spreadBps.setScale(2, RoundingMode.HALF_UP)
            val signed = if (bps.signum() > 0) "+${quantity.format(bps)}" else quantity.format(bps)
            val formatter = if (comparison.reference >= BigDecimal.ONE && comparison.poolPrice >= BigDecimal.ONE) {
                usd
            } else smallPrice
            BuyHeroReadout(symbol, tr(R.string.trade_pool_bps, signed), tr(comparison.fairness.label),
                tr(R.string.trade_pool_prices,
                    formatter.format(comparison.poolPrice), formatter.format(comparison.reference)),
                fairnessInk(comparison.fairness))
        }
    }
    val comparisonCaption = if (demo) R.string.trade_pool_simulated else R.string.trade_pool_spot
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = sheetColor,
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = edgeColor) },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.trade_title), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(tr(if (demo) R.string.trade_simulation else R.string.trade_jupiter_badge),
                    color = brass, style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, tr(R.string.close)) }
            }
            BuyHeroRive(
                readout = readout,
                showPool = showPool,
                fairness = comparison?.fairness,
                demo = demo,
                onModeChanged = { showPool = it },
                onScenarioSelected = {
                    if (demo) {
                        demoFairness = it
                        reviewing = false
                    }
                },
                modifier = Modifier.fillMaxWidth().aspectRatio(400f / 260f),
            )
            OutlinedTextField(
                value = amount,
                onValueChange = { if (amountPattern.matches(it)) { amount = it; reviewing = false } },
                label = { Text(tr(R.string.trade_you_pay)) },
                suffix = { Text("USDC") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = brass, unfocusedBorderColor = edgeColor,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedLabelColor = brass, unfocusedLabelColor = quiet,
                    focusedSuffixColor = quiet, unfocusedSuffixColor = quiet,
                    cursorColor = brass,
                ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("10", "50", "100").forEach { preset ->
                    FilterChip(
                        selected = amount == preset, onClick = { amount = preset; reviewing = false },
                        label = { Text(usd.format(preset.toInt())) }, modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = quiet, selectedLabelColor = sheetColor, selectedContainerColor = brass,
                        ),
                    )
                }
            }
            Surface(color = panelColor, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(tr(R.string.trade_receive), color = quiet, style = MaterialTheme.typography.labelLarge)
                    Text(receive?.let { "≈ ${quantity.format(it)} $symbol" } ?: "—",
                        style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold, color = brass)
                    when {
                        quoteLoading -> Text(tr(R.string.trade_jupiter_loading),
                            color = quiet, style = MaterialTheme.typography.bodySmall)
                        !demo && mintAddress == USDC_MINT -> Text(tr(R.string.trade_jupiter_usdc_same),
                            color = quiet, style = MaterialTheme.typography.bodySmall)
                        jupiterQuote != null -> {
                            val quote = jupiterQuote!!
                            val routeText = quote.routes.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Jupiter"
                            Text(tr(R.string.trade_jupiter_caption, routeText),
                                color = quiet, style = MaterialTheme.typography.bodySmall)
                            quote.priceImpactPct?.let { impact ->
                                val impactColor = if (impact >= 1.0) Color(0xFFE58F65) else quiet
                                Text(tr(R.string.trade_jupiter_impact, String.format(locale, "%.2f%%", impact)),
                                    color = impactColor, style = MaterialTheme.typography.bodySmall)
                            }
                            quote.minOutAmount?.let { minOut ->
                                Text(tr(R.string.trade_jupiter_min_receive, quantity.format(minOut), symbol),
                                    color = quiet, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        quoteError != null -> Text(quoteError!!,
                            color = Color(0xFFE58F65), style = MaterialTheme.typography.bodySmall)
                        else -> Text(tr(when {
                            comparison != null -> comparisonCaption
                            demo -> R.string.trade_sample_price
                            else -> R.string.trade_reference_price
                        }), color = quiet, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (demo && reviewing && spend != null) {
                Text(tr(R.string.trade_review_line, usd.format(spend), symbol), color = quiet,
                    modifier = Modifier.fillMaxWidth().background(panelColor, RoundedCornerShape(14.dp))
                        .padding(14.dp))
            }
            swapError?.let { errorText ->
                Text(errorText, color = Color(0xFFE58F65), style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().background(panelColor, RoundedCornerShape(14.dp))
                        .padding(14.dp))
            }
            txSignature?.let { sig ->
                val shortSig = if (sig.length > 16) "${sig.take(6)}…${sig.takeLast(6)}" else sig
                Text(tr(R.string.trade_jupiter_sent, shortSig), color = Color(0xFFB8FF8D),
                    style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.fillMaxWidth().background(panelColor, RoundedCornerShape(14.dp))
                        .padding(14.dp))
            }
            Button(
                onClick = {
                    if (demo) {
                        if (reviewing) onDismiss() else reviewing = true
                    } else if (txSignature != null) {
                        onDismiss()
                    } else {
                        val quote = jupiterQuote ?: return@Button
                        val activeSender = sender ?: return@Button
                        swapping = true
                        swapError = null
                        scope.launch {
                            try {
                                txSignature = WalletAuthenticator().signAndSendSwap(
                                    context = context,
                                    sender = activeSender,
                                    repository = repository,
                                    quoteResponse = quote.quoteResponse,
                                )
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                swapError = error.message ?: unavailableText
                            } finally {
                                swapping = false
                            }
                        }
                    }
                },
                enabled = if (demo) receive?.signum() == 1
                else txSignature != null || (!swapping && !quoteLoading && jupiterQuote != null && sender != null),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = brass, contentColor = sheetColor),
            ) {
                if (swapping) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = sheetColor,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(tr(R.string.trade_jupiter_signing), fontWeight = FontWeight.Bold)
                } else {
                    val label = when {
                        demo -> if (reviewing) R.string.trade_done else R.string.trade_review
                        txSignature != null -> R.string.trade_done
                        else -> R.string.trade_jupiter_buy
                    }
                    Text(tr(label), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}


private fun fairnessInk(fairness: PriceFairness) = when (fairness) {
    PriceFairness.Fair -> 0xFF315C3F.toInt()
    PriceFairness.Pricey -> 0xFF79511D.toInt()
    PriceFairness.Overpriced -> 0xFF9B3339.toInt()
}
