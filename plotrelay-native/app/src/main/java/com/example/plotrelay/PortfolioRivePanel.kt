package com.example.plotrelay

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Fit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val portfolioRiveScenes =
    mapOf(
        "orbit-assets-v1" to ("AssetOrbit" to "Orbit"),
        "orbit-multi-v1" to ("Constellation" to "Orbit"),
        "orbit-halo-v1" to ("Halo" to "Halo"),
        "orbit-radar-v1" to ("Sonar Radar" to "Radar"),
        "portfolio-honeycomb-v2" to ("Voronoi Modular" to "Mosaic"),
    )

@Composable
fun PortfolioRivePanel(id: String, modifier: Modifier = Modifier, playing: Boolean = true) {
    val context = LocalContext.current
    val scene = portfolioRiveScenes.getValue(id)
    var failure by remember(id) { mutableStateOf(false) }
    val bytes by
        produceState<ByteArray?>(null, id) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching { context.assets.open("$id.riv").use { it.readBytes() } }
                        .getOrNull()
                }
            failure = value == null
        }
    if (failure) {
        Text(tr(R.string.balance_load_error), modifier)
    } else if (bytes != null) {
        AndroidView(
            factory = { ctx ->
                RiveAnimationView(ctx).apply {
                    setRiveBytes(
                        bytes!!,
                        artboardName = scene.first,
                        stateMachineName = scene.second,
                        autoBind = true,
                        fit = Fit.CONTAIN,
                    )
                }
            },
            modifier =
                modifier
                    .fillMaxSize()
                    .background(
                        if (id == "orbit-halo-v1") Color(0xFFFBF8FF) else Color(0xFF12101E)
                    ),
            onRelease = { it.stop() },
            update = { view ->
                if (playing && ValueAnimator.areAnimatorsEnabled()) view.play() else view.pause()
            },
        )
    }
}
