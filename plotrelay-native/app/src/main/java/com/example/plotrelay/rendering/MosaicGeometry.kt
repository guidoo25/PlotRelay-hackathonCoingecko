package com.example.plotrelay

import android.graphics.RectF
import org.json.JSONObject

private const val cellGap = 10f

internal fun mosaicCellBounds(bounds: RectF, rows: Int, placement: MosaicPlacement): RectF {
    val columnWidth = bounds.width() / 4
    val rowHeight = bounds.height() / rows
    val horizontalGap = cellGap * bounds.width() / PlotRelayMosaicRenderer.MOSAIC_WIDTH
    val verticalGap = cellGap * rowHeight / MosaicGrid.ROW_HEIGHT
    return RectF(
        bounds.left + placement.x * columnWidth,
        bounds.top + placement.y * rowHeight,
        bounds.left + placement.right * columnWidth - if (placement.right < 4) horizontalGap else 0f,
        bounds.top + placement.bottom * rowHeight - if (placement.bottom < rows) verticalGap else 0f,
    )
}

internal fun layoutBlock(block: JSONObject, bounds: RectF, draw: (JSONObject, RectF) -> Unit) {
    val mode = block.optString("mode", "mosaic4")
    val cells = block.optJSONArray("cells") ?: return
    val count = cells.length()
    if (count == 0) return

    if (mode == MosaicGrid.MODE) {
        val rows = MosaicGrid.rowCount(MosaicGrid.placements(block))
        for (cell in cells.objects()) {
            val placement = MosaicGrid.placement(cell) ?: continue
            draw(cell, mosaicCellBounds(bounds, rows, placement))
        }
        return
    }

    if (mode == "full1" || count == 1) {
        draw(cells.getJSONObject(0), bounds)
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
        draw(
            cells.getJSONObject(0),
            RectF(bounds.left, bounds.top, bounds.left + w0, bounds.bottom),
        )
        draw(
            cells.getJSONObject(1),
            RectF(bounds.left + w0 + cellGap, bounds.top, bounds.right, bounds.bottom),
        )
        return
    }

    if (mode == "row3" && count == 3) {
        val eachW = (bounds.width() - cellGap * 2f) / 3f
        for (i in 0..2) {
            val left = bounds.left + i * (eachW + cellGap)
            draw(cells.getJSONObject(i), RectF(left, bounds.top, left + eachW, bounds.bottom))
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

        draw(cells.getJSONObject(tallIdx), tallRect)
        val halfH = (stackRect.height() - cellGap) / 2f
        draw(
            cells.getJSONObject(stackAIdx),
            RectF(stackRect.left, stackRect.top, stackRect.right, stackRect.top + halfH),
        )
        draw(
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
        draw(
            cells.getJSONObject(0),
            RectF(bounds.left, bounds.top, bounds.right, bounds.top + topH),
        )
        val botTop = bounds.top + topH + cellGap
        val halfW = (bounds.width() - cellGap) / 2f
        draw(
            cells.getJSONObject(1),
            RectF(bounds.left, botTop, bounds.left + halfW, bounds.bottom),
        )
        draw(
            cells.getJSONObject(2),
            RectF(bounds.left + halfW + cellGap, botTop, bounds.right, bounds.bottom),
        )
        return
    }

    if (mode == "bento4" && count == 4) {
        val topH = bounds.height() * 0.52f
        draw(
            cells.getJSONObject(0),
            RectF(bounds.left, bounds.top, bounds.right, bounds.top + topH),
        )
        val botTop = bounds.top + topH + cellGap
        val eachW = (bounds.width() - cellGap * 2f) / 3f
        for (i in 1..3) {
            val left = bounds.left + (i - 1) * (eachW + cellGap)
            draw(cells.getJSONObject(i), RectF(left, botTop, left + eachW, bounds.bottom))
        }
        return
    }

    // mosaic4 default 2x2
    val halfW = (bounds.width() - cellGap) / 2f
    var rows = 0
    var cursor = 0
    while (cursor < count) {
        val full =
            cells.getJSONObject(cursor).optInt("span", 1) == 2 ||
                cursor + 1 >= count ||
                cells.getJSONObject(cursor + 1).optInt("span", 1) == 2
        cursor += if (full) 1 else 2
        rows++
    }
    val rowH = (bounds.height() - cellGap * (rows - 1)) / rows
    var idx = 0
    var r = 0
    while (idx < count) {
        val c0 = cells.getJSONObject(idx)
        val span0 = c0.optInt("span", 1).coerceIn(1, 2)
        val top = bounds.top + r * (rowH + cellGap)
        if (
            span0 == 2 ||
                idx + 1 >= count ||
                cells.getJSONObject(idx + 1).optInt("span", 1) == 2
        ) {
            draw(c0, RectF(bounds.left, top, bounds.right, top + rowH))
            idx += 1
        } else {
            draw(c0, RectF(bounds.left, top, bounds.left + halfW, top + rowH))
            draw(
                cells.getJSONObject(idx + 1),
                RectF(bounds.left + halfW + cellGap, top, bounds.right, top + rowH),
            )
            idx += 2
        }
        r++
    }
}

internal fun layoutCell(cell: JSONObject, bounds: RectF, draw: (JSONObject, RectF) -> Unit) {
    val chart = cell.optJSONObject("chart") ?: return
    val mini = cell.optJSONObject("miniChart")
    val split = cell.optString("split", "none")
    if (mini == null || split == "none") {
        draw(chart, bounds)
        return
    }
    val ratio = cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f
    if (split == "vertical") {
        val h0 = (bounds.height() - cellGap) * ratio
        draw(chart, RectF(bounds.left, bounds.top, bounds.right, bounds.top + h0))
        draw(mini, RectF(bounds.left, bounds.top + h0 + cellGap, bounds.right, bounds.bottom))
    } else {
        val w0 = (bounds.width() - cellGap) * ratio
        draw(chart, RectF(bounds.left, bounds.top, bounds.left + w0, bounds.bottom))
        draw(mini, RectF(bounds.left + w0 + cellGap, bounds.top, bounds.right, bounds.bottom))
    }
}
