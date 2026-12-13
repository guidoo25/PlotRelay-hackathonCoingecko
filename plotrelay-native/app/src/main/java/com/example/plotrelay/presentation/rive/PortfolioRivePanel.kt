package com.example.plotrelay

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.Alignment
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.CancellationException
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.RiveRenderImage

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
    placement: MosaicPlacement? = null,
) {
    val context = LocalContext.current
    val locale = LocalAppLanguage.current.locale
    val scene = portfolioRiveScenes.getValue(id)
    var failure by remember(id) { mutableStateOf(false) }
    val bytes by
        produceState<ByteArray?>(null, id) {
            value =
                RiveAssets.load(context, id)
            failure = value == null
        }
    var walletError by remember(wallet, id) { mutableStateOf(false) }
    val customKey = customTokens.joinToString(",") { it.optString("symbol") + ":" + it.optString("mint") }
    val portfolio by produceState<WalletPortfolio?>(null, wallet, id, data, customKey) {
        value = null
        walletError = false
        if (wallet.isEmpty() || data == null) return@produceState
        try {
            val raw = data.wallet(wallet)
            val balances = raw.getJSONArray("balances")
            val assets = portfolioAssets(raw, id, customTokens)
            if (balances.length() > 0 && assets.isEmpty() && customTokens.isEmpty()) {
                walletError = true
                return@produceState
            }
            value = WalletPortfolio(assets.toWalletPlanets(data),
                assetOrbitTotalUsd(raw, id))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            walletError = true
        }
    }
    val planets = portfolio?.planets
    val payload = remember(id, portfolio, locale) {
        portfolio?.let { portfolioMosaicPayload(id, it.planets, locale, it.totalUsd) }
    }
    if (wallet.isEmpty() || data == null) {
        Text(tr(R.string.wallet_source_required), modifier)
    } else if (planets != null && planets.size < customTokens.size) {
        Text(tr(R.string.wallet_position_missing), modifier)
    } else if (walletError) {
        Text(tr(R.string.wallet_unavailable), modifier)
    } else if (wallet.isNotEmpty() && planets == null) {
        Box(modifier, contentAlignment = Alignment.Center) { PlotRelayLogoLoader() }
    } else if (wallet.isNotEmpty() && planets?.isEmpty() == true) {
        EmptyWalletTile(id, modifier)
    } else if (failure) {
        Text(tr(R.string.balance_load_error), modifier)
    } else if (bytes != null) {
        BoxWithConstraints(modifier.background(riveBackgroundColor(id))) {
            val layout = WhalePanelLayout.from(placement, maxWidth.value, maxHeight.value)
            val fit = layout.fit(id, maxWidth.value, maxHeight.value)
            key(id, bytes, layout, payload) {
                AndroidView(
                    factory = { ctx ->
                        RiveAnimationView(ctx).apply {
                            setRiveBytes(
                                bytes!!,
                                artboardName = layout.artboard,
                                stateMachineName = scene.second,
                                autoBind = true,
                                autoplay = false,
                                fit = fit,
                            )
                            val model = checkNotNull(stateMachines.firstOrNull()?.viewModelInstance)
                            payload?.let {
                                it.strings.forEach { (name, value) -> model.getStringProperty(name).value = value }
                                it.numbers.forEach { (name, value) -> model.getNumberProperty(name).value = value }
                                it.colors.forEach { (name, value) -> model.getColorProperty(name).value = value }
                                it.logos.forEach { (name, value) ->
                                    RiveRenderImage.fromEncoded(value)?.let { image ->
                                        try {
                                            model.getImageProperty(name).set(image)
                                        } finally {
                                            image.release()
                                        }
                                    }
                                }
                            }
                            contentDescription = planets?.joinToString { it.symbol }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.stop() },
                    update = { view ->
                        view.fit = fit
                        if (playing && ValueAnimator.areAnimatorsEnabled()) view.play() else view.pause()
                    },
                )
            }
        }
    }
}
