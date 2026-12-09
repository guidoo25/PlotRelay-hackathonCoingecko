package com.example.plotrelay

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
                "whale-lake-v1" to listOf("waterRippleTrigger"),
                "news-flash-v1" to listOf("rustleTrigger"),
                "liquidity-garden-v1" to listOf("breezeTrigger"),
                "mirror-aquarium-v1" to listOf("swimTrigger"),
                "hot-pools-marquee-v1" to listOf("popTrigger"),
                "safety-shield-v1" to listOf("burstTrigger"),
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

@Composable
internal fun RiveAmbientMotion(view: RiveAnimationView?, id: String, playing: Boolean) {
    LaunchedEffect(view, id, playing) {
        if (view == null || !playing || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        val triggers = AMBIENT_TRIGGERS[id] ?: FALLBACK_TRIGGERS
        delay(Random.nextLong(350L, 1400L))
        while (true) {
            runCatching {
                val model = view.stateMachines.firstOrNull()?.viewModelInstance
                if (model != null) {
                    for (name in triggers) {
                        runCatching { model.getTriggerProperty(name).trigger() }
                    }
                }
            }
            delay(Random.nextLong(2600L, 4800L))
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
                "trade-harvest-v1" to (560f / 440f),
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
            "news-flash-v1" -> Color(0xFFEFEAD8)
            "balance-v1",
            "orbit-halo-v1",
            "pnl-honeycomb-v1",
            "trade-harvest-v1",
            "order-flow-grid-v1",
            "whale-lake-v1",
            "alchemist-potion-shelf-v1",
            "lantern-pulse-v1",
            "liquidity-garden-v1",
            "mirror-aquarium-v1",
            "price-fairness-v1" -> Color.White
            "wallet-protection-v1", "xray-wallet-v1", "rwa-spread-v1" -> Color(0xFF1A1D26)
            else -> Color(0xFF151124)
        }
