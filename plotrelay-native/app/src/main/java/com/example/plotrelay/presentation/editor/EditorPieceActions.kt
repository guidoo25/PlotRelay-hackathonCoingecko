package com.example.plotrelay

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun EditorPieceActions(
    target: Triple<Int, Int, String>?, wheel: String, anchor: Offset, blocks: JSONArray, chartCount: Int,
    changeCellAt: (Pair<Int, Int>, (JSONObject) -> Unit) -> Unit,
    onEdit: (Pair<Int, Int>, String) -> Unit, onMove: (String) -> Unit,
    onResize: (String) -> Unit, onRemove: (Pair<Int, Int>) -> Unit, onOpen: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    target?.let { target ->
        val (blockIndex, cellIndex, field) = target
        val address = blockIndex to cellIndex
        val cell = blocks.optJSONObject(blockIndex)?.optJSONArray("cells")?.optJSONObject(cellIndex)
        if (cell != null) {
            if (!cell.has(field)) return
            val totalCells = blocks.objects().sumOf { it.optJSONArray("cells")?.length() ?: 0 }
            val actions = when (wheel) {
                "split" -> buildList {
                    for ((axis, label, icon) in listOf(
                        Triple("vertical", R.string.vertical, Icons.Outlined.ViewAgenda),
                        Triple("horizontal", R.string.horizontal, Icons.Outlined.ViewColumn),
                    )) {
                        add(WheelAction(tr(label), icon) {
                            changeCellAt(address) {
                                if (!it.has("miniChart")) {
                                    val copy = it.getJSONObject("chart").copyJson()
                                    val metric = if (copy.optString("metric") == "base_token_price_usd")
                                        "volume_interval_usd" else "base_token_price_usd"
                                    copy.put("metric", metric).remove("visualization")
                                    it.put("miniChart", copy).put("splitRatio", 50)
                                }
                                it.put("split", axis)
                            }
                        })
                    }
                    if (cell.has("miniChart")) add(WheelAction(tr(R.string.remove_split), Icons.Outlined.CropSquare) {
                        changeCellAt(address) {
                            it.remove("miniChart")
                            it.remove("splitRatio")
                            it.put("split", "none")
                        }
                    })
                }
                else -> buildList {
                    val id = cell.optString("id")
                    add(WheelAction(tr(R.string.mosaic_adjust_size), Icons.Outlined.CropFree) {
                        onResize(id)
                    })
                    add(WheelAction(tr(R.string.edit_chart), Icons.Outlined.Edit) {
                        onEdit(address, field)
                    })
                    add(WheelAction(tr(R.string.mosaic_split_piece), Icons.Outlined.CallSplit,
                        enabled = cell.has("miniChart") || chartCount < 12) {
                        onOpen("split")
                    })
                    add(WheelAction(tr(R.string.mosaic_remove_piece), Icons.Outlined.DeleteOutline,
                        enabled = totalCells > 1) {
                        onRemove(address)
                    })
                    add(WheelAction(tr(R.string.move_chart), Icons.Outlined.OpenWith) {
                        onMove(id)
                    })
                }
            }
            key(wheel) { EditorActionWheel(actions, anchor, onDismiss = onDismiss) }
        }
    }
}
