package com.example.plotrelay

import app.rive.runtime.kotlin.core.Fit
import org.json.JSONArray

internal const val WHALE_LAKE = "whale-lake-v1"
internal const val WHALE_BRIDGE = "whale-bridge-v1"
internal const val PEG_CALIPER = "peg-caliper-v1"
internal const val RWA_GECKO_VAULT = "rwa-gecko-vault-v1"
internal const val LAUNCHYARD = "launchyard-v1"
internal const val DEPARTURE_BOARD = "departure-board-v1"
internal const val DEPTH_COCKPIT_PANEL = "depth-cockpit-panel-v1"
internal const val RWA_TICKER_RELAY = "rwa-ticker-relay-v1"
internal const val RWA_VU_CONSOLE = "rwa-vu-console-v1"
internal const val CONTRACT_BREAKER = "contract-breaker-v1"
internal const val CONTRACT_PASSPORT_BOARD = "contract-passport-board-v1"
internal const val CONTRACT_PRINTER = "contract-printer-v1"
internal const val HOT_POOLS_GRILL = "hot-pools-grill-v1"
internal const val BUY_RADAR_SONAR = "buy-radar-sonar-v1"
internal const val HOT_POOLS_POKER = "hot-pools-poker-v1"
internal const val PNL_SMOKE_TABLE = "pnl-smoke-table-v2"
internal const val PNL_SMOKE_TABLE_WEEKLY = "pnl-smoke-table-7d-v1"
internal const val PNL_MARINA_DAYS = "pnl-marina-days-v1"
internal const val PNL_NEIGHBORHOOD_DAYS = "pnl-neighborhood-days-v1"
internal const val PNL_RANCH = "pnl-ranch-v1"
internal const val PNL_SUSHI_BELT = "pnl-sushi-belt-v1"
internal const val PNL_BANQUET = "pnl-banquet-v1"
internal const val PORTFOLIO_ARRIVALS = "portfolio-arrivals-v1"
internal const val SECTOR_RACE = "sector-race-v1"
internal const val PORTFOLIO_GAP_BUILDER = "portfolio-gap-builder-v1"
internal const val HOLDERS_STADIUM = "token-holders-stadium-v1"
internal const val TOKEN_PET = "token-pet-v1"
internal const val TOKEN_LIQUIDITY_DIVER = "token-liquidity-diver-pov-v1"
internal const val PRICE_TARGET_ASCENT = "price-target-ascent-v1"
internal const val PRICE_TARGET_DARKROOM = "price-target-darkroom-v1"

internal fun String.usesWhaleLayout() = this == WHALE_LAKE || this == WHALE_BRIDGE

internal fun String.usesMosaicRiveLayout() =
        isDynamicRive() || this in recomposedMosaicRives ||
                usesWhaleLayout() ||
                this == PNL_HARVEST ||
                this == CART || this == ORDER_FLOW_GRID ||
                this in otherMosaicRives

private val otherMosaicRives =
        setOf(
                "mirror-aquarium-v1",
                "whale-share-v1",
                "wallet-clock-v1",
                "lantern-pulse-v1",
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
        return (id.isDynamicRive() || id in recomposedMosaicRives) && relativeRatio in 0.94f..1.06f
    }

    companion object {
        fun forVisualization(id: String, layout: WhalePanelLayout): WhalePanelLayout =
                when (id) {
                    LAUNCHYARD ->
                            if (layout == Small || layout == Wide || layout == Strip) Strip
                            else Large
                    DEPARTURE_BOARD,
                    DEPTH_COCKPIT_PANEL,
                    RWA_TICKER_RELAY,
                    RWA_VU_CONSOLE,
                    CONTRACT_BREAKER,
                    CONTRACT_PASSPORT_BOARD,
                    HOT_POOLS_GRILL,
                    HOT_POOLS_POKER,
                    PORTFOLIO_ARRIVALS,
                    PNL_RANCH,
                    PNL_BANQUET -> if (layout == Tall) Large else layout
                    else -> layout
                }

        fun from(
                placement: MosaicPlacement?,
                width: Float = 0f,
                height: Float = 0f
        ): WhalePanelLayout {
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
                    val placement =
                            if (block.optString("mode") == MosaicGrid.MODE &&
                                            cell.optString("split", "none") == "none"
                            )
                                    MosaicGrid.placement(cell)
                            else null
                    listOfNotNull(cell.optJSONObject("chart"), cell.optJSONObject("miniChart"))
                            .forEach { chart ->
                                val vizId = chart.optString("visualization")
                                if (vizId.usesMosaicRiveLayout()) {
                                    variants
                                            .getOrPut(WalletWidgetFrames.key(chart)) {
                                                linkedSetOf()
                                            }
                                            .addAll(
                                                    if (placement == null)
                                                            entries.map {
                                                                forVisualization(vizId, it)
                                                            }
                                                    else
                                                            listOf(
                                                                    forVisualization(
                                                                            vizId,
                                                                            from(placement)
                                                                    )
                                                            )
                                            )
                                }
                            }
                }
            }
            return variants
        }
    }
}

internal val recomposedMosaicRives =
        portfolioRiveScenes.keys +
                setOf(
                        "liquidity-garden-v1",
                        "alchemist-potion-shelf-v1",
                        "news-flash-v1",
                        WALLET_PROTECTION,
                        RWA_SPREAD,
                        XRAY_WALLET,
                        GM_REKT_CLOCK,
                        PNL_HIVE,
                        PNL_RING,
                        PNL_EYE,
                        PNL_TIDE,
                        "balance-v1",
                        "buy-fairness-v1",
                        "buy-hero-panel-v1",
                        "crowd-hype-v1",
                        "hot-pools-marquee-v1",
                        "hot-pools-toaster-v1",
                        "price-fairness-v1",
                        "prism-yield-v1",
                        "safety-shield-v1",
                        "token-pulse-reactor-v1",
                        "token-pulse-tug-of-war-v1",
                        "token-sentiment-stage-v1",
                        "trade-desk-v1",
                        "wallet-dna-v1",
                        PEG_PARITY,
                        PEG_CALIPER,
                        RWA_GECKO_VAULT,
                        LAUNCHYARD,
                        DEPARTURE_BOARD,
                        DEPTH_COCKPIT_PANEL,
                        RWA_TICKER_RELAY,
                        RWA_VU_CONSOLE,
                        CONTRACT_BREAKER,
                        CONTRACT_PASSPORT_BOARD,
                        CONTRACT_PRINTER,
                        SEEKER_REACTOR, SEEKER_OBSERVATORY, SEEKER_LIGHTHOUSE, SEEKER_CONCH,
                        HOT_POOLS_GRILL,
                        HOT_POOLS_POKER, BUY_RADAR_SONAR,
                        PNL_SMOKE_TABLE,
                        PNL_SMOKE_TABLE_WEEKLY,
                        PNL_MARINA_DAYS,
                        PNL_NEIGHBORHOOD_DAYS,
                        PNL_RANCH,
                        PNL_SUSHI_BELT,
                        PNL_BANQUET,
                        PORTFOLIO_ARRIVALS,
                        SECTOR_RACE,
                        TOKEN_PET, HOLDERS_STADIUM, PORTFOLIO_GAP_BUILDER, TOKEN_LIQUIDITY_DIVER,
                        PRICE_TARGET_ASCENT, PRICE_TARGET_DARKROOM,
                )
