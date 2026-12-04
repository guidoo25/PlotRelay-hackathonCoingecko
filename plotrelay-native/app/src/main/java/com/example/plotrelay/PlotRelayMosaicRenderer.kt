package com.example.plotrelay

import android.graphics.Bitmap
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
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

class PlotRelayMosaicRenderer(
    private val ohlcvByPool: Map<String, List<DoubleArray>>,
    private val compareByPool: Map<String, JSONObject>,
    private val bitmapsByKey: Map<String, Bitmap>,
    private val defaultMoodStickers: Map<String, String> = emptyMap(),
    private val locale: Locale = Locale.getDefault(),
    private val cardBackground: Int? = null,
) {
    private var animationPhase = 0f
    private val isEn: Boolean
        get() = locale.language == "en"

    data class DeltaAnalysis(
        val pctChange: Double?,
        val volMultiple: Double?,
        val closedTimestamp: Long,
        val mood: String,
    )

    companion object {
        fun defaultStickerIdForMood(mood: String): String =
            when (mood) {
                "bullish" -> "rocket-v1"
                "bearish" -> "this-is-fine-v1"
                else -> "do-something-v1"
            }

        fun analyzeDelta(ohlcv: List<DoubleArray>?): DeltaAnalysis {
            val nowSec = System.currentTimeMillis() / 1000.0
            val closed =
                if (
                    ohlcv != null &&
                        ohlcv.size >= 2 &&
                        ohlcv.last()[0] > 1_000_000_000.0 &&
                        (nowSec - ohlcv.last()[0]) < 3600.0
                ) {
                    ohlcv.dropLast(1)
                } else {
                    ohlcv ?: emptyList()
                }

            var pctChange: Double? = null
            var volMultiple: Double? = null
            var closedTs = 0L
            if (closed.isNotEmpty()) {
                val latest = closed.last()
                closedTs = latest[0].toLong()
                val open = latest[1]
                val close = latest[4]
                val lastVol = latest[5]
                if (open > 0.0) {
                    pctChange = ((close - open) / open) * 100.0
                }
                val history = closed.dropLast(1).takeLast(24).map { it[5] }.sorted()
                if (history.size >= 6) {
                    val mid = history.size / 2
                    val median =
                        if (history.size % 2 == 1) history[mid]
                        else (history[mid - 1] + history[mid]) / 2.0
                    if (median > 0.0) {
                        volMultiple = lastVol / median
                    }
                }
            }

            val mood =
                when {
                    (pctChange ?: 0.0) >= 1.5 ||
                        ((pctChange ?: 0.0) >= 0.3 && (volMultiple ?: 1.0) >= 1.5) -> "bullish"
                    (pctChange ?: 0.0) <= -1.5 -> "bearish"
                    else -> "neutral"
                }
            return DeltaAnalysis(pctChange, volMultiple, closedTs, mood)
        }
    }

    private val blockGap = 12f
    private val cellGap = 10f

    // The in-app carousel uses the Flutter media aspect ratio. Home rendering retains its original
    // path.
    fun renderCarousel(chart: JSONObject, width: Int = 640, height: Int = 520): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        drawChartCard(Canvas(bitmap), chart, RectF(0f, 0f, width.toFloat(), height.toFloat()))
        return bitmap
    }

    fun drawCarouselFrame(
        canvas: Canvas,
        chart: JSONObject,
        width: Int,
        height: Int,
        phase: Float,
    ) {
        animationPhase = phase
        drawChartCard(canvas, chart, RectF(0f, 0f, width.toFloat(), height.toFloat()))
    }

    fun render(blocks: JSONArray, width: Int = 900): Bitmap? {
        if (blocks.length() == 0) return null
        val w = width.toFloat()
        val blockHeights = FloatArray(blocks.length())
        var totalHeight = 0f
        for (i in 0 until blocks.length()) {
            val h = measureBlockHeight(blocks.getJSONObject(i))
            blockHeights[i] = h
            totalHeight += h
            if (i > 0) totalHeight += blockGap
        }
        val finalH = max(160, totalHeight.toInt())
        val output = Bitmap.createBitmap(width, finalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        var y = 0f
        for (i in 0 until blocks.length()) {
            val block = blocks.getJSONObject(i)
            val bh = blockHeights[i]
            drawBlock(canvas, block, RectF(0f, y, w, y + bh))
            y += bh + blockGap
        }
        return output
    }

    private fun measureBlockHeight(block: JSONObject): Float {
        val mode = block.optString("mode", "mosaic4")
        val cells = block.optJSONArray("cells") ?: JSONArray()
        fun cellExtra(idx: Int): Float {
            val c = cells.optJSONObject(idx) ?: return 0f
            return if (c.optString("split") == "vertical") 120f else 0f
        }
        if (mode == "full1" || cells.length() == 1) return 320f + cellExtra(0)
        if (mode == "row2" || mode == "asymLeft2" || mode == "asymRight2") {
            return 280f + max(cellExtra(0), cellExtra(1))
        }
        if (mode == "row3" && cells.length() == 3) {
            var extra = 0f
            for (i in 0..2) extra = max(extra, cellExtra(i))
            return 250f + extra
        }
        if ((mode == "bentoLeft3" || mode == "bentoRight3") && cells.length() == 3) {
            val stackedVertical =
                cells.optJSONObject(1)?.optString("split") == "vertical" ||
                    cells.optJSONObject(2)?.optString("split") == "vertical" ||
                    cells.optJSONObject(0)?.optString("split") == "vertical"
            return if (stackedVertical) 520f else 440f
        }
        if (mode == "heroTop3" && cells.length() == 3) {
            return 250f + cellExtra(0) + cellGap + 230f + max(cellExtra(1), cellExtra(2))
        }
        if (mode == "bento4" && cells.length() == 4) {
            var bottomExtra = 0f
            for (i in 1..3) bottomExtra = max(bottomExtra, cellExtra(i))
            return 250f + cellExtra(0) + cellGap + 225f + bottomExtra
        }
        // mosaic4
        var rows = 0
        var usedInRow = 0
        var rowHeight = 0f
        var sum = 0f
        for (i in 0 until cells.length()) {
            val c = cells.getJSONObject(i)
            val span = c.optInt("span", 1).coerceIn(1, 2)
            val h = if (c.optString("split") == "vertical") 380f else 260f
            if (usedInRow + span > 2) {
                sum += rowHeight + cellGap
                rows++
                usedInRow = 0
                rowHeight = 0f
            }
            usedInRow += span
            rowHeight = max(rowHeight, h)
            if (usedInRow == 2) {
                sum += rowHeight
                if (i + 1 < cells.length()) sum += cellGap
                rows++
                usedInRow = 0
                rowHeight = 0f
            }
        }
        if (usedInRow > 0) sum += rowHeight
        return max(260f, sum)
    }

    private fun drawBlock(canvas: Canvas, block: JSONObject, bounds: RectF) {
        val mode = block.optString("mode", "mosaic4")
        val cells = block.optJSONArray("cells") ?: return
        val count = cells.length()
        if (count == 0) return

        if (mode == "full1" || count == 1) {
            drawCell(canvas, cells.getJSONObject(0), bounds)
            return
        }

        if ((mode == "row2" || mode == "asymLeft2" || mode == "asymRight2") && count == 2) {
            val totalW = bounds.width() - cellGap
            val w0 =
                when (mode) {
                    "asymLeft2" -> totalW * 2f / 3f
                    "asymRight2" -> totalW * 1f / 3f
                    else -> totalW / 2f
                }
            drawCell(
                canvas,
                cells.getJSONObject(0),
                RectF(bounds.left, bounds.top, bounds.left + w0, bounds.bottom),
            )
            drawCell(
                canvas,
                cells.getJSONObject(1),
                RectF(bounds.left + w0 + cellGap, bounds.top, bounds.right, bounds.bottom),
            )
            return
        }

        if (mode == "row3" && count == 3) {
            val eachW = (bounds.width() - cellGap * 2f) / 3f
            for (i in 0..2) {
                val left = bounds.left + i * (eachW + cellGap)
                drawCell(
                    canvas,
                    cells.getJSONObject(i),
                    RectF(left, bounds.top, left + eachW, bounds.bottom),
                )
            }
            return
        }

        if ((mode == "bentoLeft3" || mode == "bentoRight3") && count == 3) {
            val halfW = (bounds.width() - cellGap) / 2f
            val leftRect = RectF(bounds.left, bounds.top, bounds.left + halfW, bounds.bottom)
            val rightRect =
                RectF(bounds.left + halfW + cellGap, bounds.top, bounds.right, bounds.bottom)
            val tallRect = if (mode == "bentoLeft3") leftRect else rightRect
            val stackRect = if (mode == "bentoLeft3") rightRect else leftRect
            val tallIdx = if (mode == "bentoLeft3") 0 else 2
            val stackAIdx = if (mode == "bentoLeft3") 1 else 0
            val stackBIdx = if (mode == "bentoLeft3") 2 else 1

            drawCell(canvas, cells.getJSONObject(tallIdx), tallRect)
            val halfH = (stackRect.height() - cellGap) / 2f
            drawCell(
                canvas,
                cells.getJSONObject(stackAIdx),
                RectF(stackRect.left, stackRect.top, stackRect.right, stackRect.top + halfH),
            )
            drawCell(
                canvas,
                cells.getJSONObject(stackBIdx),
                RectF(
                    stackRect.left,
                    stackRect.top + halfH + cellGap,
                    stackRect.right,
                    stackRect.bottom,
                ),
            )
            return
        }

        if (mode == "heroTop3" && count == 3) {
            val topH = bounds.height() * 0.52f
            drawCell(
                canvas,
                cells.getJSONObject(0),
                RectF(bounds.left, bounds.top, bounds.right, bounds.top + topH),
            )
            val botTop = bounds.top + topH + cellGap
            val halfW = (bounds.width() - cellGap) / 2f
            drawCell(
                canvas,
                cells.getJSONObject(1),
                RectF(bounds.left, botTop, bounds.left + halfW, bounds.bottom),
            )
            drawCell(
                canvas,
                cells.getJSONObject(2),
                RectF(bounds.left + halfW + cellGap, botTop, bounds.right, bounds.bottom),
            )
            return
        }

        if (mode == "bento4" && count == 4) {
            val topH = bounds.height() * 0.52f
            drawCell(
                canvas,
                cells.getJSONObject(0),
                RectF(bounds.left, bounds.top, bounds.right, bounds.top + topH),
            )
            val botTop = bounds.top + topH + cellGap
            val eachW = (bounds.width() - cellGap * 2f) / 3f
            for (i in 1..3) {
                val left = bounds.left + (i - 1) * (eachW + cellGap)
                drawCell(
                    canvas,
                    cells.getJSONObject(i),
                    RectF(left, botTop, left + eachW, bounds.bottom),
                )
            }
            return
        }

        // mosaic4 default 2x2
        val halfW = (bounds.width() - cellGap) / 2f
        val rows = ((count + 1) / 2).coerceAtLeast(1)
        val rowH = (bounds.height() - cellGap * (rows - 1)) / rows
        var idx = 0
        var r = 0
        while (idx < count) {
            val c0 = cells.getJSONObject(idx)
            val span0 = c0.optInt("span", 1).coerceIn(1, 2)
            val top = bounds.top + r * (rowH + cellGap)
            if (span0 == 2 || idx + 1 >= count) {
                drawCell(canvas, c0, RectF(bounds.left, top, bounds.right, top + rowH))
                idx += 1
            } else {
                drawCell(canvas, c0, RectF(bounds.left, top, bounds.left + halfW, top + rowH))
                drawCell(
                    canvas,
                    cells.getJSONObject(idx + 1),
                    RectF(bounds.left + halfW + cellGap, top, bounds.right, top + rowH),
                )
                idx += 2
            }
            r++
        }
    }

    private fun drawCell(canvas: Canvas, cell: JSONObject, bounds: RectF) {
        val chart = cell.optJSONObject("chart") ?: return
        val mini = cell.optJSONObject("miniChart")
        val split = cell.optString("split", "none")
        if (mini == null || split == "none") {
            drawChartCard(canvas, chart, bounds)
            return
        }
        val ratio = cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f
        if (split == "vertical") {
            val h0 = (bounds.height() - cellGap) * ratio
            drawChartCard(
                canvas,
                chart,
                RectF(bounds.left, bounds.top, bounds.right, bounds.top + h0),
            )
            drawChartCard(
                canvas,
                mini,
                RectF(bounds.left, bounds.top + h0 + cellGap, bounds.right, bounds.bottom),
            )
        } else {
            val w0 = (bounds.width() - cellGap) * ratio
            drawChartCard(
                canvas,
                chart,
                RectF(bounds.left, bounds.top, bounds.left + w0, bounds.bottom),
            )
            drawChartCard(
                canvas,
                mini,
                RectF(bounds.left + w0 + cellGap, bounds.top, bounds.right, bounds.bottom),
            )
        }
    }

    private fun drawChartCard(canvas: Canvas, chart: JSONObject, bounds: RectF) {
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
        val shortPool = if (pool.length > 10) "${pool.take(4)}…${pool.takeLast(4)}" else pool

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

    private fun drawPoolDeltaCard(
        canvas: Canvas,
        rect: RectF,
        pool: String,
        shortPool: String,
        ohlcv: List<DoubleArray>?,
        compareAttrs: JSONObject?,
        chart: JSONObject,
        colors: List<Int>,
    ) {
        val analysis = analyzeDelta(ohlcv)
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
                    ?: defaultStickerIdForMood(mood)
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

    private fun buildHeadlineSentence(pct: Double?, vol: Double?): String {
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

    private fun wrapLines(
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

    private fun formatSpanishCompactUsd(raw: String): String {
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

    private fun drawSeries(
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

    private fun randomMoodSticker(values: List<Double>): JSONArray {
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
                    .put("assetId", defaultMoodStickers[mood] ?: defaultStickerIdForMood(mood))
                    .put(
                        "anchor",
                        if (mood == "bullish") "high"
                        else if (mood == "bearish") "low" else "latest",
                    )
                    .put("x", .8)
                    .put("y", .25)
            )
    }

    private fun seriesPoint(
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

    private fun drawEffects(canvas: Canvas, rect: RectF, values: List<Double>, chart: JSONObject) {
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

    private fun drawStickers(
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

    private fun resolveColors(chart: JSONObject): List<Int> {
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

    private fun extractSingleMetric(attrs: JSONObject?, metric: String): String? {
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

    private fun formatCompactUsd(raw: String): String {
        val num = raw.toDoubleOrNull() ?: return "$$raw"
        return when {
            num >= 1_000_000_000 -> String.format(locale, "$%.2fB", num / 1_000_000_000)
            num >= 1_000_000 -> String.format(locale, "$%.2fM", num / 1_000_000)
            num >= 1_000 -> String.format(locale, "$%.1fK", num / 1_000)
            else -> formatValue(num, isCurrency = true)
        }
    }

    private fun formatValue(value: Double, isCurrency: Boolean): String {
        val prefix = if (isCurrency) "$" else ""
        return when {
            value >= 100 -> String.format(locale, "%s%.2f", prefix, value)
            value >= 1 -> String.format(locale, "%s%.3f", prefix, value)
            else -> String.format(locale, "%s%.6f", prefix, value)
        }
    }

    private fun metricLabel(metric: String): String =
        when (metric) {
            "base_token_price_usd" -> if (isEn) "Price (USD)" else "Precio (USD)"
            "volume_interval_usd" -> if (isEn) "Hourly Vol" else "Volumen/h"
            "pool_delta_summary" -> if (isEn) "What changed" else "Qué cambió"
            "transactions.h24" -> if (isEn) "24h Trades" else "Operaciones 24 h"
            "volume_usd.h24" -> if (isEn) "24h Volume" else "Volumen 24 h"
            "reserve_in_usd" -> if (isEn) "Liquidity (USD)" else "Liquidez (USD)"
            else -> if (isEn) "Metric" else "Métrica"
        }
}
