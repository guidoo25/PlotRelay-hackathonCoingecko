package com.example.plotrelay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun MosaicGridEditor(
    spec: JSONObject,
    grid: JSONObject,
    repository: PanelRepository,
    adjusting: Boolean,
    onEdit: (Int, String) -> Unit,
    onResize: (JSONObject) -> Unit,
    selectedIndex: Int = 0,
    onSelect: (Int) -> Unit = {},
    moving: Boolean = false,
) {
    val cells = grid.getJSONArray("cells").objects()
    val placements = cells.map { checkNotNull(MosaicGrid.placement(it)) }
    val selected = selectedIndex.coerceIn(cells.indices)
    var draft by remember(grid.toString(), selected, adjusting, moving) {
        mutableStateOf<MosaicPlacement?>(null)
    }
    val finishChange by rememberUpdatedState(onResize)
    fun save(index: Int, position: MosaicPlacement) {
        finishChange(grid.copyJson().apply {
            getJSONArray("cells").getJSONObject(index).put("placement", position.json())
        })
    }
    val boxes =
        placements.mapIndexed { index, placement ->
            if (index == selected) draft ?: placement else placement
        }
    val displayed =
        remember(grid.toString(), draft, selected) {
            if (draft == null) grid
            else
                grid.copyJson().apply {
                    getJSONArray("cells").getJSONObject(selected).put("placement", draft!!.json())
                }
        }
    val displayBlocks = remember(displayed) { JSONArray().put(displayed) }

    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val columnWidth = maxWidth / 4
        val rowHeight =
            maxWidth * (MosaicGrid.ROW_HEIGHT.toFloat() / PlotRelayMosaicRenderer.MOSAIC_WIDTH)
        val rows = MosaicGrid.rowCount(boxes)
        val height = rowHeight * if (adjusting) 4 else rows
        val density = LocalDensity.current
        val stepX = with(density) { columnWidth.toPx() }
        val stepY = with(density) { rowHeight.toPx() }

        Box(
            Modifier.fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFECEAF6))
        ) {
            if (adjusting) {
                Canvas(Modifier.matchParentSize()) {
                    val guide = Violet.copy(alpha = .14f)
                    for (column in 1..3) {
                        val x = size.width * column / 4
                        drawLine(guide, Offset(x, 0f), Offset(x, size.height))
                    }
                    for (row in 1..3) {
                        val y = size.height * row / 4
                        drawLine(guide, Offset(0f, y), Offset(size.width, y))
                    }
                }
            }
            Board(
                spec,
                repository,
                Modifier.fillMaxWidth().height(rowHeight * rows),
                layoutOverride = displayBlocks,
            )
            boxes.forEachIndexed { index, box ->
                val active = adjusting && selected == index
                val original = placements[index]
                val occupied = placements.filterIndexed { position, _ -> position != index }
                val moveModifier = if (active && moving) {
                    Modifier.pointerInput(grid.toString(), index, stepX, stepY) {
                        var drag = Offset.Zero
                        detectDragGestures(
                            onDragStart = { drag = Offset.Zero },
                            onDragCancel = { draft = null },
                            onDragEnd = {
                                draft?.takeIf { it != original }?.let { save(index, it) }
                                draft = null
                            },
                        ) { change, delta ->
                            change.consume()
                            drag += delta
                            val next = original.copy(
                                x = (original.x + (drag.x / stepX).roundToInt()).coerceIn(0, 4 - original.width),
                                y = (original.y + (drag.y / stepY).roundToInt()).coerceIn(0, 4 - original.height),
                            )
                            if (next.fits(occupied)) draft = next
                        }
                    }
                } else Modifier
                Box(
                    Modifier.offset(columnWidth * box.x, rowHeight * box.y)
                        .size(columnWidth * box.width, rowHeight * box.height)
                        .then(moveModifier)
                        .then(if (adjusting) Modifier.clickable { onSelect(index) } else Modifier)
                        .then(
                            if (active) Modifier.border(2.dp, Violet, RoundedCornerShape(10.dp))
                            else Modifier
                        )
                ) {
                    if (!adjusting) {
                        val cell = cells[index]
                        val ratio = cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f
                        if (!cell.has("miniChart")) {
                            Box(Modifier.fillMaxSize().clickable { onEdit(index, "chart") })
                        } else if (cell.optString("split") == "horizontal") {
                            Row(Modifier.fillMaxSize()) {
                                Box(
                                    Modifier.weight(ratio).fillMaxHeight().clickable {
                                        onEdit(index, "chart")
                                    }
                                )
                                Box(
                                    Modifier.weight(1 - ratio).fillMaxHeight().clickable {
                                        onEdit(index, "miniChart")
                                    }
                                )
                            }
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                Box(
                                    Modifier.weight(ratio).fillMaxWidth().clickable {
                                        onEdit(index, "chart")
                                    }
                                )
                                Box(
                                    Modifier.weight(1 - ratio).fillMaxWidth().clickable {
                                        onEdit(index, "miniChart")
                                    }
                                )
                            }
                        }
                    }
                    if (active && !moving) {
                        val resizeLabel = tr(R.string.mosaic_resize_handle)
                        val growLabel = tr(R.string.mosaic_grow_piece)
                        val shrinkLabel = tr(R.string.mosaic_shrink_piece)
                        for (left in listOf(true, false)) {
                            for (top in listOf(true, false)) {
                                val alignment =
                                    when {
                                        left && top -> Alignment.TopStart
                                        left -> Alignment.BottomStart
                                        top -> Alignment.TopEnd
                                        else -> Alignment.BottomEnd
                                    }
                                var drag by
                                    remember(left, top, original) { mutableStateOf(Offset.Zero) }
                                Box(
                                    Modifier.align(alignment)
                                        .size(44.dp)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = resizeLabel
                                            customActions =
                                                listOf(growLabel to 1, shrinkLabel to -1)
                                                    .mapNotNull { (label, amount) ->
                                                        val next =
                                                            original.resize(
                                                                left,
                                                                top,
                                                                if (left) -amount else amount,
                                                                if (top) -amount else amount,
                                                            )
                                                        if (
                                                            next == original || !next.fits(occupied)
                                                        )
                                                            null
                                                        else
                                                            CustomAccessibilityAction(label) {
                                                                save(index, next)
                                                                true
                                                            }
                                                    }
                                        }
                                        .pointerInput(
                                            grid.toString(),
                                            index,
                                            stepX,
                                            stepY,
                                            left,
                                            top,
                                        ) {
                                            detectDragGestures(
                                                onDragStart = { drag = Offset.Zero },
                                                onDragCancel = { draft = null },
                                                onDragEnd = {
                                                    val result = draft
                                                    if (result != null && result != original) {
                                                        save(index, result)
                                                    }
                                                    draft = null
                                                },
                                            ) { change, delta ->
                                                change.consume()
                                                drag += delta
                                                val next =
                                                    original.resize(
                                                        left,
                                                        top,
                                                        (drag.x / stepX).roundToInt(),
                                                        (drag.y / stepY).roundToInt(),
                                                    )
                                                if (next.fits(occupied)) draft = next
                                            }
                                        },
                                    contentAlignment = alignment,
                                ) {
                                    Box(
                                        Modifier.size(16.dp)
                                            .background(Color.White, CircleShape)
                                            .border(2.dp, Violet, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
