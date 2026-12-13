package com.example.plotrelay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.json.JSONObject

@Composable
internal fun BoxScope.EditablePieceTools(
    cell: JSONObject,
    selectedField: String?,
    onSelect: (String) -> Unit,
    onTools: (String, Offset) -> Unit,
    onRemove: (() -> Unit)?,
) {
    PieceTapAreas(cell, onSelect)
    if (selectedField != null) {
        Box(Modifier.matchParentSize().border(2.dp, Violet, RoundedCornerShape(10.dp)))
    }
    val horizontalSplit = cell.optString("split") == "horizontal" && cell.has("miniChart")
    if (cell.has("miniChart")) {
        val primaryAlign = if (horizontalSplit) Alignment.CenterStart else Alignment.TopCenter
        val secondaryAlign = if (horizontalSplit) Alignment.CenterEnd else Alignment.BottomCenter
        PieceTool(
            Icons.Outlined.Tune,
            R.string.mosaic_quick_actions,
            Modifier.align(primaryAlign),
            if (selectedField == "chart") Violet else Ink.copy(alpha = 0.82f),
        ) { anchor -> onSelect("chart"); onTools("chart", anchor) }
        PieceTool(
            Icons.Outlined.Tune,
            R.string.mosaic_quick_actions,
            Modifier.align(secondaryAlign),
            if (selectedField == "miniChart") Violet else Ink.copy(alpha = 0.82f),
        ) { anchor -> onSelect("miniChart"); onTools("miniChart", anchor) }
    } else {
        PieceTool(
            Icons.Outlined.Tune,
            R.string.mosaic_quick_actions,
            Modifier.align(Alignment.Center),
            if (selectedField == "chart") Violet else Ink.copy(alpha = 0.82f),
        ) { anchor -> onSelect("chart"); onTools("chart", anchor) }
    }
    if (selectedField == null) return

    onRemove?.let { remove ->
        PieceTool(Icons.Outlined.DeleteOutline, R.string.mosaic_remove_piece,
            Modifier.align(Alignment.TopEnd), Ink) { remove() }
    }
}

@Composable
internal fun BoxScope.PieceTapAreas(cell: JSONObject, onSelect: (String) -> Unit) {
    val ratio = cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f
    val select = tr(R.string.mosaic_select_piece)
    val selectSecond = tr(R.string.edit_second_chart)
    val primary = Modifier.clickable { onSelect("chart") }.semantics { contentDescription = select }
    val secondary = Modifier.clickable { onSelect("miniChart") }.semantics { contentDescription = selectSecond }
    if (!cell.has("miniChart")) {
        Box(primary.matchParentSize())
    } else if (cell.optString("split") == "horizontal") {
        Row(Modifier.matchParentSize()) {
            Box(primary.weight(ratio).fillMaxHeight())
            Box(secondary.weight(1f - ratio).fillMaxHeight())
        }
    } else {
        Column(Modifier.matchParentSize()) {
            Box(primary.weight(ratio).fillMaxWidth())
            Box(secondary.weight(1f - ratio).fillMaxWidth())
        }
    }
}

@Composable
internal fun PieceTool(
    icon: ImageVector,
    label: Int,
    modifier: Modifier = Modifier,
    background: Color = Ink,
    onClick: (Offset) -> Unit,
) {
    var anchor by remember { mutableStateOf(Offset.Zero) }
    IconButton(
        onClick = { onClick(anchor) },
        modifier = modifier.size(48.dp).onGloballyPositioned { anchor = it.boundsInWindow().center },
    ) {
        Box(Modifier.size(36.dp).background(background, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(icon, tr(label), tint = Color.White, modifier = Modifier.size(19.dp))
        }
    }
}
