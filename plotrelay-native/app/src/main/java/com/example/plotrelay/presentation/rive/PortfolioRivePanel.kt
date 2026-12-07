package com.example.plotrelay

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.CancellationException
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
internal fun PortfolioRivePanel(
    id: String, modifier: Modifier = Modifier, playing: Boolean = true,
    wallet: String = "", data: WalletSessionData? = null,
    customTokens: List<org.json.JSONObject> = emptyList(),
) {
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
    var walletError by remember(wallet, id) { mutableStateOf(false) }
    val customKey = customTokens.joinToString(",") { it.optString("symbol") + ":" + it.optString("mint") }
    val planets by produceState<List<WalletPlanet>?>(null, wallet, id, data, customKey) {
        if (customTokens.isNotEmpty()) {
            val basePlanets = if (wallet.isNotEmpty() && data != null) {
                runCatching { data.portfolio(wallet, id) }.getOrNull().orEmpty()
            } else emptyList()
            value = customTokens.mapIndexed { index, item ->
                val sym = item.optString("symbol")
                val existing = basePlanets.firstOrNull { it.symbol.equals(sym, ignoreCase = true) }
                existing ?: WalletPlanet(
                    symbol = sym.ifBlank { "TOKEN" },
                    value = 0.0,
                    price = 0.0,
                    change = 0.0,
                    logo = data?.icon(item),
                )
            }
            return@produceState
        }
        if (wallet.isEmpty() || data == null) return@produceState
        value = null
        walletError = false
        try {
            value = data.portfolio(wallet, id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            walletError = true
        }
    }
    if (walletError) {
        Text(tr(R.string.wallet_unavailable), modifier)
    } else if (wallet.isNotEmpty() && planets == null) {
        Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else if (wallet.isNotEmpty() && planets?.isEmpty() == true) {
        Text(tr(R.string.wallet_empty), modifier)
    } else if (failure) {
        Text(tr(R.string.balance_load_error), modifier)
    } else if (bytes != null) {
        key(id, wallet, planets) {
            AndroidView(
                factory = { ctx ->
                    RiveAnimationView(ctx).apply {
                        setRiveBytes(
                            bytes!!,
                            artboardName = scene.first,
                            stateMachineName = scene.second,
                            autoBind = true,
                            autoplay = false,
                            fit = Fit.CONTAIN,
                        )
                        planets?.let { holdings ->
                            try {
                                bindWalletPortfolio(id, holdings)
                                contentDescription = holdings.joinToString { it.symbol }
                            } catch (_: Exception) {
                                if (wallet.isNotEmpty()) walletError = true
                            }
                        }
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
}
