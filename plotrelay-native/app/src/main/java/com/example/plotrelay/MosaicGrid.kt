package com.example.plotrelay

import org.json.JSONArray
import org.json.JSONObject

internal data class MosaicPlacement(val x: Int, val y: Int, val width: Int, val height: Int) {
    val right
        get() = x + width

    val bottom
        get() = y + height

    fun fits(other: List<MosaicPlacement>): Boolean =
        x >= 0 &&
            y >= 0 &&
            width > 0 &&
            height > 0 &&
            right <= 4 &&
            bottom <= 4 &&
            other.none { x < it.right && right > it.x && y < it.bottom && bottom > it.y }

    fun resize(left: Boolean, top: Boolean, dx: Int, dy: Int): MosaicPlacement {
        val newX = if (left) (x + dx).coerceIn(0, right - 1) else x
        val newY = if (top) (y + dy).coerceIn(0, bottom - 1) else y
        val newRight = if (left) right else (right + dx).coerceIn(x + 1, 4)
        val newBottom = if (top) bottom else (bottom + dy).coerceIn(y + 1, 4)
        return MosaicPlacement(newX, newY, newRight - newX, newBottom - newY)
    }

    fun json(): JSONObject =
        JSONObject().put("x", x).put("y", y).put("width", width).put("height", height)
}

internal object MosaicGrid {
    const val MODE = "grid"
    const val ROW_HEIGHT = 245

    fun placement(cell: JSONObject): MosaicPlacement? {
        val value = cell.optJSONObject("placement") ?: return null
        return MosaicPlacement(
                value.optInt("x", -1),
                value.optInt("y", -1),
                value.optInt("width"),
                value.optInt("height"),
            )
            .takeIf { it.fits(emptyList()) }
    }

    fun fromBlocks(blocks: JSONArray): JSONObject {
        val source = blocks.objects()
        val cells = source.flatMap { it.getJSONArray("cells").objects() }
        val preset = mutableListOf<MosaicPlacement>()
        for (block in source) {
            val row = preset.maxOfOrNull { it.bottom } ?: 0
            preset += blockShape(block).map { it.copy(y = it.y + row) }
        }
        val positions = if ((preset.maxOfOrNull { it.bottom } ?: 0) <= 4) preset
            else compactPlacements(cells.size)
        val grid = cells.zip(positions).map { (cell, position) ->
            cell.copyJson().put("placement", position.json())
        }
        return JSONObject()
            .put("id", java.util.UUID.randomUUID().toString())
            .put("mode", MODE)
            .put("cells", JSONArray(grid))
    }

    private fun blockShape(block: JSONObject): List<MosaicPlacement> {
        val cells = block.getJSONArray("cells").objects()
        return when (block.optString("mode")) {
            "full1" -> listOf(MosaicPlacement(0, 0, 4, 1))
            "row2" -> listOf(MosaicPlacement(0, 0, 2, 1), MosaicPlacement(2, 0, 2, 1))
            "asymLeft2" -> listOf(MosaicPlacement(0, 0, 3, 1), MosaicPlacement(3, 0, 1, 1))
            "asymRight2" -> listOf(MosaicPlacement(0, 0, 1, 1), MosaicPlacement(1, 0, 3, 1))
            "row3" -> listOf(
                MosaicPlacement(0, 0, 1, 1), MosaicPlacement(1, 0, 2, 1),
                MosaicPlacement(3, 0, 1, 1),
            )
            "heroTop3" -> listOf(
                MosaicPlacement(0, 0, 4, 1), MosaicPlacement(0, 1, 2, 1),
                MosaicPlacement(2, 1, 2, 1),
            )
            "bento4" -> listOf(
                MosaicPlacement(0, 0, 4, 1), MosaicPlacement(0, 1, 1, 1),
                MosaicPlacement(1, 1, 2, 1), MosaicPlacement(3, 1, 1, 1),
            )
            "bentoLeft3" -> listOf(
                MosaicPlacement(0, 0, 2, 2), MosaicPlacement(2, 0, 2, 1),
                MosaicPlacement(2, 1, 2, 1),
            )
            "bentoRight3" -> listOf(
                MosaicPlacement(0, 0, 2, 1), MosaicPlacement(0, 1, 2, 1),
                MosaicPlacement(2, 0, 2, 2),
            )
            else -> buildList {
                var index = 0
                var row = 0
                while (index < cells.size) {
                    if (cells[index].optInt("span") == 2 || index + 1 >= cells.size ||
                        cells[index + 1].optInt("span") == 2) {
                        add(MosaicPlacement(0, row, 4, 1))
                        index++
                    } else {
                        add(MosaicPlacement(0, row, 2, 1))
                        add(MosaicPlacement(2, row, 2, 1))
                        index += 2
                    }
                    row++
                }
            }
        }.takeIf { it.size == cells.size } ?: compactPlacements(cells.size)
    }

    private fun compactPlacements(count: Int): List<MosaicPlacement> {
        val wide = minOf(count, 16 - count)
        var position = 0
        return List(count) { index ->
            val width = if (index < wide) 2 else 1
            if (position % 4 + width > 4) position += 4 - position % 4
            MosaicPlacement(position % 4, position / 4, width, 1).also { position += width }
        }
    }

    fun placements(block: JSONObject): List<MosaicPlacement> =
        block.optJSONArray("cells")?.objects().orEmpty().mapNotNull(::placement)

    fun firstVacancy(block: JSONObject): MosaicPlacement? {
        val occupied = placements(block)
        return (0 until 16)
            .asSequence()
            .map { MosaicPlacement(it % 4, it / 4, 1, 1) }
            .firstOrNull { it.fits(occupied) }
    }

    fun rowCount(placements: List<MosaicPlacement>): Int = placements.maxOfOrNull { it.bottom } ?: 1

    fun visibleBottoms(block: JSONObject): List<Int> {
        val placements = placements(block)
        return (1..rowCount(placements))
            .filter { row ->
                placements.none { it.y < row && it.bottom > row } &&
                    placements.any { it.bottom == row }
            }
            .map { it * ROW_HEIGHT }
    }
}
