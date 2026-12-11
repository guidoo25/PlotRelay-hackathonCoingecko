package com.example.plotrelay

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorLayoutDialogs(
    spec: JSONObject, blocks: JSONArray, axis: String?, distribution: Int,
    changeCell: ((JSONObject) -> Unit) -> Unit, update: (JSONArray) -> Unit,
    onDismissSplit: () -> Unit, onSplitComplete: () -> Unit, onDismissDistribution: () -> Unit,
) {
    if (axis != null)
        BlackDialog(
            onDismissRequest = { onDismissSplit() },
            title = tr(R.string.second_chart),
        ) {
            BlackModalCard {
                Column(
                    Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    spec.getJSONArray("charts").objects().forEach { chart ->
                        Surface(
                            onClick = {
                                val splitAxis = axis
                                changeCell {
                                    it.put("miniChart", chart.copyJson())
                                        .put("split", splitAxis)
                                        .put("splitRatio", 50)
                                }
                                onDismissSplit()
                                onSplitComplete()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = BlackButtonBg,
                            border = BorderStroke(1.dp, BlackBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                tr(metrics[chart.optString("metric")] ?: R.string.chart) +
                                    " · " +
                                    chart.optString("pool").take(8),
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
            BlackSecondaryButton(text = tr(R.string.cancel), onClick = { onDismissSplit() })
        }
    if (distribution >= 0) {
        val block = blocks.optJSONObject(distribution)
        if (block != null)
            ModalBottomSheet(
                onDismissRequest = { onDismissDistribution() },
                containerColor = BlackSheetBg,
                contentColor = Color.White,
                dragHandle = { BlackSheetHandle() },
            ) {
                Column(Modifier.padding(20.dp).navigationBarsPadding()) {
                    Text(
                        plural(R.plurals.block_charts, block.getJSONArray("cells").length()),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    val modes =
                        when (block.getJSONArray("cells").length()) {
                            1 -> listOf("full1")
                            2 -> listOf("row2", "asymLeft2", "asymRight2")
                            3 -> listOf("bentoLeft3", "bentoRight3", "row3", "heroTop3")
                            else -> listOf("mosaic4", "bento4")
                        }
                    Row(
                        Modifier.padding(top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        modes.forEach { mode ->
                            Surface(
                                onClick = {
                                    val layout = JSONArray(blocks.toString())
                                    layout.getJSONObject(distribution).put("mode", mode)
                                    update(layout)
                                    onDismissDistribution()
                                },
                                shape = RoundedCornerShape(16.dp),
                                border =
                                    BorderStroke(
                                        2.dp,
                                        if (mode == block.getString("mode")) Violet
                                        else Color(0xFFE2E4EC),
                                    ),
                                modifier = Modifier.weight(1f).height(90.dp),
                            ) {
                                LayoutGlyph(mode)
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
    }
}
