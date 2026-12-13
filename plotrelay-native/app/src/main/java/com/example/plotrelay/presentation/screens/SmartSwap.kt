package com.example.plotrelay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.text.NumberFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val accent = Color(0xFFE9C98D)
private val paper = Color(0xFFF2E9D9)

@Composable
private fun Metric(label: String, value: String, warn: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), color = paper, style = MaterialTheme.typography.bodySmall)
        Text(value, color = if (warn) Color(0xFFFFAA83) else accent,
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Details(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF342B21), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

@Composable
internal fun TradeSignals(tab: TradeTab, insights: TradeInsights, demo: Boolean) {
    val locale = LocalAppLanguage.current.locale
    val numbers = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }
    val usd = NumberFormat.getCurrencyInstance(locale).apply { currency = java.util.Currency.getInstance("USD") }
    val missing = tr(R.string.trade_unavailable)
    val on = tr(R.string.smart_active)
    val off = tr(R.string.smart_off)
    fun flag(value: Boolean?) = when (value) { true -> on; false -> off; null -> missing }
    Details {
        if (tab == TradeTab.Safety) {
            Metric(tr(R.string.smart_mint), flag(insights.mintActive), insights.mintActive == true)
            Metric(tr(R.string.smart_freeze), flag(insights.freezeActive), insights.freezeActive == true)
            Metric(tr(R.string.smart_top), insights.topTen?.let { numbers.format(it) + "%" } ?: missing,
                (insights.topTen ?: 0.0) >= 50)
            if (insights.honeypot == true) Text(tr(R.string.smart_honeypot), color = Color(0xFFFFAA83))
            Text(tr(R.string.smart_caution), color = paper, style = MaterialTheme.typography.bodySmall)
        } else {
            if (insights.legacyVolume != null) Metric(tr(R.string.smart_token_volume), usd.format(insights.legacyVolume))
            else Metric(tr(R.string.smart_volume), insights.volume?.let(usd::format) ?: missing)
            Metric(tr(R.string.smart_activity), listOf(insights.buys, insights.sells)
                .joinToString(" / ") { it?.let(numbers::format) ?: "—" })
            if (!demo) {
                val minutes = insights.lastTrade?.let { (System.currentTimeMillis()/1000 - it).coerceAtLeast(0)/60 }
                Metric(tr(R.string.smart_last), minutes?.let { tr(R.string.smart_minutes, it) } ?: missing, insights.oldTrade)
            }
            Text(tr(R.string.smart_pool_note), color = paper, style = MaterialTheme.typography.bodySmall)
        }
    }
}

internal data class TimedEstimate(val quote: JupiterQuote?, val refreshAt: Long)

@Composable
internal fun TradePriceDetails(
    repository: PanelRepository, mint: String, quote: JupiterQuote?, market: TradeMarket?,
    insights: TradeInsights, reference: BigDecimal?, cost: TradeCost?, estimates: MutableMap<Int, TimedEstimate>, active: Boolean,
) {
    val locale = LocalAppLanguage.current.locale
    val usd = NumberFormat.getCurrencyInstance(locale).apply {
        currency = java.util.Currency.getInstance("USD")
        maximumFractionDigits = 6
    }
    val amounts = listOf(10, 50, 100, 500)
    val current = quote?.inAmount?.toBigDecimal()?.movePointLeft(6)
    val selected = amounts.firstOrNull { current?.compareTo(it.toBigDecimal()) == 0 }
    var pending by remember { mutableStateOf(false) }
    val interval = quote?.refreshMs ?: 30_000L
    LaunchedEffect(active, mint, repository.base, selected, interval) {
        pending = false
        if (!active) return@LaunchedEffect
        var limited = 0
        while (true) {
            val start = android.os.SystemClock.elapsedRealtime()
            pending = true
            for (size in amounts) {
                if (size == selected) continue
                val cached = estimates[size]
                if (cached != null && start < cached.refreshAt) continue
                delay(1150)
                var refreshAt = start + interval
                val next = try {
                    repository.jupiterQuote(mint, size.toBigDecimal(), mode = "comparison").also { limited = 0 }
                } catch (e: QuoteDelay) {
                    if (e.status == 429) {
                        estimates.clear()
                        pending = false
                        delay(interval.coerceAtLeast(30_000L shl (limited++).coerceAtMost(4)))
                        break
                    }
                    refreshAt = android.os.SystemClock.elapsedRealtime() + 120_000L
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                estimates[size] = TimedEstimate(next, refreshAt)
            }
            pending = false
            val nextRefresh = amounts.filter { it != selected }.mapNotNull { estimates[it]?.refreshAt }.minOrNull() ?: (start + interval)
            delay((nextRefresh - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(1000L))
        }
    }
    Details {
        market?.comparison?.let { Metric(tr(R.string.trade_pool_tab), usd.format(it.poolPrice)) }
        reference?.let { Metric(tr(R.string.smart_reference), usd.format(it)) }
        if (cost != null) {
            Metric(tr(R.string.smart_difference), usd.format(cost.difference))
            cost.worst?.let { Metric(tr(R.string.smart_worst), usd.format(it)) }
            if (insights.usdcUsd == null) Text(tr(R.string.smart_parity), color = accent, style = MaterialTheme.typography.bodySmall)
            if (insights.oldTrade) Text(tr(R.string.smart_stale), color = Color(0xFFFFAA83))
            Text(tr(R.string.smart_sizes), color = paper, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (size in amounts) {
                    val comparison = (if (size == selected) quote else estimates[size]?.quote)?.cost(reference, insights.usdcUsd)?.comparison
                    Column(Modifier.weight(1f).background(if (size == selected) Color(0xFF5D4933) else Color(0xFF241F19),
                        RoundedCornerShape(8.dp)).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(size.toString(), color = paper, style = MaterialTheme.typography.labelMedium)
                        Text(comparison?.let { String.format(locale, "%+.2f%%", it.spreadBps.movePointLeft(2)) }
                            ?: if (pending) "…" else "—", color = when(comparison?.fairness) {
                                PriceFairness.Fair -> Color(0xFFA8E6B0)
                                PriceFairness.Overpriced -> Color(0xFFFFAA83)
                                else -> accent
                            }, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text(tr(R.string.smart_estimates), color = paper, style = MaterialTheme.typography.bodySmall)
        }
    }
}
