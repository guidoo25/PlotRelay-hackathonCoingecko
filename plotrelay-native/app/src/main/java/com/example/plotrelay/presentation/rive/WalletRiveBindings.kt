package com.example.plotrelay

import java.io.ByteArrayOutputStream
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.RiveRenderImage
import app.rive.runtime.kotlin.core.ViewModelInstance
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONObject

internal data class WalletPlanet(
    val symbol: String,
    val value: Double,
    val price: Double,
    val change: Double,
    val logo: ByteArray?,
    val mint: String? = null,
)

internal data class WalletPortfolio(val planets: List<WalletPlanet>, val totalUsd: Double? = null)

internal suspend fun WalletSessionData.portfolio(address: String, visualization: String): WalletPortfolio {
    val snapshot = wallet(address)
    return WalletPortfolio(
        portfolioAssets(snapshot, visualization).toWalletPlanets(this),
        assetOrbitTotalUsd(snapshot, visualization),
    )
}

internal fun assetOrbitTotalUsd(snapshot: JSONObject, visualization: String): Double? =
    if (visualization != "orbit-assets-v1") null else snapshot.optJSONArray("balances")?.objects()?.sumOf {
        it.optDouble("value_usd").takeIf { value -> value.isFinite() && value > 0.0 } ?: 0.0
    }

internal suspend fun List<JSONObject>.toWalletPlanets(icons: WalletSessionData, allowIconNetwork: Boolean = true) =
    map { asset ->
        WalletPlanet(
            asset.optString("symbol").take(12),
            asset.optDouble("value_usd"),
            asset.optDouble("price_usd"),
            asset.optDouble("h24_price_change_percentage"),
            if (allowIconNetwork) icons.icon(asset) else null,
            asset.walletAssetMint(),
        )
    }

internal suspend fun List<WalletPlanet>.selectCustomTokens(
    customTokens: List<JSONObject>,
    icons: WalletSessionData?,
    allowIconNetwork: Boolean = true,
): List<WalletPlanet> =
    if (customTokens.isEmpty()) this else customTokens.map { token ->
        val symbol = token.optString("symbol").take(12)
        val mint = token.walletAssetMint()
        firstOrNull { if (mint == null) it.symbol.equals(symbol, ignoreCase = true) else it.mint == mint }
            ?: WalletPlanet(symbol.ifBlank { "TOKEN" }, 0.0, Double.NaN, Double.NaN,
                if (allowIconNetwork) icons?.icon(token) else null, mint)
    }

internal fun portfolioMosaicPayload(
    id: String,
    planets: List<WalletPlanet>,
    locale: Locale,
    totalUsd: Double? = null,
): RiveBindPayload {
    val strings = mutableMapOf<String, String>()
    val numbers = mutableMapOf<String, Float>()
    val logos = mutableMapOf<String, ByteArray>()
    val colors = mutableMapOf<String, Int>()
    val total = totalUsd ?: planets.sumOf { it.value }
    strings["totalLabel"] = walletUsd(total, locale, signed = false)
    val count = when (id) {
        "orbit-assets-v1" -> 3
        "orbit-halo-v1", "orbit-multi-v1" -> 12
        else -> 5
    }
    val voronoi = id == "portfolio-honeycomb-v2"
    if (count == 12) {
        numbers["cardSingleRow"] = if (planets.size <= 6) 1f else 0f
        numbers["cardTwoRows"] = 1f - numbers.getValue("cardSingleRow")
    }
    for (i in 1..count) {
        val planet = planets.getOrNull(i - 1)
        val prefix = if (voronoi) "cell$i" else "cardAsset$i"
        val weight = if (total > 0 && planet != null) 100 * planet.value / total else 0.0
        strings["${prefix}Symbol"] = planet?.symbol.orEmpty()
        strings[if (voronoi) "${prefix}WeightLabel" else "${prefix}Weight"] =
            if (planet == null) "" else percent(weight)
        strings[if (voronoi) "${prefix}ChangeLabel" else "${prefix}Change"] = changeLabel(planet)
        if (voronoi) {
            strings["${prefix}PriceLabel"] = planet?.price?.takeIf { it.isFinite() }
                ?.let { walletUsd(it, locale, signed = false) }.orEmpty()
            colors["${prefix}ChangeColor"] = changeColor(planet)
            numbers["${prefix}AlertOpacity"] = if ((planet?.change ?: 0.0) <= -8) 100f else 0f
        }
        numbers["${prefix}Visible"] = if (planet == null) 0f else 1f
        val bitmap = walletPlanetLogo(planet)
        try {
            logos["${prefix}Logo"] = ByteArrayOutputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                it.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
    return RiveBindPayload(strings = strings, numbers = numbers, colors = colors, logos = logos)
}

internal fun RiveAnimationView.bindWalletPortfolio(visualization: String, planets: List<WalletPlanet>) {
    val model = checkNotNull(stateMachines.firstOrNull()?.viewModelInstance)
    val total = planets.sumOf { it.value }
    val usd = NumberFormat.getCurrencyInstance().apply {
        currency = Currency.getInstance("USD")
        maximumFractionDigits = 0
    }
    model.getStringProperty("totalLabel").value = usd.format(total)
    fun weight(planet: WalletPlanet?) = if (planet == null || total == 0.0) 0.0 else 100 * planet.value / total

    when (visualization) {
        "orbit-assets-v1" -> for (index in 1..3) {
            val planet = planets.getOrNull(index - 1)
            val weight = weight(planet).toFloat()
            model.getStringProperty("symbol$index").value = planet?.symbol.orEmpty()
            model.getNumberProperty("weight$index").value = weight
            model.getNumberProperty("diameter$index").value = if (planet == null) 0f else diameter(weight)
            model.setLogo("logo$index", planet)
        }
        "portfolio-honeycomb-v2" -> for (index in 1..5) {
            val planet = planets.getOrNull(index - 1)
            val field = "cell$index"
            model.getStringProperty("${field}Symbol").value = planet?.symbol.orEmpty()
            model.getStringProperty("${field}WeightLabel").value =
                if (planet == null) "" else percent(weight(planet))
            model.getStringProperty("${field}PriceLabel").value = planet?.price?.takeIf { it.isFinite() }
                ?.let { NumberFormat.getCurrencyInstance(Locale.US).format(it) }.orEmpty()
            model.getStringProperty("${field}ChangeLabel").value = changeLabel(planet)
            model.getColorProperty("${field}ChangeColor").value = changeColor(planet)
            model.getNumberProperty("${field}AlertOpacity").value = if ((planet?.change ?: 0.0) <= -8) 100f else 0f
            model.setLogo("${field}Logo", planet)
        }
        else -> {
            val radar = visualization == "orbit-radar-v1"
            if (radar) model.getNumberProperty("totalValue").value = total.toFloat()
            val nodes = model.getListProperty("assets")
            val type = checkNotNull(file?.getViewModelByName(if (radar) "SignalData" else "PlanetData"))
            while (nodes.size > planets.size) nodes.removeAt(nodes.size - 1)
            planets.forEachIndexed { index, planet ->
                if (index >= nodes.size) {
                    nodes.add(type.createBlankInstance())
                }
                val node = nodes.elementAt(index)
                val weight = weight(planet).toFloat()
                node.getStringProperty("symbol").value = planet.symbol
                node.getNumberProperty("weight").value = weight
                node.getStringProperty("changeLabel").value = changeLabel(planet)
                node.getColorProperty("changeColor").value = changeColor(planet)
                val angle = index * 2 * PI / planets.size - PI / 2
                val radius = if (planets.size > 7 && index % 2 == 1) 116.0 else 151.0
                node.getNumberProperty("x").value = (240 + radius * cos(angle)).toFloat()
                node.getNumberProperty("y").value = (240 + radius * sin(angle)).toFloat() - index
                if (!radar) node.getNumberProperty("diameter").value =
                    if (planets.size > 7) diameter(weight).coerceAtMost(58f) else diameter(weight)
                node.setLogo("logo", planet)
            }
        }
    }
}

private fun diameter(weight: Float) = (sqrt(weight) * 12f).coerceIn(35f, 108f)
private fun percent(value: Double) = String.format(Locale.US, "%.1f%%", value)
private fun changeLabel(planet: WalletPlanet?) =
    planet?.change?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%+.2f%%", it) }.orEmpty()
private fun changeColor(planet: WalletPlanet?) = if ((planet?.change ?: 0.0) < 0) 0xFFF0788A.toInt() else 0xFF40C8A2.toInt()

private fun walletPlanetLogo(planet: WalletPlanet?): Bitmap {
    val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val logo = planet?.logo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    if (logo != null) {
        try {
            val scale = 40f / maxOf(logo.width, logo.height)
            val width = logo.width * scale
            val height = logo.height * scale
            canvas.drawBitmap(logo, null,
                RectF((40 - width) / 2, (40 - height) / 2, (40 + width) / 2, (40 + height) / 2), paint)
        } finally {
            logo.recycle()
        }
    } else if (planet != null) {
        paint.color = 0xFF332751.toInt()
        canvas.drawCircle(20f, 20f, 19f, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 16f
        canvas.drawText(planet.symbol.take(2), 20f, 25f, paint)
    }
    return bitmap
}

private fun ViewModelInstance.setLogo(field: String, planet: WalletPlanet?) {
    val bitmap = walletPlanetLogo(planet)
    try {
        val image = RiveRenderImage.fromBitmap(bitmap)
        try {
            getImageProperty(field).set(image)
        } finally {
            image.release()
        }
    } finally {
        bitmap.recycle()
    }
}
