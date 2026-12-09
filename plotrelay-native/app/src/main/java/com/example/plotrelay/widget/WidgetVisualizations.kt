package com.example.plotrelay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.min
import org.json.JSONObject

internal object WidgetVisualizations {
    val portfolioPreviews =
        setOf(
            "orbit-assets-v1",
            "orbit-multi-v1",
            "orbit-halo-v1",
            "orbit-radar-v1",
            "portfolio-honeycomb-v2",
        )

    fun isSelfContained(id: String): Boolean = id.isNotEmpty() && id != "classic" && id != "balance-v1"

    fun load(context: Context, charts: List<JSONObject>, images: MutableMap<String, Bitmap>) {
        val selected = charts.map { it.optString("visualization") }.toSet()
        for (id in portfolioPreviews.intersect(selected)) {
            context.assets.open("$id.png").use { input ->
                BitmapFactory.decodeStream(input)?.let { images["viz:$id"] = it }
            }
        }
    }

    fun draw(
        canvas: Canvas,
        chart: JSONObject,
        bounds: RectF,
        images: Map<String, Bitmap>,
        placement: MosaicPlacement? = null,
    ): Boolean {
        val id = chart.optString("visualization")
        if (!isSelfContained(id)) return false
        if (bounds.isEmpty) return true
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.color =
            when (id) {
                WHALE_LAKE -> 0xFF0E7490.toInt()
                "news-flash-v1" -> 0xFFEFEAD8.toInt()
                "orbit-halo-v1",
                "pnl-honeycomb-v1",
                "trade-harvest-v1",
                "order-flow-grid-v1",
                "alchemist-potion-shelf-v1",
                "lantern-pulse-v1",
                "liquidity-garden-v1",
                "mirror-aquarium-v1",
                "price-fairness-v1" -> 0xFFFFFFFF.toInt()
                "wallet-protection-v1",
                "xray-wallet-v1",
                "rwa-spread-v1" -> 0xFF1A1D26.toInt()
                else -> 0xFF151124.toInt()
            }
        canvas.drawRoundRect(bounds, 18f, 18f, paint)
        val checkpoint = canvas.save()
        canvas.clipRect(bounds)
        val source = WalletPanelSource.from(chart)
        val walletKey = WalletWidgetFrames.key(chart)
        val walletFrame = if (id == WHALE_LAKE) {
            val layout = WhaleLakeLayout.from(placement, bounds.width(), bounds.height())
            images["$walletKey:${layout.artboard}"]
        } else images[walletKey]
        if (walletFrame != null) {
            val sx = bounds.width() / walletFrame.width
            val sy = bounds.height() / walletFrame.height
            val scale = if (id == WHALE_LAKE) maxOf(sx, sy) else min(sx, sy)
            val width = walletFrame.width * scale / 2
            val height = walletFrame.height * scale / 2
            canvas.drawBitmap(walletFrame, null, RectF(bounds.centerX() - width, bounds.centerY() - height,
                bounds.centerX() + width, bounds.centerY() + height), paint)
        } else if (source != null || id in pnlScenes || id in marketGridScenes) {
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = min(bounds.width() / 16f, bounds.height() / 7f)
            canvas.drawText(if (source == null) "Wallet · —" else "—", bounds.centerX(), bounds.centerY(), paint)
        } else if (id == "prism-yield-v1") {
            val scale = min(bounds.width() / 140f, bounds.height() / 184f)
            canvas.translate(bounds.centerX() - 150f * scale, bounds.centerY() - 133f * scale)
            canvas.scale(scale, scale)
            drawPrism(canvas, chart, paint)
        } else {
            images["viz:$id"]?.let { bitmap ->
                val scale = min(bounds.width() / bitmap.width, bounds.height() / bitmap.height)
                val width = scale * bitmap.width / 2
                val height = scale * bitmap.height / 2
                canvas.drawBitmap(
                    bitmap,
                    null,
                    RectF(
                        bounds.centerX() - width,
                        bounds.centerY() - height,
                        bounds.centerX() + width,
                        bounds.centerY() + height,
                    ),
                    paint,
                )
                if (id == "orbit-radar-v1") {
                    paint.color = 0xFF9CAAC2.toInt()
                    paint.textSize = 11f * scale
                    canvas.drawText(
                        "Demo",
                        bounds.centerX() - width + 18f * scale,
                        bounds.centerY() + height - 17f * scale,
                        paint,
                    )
                }
            }
        }
        canvas.restoreToCount(checkpoint)
        return true
    }

    private fun drawPrism(canvas: Canvas, chart: JSONObject, paint: Paint) {
        val progress = chart.optDouble("stakingProgress", 64.0).coerceIn(0.0, 100.0)
        val cooldown = chart.optBoolean("isUnstaking")
        val tip = 49f
        val bottom = 217f
        val outline =
            Path().apply {
                moveTo(150f, tip)
                lineTo(201f, 111f)
                lineTo(184f, 187f)
                lineTo(150f, bottom)
                lineTo(116f, 187f)
                lineTo(99f, 111f)
                close()
            }
        paint.color = 0xFF2D2946.toInt()
        canvas.drawPath(outline, paint)
        val clip = canvas.save()
        canvas.clipPath(outline)
        paint.shader =
            LinearGradient(
                102f,
                89f,
                199f,
                212f,
                if (cooldown) 0xFFFFDD99.toInt() else 0xFF6EFBE2.toInt(),
                if (cooldown) 0xFFAF592F.toInt() else 0xFF955FFF.toInt(),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(
            94f,
            bottom - (bottom - tip) * progress.toFloat() / 100f,
            206f,
            bottom,
            paint,
        )
        paint.shader = null
        canvas.restoreToCount(clip)
        paint.color = 0xFFE3D5FF.toInt()
        paint.strokeWidth = 1.5f
        paint.style = Paint.Style.STROKE
        canvas.drawPath(outline, paint)
        canvas.drawLine(150f, tip, 150f, bottom, paint)
        canvas.drawLine(99f, 111f, 150f, 127f, paint)
        canvas.drawLine(150f, 127f, 201f, 111f, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textSize = 12f
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(chart.optString("stakingTokenSymbol", "SOL"), 88f, 57f, paint)
    }
}
