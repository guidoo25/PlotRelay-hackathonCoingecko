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
internal fun BalancePanel(
    data: BalanceData?, modifier: Modifier = Modifier, playing: Boolean = true, placement: MosaicPlacement? = null,
) {
    val context = LocalContext.current
    var failure by remember { mutableStateOf(false) }
    val bytes by
        produceState<ByteArray?>(null) {
            value =
                RiveAssets.load(context, "balance-v1")
            failure = value == null
        }
    BoxWithConstraints(modifier.background(Color(0xFFFBF8FF)), contentAlignment = Alignment.Center) {
        val layout = WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value)
        val fit = layout.fit("balance-v1", maxWidth.value, maxHeight.value)
        if (data == null)
            Text(tr(R.string.balance_no_data), color = Color(0xFF6A607E), fontSize = 12.sp)
        else if (failure)
            Text(tr(R.string.balance_load_error), color = Color(0xFF6A607E), fontSize = 12.sp)
        else
            bytes?.let { asset ->
                key(layout) {
                    AndroidView(
                        factory = { ctx ->
                            RiveAnimationView(ctx).apply {
                                setRiveBytes(
                                    asset,
                                    artboardName = layout.artboard,
                                    stateMachineName = "Balance",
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
                                    runCatching {
                                        model.getNumberProperty("motionSeconds").value =
                                            if (ValueAnimator.areAnimatorsEnabled()) 1.1f else 0f
                                    }
                                    model.getNumberProperty("buyShare").value = data.buyShare
                                    if (playing && ValueAnimator.areAnimatorsEnabled()) view.play()
                                    else view.pause()
                                }
                                .onFailure { failure = true }
                            view.contentDescription =
                                Intl.text(
                                    context,
                                    R.string.balance_accessibility,
                                    Intl.number(data.frame, LanguageSettings.current(context).locale),
                                    Intl.number(
                                        100 - data.frame,
                                        LanguageSettings.current(context).locale,
                                    ),
                                )
                        },
                    )
                }
            } ?: CircularProgressIndicator(Modifier.size(22.dp), color = Violet)
    }
}
