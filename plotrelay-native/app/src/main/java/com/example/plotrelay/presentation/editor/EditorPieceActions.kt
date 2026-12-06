package com.example.plotrelay

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun EditorPieceActions(
    target: Triple<Int, Int, String>?, wheel: String, blocks: JSONArray, chartCount: Int,
    customGrid: Boolean, changeCellAt: (Pair<Int, Int>, (JSONObject) -> Unit) -> Unit,
    onEdit: (Pair<Int, Int>, String) -> Unit, onMove: (String) -> Unit,
    onOpen: (String) -> Unit, onLayout: (Int) -> Unit, onRemove: (Pair<Int, Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    target?.let { target ->
        val (blockIndex, cellIndex, field) = target
        val address = blockIndex to cellIndex
        val cell = blocks.optJSONObject(blockIndex)?.optJSONArray("cells")?.optJSONObject(cellIndex)
        if (cell != null) {
            val chart = cell.getJSONObject(field)
            val actions = when (wheel) {
                "type" -> listOf(
                    Triple("line", R.string.mosaic_type_line, Icons.Outlined.ShowChart),
                    Triple("area", R.string.mosaic_type_area, Icons.Outlined.AreaChart),
                    Triple("bars", R.string.mosaic_type_bars, Icons.Outlined.BarChart),
                ).map { (type, label, icon) ->
                    WheelAction(tr(label), icon) {
                        changeCellAt(address) { it.getJSONObject(field).put("chartType", type) }
                    }
                }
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
                    add(WheelAction(tr(R.string.edit_chart), Icons.Outlined.Edit) {
                        onEdit(address, field)
                    })
                    add(WheelAction(tr(R.string.move_chart), Icons.Outlined.OpenWith) {
                        onMove(cell.optString("id"))
                    })
                    if (chart.optString("visualization", "classic") == "classic") {
                        add(WheelAction(tr(R.string.mosaic_chart_type), Icons.Outlined.BarChart) {
                            onOpen("type")
                        })
                    }
                    if (cell.has("miniChart") || (chartCount) < 12) {
                        add(WheelAction(tr(R.string.mosaic_split_piece), Icons.Outlined.CallSplit) {
                            onOpen("split")
                        })
                    }
                    if (!customGrid) add(WheelAction(tr(R.string.layout), Icons.Outlined.ViewAgenda) {
                        onLayout(blockIndex)
                    })
                    if (blocks.length() > 1 || blocks.getJSONObject(blockIndex).getJSONArray("cells").length() > 1) {
                        add(WheelAction(tr(R.string.mosaic_remove_action), Icons.Outlined.DeleteOutline) {
                            onRemove(address)
                        })
                    }
                }
            }
            key(wheel) { EditorActionWheel(actions, onDismiss = onDismiss) }
        }
    }
}
