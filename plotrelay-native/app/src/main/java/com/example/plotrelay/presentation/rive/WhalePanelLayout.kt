package com.example.plotrelay

import org.json.JSONArray

internal const val WHALE_LAKE = "whale-lake-v1"
internal const val WHALE_BRIDGE = "whale-bridge-v1"

internal fun String.usesWhaleLayout() = this == WHALE_LAKE || this == WHALE_BRIDGE

internal fun String.usesMosaicRiveLayout() = usesWhaleLayout() || this == PNL_HARVEST ||
    this == ORDER_FLOW_GRID || this in adaptiveWalletRives

private val adaptiveWalletRives = setOf(
    "mirror-aquarium-v1", "whale-share-v1", "wallet-clock-v1",
    "lantern-pulse-v1", "liquidity-garden-v1", "alchemist-potion-shelf-v1",
    "crowd-hype-v1", "wallet-dna-v1", "safety-shield-v1", "token-pulse-reactor-v1",
    "token-pulse-tug-of-war-v1", "token-sentiment-stage-v1", "hot-pools-marquee-v1",
    "hot-pools-toaster-v1", PNL_HIVE, PNL_TIDE, PNL_RING, PNL_EYE,
    XRAY_WALLET, WALLET_PROTECTION, RWA_SPREAD, GM_REKT_CLOCK, "prism-yield-v1",
    "news-flash-v1", "buy-fairness-v1", "buy-hero-panel-v1", "price-fairness-v1", "trade-desk-v1",
)

internal enum class WhalePanelLayout(val artboard: String, val width: Int, val height: Int) {
    Small("Card_1x1", 360, 400),
    Wide("Card_2x1", 820, 450),
    Strip("Card_4x1", 900, 245),
    Large("Card_4x2", 900, 490),
    Tall("Card_2x2", 660, 490);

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
            return when {
                width / height >= 2.65f -> Strip
                width / height >= 1.5f -> Large
                else -> Tall
            }
        }

        fun usedBy(blocks: JSONArray): Map<String, Set<WhalePanelLayout>> {
            val variants = mutableMapOf<String, MutableSet<WhalePanelLayout>>()
            blocks.objects().forEach { block ->
                block.optJSONArray("cells")?.objects()?.forEach { cell ->
                    val placement = MosaicGrid.placement(cell)?.takeIf { cell.optString("split", "none") == "none" }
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
