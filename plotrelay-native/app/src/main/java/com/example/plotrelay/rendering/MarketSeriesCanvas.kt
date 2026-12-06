package com.example.plotrelay

import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import org.json.JSONArray
import org.json.JSONObject

internal fun PlotRelayMosaicRenderer.drawSeries(
    canvas: Canvas,
    rect: RectF,
    values: List<Double>,
    colors: List<Int>,
    chart: JSONObject,
) {
    val low = values.minOrNull() ?: 0.0
    val high = values.maxOrNull() ?: 0.0
    val range = high - low
    val type = chart.optString("chartType", "area")
    val textureId = chart.optString("textureId", "")
    val textureMode = chart.optString("textureMode", "tile")
    val lineWidth = chart.optDouble("lineWidth", 3.5).toFloat().coerceIn(2f, 12f)
    val texBitmap =
        if (textureId.isNotEmpty() && textureId != "null") bitmapsByKey["tex:$textureId"]
        else null

    val shaderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.first()
            if (texBitmap != null) {
                val shader =
                    BitmapShader(texBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                val matrix = Matrix().apply { setScale(0.65f, 0.65f) }
                shader.setLocalMatrix(matrix)
                this.shader = shader
            }
        }

    if (type == "bars") {
        val maxV = max(high, 0.0)
        val step = rect.width() / values.size
        val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.first() }
        for ((i, v) in values.withIndex()) {
            val h =
                if (maxV <= 0.0) 0f
                else ((v / maxV).coerceIn(0.0, 1.0) * rect.height()).toFloat()
            val barRect =
                RectF(
                    rect.left + i * step,
                    rect.bottom - h,
                    rect.left + i * step + step * 0.78f,
                    rect.bottom,
                )
            canvas.drawRoundRect(barRect, 4f, 4f, solidPaint)
            if (texBitmap != null) {
                canvas.drawRoundRect(barRect, 4f, 4f, shaderPaint)
            }
        }
        drawEffects(canvas, rect, values, chart)
        return
    }

    val plot = Path()
    for (i in values.indices) {
        val x = rect.left + rect.width() * i / (values.size - 1)
        val norm = if (range == 0.0) 0.5 else 0.82 - 0.62 * (values[i] - low) / range
        val y = rect.top + (rect.height() * norm).toFloat()
        if (i == 0) plot.moveTo(x, y) else plot.lineTo(x, y)
    }

    if (type == "area") {
        val fill =
            Path(plot).apply {
                lineTo(rect.right, rect.bottom)
                lineTo(rect.left, rect.bottom)
                close()
            }
        val gradColors =
            colors.map { Color.argb(95, Color.red(it), Color.green(it), Color.blue(it)) } +
                listOf(
                    Color.argb(
                        15,
                        Color.red(colors.last()),
                        Color.green(colors.last()),
                        Color.blue(colors.last()),
                    )
                )
        canvas.drawPath(
            fill,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader =
                    LinearGradient(
                        0f,
                        rect.top,
                        0f,
                        rect.bottom,
                        gradColors.toIntArray(),
                        null,
                        Shader.TileMode.CLAMP,
                    )
            },
        )
        if (texBitmap != null && textureMode == "tile") {
            canvas.drawPath(fill, shaderPaint)
        }
    }

    if (texBitmap != null && textureMode == "tile") {
        canvas.drawPath(
            plot,
            Paint(shaderPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(9f, lineWidth * 2f)
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            },
        )
    }

    canvas.drawPath(
        plot,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.first()
            style = Paint.Style.STROKE
            strokeWidth = lineWidth
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        },
    )

    if (texBitmap != null && textureMode == "stamp") {
        val pm = PathMeasure(plot, false)
        val len = pm.length
        val extent = lineWidth * 3f + 14f
        val pos = FloatArray(2)
        val tan = FloatArray(2)
        val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {}
        var d = extent / 2f
        while (d < len) {
            pm.getPosTan(d, pos, tan)
            val angle = Math.toDegrees(atan2(tan[1].toDouble(), tan[0].toDouble())).toFloat()
            canvas.save()
            canvas.translate(pos[0], pos[1])
            canvas.rotate(angle)
            val dst = RectF(-extent / 2f, -extent / 2f, extent / 2f, extent / 2f)
            canvas.drawBitmap(texBitmap, null, dst, stampPaint)
            canvas.restore()
            d += extent
        }
    }
    drawEffects(canvas, rect, values, chart)
}

internal fun PlotRelayMosaicRenderer.randomMoodSticker(values: List<Double>): JSONArray {
    val first = values.firstOrNull() ?: return JSONArray()
    val change = if (first == 0.0) 0.0 else (values.last() - first) / kotlin.math.abs(first)
    val mood =
        when {
            change > .005 -> "bullish"
            change < -.005 -> "bearish"
            else -> "neutral"
        }
    return JSONArray()
        .put(
            JSONObject()
                .put("assetId", defaultMoodStickers[mood] ?: PlotRelayMosaicRenderer.defaultStickerIdForMood(mood))
                .put(
                    "anchor",
                    if (mood == "bullish") "high"
                    else if (mood == "bearish") "low" else "latest",
                )
                .put("x", .8)
                .put("y", .25)
        )
}

internal fun PlotRelayMosaicRenderer.seriesPoint(
    rect: RectF,
    values: List<Double>,
    anchor: String,
    type: String,
): Pair<Float, Float> {
    val low = values.minOrNull() ?: 0.0
    val high = values.maxOrNull() ?: 0.0
    val index =
        when (anchor) {
            "high" -> values.indexOf(high)
            "low" -> values.indexOf(low)
            else -> values.lastIndex
        }.coerceAtLeast(0)
    val value = values.getOrElse(index) { 0.0 }
    val x =
        if (type == "bars")
            rect.left + rect.width() * (index + .39f) / values.size.coerceAtLeast(1)
        else rect.left + rect.width() * index / (values.size - 1).coerceAtLeast(1)
    val y =
        if (type == "bars")
            rect.bottom - (if (high <= 0) 0f else (value / high).toFloat()) * rect.height()
        else
            rect.top +
                rect.height() *
                    (if (high == low) .5f
                    else (.82 - .62 * (value - low) / (high - low)).toFloat())
    return x to y
}

internal fun PlotRelayMosaicRenderer.drawEffects(canvas: Canvas, rect: RectF, values: List<Double>, chart: JSONObject) {
    val effects = chart.optJSONArray("effects") ?: return
    val size = min(rect.width(), rect.height()).times(.2f).coerceIn(24f, 65f)
    effects.objects().take(3).forEach { effect ->
        val kind = effect.optString("kind")
        val (px, py) =
            seriesPoint(
                rect,
                values,
                effect.optString("anchor", "high"),
                chart.optString("chartType"),
            )
        val x =
            px.coerceIn(rect.left + size / 2, max(rect.left + size / 2, rect.right - size / 2))
        val y =
            py.coerceIn(rect.top + size / 2, max(rect.top + size / 2, rect.bottom - size / 2))
        val color =
            when (kind) {
                "radioactive" -> Color.rgb(178, 255, 66)
                "electric" -> Color.rgb(99, 228, 255)
                else -> Color.rgb(255, 153, 31)
            }
        val wave = kotlin.math.sin(animationPhase * 2 * Math.PI).toFloat()
        val radius = size * (.8f + wave * .12f)
        canvas.drawCircle(
            x,
            y,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader =
                    android.graphics.RadialGradient(
                        x,
                        y,
                        radius,
                        intArrayOf(
                            Color.argb(
                                115,
                                Color.red(color),
                                Color.green(color),
                                Color.blue(color),
                            ),
                            Color.TRANSPARENT,
                        ),
                        null,
                        Shader.TileMode.CLAMP,
                    )
            },
        )
        val id =
            when (kind) {
                "radioactive" -> "radioactive-v1"
                "electric" -> "lightning-v1"
                else -> "flame-v1"
            }
        bitmapsByKey["stk:$id"]?.let { image ->
            canvas.save()
            if (kind == "radioactive") canvas.rotate(animationPhase * 360f, x, y)
            val h = size * (1 + wave * .12f)
            canvas.drawBitmap(
                image,
                null,
                RectF(x - size / 2, y - h / 2, x + size / 2, y + h / 2),
                Paint(Paint.ANTI_ALIAS_FLAG),
            )
            canvas.restore()
        }
        repeat(6) { particle ->
            val progress = (animationPhase + particle / 6f) % 1f
            val angle = particle * Math.PI / 3
            val dx =
                if (kind == "fire") kotlin.math.sin(angle).toFloat() * size * .32f
                else kotlin.math.cos(angle).toFloat() * size * progress
            val dy =
                if (kind == "fire") -size * progress
                else kotlin.math.sin(angle).toFloat() * size * progress
            canvas.drawCircle(
                x + dx,
                y + dy,
                2f + 2f * (1 - progress),
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    alpha = (220 * (1 - progress)).toInt()
                },
            )
        }
    }
}

internal fun PlotRelayMosaicRenderer.drawStickers(
    canvas: Canvas,
    rect: RectF,
    stickers: JSONArray?,
    values: List<Double> = emptyList(),
    type: String = "area",
) {
    if (stickers == null) return
    for (i in 0 until stickers.length()) {
        val s = stickers.optJSONObject(i) ?: continue
        val id = s.optString("assetId", "")
        val anchor = s.optString("anchor", "free")
        val point =
            if (anchor != "free" && values.size >= 2) seriesPoint(rect, values, anchor, type)
            else null
        val size =
            (min(rect.width(), rect.height()) * .28f * s.optDouble("scale", 1.0).toFloat())
                .coerceIn(30f, 140f)
        val x =
            (point?.first ?: (rect.left + rect.width() * s.optDouble("x", 0.8).toFloat()))
                .coerceIn(
                    rect.left + size / 2,
                    max(rect.left + size / 2, rect.right - size / 2),
                )
        val y =
            (point?.second ?: (rect.top + rect.height() * s.optDouble("y", 0.25).toFloat()))
                .coerceIn(rect.top + size / 2, max(rect.top + size / 2, rect.bottom - size / 2))
        val bmp = bitmapsByKey["stk:$id"]
        if (bmp != null) {
            canvas.drawBitmap(
                bmp,
                null,
                RectF(x - size / 2, y - size / 2, x + size / 2, y + size / 2),
                Paint(Paint.ANTI_ALIAS_FLAG),
            )
        } else {
            val glyph =
                when (id) {
                    "flame-v1" -> "🔥"
                    "cobweb-v1" -> "🕸️"
                    "rocket-v1" -> "🚀"
                    else -> "🪐"
                }
            canvas.drawText(
                glyph,
                x - 14f,
                y + 10f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 28f },
            )
        }
    }
}

internal fun PlotRelayMosaicRenderer.resolveColors(chart: JSONObject): List<Int> {
    val arr = chart.optJSONArray("colors")
    if (arr != null && arr.length() >= 2) {
        val parsed = mutableListOf<Int>()
        for (i in 0 until arr.length()) {
            runCatching { parsed.add(Color.parseColor(arr.getString(i))) }
        }
        if (parsed.size >= 2) return parsed
    }
    return if (chart.optString("preset") == "lava-v1") {
        listOf(
            Color.parseColor("#FFD166"),
            Color.parseColor("#FF7518"),
            Color.parseColor("#BA2449"),
        )
    } else {
        listOf(Color.parseColor("#B6A8FF"), Color.parseColor("#7761ED"))
    }
}

internal fun PlotRelayMosaicRenderer.extractSingleMetric(attrs: JSONObject?, metric: String): String? {
    if (attrs == null) return null
    return when (metric) {
        "transactions.h24" -> {
            val t = attrs.optJSONObject("transactions")?.optJSONObject("h24") ?: return null
            "${t.optInt("buys") + t.optInt("sells")}"
        }
        "volume_usd.h24" -> {
            val v = attrs.optJSONObject("volume_usd")?.optString("h24", "") ?: ""
            if (v.isEmpty() || v == "null") null else formatCompactUsd(v)
        }
        else -> {
            val v = attrs.optString(metric, "")
            if (v.isEmpty() || v == "null") null else formatCompactUsd(v)
        }
    }
}

internal fun PlotRelayMosaicRenderer.formatCompactUsd(raw: String): String {
    val num = raw.toDoubleOrNull() ?: return "$$raw"
    return when {
        num >= 1_000_000_000 -> String.format(locale, "$%.2fB", num / 1_000_000_000)
        num >= 1_000_000 -> String.format(locale, "$%.2fM", num / 1_000_000)
        num >= 1_000 -> String.format(locale, "$%.1fK", num / 1_000)
        else -> formatValue(num, isCurrency = true)
    }
}

internal fun PlotRelayMosaicRenderer.formatValue(value: Double, isCurrency: Boolean): String {
    val prefix = if (isCurrency) "$" else ""
    return when {
        value >= 100 -> String.format(locale, "%s%.2f", prefix, value)
        value >= 1 -> String.format(locale, "%s%.3f", prefix, value)
        else -> String.format(locale, "%s%.6f", prefix, value)
    }
}

internal fun PlotRelayMosaicRenderer.metricLabel(metric: String): String =
    when (metric) {
        "base_token_price_usd" -> if (isEn) "Price (USD)" else "Precio (USD)"
        "volume_interval_usd" -> if (isEn) "Hourly Vol" else "Volumen/h"
        "pool_delta_summary" -> if (isEn) "What changed" else "Qué cambió"
        "transactions.h24" -> if (isEn) "24h Trades" else "Operaciones 24 h"
        "volume_usd.h24" -> if (isEn) "24h Volume" else "Volumen 24 h"
        "reserve_in_usd" -> if (isEn) "Liquidity (USD)" else "Liquidez (USD)"
        else -> if (isEn) "Metric" else "Métrica"
    }
