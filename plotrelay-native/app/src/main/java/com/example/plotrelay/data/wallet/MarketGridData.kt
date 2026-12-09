package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

internal const val ORDER_FLOW_GRID = "order-flow-grid-v1"
internal const val GM_REKT_CLOCK = "gm-rekt-clock-v1"

internal data class MarketGridScene(val artboard: String, val machine: String, val width: Int, val height: Int)

internal val marketGridScenes = mapOf(
    ORDER_FLOW_GRID to MarketGridScene("Order-Flow Grid", "Order flow motion", 660, 490),
    GM_REKT_CLOCK to MarketGridScene("GM REKT Clock", "Clock motion", 680, 385),
)

internal data class MarketGridData(
    val labels: Map<String, String>,
    val states: Map<String, Boolean>,
    val hiddenSlots: List<Int>,
    val logos: Map<String, ByteArray>,
)

internal suspend fun prepareMarketGrid(
    id: String, snapshot: JSONObject, data: WalletSessionData, locale: Locale,
    allowNetwork: Boolean = true,
): MarketGridData {
    val flow = id == ORDER_FLOW_GRID
    val count = if (flow) 6 else 4
    val labels = linkedMapOf<String, String>()
    val states = linkedMapOf<String, Boolean>()
    val hidden = mutableListOf<Int>()
    val logos = mutableMapOf<String, ByteArray>()
    val assets = if (flow) snapshot.optJSONArray("tokens")?.objects().orEmpty()
    else snapshot.optJSONArray("balances")?.objects().orEmpty()
        .filter { it.optDouble("value_usd") > 0 && it.optDouble("value_usd").isFinite() }
        .sortedByDescending { it.optDouble("value_usd") }
        .distinctBy { it.walletAssetMint() }
    val percent = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
    val spanish = locale.language == "es"
    var buyCount = 0
    var sellCount = 0
    var current = 0.0
    var previous = 0.0
    var rated = 0
    for (index in 1..count) {
        val field = "slot$index"
        val asset = assets.getOrNull(index - 1)
        val metric = if (asset == null) null else if (flow) {
            val buys = asset.optDouble("buys")
            val sells = asset.optDouble("sells")
            if (buys.isFinite() && sells.isFinite() && buys >= 0 && sells >= 0 && buys != sells)
                if (buys > sells) 100 * buys / (buys + sells) else -100 * sells / (buys + sells)
            else null
        } else asset.optDouble("h24_price_change_percentage").takeIf { it.isFinite() && it >= -100 }
        if (asset == null || metric == null) {
            hidden.add(index)
            continue
        }
        val positive = metric >= 0
        val symbol = asset.optString("symbol").take(12)
        if (flow) {
            if (positive) buyCount++ else sellCount++
            val direction = if (spanish) (if (positive) "COMP." else "VENTA")
                else if (positive) "BUY" else "SELL"
            labels["${field}FlowText"] = "${percent.format(kotlin.math.abs(metric))}% $direction"
            states["${field}IsBullish"] = positive
        } else {
            labels["${field}Symbol"] = symbol
            labels["${field}Pct"] = (if (positive) "+" else "−") + percent.format(kotlin.math.abs(metric)) + "%"
            states["${field}IsPumping"] = positive
            if (metric > -100) {
                val value = asset.getDouble("value_usd")
                rated++
                current += value
                previous += value / (1.0 + metric / 100)
            }
        }
        val bytes = if (allowNetwork) data.icon(asset) else null
        logos["${field}Logo"] = if (id == ORDER_FLOW_GRID) gridLogo(bytes, symbol, size = 32, circular = true) else gridLogo(bytes, symbol)
    }
    if (flow) {
        labels["footerText"] = if (spanish) "$buyCount COMPRA · $sellCount VENTA" else "$buyCount BUY · $sellCount SELL"
        if (hidden.isNotEmpty()) labels["footerText"] += if (spanish) " · SIN DOMINIO ${hidden.size}" else " · NO SIGNAL ${hidden.size}"
    } else {
        val change = if (previous > 0 && rated == minOf(count, assets.size))
            ((current / previous - 1) * 100).takeIf { it.isFinite() } else null
        val up = change == null || change >= 0
        labels["marketMoodText"] = if (change == null) "24H · —"
            else (if (up) "GM · +" else "REKT · −") + percent.format(kotlin.math.abs(change)) + "%"
        states["marketIsPositive"] = up
    }
    return MarketGridData(labels, states, hidden, logos)
}

internal fun clockFields(locale: Locale, now: ZonedDateTime = ZonedDateTime.now()): Map<String, String> {
    val format = "HH:mm"
    return mapOf(
        "clockText" to now.format(DateTimeFormatter.ofPattern(format, locale)),
        "dateText" to now.format(DateTimeFormatter.ofPattern("EEE · MMM dd", locale)).uppercase(locale),
    )
}

internal fun drawClockEmptySlots(canvas: Canvas, hidden: List<Int>) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    hidden.forEach { index ->
        val x = 21f + 326f * ((index - 1) % 2)
        val y = 154f + 111f * ((index - 1) / 2)
        val bounds = RectF(x, y, x + 312, y + 98)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF161B26.toInt()
        canvas.drawRoundRect(bounds, 15f, 15f, paint)
        paint.color = 0xFFBAC3D2.toInt()
        paint.textSize = 30f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("—", bounds.centerX(), bounds.centerY() + 10, paint)
    }
}

internal fun gridLogo(
    bytes: ByteArray?,
    symbol: String,
    size: Int = 18,
    circular: Boolean = false,
): ByteArray {
    val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val half = size / 2f
    if (circular) {
        val clip = android.graphics.Path().apply {
            addCircle(half, half, half, android.graphics.Path.Direction.CW)
        }
        canvas.clipPath(clip)
    }
    val source = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    if (source != null) {
        val scale = size.toFloat() / minOf(source.width, source.height).coerceAtLeast(1)
        val x = source.width * scale / 2f
        val y = source.height * scale / 2f
        canvas.drawBitmap(source, null, RectF(half - x, half - y, half + x, half + y), paint)
        source.recycle()
    } else {
        paint.color = Color.GRAY
        canvas.drawCircle(half, half, half, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = (size * 0.44f).coerceAtLeast(8f)
        canvas.drawText(symbol.take(2), half, half + paint.textSize * 0.35f, paint)
    }
    return try {
        ByteArrayOutputStream().use { output ->
            result.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
    } finally {
        result.recycle()
    }
}


internal fun Canvas.fitOriginalArtboard(width: Float, height: Float, originalWidth: Int, originalHeight: Int) {
    val scale = minOf(width / originalWidth, height / originalHeight)
    translate((width - originalWidth * scale) / 2, (height - originalHeight * scale) / 2)
    scale(scale, scale)
}
