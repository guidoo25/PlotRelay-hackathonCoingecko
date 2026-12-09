package com.example.plotrelay

import app.rive.runtime.kotlin.core.Fit
import org.json.JSONArray

internal const val WHALE_LAKE = "whale-lake-v1"
internal const val WHALE_BRIDGE = "whale-bridge-v1"

internal fun String.usesWhaleLayout() = this == WHALE_LAKE || this == WHALE_BRIDGE

internal fun String.usesMosaicRiveLayout() = this in recomposedMosaicRives ||
    usesWhaleLayout() || this == PNL_HARVEST || this == ORDER_FLOW_GRID ||
    this in otherMosaicRives

private val otherMosaicRives = setOf(
    "mirror-aquarium-v1", "whale-share-v1", "wallet-clock-v1", "lantern-pulse-v1",
)

internal enum class WhalePanelLayout(val artboard: String, val width: Int, val height: Int) {
    Small("Card_1x1", 215, 235),
    Wide("Card_2x1", 440, 235),
    Strip("Card_4x1", 900, 235),
    Large("Card_4x2", 900, 480),
    Tall("Card_2x2", 440, 480);

    fun fit(id: String, targetWidth: Float, targetHeight: Float): Fit =
        if (canFill(id, targetWidth, targetHeight)) Fit.FILL else Fit.CONTAIN

    fun canFill(id: String, targetWidth: Float, targetHeight: Float): Boolean {
        val relativeRatio = (targetWidth / targetHeight) / (width.toFloat() / height)
        return id in recomposedMosaicRives && relativeRatio in 0.94f..1.06f
    }

    companion object {
        fun from(placement: MosaicPlacement?, width: Float = 0f, height: Float = 0f): WhalePanelLayout {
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
            val ratio = width / height
            return when {
                ratio >= 2.65f -> Strip
                ratio >= 1.45f -> Large
                else -> Tall
            }
        }

        fun usedBy(blocks: JSONArray): Map<String, Set<WhalePanelLayout>> {
            val variants = mutableMapOf<String, MutableSet<WhalePanelLayout>>()
            blocks.objects().forEach { block ->
                block.optJSONArray("cells")?.objects()?.forEach { cell ->
                    val placement = if (block.optString("mode") == MosaicGrid.MODE &&
                        cell.optString("split", "none") == "none"
                    ) MosaicGrid.placement(cell) else null
                    listOfNotNull(cell.optJSONObject("chart"), cell.optJSONObject("miniChart")).forEach { chart ->
                        if (chart.optString("visualization").usesMosaicRiveLayout()) {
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

internal val recomposedMosaicRives = portfolioRiveScenes.keys + setOf(
    "liquidity-garden-v1", "alchemist-potion-shelf-v1", "news-flash-v1",
    WALLET_PROTECTION, RWA_SPREAD, XRAY_WALLET, GM_REKT_CLOCK, PNL_HIVE, PNL_RING, PNL_EYE, PNL_TIDE,
    "balance-v1", "buy-fairness-v1", "buy-hero-panel-v1", "crowd-hype-v1",
    "hot-pools-marquee-v1", "hot-pools-toaster-v1", "price-fairness-v1", "prism-yield-v1",
    "safety-shield-v1", "token-pulse-reactor-v1", "token-pulse-tug-of-war-v1",
    "token-sentiment-stage-v1", "trade-desk-v1", "wallet-dna-v1", PEG_PARITY,
)
