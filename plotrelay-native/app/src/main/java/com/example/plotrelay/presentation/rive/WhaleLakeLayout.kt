package com.example.plotrelay

import org.json.JSONArray

internal const val WHALE_LAKE = "whale-lake-v1"

internal enum class WhaleLakeLayout(val artboard: String, val width: Int, val height: Int) {
    Small("Card_1x1", 360, 400),
    Wide("Card_2x1", 820, 450),
    Strip("Card_4x1", 900, 245),
    Large("Card_4x2", 900, 490),
    Tall("Card_2x2", 450, 490);

    companion object {
        fun from(placement: MosaicPlacement?, width: Float = 0f, height: Float = 0f): WhaleLakeLayout {
            if (placement != null) {
                return when {
                    placement.height == 1 && placement.width == 1 -> Small
                    placement.height == 1 && placement.width == 4 -> Strip
                    placement.height == 1 -> Wide
                    placement.width <= 2 -> Tall
                    else -> Large
                }
            }
            if (height <= 0f || !width.isFinite() || !height.isFinite()) return Large
            return when {
                width / height >= 2.65f -> Strip
                width / height >= 1.5f -> Large
                else -> Tall
            }
        }

        fun usedBy(blocks: JSONArray): Map<String, Set<WhaleLakeLayout>> {
            val variants = mutableMapOf<String, MutableSet<WhaleLakeLayout>>()
            blocks.objects().forEach { block ->
                block.optJSONArray("cells")?.objects()?.forEach { cell ->
                    val placement = MosaicGrid.placement(cell)?.takeIf { cell.optString("split", "none") == "none" }
                    listOfNotNull(cell.optJSONObject("chart"), cell.optJSONObject("miniChart")).forEach { chart ->
                        if (chart.optString("visualization") == WHALE_LAKE) {
                            variants.getOrPut(WalletWidgetFrames.key(chart)) { linkedSetOf() }
                                .addAll(if (placement == null) entries else listOf(from(placement)))
                        }
                    }
                }
            }
            return variants
        }
    }
}
