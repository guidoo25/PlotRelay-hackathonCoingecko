package com.example.plotrelay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import org.json.JSONObject

internal fun PlotRelayMosaicRenderer.drawPoolDeltaCard(
    canvas: Canvas,
    rect: RectF,
    pool: String,
    shortPool: String,
    ohlcv: List<DoubleArray>?,
    compareAttrs: JSONObject?,
    chart: JSONObject,
    colors: List<Int>,
) {
    val analysis = PlotRelayMosaicRenderer.analyzeDelta(ohlcv)
    val pctChange = analysis.pctChange
    val volMultiple = analysis.volMultiple
    val mood = analysis.mood

    val rawPair = compareAttrs?.optString("name", "") ?: ""
    val cleanPair =
        if (rawPair.isNotEmpty() && rawPair != "null") {
            val paren = rawPair.indexOf('(')
            if (paren > 2) rawPair.substring(0, paren).trim() else rawPair.trim()
        } else {
            shortPool
        }
    val liqRaw = compareAttrs?.optString("reserve_in_usd", "") ?: ""
    val liqText =
        if (liqRaw.isNotEmpty() && liqRaw != "null") formatSpanishCompactUsd(liqRaw) else null

    val customMoodId = chart.optJSONObject("moodStickers")?.optString(mood, "")
    val moodStickerId =
        if (!customMoodId.isNullOrEmpty() && customMoodId != "null") {
            customMoodId
        } else {
            defaultMoodStickers["$pool:$mood"]
                ?: defaultMoodStickers[mood]
                ?: PlotRelayMosaicRenderer.defaultStickerIdForMood(mood)
        }

    val compact = rect.width() < 320f
    val stickerSize = if (compact) 52f else 66f
    val textMaxW = rect.width() - stickerSize - 14f

    val subPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 255, 255, 255)
            textSize = if (compact) 16f else 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    val pctColor =
        when {
            pctChange == null -> Color.argb(190, 255, 255, 255)
            pctChange >= 0.5 -> Color.parseColor("#B8FF8D")
            pctChange <= -0.5 -> Color.parseColor("#E5AFAF")
            else -> Color.WHITE
        }
    val bodyPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pctColor
            textSize = if (compact) 18f else 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    val liqPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 255, 255, 255)
            textSize = if (compact) 16.5f else 18.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

    val sentence = buildHeadlineSentence(pctChange, volMultiple)
    val wrapped = wrapLines(sentence, bodyPaint, textMaxW, maxLines = 3)

    var y = rect.top + 18f
    val subSuffix = if (isEn) "Last closed hour" else "Última hora cerrada"
    canvas.drawText(
        "$cleanPair · $subSuffix".takeWhileWidth(subPaint, textMaxW),
        rect.left,
        y,
        subPaint,
    )
    y += if (compact) 22f else 25f
    val lineStep = if (compact) 21f else 24f
    for (line in wrapped) {
        canvas.drawText(line, rect.left, y, bodyPaint)
        y += lineStep
    }
    if (liqText != null) {
        y += 2f
        val liqPrefix = if (isEn) "Current liquidity" else "Liquidez actual"
        canvas.drawText(
            "$liqPrefix: $liqText".takeWhileWidth(liqPaint, textMaxW),
            rect.left,
            y,
            liqPaint,
        )
    }

    // Draw mood sticker box on the right
    val badgeRect =
        RectF(
            rect.right - stickerSize,
            rect.centerY() - stickerSize / 2f,
            rect.right,
            rect.centerY() + stickerSize / 2f,
        )
    canvas.drawRoundRect(
        badgeRect,
        16f,
        16f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(22, 255, 255, 255) },
    )
    val bmp = bitmapsByKey["stk:$moodStickerId"]
    if (bmp != null) {
        val inner =
            RectF(
                badgeRect.left + 6f,
                badgeRect.top + 6f,
                badgeRect.right - 6f,
                badgeRect.bottom - 6f,
            )
        canvas.drawBitmap(bmp, null, inner, Paint(Paint.ANTI_ALIAS_FLAG))
    } else {
        val glyph =
            when (moodStickerId) {
                "rocket-v1",
                "stonks-v1",
                "chart-up-v1" -> "🚀"
                "this-is-fine-v1",
                "chart-down-v1" -> "🐶"
                "cobweb-v1" -> "🕸️"
                "flame-v1" -> "🔥"
                else -> "👀"
            }
        canvas.drawText(
            glyph,
            badgeRect.centerX() - 14f,
            badgeRect.centerY() + 10f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 28f },
        )
    }
}

private fun PlotRelayMosaicRenderer.buildHeadlineSentence(pct: Double?, vol: Double?): String {
    if (pct == null) {
        return if (isEn) "No recent closed-hour data"
        else "Sin datos recientes de la última hora cerrada"
    }
    val rawPct = String.format(locale, "%.1f", abs(pct))
    val absStr = if (isEn) rawPct else rawPct.replace('.', ',')
    val pricePart =
        if (isEn) {
            when {
                pct >= 0.1 -> "Price rose $absStr%"
                pct <= -0.1 -> "Price dropped $absStr%"
                else -> "Price stayed flat"
            }
        } else {
            when {
                pct >= 0.1 -> "El precio subió $absStr %"
                pct <= -0.1 -> "El precio bajó $absStr %"
                else -> "El precio se mantuvo estable"
            }
        }
    if (vol == null) return pricePart
    val rawVol = String.format(locale, "%.1f", vol)
    val volStr = if (isEn) rawVol else rawVol.replace('.', ',')
    val volPart =
        if (isEn) {
            when {
                vol >= 3.0 -> "on over 3× normal volume ($volStr×)"
                vol >= 2.0 -> "on more than 2× normal volume"
                vol >= 1.3 -> "on higher volume than usual ($volStr×)"
                vol <= 0.6 -> "on low volume ($volStr× normal)"
                else -> "on normal volume"
            }
        } else {
            when {
                vol >= 3.0 -> "con más del triple del volumen habitual ($volStr×)"
                vol >= 2.0 -> "con más del doble del volumen habitual"
                vol >= 1.3 -> "con más volumen de lo habitual ($volStr×)"
                vol <= 0.6 -> "con poco volumen ($volStr× de lo habitual)"
                else -> "con volumen habitual"
            }
        }
    return "$pricePart $volPart"
}

private fun PlotRelayMosaicRenderer.wrapLines(
    text: String,
    paint: Paint,
    maxWidth: Float,
    maxLines: Int,
): List<String> {
    val words = text.split(" ")
    val lines = mutableListOf<String>()
    var current = ""
    for ((index, word) in words.withIndex()) {
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (paint.measureText(candidate) <= maxWidth) {
            current = candidate
        } else {
            if (current.isNotEmpty()) {
                lines.add(current)
                if (lines.size == maxLines - 1) {
                    val remaining = words.drop(index).joinToString(" ")
                    lines.add(remaining.takeWhileWidth(paint, maxWidth))
                    return lines
                }
            }
            current = word
        }
    }
    if (current.isNotEmpty() && lines.size < maxLines) {
        lines.add(current)
    }
    return lines
}

private fun String.takeWhileWidth(paint: Paint, maxWidth: Float): String {
    if (paint.measureText(this) <= maxWidth) return this
    var end = length
    while (end > 3 && paint.measureText(substring(0, end) + "…") > maxWidth) {
        end--
    }
    return substring(0, end) + "…"
}

private fun PlotRelayMosaicRenderer.formatSpanishCompactUsd(raw: String): String {
    val num = raw.replace(",", "").trim().toDoubleOrNull() ?: return "$$raw"
    return when {
        num >= 1_000_000_000 -> String.format(locale, "$%.2f B", num / 1_000_000_000)
        num >= 1_000_000 -> String.format(locale, "$%.1f M", num / 1_000_000)
        num >= 1_000 -> {
            val k = (num / 1_000.0).roundToInt()
            if (isEn) "\$${k}K" else "\$$k mil"
        }
        else -> formatValue(num, isCurrency = true)
    }
}

internal fun PlotRelayMosaicRenderer.drawBalanceCard(canvas: Canvas, chart: JSONObject, bounds: RectF) {
    val data = balanceData(chart)
    canvas.drawRoundRect(
        bounds,
        26f,
        26f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FBF8FF") },
    )
    val compact = bounds.width() < 300f
    val font = if (compact) 17f else 23f
    fun label(text: String, x: Float, y: Float, color: Int, size: Float = font) {
        canvas.drawText(
            text,
            x,
            y,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
        )
    }
    label(
        if (isEn) "Buys vs. sells" else "Compras vs. ventas",
        bounds.centerX(),
        bounds.top + font + 10,
        Color.parseColor("#302843"),
    )
    if (data == null) {
        label(
            if (isEn) "No trading data" else "Sin datos de operaciones",
            bounds.centerX(),
            bounds.centerY(),
            Color.parseColor("#6A607E"),
            font * .8f,
        )
        return
    }
    val image = bitmapsByKey["viz:balance-v1:${data.frame}"]
    val body =
        RectF(
            bounds.left + 8,
            bounds.top + font + 18,
            bounds.right - 8,
            bounds.bottom - font * 2.6f,
        )
    image?.let {
        val scale = min(body.width() / it.width, body.height() / it.height)
        val w = it.width * scale
        val h = it.height * scale
        canvas.drawBitmap(
            it,
            null,
            RectF(
                body.centerX() - w / 2,
                body.centerY() - h / 2,
                body.centerX() + w / 2,
                body.centerY() + h / 2,
            ),
            Paint(Paint.ANTI_ALIAS_FLAG),
        )
    }
    label(
        "${if(isEn) "Buys" else "Compras"} ${data.frame}%",
        bounds.left + bounds.width() * .25f,
        bounds.bottom - font * 1.25f,
        Color.parseColor("#245C51"),
        font * .85f,
    )
    label(
        "${if(isEn) "Sells" else "Ventas"} ${100-data.frame}%",
        bounds.left + bounds.width() * .75f,
        bounds.bottom - font * 1.25f,
        Color.parseColor("#644187"),
        font * .85f,
    )
    label(
        if (isEn) "24h · CoinGecko" else "24 h · CoinGecko",
        bounds.centerX(),
        bounds.bottom - 8,
        Color.parseColor("#6A607E"),
        font * .6f,
    )
}
