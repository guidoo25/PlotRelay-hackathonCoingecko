package com.example.plotrelay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import org.json.JSONObject

internal fun PlotRelayMosaicRenderer.drawChartCard(
    canvas: Canvas, chart: JSONObject, bounds: RectF, placement: MosaicPlacement? = null,
) {
    if (chart.optString("visualization") == "balance-v1") {
        drawBalanceCard(canvas, chart, bounds)
        return
    }
    if (WidgetVisualizations.draw(canvas, chart, bounds, bitmapsByKey, placement)) return
    val radius = 26f
    val bgPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cardBackground ?: Color.parseColor("#161616")
        }
    canvas.drawRoundRect(bounds, radius, radius, bgPaint)

    val borderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(30, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
    canvas.drawRoundRect(bounds, radius, radius, borderPaint)

    val pad = 18f
    val metric = chart.optString("metric", "base_token_price_usd")
    val pool = chart.optString("pool", "")
    val colors = resolveColors(chart)
    val label = metricLabel(metric)
    val shortPool = chart.optString("tokenSymbol").ifBlank {
        if (pool.length > 10) "${pool.take(4)}…${pool.takeLast(4)}" else pool
    }

    // Header badge
    val badgePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(26, 255, 255, 255) }
    val labelPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    val labelW = labelPaint.measureText(label)
    val pillRect =
        RectF(
            bounds.left + pad,
            bounds.top + pad,
            bounds.left + pad + labelW + 24f,
            bounds.top + pad + 34f,
        )
    canvas.drawRoundRect(pillRect, 17f, 17f, badgePaint)
    canvas.drawText(label, pillRect.left + 12f, pillRect.top + 23f, labelPaint)

    if (shortPool.isNotEmpty() && bounds.width() > 300f) {
        val poolPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(140, 255, 255, 255)
                textSize = 19f
            }
        canvas.drawText(shortPool, pillRect.right + 10f, pillRect.top + 23f, poolPaint)
    }

    val plotRect =
        RectF(bounds.left + pad, pillRect.bottom + 14f, bounds.right - pad, bounds.bottom - 34f)

    val ohlcv = ohlcvByPool[pool]
    if (metric == "pool_delta_summary") {
        drawPoolDeltaCard(
            canvas,
            plotRect,
            pool,
            shortPool,
            ohlcv,
            compareByPool[pool],
            chart,
            colors,
        )
        drawStickers(canvas, plotRect, chart.optJSONArray("stickers"))
    } else if (
        (metric == "base_token_price_usd" || metric == "volume_interval_usd") &&
            ohlcv != null &&
            ohlcv.size >= 2 &&
            plotRect.height() > 20f
    ) {
        val idx = if (metric == "volume_interval_usd") 5 else 4
        val values = ohlcv.map { it[idx] }
        drawSeries(canvas, plotRect, values, colors, chart)

        // Top-right latest value pill
        val valText = formatValue(values.last(), isCurrency = true)
        val valPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.first()
                textSize = 21f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
        val vw = valPaint.measureText(valText)
        val vPill =
            RectF(plotRect.right - vw - 22f, plotRect.top, plotRect.right, plotRect.top + 34f)
        canvas.drawRoundRect(
            vPill,
            14f,
            14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 0, 0, 0) },
        )
        canvas.drawText(valText, vPill.left + 11f, vPill.top + 23f, valPaint)

        drawStickers(
            canvas,
            plotRect,
            chart.optJSONArray("stickers") ?: randomMoodSticker(values),
            values,
            chart.optString("chartType"),
        )
    } else {
        val attrs = compareByPool[pool]
        val single = extractSingleMetric(attrs, metric)
        val bigPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.first()
                textSize = if (bounds.width() < 260f) 28f else 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
        canvas.drawText(
            single ?: if (isEn) "No data" else "Sin datos",
            plotRect.centerX(),
            plotRect.centerY() + 10f,
            bigPaint,
        )
    }

    val footPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(115, 255, 255, 255)
            textSize = 17f
        }
    canvas.drawText(
        if (isEn) "Data by CoinGecko" else "Datos de CoinGecko",
        bounds.left + pad,
        bounds.bottom - 12f,
        footPaint,
    )
}
