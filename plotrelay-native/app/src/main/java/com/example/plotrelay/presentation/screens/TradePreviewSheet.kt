package com.example.plotrelay

import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import androidx.activity.compose.LocalActivity
import androidx.activity.ComponentActivity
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

private val sheetColor = Color(0xFF201C17)
private val panelColor = Color(0xFF2B241B)
private val edgeColor = Color(0xFF6C5740)
private val quiet = Color(0xFFDCD0BE)
private val brass = Color(0xFFE9C98D)
private val amountPattern = Regex("[0-9]{0,8}([.,][0-9]{0,2})?")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TradePreviewSheet(
    repository: PanelRepository,
    asset: JSONObject?,
    initialAmount: String = "50",
    loadQuote: suspend (String, BigDecimal) -> JupiterQuote? = { mint, amount -> repository.jupiterQuote(mint, amount) },
    onDismiss: () -> Unit,
) {
    val locale = LocalAppLanguage.current.locale
    val host = LocalActivity.current as? ComponentActivity
    val wallet = LocalWallet.current
    val scope = rememberCoroutineScope()
    val symbol = asset?.optString("symbol")?.takeIf { it.isNotBlank() }?.take(16) ?: "SOL"
    val demo = asset == null
    val unitPrice = if (demo) BigDecimal("120.50")
        else asset?.optString("price_usd")?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val walletChange = if (demo) 4.28
        else asset?.optDouble("h24_price_change_percentage")?.takeIf(Double::isFinite)
    var demoFairness by rememberSaveable { mutableStateOf(PriceFairness.Fair) }
    var tab by rememberSaveable { mutableStateOf(TradeTab.Price) }
    val mintAddress = asset?.walletAssetMint()
    var amount by rememberSaveable(mintAddress, initialAmount) { mutableStateOf(initialAmount) }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    val spend = amount.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    var jupiterQuote by remember(mintAddress, spend, repository.base) { mutableStateOf<JupiterQuote?>(null) }
    var quoteLoading by remember(mintAddress) { mutableStateOf(false) }
    var quoteError by remember(mintAddress, spend) { mutableStateOf<String?>(null) }
    var swapping by remember(mintAddress) { mutableStateOf(false) }
    var swapError by remember(mintAddress, spend) { mutableStateOf<String?>(null) }
    var txSignature by remember(mintAddress) { mutableStateOf<String?>(null) }
    val reviewChange = tr(R.string.trade_review_change)
    val unavailableText = tr(R.string.trade_quote_missing)
    var retry by remember { mutableIntStateOf(0) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val active = lifecycle == Lifecycle.State.RESUMED && !swapping && txSignature == null
    val market by produceState<TradeMarket?>(null, mintAddress, repository.base, active) {
        if (!active || mintAddress == null) return@produceState
        while (true) {
            value = try {
                repository.tradePriceComparison(mintAddress)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            delay(60_000)
        }
    }
    val insights by produceState(if (demo) TradeInsights.example else TradeInsights(), mintAddress, repository.base, active) {
        if (!active || mintAddress == null) return@produceState
        while (true) {
            value = try {
                TradeInsights.parse(repository.json("market/tokens/$mintAddress/trade-insights"))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                try {
                    TradeInsights.legacy(repository.json("market/tokens/$mintAddress/pulse?timeframe=24H"))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    TradeInsights()
                }
            }
            delay(120_000)
        }
    }
    var period by remember(mintAddress, spend) { mutableLongStateOf(30_000L) }
    var deadline by remember(mintAddress, spend, repository.base) { mutableLongStateOf(0L) }
    LaunchedEffect(active, demo, mintAddress, spend, repository.base, retry) {
        deadline = 0L
        if (!active || demo) return@LaunchedEffect
        if (mintAddress == null || mintAddress == USDC_MINT || spend == null) {
            if (spend != null) quoteError = unavailableText
            quoteLoading = false
            return@LaunchedEffect
        }
        quoteLoading = true
        delay(250)
        var limited = 0
        while (true) {
            quoteLoading = true
            val started = SystemClock.elapsedRealtime()
            var wait = 30_000L
            val fresh = try {
                loadQuote(mintAddress, spend).also { limited = 0 }
            } catch (e: QuoteDelay) {
                wait = if (e.status == 422) 120_000L else 30_000L shl (limited++).coerceAtMost(4)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            period = fresh?.refreshMs ?: wait
            val expires = started + period
            val now = SystemClock.elapsedRealtime()
            jupiterQuote = fresh?.takeIf { now < expires }
            quoteError = if (jupiterQuote == null) unavailableText else null
            deadline = if (jupiterQuote != null) expires else now + period
            quoteLoading = false
            delay(deadline - now)
        }
    }
    val estimates = remember(mintAddress, repository.base) { mutableStateMapOf<Int, TimedEstimate>() }
    val marketChange = market?.change24h ?: walletChange
    val comparison = if (demo && unitPrice != null) demoFairness.example(unitPrice) else market?.comparison
    val reference = market?.reference ?: unitPrice
    val cost = jupiterQuote?.cost(reference, insights.usdcUsd)
    val price = if (quoteError != null) null else cost?.comparison ?: comparison
    val rate = comparison?.poolPrice ?: unitPrice
    val fallbackReceive = if (demo && spend != null && rate != null) spend.divide(rate, 8, RoundingMode.DOWN) else null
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
    val routePrice = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply { minimumFractionDigits = 2; maximumFractionDigits = 10 }
    }
    val readout = when {
        tab == TradeTab.Move -> {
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
                (reference ?: comparison?.reference)?.let { (if (it < BigDecimal.ONE) smallPrice else usd).format(it) }.orEmpty(), color)
        }
        tab == TradeTab.Safety -> {
            val alert = insights.honeypot == true || insights.mintActive == true || insights.freezeActive == true ||
                (insights.score ?: 100.0) < 40 || (insights.topTen ?: 0.0) >= 50
            BuyHeroReadout(symbol, insights.score?.let { "GT " + quantity.format(it) + "/100" } ?: "GT —",
                tr(when { alert -> R.string.smart_risk_alert; insights.score == null -> R.string.smart_risk_missing
                    else -> R.string.smart_signal }),
                insights.topTen?.let { "Top 10 · " + quantity.format(it) + "%" } ?: "Top 10 · —",
                if (alert) 0xFF9B3339.toInt() else 0xFF484B57.toInt())
        }
        tab == TradeTab.Liquidity -> BuyHeroReadout(symbol, insights.reserve?.let(usd::format) ?: "—",
            tr(if (insights.reserve == null) R.string.smart_risk_missing else R.string.smart_reserve),
            insights.volume?.let { "24 h · " + usd.format(it) }.orEmpty(), 0xFF165E68.toInt())
        quoteError != null && reference != null -> BuyHeroReadout(
            symbol, smallPrice.format(reference), tr(R.string.trade_ref_only),
            "", 0xFF544B40.toInt())
        price == null -> BuyHeroReadout(symbol, "—", tr(R.string.trade_unavailable),
            tr(R.string.trade_pool_no_comparison), 0xFF544B40.toInt())
        else -> {
            val delta = String.format(locale, "%+.2f%%", price.spreadBps.movePointLeft(2))
            val formatter = if (price.reference >= BigDecimal.ONE && price.poolPrice >= BigDecimal.ONE) usd else smallPrice
            BuyHeroReadout(symbol, delta, tr(price.fairness.label),
                tr(if (cost != null) R.string.smart_route else R.string.trade_pool_prices,
                    formatter.format(price.poolPrice), formatter.format(price.reference)), fairnessInk(price.fairness))
        }
    }
    val animation = when (tab) {
        TradeTab.Price -> price?.fairness ?: PriceFairness.Pricey
        TradeTab.Move -> when {
            marketChange == null -> PriceFairness.Pricey
            marketChange <= -0.5 -> PriceFairness.Overpriced
            marketChange >= 0.5 -> PriceFairness.Fair
            else -> PriceFairness.Pricey
        }
        TradeTab.Safety -> PriceFairness.Fair
        TradeTab.Liquidity -> PriceFairness.Fair
    }
    val footer = tr(when {
        demo -> R.string.trade_simulation
        tab == TradeTab.Safety -> R.string.smart_risk_footer
        tab == TradeTab.Liquidity -> R.string.smart_depth_footer
        tab == TradeTab.Move -> R.string.trade_move_attribution
        quoteError != null -> R.string.trade_no_quote
        cost != null -> R.string.smart_price_footer
        else -> R.string.trade_pool_attribution
    })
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
                if (active && !demo && (deadline > 0L || quoteLoading)) QuoteCountdown(deadline, period)
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, tr(R.string.close)) }
            }
            BuyHeroRive(
                readout = readout,
                tab = tab,
                piles = insights.piles,
                footer = footer,
                fairness = animation,
                demo = demo && tab == TradeTab.Price,
                onModeChanged = { tab = it },
                onScenarioSelected = {
                    if (demo) {
                        tab = TradeTab.Price
                        demoFairness = it
                        reviewing = false
                    }
                },
                modifier = Modifier.fillMaxWidth().aspectRatio(400f / 260f),
            )
            when (tab) {
                TradeTab.Safety, TradeTab.Liquidity -> TradeSignals(tab, insights, demo)
                TradeTab.Price -> if (mintAddress != null && jupiterQuote != null && reference != null) {
                    TradePriceDetails(repository, mintAddress, jupiterQuote, market, insights, reference, cost, estimates, active)
                }
                TradeTab.Move -> Unit
            }
            if (asset?.has("budgetUsdc") == true && mintAddress != null) {
                Text(mintAddress, color = quiet, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(
                value = amount,
                enabled = !swapping && txSignature == null,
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
                        selected = spend?.compareTo(preset.toBigDecimal()) == 0,
                        enabled = !swapping && txSignature == null,
                        onClick = { amount = preset; reviewing = false },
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
                        quoteLoading && jupiterQuote == null -> Text(tr(R.string.trade_jupiter_loading),
                            color = quiet, style = MaterialTheme.typography.bodySmall)
                        !demo && mintAddress == USDC_MINT -> Text(tr(R.string.trade_jupiter_usdc_same),
                            color = quiet, style = MaterialTheme.typography.bodySmall)
                        jupiterQuote != null -> {
                            val quote = jupiterQuote!!
                            val routeText = quote.routes.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Jupiter"
                            Text(tr(R.string.trade_jupiter_caption, routeText),
                                color = quiet, style = MaterialTheme.typography.bodySmall)
                            if (spend != null && quote.outAmount != null) {
                                val price = spend.divide(quote.outAmount, 12, RoundingMode.HALF_UP)
                                Text(tr(R.string.trade_route_price, symbol,
                                    routePrice.format(price)),
                                    color = quiet, style = MaterialTheme.typography.bodySmall)
                            }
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
                        quoteError != null -> {
                            Text(quoteError!!, color = quiet, style = MaterialTheme.typography.bodyMedium)
                            if (mintAddress != null && mintAddress != USDC_MINT) {
                                TextButton(onClick = { retry++ }) { Text(tr(R.string.retry_action), color = brass) }
                            }
                        }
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
                        if (!active || swapping || quoteLoading || SystemClock.elapsedRealtime() >= deadline) {
                            if (active && !quoteLoading) retry++
                            return@Button
                        }
                        val activeHost = host ?: return@Button
                        val activeWallet = wallet ?: return@Button
                        swapping = true
                        swapError = null
                        scope.launch {
                            try {
                                val started = SystemClock.elapsedRealtime()
                                val fresh = repository.jupiterQuote(quote.outputMint, spend ?: return@launch, mode = "live")
                                if (fresh == null || !fresh.protects(quote) ||
                                    SystemClock.elapsedRealtime() - started >= 30_000L ||
                                    !activeHost.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                    jupiterQuote = fresh
                                    swapError = if (fresh == null) unavailableText else reviewChange
                                    return@launch
                                }
                                txSignature = activeWallet.signAndSendSwap(
                                    host = activeHost,
                                    repository = repository,
                                    quoteResponse = fresh.quoteResponse,
                                )
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                swapError = if (error is QuoteDelay) unavailableText else error.message ?: unavailableText
                            } finally {
                                swapping = false
                            }
                        }
                    }
                },
                enabled = if (demo) receive?.signum() == 1
                else txSignature != null || (active && deadline > 0L && !quoteLoading && jupiterQuote != null && host != null && wallet != null),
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


@Composable
private fun QuoteCountdown(deadline: Long, period: Long) {
    var remaining by remember(deadline) { mutableLongStateOf(deadline - SystemClock.elapsedRealtime()) }
    LaunchedEffect(deadline) {
        while (remaining > 0) {
            delay(200)
            remaining = deadline - SystemClock.elapsedRealtime()
        }
    }
    Box(Modifier.padding(start = 8.dp).size(30.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { (remaining.toFloat() / period).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxSize(), color = brass, trackColor = edgeColor, strokeWidth = 2.dp,
        )
        Text(((remaining.coerceAtLeast(0L) + 999) / 1000).toString(),
            color = brass, style = MaterialTheme.typography.labelSmall)
    }
}
