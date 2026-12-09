package com.example.plotrelay

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView

@Composable
internal fun YieldPrismPanel(
    chart: org.json.JSONObject,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    stakeCaption: String? = null,
    placement: MosaicPlacement? = null,
) {
    val context = LocalContext.current
    val progress = chart.optDouble("stakingProgress", 64.0).toFloat().coerceIn(0f, 100f)
    val stakingDays = chart.optDouble("stakingDays", 21.0).toFloat().coerceAtLeast(0f)
    val rewardsSol = chart.optDouble("stakingRewardsSol", 0.84).toFloat().coerceAtLeast(0f)
    val isUnstaking = chart.optBoolean("isUnstaking", false)
    var failure by remember { mutableStateOf(false) }
    val bytes by
        produceState<ByteArray?>(null) {
            value =
                RiveAssets.load(context, "prism-yield-v1")
            failure = value == null
        }

    BoxWithConstraints(modifier.background(riveBackgroundColor("prism-yield-v1")), contentAlignment = Alignment.Center) {
        val layout = WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value)
        val fit = layout.fit("prism-yield-v1", maxWidth.value, maxHeight.value)
        if (failure) {
            Text(tr(R.string.balance_load_error), color = Color(0xFF6A607E), fontSize = 11.sp)
        } else if (bytes == null) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Violet)
        } else {
            key(layout) {
                AndroidView(
                    factory = { ctx ->
                        RiveAnimationView(ctx).apply {
                            setRiveBytes(
                                bytes!!,
                                artboardName = layout.artboard,
                                stateMachineName = "Prism motion",
                                autoBind = true,
                                fit = fit,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.stop() },
                    update = { view ->
                        view.fit = fit
                        runCatching {
                                val model = view.stateMachines.first().viewModelInstance!!
                                model.getNumberProperty("progress").value = progress
                                model.getNumberProperty("stakingDays").value = stakingDays
                                model.getNumberProperty("rewardsSol").value = rewardsSol
                                model.getBooleanProperty("isUnstaking").value = isUnstaking
                                model.getStringProperty("tokenSymbol").value =
                                    chart.optString("stakingTokenSymbol", "SOL")
                                model.getStringProperty("stakeCaption").value =
                                    stakeCaption ?: "${progress.toInt()}% · ${stakingDays.toInt()} d"
                                model.getStringProperty("rewardCaption").value =
                                    if (stakeCaption != null) "" else "+$rewardsSol SOL"
                                if (playing && ValueAnimator.areAnimatorsEnabled()) view.play()
                                else view.pause()
                            }
                            .onFailure { failure = true }
                        view.contentDescription = context.getString(R.string.yield_prism_accessibility)
                    },
                )
            }
        }

    }
}
