package com.example.plotrelay

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Fit
import kotlin.random.Random
import kotlinx.coroutines.delay

private val AMBIENT_TRIGGERS =
        mapOf(
                "gm-rekt-clock-v1" to listOf("pulseTrigger"),
                "order-flow-grid-v1" to listOf("pulseTrigger"),
                "wallet-protection-v1" to listOf("pulseTrigger"),
                "pnl-honeycomb-v1" to listOf("dripTrigger"),
                "trade-harvest-v1" to listOf("harvestTrigger"),
                "xray-wallet-v1" to listOf("siftTrigger"),
                WHALE_LAKE to listOf("waterRippleTrigger"),
                WHALE_BRIDGE to listOf("bridgeSwayTrigger"),
                "news-flash-v1" to listOf("rustleTrigger"),
                "liquidity-garden-v1" to listOf("breezeTrigger"),
                "mirror-aquarium-v1" to listOf("swimTrigger"),
                "hot-pools-marquee-v1" to listOf("popTrigger"),
                "safety-shield-v1" to listOf("burstTrigger"),
        )

private val NUMERIC_PULSE_TRIGGERS =
        mapOf(
                RWA_GECKO_VAULT to "geckoIdleTrigger",
                RWA_VU_CONSOLE to "consoleHumTrigger",
        )

private val FALLBACK_TRIGGERS =
        listOf(
                "pulseTrigger",
                "waterRippleTrigger",
                "breezeTrigger",
                "swimTrigger",
                "rustleTrigger",
                "popTrigger",
                "burstTrigger",
                "dripTrigger",
                "harvestTrigger",
                "siftTrigger",
        )

private val BRIEF_PLAYBACK_SCENES = setOf(
        SEEKER_REACTOR, SEEKER_OBSERVATORY, SEEKER_LIGHTHOUSE, SEEKER_CONCH,
        PNL_RANCH,
        PNL_MARINA_DAYS,
        PNL_NEIGHBORHOOD_DAYS,
        PNL_SUSHI_BELT,
        PNL_SMOKE_TABLE,
        PNL_SMOKE_TABLE_WEEKLY,
        TOKEN_PET,
        TOKEN_LIQUIDITY_DIVER,
        SECTOR_RACE,
        HOLDERS_STADIUM,
        BUY_RADAR_SONAR,
        "mirror-aquarium-v1",
)

@Composable
internal fun rememberRivePlayback(
        view: RiveAnimationView?,
        id: String,
        visible: Boolean,
    motion: String? = null,
): State<Boolean> = produceState(false, view, id, visible, motion) {
    value = motion != "static" && view != null && visible && ValueAnimator.areAnimatorsEnabled()
    if (value && motion == "ambient") {
        while (true) {
            delay(1800)
            value = false
            delay(8200)
            value = true
        }
    }
    if (value && (motion == "brief" || id in BRIEF_PLAYBACK_SCENES)) {
        delay(if (motion == "brief") 3_000L else 1_800L)
        value = false
    }
}

@Composable
internal fun RiveAmbientMotion(view: RiveAnimationView?, id: String, playing: Boolean) {
    LaunchedEffect(view, id, playing) {
        if (view == null || !playing || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        val triggers = AMBIENT_TRIGGERS[id] ?: FALLBACK_TRIGGERS
        delay(Random.nextLong(80L, 260L))
        while (true) {
            runCatching {
                val model = view.stateMachines.firstOrNull()?.viewModelInstance
                if (model != null) {
                    for (name in triggers) {
                        runCatching { model.getTriggerProperty(name).trigger() }
                    }
                    NUMERIC_PULSE_TRIGGERS[id]?.let { prop ->
                        runCatching { model.getNumberProperty(prop).value = 1f }
                        delay(280L)
                        runCatching { model.getNumberProperty(prop).value = 0f }
                    }
                }
            }
            delay(Random.nextLong(2400L, 4200L))
        }
    }
}

private val ARTBOARD_RATIOS =
        mapOf(
                "whale-lake-v1" to (840f / 528f),
                "whale-share-v1" to (650f / 423f),
                "news-flash-v1" to (880f / 426f),
                "wallet-protection-v1" to (840f / 420f),
                "xray-wallet-v1" to (760f / 480f),
                "rwa-spread-v1" to (840f / 420f),
                "order-flow-grid-v1" to (660f / 490f),
                "pnl-honeycomb-v1" to 1.0f,
                "pnl-segmented-ring-v1" to 1.0f,
                "pnl-tide-eye-v1" to 1.0f,
                "liquidity-garden-v1" to (690f / 774f),
                "mirror-aquarium-v1" to (660f / 490f),
                "alchemist-potion-shelf-v1" to (800f / 397f),
                "lantern-pulse-v1" to (890f / 548f),
                "wallet-clock-v1" to (680f / 374f),
                "wallet-dna-v1" to (840f / 437f),
                "hot-pools-marquee-v1" to (880f / 431f),
                "hot-pools-toaster-v1" to (920f / 432f),
                "buy-fairness-v1" to (300f / 225f),
                "buy-hero-panel-v1" to (400f / 260f),
                "crowd-hype-v1" to (840f / 425f),
                "price-fairness-v1" to (240f / 196f),
                "safety-shield-v1" to (760f / 340f),
                "token-pulse-reactor-v1" to (820f / 395f),
                "token-pulse-tug-of-war-v1" to (840f / 482f),
                "token-sentiment-stage-v1" to (840f / 455f),
                "trade-desk-v1" to (240f / 210f),
                PEG_PARITY to (900f / 480f),
                PEG_CALIPER to (900f / 480f),
                LAUNCHYARD to (900f / 480f),
                DEPARTURE_BOARD to (900f / 480f),
                RWA_GECKO_VAULT to (900f / 490f),
                DEPTH_COCKPIT_PANEL to (900f / 490f),
                RWA_TICKER_RELAY to (900f / 490f),
                RWA_VU_CONSOLE to (900f / 490f),
                CONTRACT_BREAKER to (900f / 490f),
                CONTRACT_PASSPORT_BOARD to (900f / 490f),
                CONTRACT_PRINTER to (900f / 480f),
                HOT_POOLS_GRILL to (900f / 490f),
                BUY_RADAR_SONAR to (900f / 490f),
                HOT_POOLS_POKER to (900f / 490f),
                PNL_SMOKE_TABLE to (900f / 480f),
                PNL_SMOKE_TABLE_WEEKLY to (900f / 480f),
                PNL_MARINA_DAYS to (900f / 490f),
                PNL_NEIGHBORHOOD_DAYS to (900f / 490f),
                PNL_RANCH to (900f / 490f),
                PNL_SUSHI_BELT to (900f / 480f),
                PNL_BANQUET to (900f / 480f),
                PORTFOLIO_ARRIVALS to (900f / 490f),
                SECTOR_RACE to (900f / 480f),
                PORTFOLIO_GAP_BUILDER to (900f / 490f),
                HOLDERS_STADIUM to (900f / 480f),
                TOKEN_PET to (900f / 480f),
                TOKEN_LIQUIDITY_DIVER to (900f / 480f),
        )

internal fun riveFitFor(id: String, widthDp: Float, heightDp: Float): Fit {
    if (widthDp <= 0f || heightDp <= 0f) return Fit.CONTAIN
    val natural = ARTBOARD_RATIOS[id] ?: return Fit.CONTAIN
    val cellRatio = widthDp / heightDp
    val delta = cellRatio / natural
    return if (delta in 0.72f..1.42f) Fit.COVER else Fit.CONTAIN
}

internal fun riveBackgroundColor(id: String): Color =
        when (id) {
            PNL_HARVEST -> Color(0xFFFAF7FD)
            "whale-share-v1" -> Color(0xFF16465D)
            "wallet-clock-v1" -> Color(0xFF111318)
            "lantern-pulse-v1" -> Color(0xFF121933)
            "liquidity-garden-v1" -> Color(0xFF263D33)
            "alchemist-potion-shelf-v1" -> Color(0xFF34251F)
            "crowd-hype-v1" -> Color(0xFF30263C)
            "wallet-dna-v1" -> Color(0xFF263745)
            "safety-shield-v1" -> Color(0xFF183238)
            "token-pulse-reactor-v1" -> Color(0xFF17343C)
            "token-pulse-tug-of-war-v1" -> Color(0xFF253A43)
            "token-sentiment-stage-v1" -> Color(0xFF371C2C)
            "hot-pools-marquee-v1" -> Color(0xFF7A1822)
            "hot-pools-toaster-v1" -> Color(0xFF1B4347)
            "pnl-honeycomb-v1" -> Color(0xFFFAF7FD)
            "pnl-two-layer-tide-v1" -> Color(0xFF153543)
            "buy-fairness-v1" -> Color(0xFFF6EFE2)
            "buy-hero-panel-v1" -> Color(0xFFF6EFE2)
            "gm-rekt-clock-v1" -> Color(0xFF0B0E14)
            "news-flash-v1" -> Color(0xFFF4EFE6)
            "orbit-assets-v1" -> Color(0xFF12101E)
            "orbit-halo-v1" -> Color(0xFFFBF8FF)
            "orbit-multi-v1" -> Color(0xFF12101E)
            "orbit-radar-v1" -> Color(0xFF0C282D)
            "pnl-segmented-ring-v1" -> Color(0xFF151124)
            "pnl-tide-eye-v1" -> Color(0xFF142D39)
            "price-fairness-v1" -> Color(0xFF13261E)
            "prism-yield-v1" -> Color(0xFF241932)
            "rwa-spread-v1" -> Color(0xFF0F1219)
            "trade-desk-v1" -> Color(0xFF141B29)
            "portfolio-honeycomb-v2" -> Color(0xFF12101E)
            PEG_PARITY -> Color(0xFFF3E2C5)
            PEG_CALIPER -> Color(0xFFD8DED1)
            LAUNCHYARD -> Color(0xFFDEE5CE)
            DEPARTURE_BOARD -> Color(0xFF252B2D)
            RWA_GECKO_VAULT -> Color(0xFFEFE3CE)
            DEPTH_COCKPIT_PANEL -> Color(0xFF232931)
            RWA_TICKER_RELAY -> Color(0xFFF4EFE6)
            RWA_VU_CONSOLE -> Color(0xFF1E242B)
            CONTRACT_BREAKER -> Color(0xFF232931)
            CONTRACT_PASSPORT_BOARD -> Color(0xFF272F39)
            CONTRACT_PRINTER -> Color(0xFFF1E3C8)
            HOT_POOLS_GRILL -> Color(0xFFF4EFE6)
            SEEKER_CONCH -> Color(0xFF073961)
                SEEKER_LIGHTHOUSE -> Color(0xFF17416B)
            SEEKER_REACTOR -> Color(0xFF225662)
            SEEKER_OBSERVATORY -> Color(0xFF292550)
            BUY_RADAR_SONAR -> Color(0xFF163033)
            HOT_POOLS_POKER -> Color(0xFF4D2E23)
            PNL_SMOKE_TABLE, PNL_SMOKE_TABLE_WEEKLY -> Color(0xFF232931)
            PNL_MARINA_DAYS -> Color(0xFF3FB8D9)
            PNL_NEIGHBORHOOD_DAYS, PNL_RANCH -> Color(0xFF8DC95A)
            PNL_SUSHI_BELT -> Color(0xFFE8BC85)
            PNL_BANQUET -> Color(0xFFA66E38)
            PORTFOLIO_ARRIVALS -> Color(0xFF26313B)
            SECTOR_RACE -> Color(0xFF9ED0D2)
            PORTFOLIO_GAP_BUILDER -> Color(0xFFF4EFE6)
            HOLDERS_STADIUM -> Color(0xFFC9CDD2)
            TOKEN_PET -> Color(0xFFA75D52)
            TOKEN_LIQUIDITY_DIVER -> Color(0xFF167589)
            PRICE_TARGET_ASCENT -> Color(0xFFF3CA9E)
            PRICE_TARGET_DARKROOM -> Color(0xFF513958)
            "wallet-protection-v1" -> Color(0xFF173439)
            "xray-wallet-v1" -> Color(0xFF3E2826)
            WHALE_BRIDGE -> Color(0xFF2A1E36)
            "balance-v1",
            "order-flow-grid-v1",
            "whale-lake-v1",
            "mirror-aquarium-v1" -> Color.White
            else -> Color(0xFF151124)
        }
