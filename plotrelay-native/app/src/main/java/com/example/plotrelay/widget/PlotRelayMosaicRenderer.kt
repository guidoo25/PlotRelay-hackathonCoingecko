package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import org.json.JSONArray
import org.json.JSONObject

class PlotRelayMosaicRenderer(
    internal val ohlcvByPool: Map<String, List<DoubleArray>>,
    internal val compareByPool: Map<String, JSONObject>,
    internal val bitmapsByKey: Map<String, Bitmap>,
    internal val defaultMoodStickers: Map<String, String> = emptyMap(),
    internal val locale: Locale = Locale.getDefault(),
    internal val cardBackground: Int? = null,
) {
    internal var animationPhase = 0f
        private set
    internal val isEn: Boolean
        get() = locale.language == "en"

    data class DeltaAnalysis(
        val pctChange: Double?,
        val volMultiple: Double?,
        val closedTimestamp: Long,
        val mood: String,
    )

    companion object {
        internal const val MOSAIC_WIDTH = 900
        private const val blockGap = 12f
        private const val cellGap = 10f

        internal fun blockBottoms(blocks: JSONArray): List<Int> {
            var bottom = 0f
            return blocks.objects().mapIndexed { index, block ->
                if (index > 0) bottom += blockGap
                bottom += measureBlockHeight(block)
                bottom.toInt()
            }
        }

        private fun measureBlockHeight(block: JSONObject): Float {
            val mode = block.optString("mode", "mosaic4")
            if (mode == MosaicGrid.MODE) {
                return (MosaicGrid.rowCount(MosaicGrid.placements(block)) * MosaicGrid.ROW_HEIGHT).toFloat()
            }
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
            var usedInRow = 0
            var rowHeight = 0f
            var sum = 0f
            for (i in 0 until cells.length()) {
                val c = cells.getJSONObject(i)
                val span = c.optInt("span", 1).coerceIn(1, 2)
                val h = if (c.optString("split") == "vertical") 380f else 260f
                if (usedInRow + span > 2) {
                    sum += rowHeight + cellGap
                    usedInRow = 0
                    rowHeight = 0f
                }
                usedInRow += span
                rowHeight = max(rowHeight, h)
                if (usedInRow == 2) {
                    sum += rowHeight
                    if (i + 1 < cells.length()) sum += cellGap
                    usedInRow = 0
                    rowHeight = 0f
                }
            }
            if (usedInRow > 0) sum += rowHeight
            return max(260f, sum)
        }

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

    fun balanceData(chart: JSONObject): BalanceData? =
        BalanceData.fromAttributes(compareByPool[chart.optString("pool")])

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

    fun render(blocks: JSONArray, width: Int = MOSAIC_WIDTH): Bitmap? {
        if (blocks.length() == 0) return null
        val w = width.toFloat()
        val blockHeights = FloatArray(blocks.length())
        var totalHeight = 0f
        for (i in 0 until blocks.length()) {
            val block = blocks.getJSONObject(i)
            val cells = block.optJSONArray("cells")
            val onlyCell = cells?.takeIf { it.length() == 1 }?.optJSONObject(0)
            val visualization = onlyCell?.optJSONObject("chart")?.optString("visualization")
            val h =
                if (block.optString("mode") != MosaicGrid.MODE && blocks.length() == 1 && onlyCell?.optString("split", "none") == "none" &&
                    visualization != null && WidgetVisualizations.isSelfContained(visualization)
                ) w
                else measureBlockHeight(block)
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
            layoutBlock(block, RectF(0f, y, w, y + bh)) { cell, rect ->
                layoutCell(cell, rect) { chart, chartRect ->
                    drawChartCard(canvas, chart, chartRect, placementFor(block, cell))
                }
            }
            y += bh + blockGap
        }
        return output
    }

    internal data class ChartSlot(val chart: JSONObject, val bounds: RectF, val placement: MosaicPlacement? = null)

    private fun placementFor(block: JSONObject, cell: JSONObject) =
        if (block.optString("mode") == MosaicGrid.MODE && cell.optString("split", "none") == "none") {
            MosaicGrid.placement(cell)
        } else null

    // Layout the actual cell rectangles. In-app views render inside these rectangles;
    // the home widget keeps its existing bitmap dimensions and render path.
    internal fun chartSlots(blocks: JSONArray, width: Int, height: Int): List<ChartSlot> {
        val entries = blocks.objects()
        if (entries.isEmpty()) return emptyList()
        val heights = entries.map { measureBlockHeight(it) }
        val gap = min(blockGap, height.toFloat() / (entries.size * 8))
        val available = (height - gap * (entries.size - 1)).coerceAtLeast(1f)
        val total = heights.sum().coerceAtLeast(1f)
        var top = 0f
        val result = mutableListOf<ChartSlot>()
        entries.forEachIndexed { i, block ->
            val bottom =
                if (i == entries.lastIndex) height.toFloat()
                else top + available * heights[i] / total
            layoutBlock(block, RectF(0f, top, width.toFloat(), bottom)) { cell, rect ->
                layoutCell(cell, rect) { chart, bounds -> result.add(ChartSlot(chart, bounds, placementFor(block, cell))) }
            }
            top = bottom + gap
        }
        return result
    }
}
