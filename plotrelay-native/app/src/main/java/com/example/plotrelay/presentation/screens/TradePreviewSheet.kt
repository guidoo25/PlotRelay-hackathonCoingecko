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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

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
    val comparison = if (demo && unitPrice != null) demoFairness.example(unitPrice) else liveComparison
    val rate = comparison?.poolPrice ?: unitPrice
    var amount by rememberSaveable { mutableStateOf("50") }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    val spend = amount.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    val receive = if (spend != null && rate != null) spend.divide(rate, 8, RoundingMode.DOWN) else null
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
                Text(tr(R.string.trade_simulation), color = brass, style = MaterialTheme.typography.labelMedium)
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
                    Text(tr(when {
                        comparison != null -> comparisonCaption
                        demo -> R.string.trade_sample_price
                        else -> R.string.trade_reference_price
                    }),
                        color = quiet, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (reviewing && spend != null) {
                Text(tr(R.string.trade_review_line, usd.format(spend), symbol), color = quiet,
                    modifier = Modifier.fillMaxWidth().background(panelColor, RoundedCornerShape(14.dp))
                        .padding(14.dp))
            }
            Button(
                onClick = { if (reviewing) onDismiss() else reviewing = true },
                enabled = receive?.signum() == 1,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = brass, contentColor = sheetColor),
            ) {
                Text(tr(if (reviewing) R.string.trade_done else R.string.trade_review),
                    fontWeight = FontWeight.Bold)
            }
        }
    }
}


private fun fairnessInk(fairness: PriceFairness) = when (fairness) {
    PriceFairness.Fair -> 0xFF315C3F.toInt()
    PriceFairness.Pricey -> 0xFF79511D.toInt()
    PriceFairness.Overpriced -> 0xFF9B3339.toInt()
}
