package com.example.plotrelay

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun fieldColors() =
    OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = Color(0xFFF0F2F6),
        focusedContainerColor = Color(0xFFF0F2F6),
        unfocusedBorderColor = Color.Transparent,
        focusedBorderColor = Violet,
    )

@Composable
internal fun Picker(
    values: List<String>,
    selected: String,
    label: @Composable (String) -> String,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label(selected), Modifier.weight(1f), fontSize = 14.sp)
            Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp), tint = Color.Gray)
        }
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = Color(0xFFF0F0F0))
        DropdownMenu(open, onDismissRequest = { open = false }) {
            values.forEach { value ->
                DropdownMenuItem(
                    text = { Text(label(value)) },
                    onClick = {
                        onSelect(value)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
internal fun LayoutGlyph(mode: String) {
    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (mode == "bento4")
            Box(Modifier.fillMaxWidth().weight(1f).background(Violet, RoundedCornerShape(3.dp)))
        repeat(if (mode == "bento4") 1 else 2) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(if (mode == "bento4") 3 else 2) {
                    Box(
                        Modifier.weight(1f)
                            .fillMaxHeight()
                            .background(Violet, RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}

@Composable
internal fun EditorBlock(
    block: JSONObject,
    repository: PanelRepository,
    onEdit: (Int, String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onLayout: () -> Unit,
    onActions: (Int) -> Unit,
) {
    val cells = block.getJSONArray("cells").objects()
    val mode = block.optString("mode")
    @Composable
    fun Cell(index: Int, modifier: Modifier) {
        if (index >= cells.size) return
        val cell = cells[index]
        val spec = JSONObject().put("charts", JSONArray().put(cell.getJSONObject("chart")))
        Box(
            modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF161616)).pointerInput(
                block.toString(),
                index,
            ) {
                var distance = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = { distance = Offset.Zero },
                    onDragEnd = {
                        val step =
                            if (kotlin.math.abs(distance.x) > kotlin.math.abs(distance.y)) {
                                if (distance.x > 0) 1 else -1
                            } else {
                                if (distance.y > 0) 2 else -2
                            }
                        onMove(index, (index + step).coerceIn(0, cells.lastIndex))
                    },
                ) { change, delta ->
                    change.consume()
                    distance += delta
                }
            }
        ) {
            if (cell.has("miniChart")) {
                if (cell.optString("split") == "horizontal")
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Board(
                            spec,
                            repository,
                            Modifier.weight(cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f)
                                .fillMaxHeight(),
                            true,
                        )
                        Board(
                            JSONObject()
                                .put("charts", JSONArray().put(cell.getJSONObject("miniChart"))),
                            repository,
                            Modifier.weight(
                                    1f - cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f
                                )
                                .fillMaxHeight(),
                            true,
                        )
                    }
                else
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Board(
                            spec,
                            repository,
                            Modifier.weight(cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f)
                                .fillMaxWidth(),
                            true,
                        )
                        Board(
                            JSONObject()
                                .put("charts", JSONArray().put(cell.getJSONObject("miniChart"))),
                            repository,
                            Modifier.weight(
                                    1f - cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f
                                )
                                .fillMaxWidth(),
                            true,
                        )
                    }
            } else Board(spec, repository, Modifier.fillMaxSize(), true)
            if (cell.has("miniChart"))
                IconButton(
                    onClick = { onEdit(index, "miniChart") },
                    modifier =
                        Modifier.align(Alignment.CenterEnd)
                            .size(28.dp)
                            .background(Color.Black, RoundedCornerShape(6.dp)),
                ) {
                    Icon(
                        Icons.Outlined.Tune,
                        tr(R.string.edit_second_chart),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            IconButton(
                onClick = onLayout,
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .size(28.dp)
                        .padding(2.dp)
                        .background(Color.Black, RoundedCornerShape(6.dp)),
            ) {
                Icon(
                    Icons.Outlined.ViewAgenda,
                    tr(R.string.layout),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = { onEdit(index, "chart") },
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .size(28.dp)
                        .padding(2.dp)
                        .background(Color.Black, RoundedCornerShape(6.dp)),
            ) {
                Icon(
                    Icons.Outlined.Tune,
                    tr(R.string.edit_chart),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = { onActions(index) },
                modifier =
                    Modifier.align(Alignment.BottomStart)
                        .size(28.dp)
                        .padding(2.dp)
                        .background(Color.Black, androidx.compose.foundation.shape.CircleShape),
            ) {
                Icon(
                    Icons.Outlined.MoreHoriz,
                    tr(R.string.mosaic_quick_actions),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            cells.size == 1 -> Cell(0, Modifier.fillMaxWidth().height(220.dp))
            cells.size == 2 ->
                Row(Modifier.height(190.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Cell(0, Modifier.weight(if (mode == "asymLeft2") 2f else 1f).fillMaxHeight())
                    Cell(1, Modifier.weight(if (mode == "asymRight2") 2f else 1f).fillMaxHeight())
                }
            cells.size == 3 && mode in listOf("bentoLeft3", "bentoRight3") ->
                Row(Modifier.height(350.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (mode == "bentoLeft3") Cell(0, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Cell(if (mode == "bentoLeft3") 1 else 0, Modifier.weight(1f).fillMaxWidth())
                        Cell(if (mode == "bentoLeft3") 2 else 1, Modifier.weight(1f).fillMaxWidth())
                    }
                    if (mode == "bentoRight3") Cell(2, Modifier.weight(1f).fillMaxHeight())
                }
            cells.size == 3 && mode == "row3" ->
                Row(Modifier.height(190.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    cells.indices.forEach { Cell(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            mode in listOf("heroTop3", "bento4") -> {
                Cell(0, Modifier.fillMaxWidth().height(180.dp))
                Row(Modifier.height(170.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1 until cells.size).forEach { Cell(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
            else ->
                cells.indices.chunked(2).forEach { row ->
                    Row(
                        Modifier.height(176.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        row.forEach { Cell(it, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun paletteName(key: String): String =
    tr(
        when (key) {
            "forest" -> R.string.palette_forest
            "autumn" -> R.string.palette_autumn
            "lava" -> R.string.palette_lava
            "ice" -> R.string.palette_ice
            "orchid" -> R.string.palette_orchid
            "coral" -> R.string.palette_coral
            else -> R.string.palette
        }
    )

@Composable
internal fun anchorLabel(key: String) =
    tr(
        when (key) {
            "high" -> R.string.anchor_high
            "low" -> R.string.anchor_low
            "latest" -> R.string.anchor_latest
            else -> R.string.anchor_free
        }
    )
