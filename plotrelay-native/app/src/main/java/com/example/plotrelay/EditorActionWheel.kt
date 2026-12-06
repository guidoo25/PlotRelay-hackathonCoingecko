package com.example.plotrelay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class WheelAction(val label: String, val icon: ImageVector, val run: () -> Unit)

@Composable
internal fun EditorActionWheel(actions: List<WheelAction>, onDismiss: () -> Unit) {
    val currentActions by rememberUpdatedState(actions)
    val dismiss by rememberUpdatedState(onDismiss)
    var hovered by remember(actions.size) { mutableIntStateOf(-1) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun select(index: Int) {
        val action = currentActions.getOrNull(index) ?: return
        dismiss()
        action.run()
    }
    fun direction(index: Int): Offset {
        val angle = -PI / 2 + 2 * PI * index / actions.size
        return Offset(cos(angle).toFloat(), sin(angle).toFloat())
    }
    fun hit(position: Offset): Int {
        val center = Offset(size.width / 2f, size.height / 2f)
        val distance = (position - center).getDistance()
        if (distance < size.width * .10f || distance > size.width * .60f) return -1
        return actions.indices.minBy { index ->
            (position - center - direction(index) * (size.width * .31f)).getDistanceSquared()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        BoxWithConstraints(
            Modifier.widthIn(max = 300.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(Color(0xFF211C31))
                .onSizeChanged { size = it }
                .pointerInput(actions.size) {
                    var position = Offset.Zero
                    detectDragGestures(
                        onDragStart = { position = it; hovered = hit(position) },
                        onDragCancel = { hovered = -1 },
                        onDragEnd = { select(hovered); hovered = -1 },
                    ) { change, _ ->
                        change.consume()
                        position = change.position
                        hovered = hit(position)
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val sweep = 360f / actions.size
                if (hovered >= 0) {
                    drawArc(
                        color = Violet.copy(alpha = .55f),
                        startAngle = -90f + sweep * (hovered - .5f),
                        sweepAngle = sweep,
                        useCenter = true,
                    )
                }
                for (index in actions.indices) {
                    val angle = (-90f + sweep * (index - .5f)) * PI / 180
                    val edge = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                    drawLine(Color.White.copy(alpha = .20f), center, center + edge * this.size.width / 2f)
                }
            }
            Icon(
                Icons.Outlined.Tune,
                contentDescription = null,
                tint = Color.White.copy(alpha = .65f),
                modifier = Modifier.align(Alignment.Center).size(23.dp),
            )
            val buttonWidth = minOf(82.dp, maxWidth * .30f)
            actions.forEachIndexed { index, item ->
                val point = direction(index)
                TextButton(
                    onClick = { select(index) },
                    modifier = Modifier.align(Alignment.Center)
                        .offset(maxWidth * (.31f * point.x), maxWidth * (.31f * point.y))
                        .width(buttonWidth)
                        .height(56.dp),
                    contentPadding = PaddingValues(2.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(item.icon, null, Modifier.size(20.dp), tint = Color.White)
                        Text(item.label, color = Color.White, fontSize = 11.sp, lineHeight = 12.sp,
                            textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }
    }
}
