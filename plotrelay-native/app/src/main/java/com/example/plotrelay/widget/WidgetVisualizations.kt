package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.min
import org.json.JSONObject

internal object WidgetVisualizations {
    val portfolioPreviews get() = portfolioRiveScenes.keys

    fun isSelfContained(id: String): Boolean = id.isNotEmpty() && id != "classic" && id != "balance-v1"

    fun draw(
        canvas: Canvas,
        chart: JSONObject,
        bounds: RectF,
        images: Map<String, Bitmap>,
        placement: MosaicPlacement? = null,
    ): Boolean {
        val id = chart.optString("visualization")
        if (!isSelfContained(id) && id != "balance-v1") return false
        if (bounds.isEmpty) return true
        val source = WalletPanelSource.from(chart)
        val walletKey = WalletWidgetFrames.key(chart)
        val layout = if (id.usesMosaicRiveLayout()) {
            WhalePanelLayout.forVisualization(id, WhalePanelLayout.from(placement, bounds.width(), bounds.height()))
        } else null
        val emptyFrame = images["$walletKey:empty"]
        val walletFrame = emptyFrame ?: layout?.let { images["$walletKey:${it.artboard}"] } ?: images[walletKey]
        if (id == "balance-v1" && walletFrame == null) return false
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.color =
            when (id) {
                "balance-v1" -> 0xFFFBF8FF.toInt()
                WHALE_LAKE -> 0xFF0E7490.toInt()
                "whale-share-v1" -> 0xFF16465D.toInt()
                "wallet-clock-v1" -> 0xFF111318.toInt()
                "lantern-pulse-v1" -> 0xFF121933.toInt()
                "liquidity-garden-v1" -> 0xFF263D33.toInt()
                "alchemist-potion-shelf-v1" -> 0xFF34251F.toInt()
                "crowd-hype-v1" -> 0xFF30263C.toInt()
                "wallet-dna-v1" -> 0xFF263745.toInt()
                "safety-shield-v1" -> 0xFF183238.toInt()
                "token-pulse-reactor-v1" -> 0xFF17343C.toInt()
                "token-pulse-tug-of-war-v1" -> 0xFF253A43.toInt()
                "token-sentiment-stage-v1" -> 0xFF371C2C.toInt()
                "hot-pools-marquee-v1" -> 0xFF7A1822.toInt()
                "hot-pools-toaster-v1" -> 0xFF1B4347.toInt()
                "pnl-honeycomb-v1" -> 0xFFFAF7FD.toInt()
                "pnl-two-layer-tide-v1" -> 0xFF153543.toInt()
                WHALE_BRIDGE -> 0xFF2A1E36.toInt()
                "buy-fairness-v1" -> 0xFFF6EFE2.toInt()
                "buy-hero-panel-v1" -> 0xFFF6EFE2.toInt()
                "gm-rekt-clock-v1" -> 0xFF0B0E14.toInt()
                "news-flash-v1" -> 0xFFF4EFE6.toInt()
                "orbit-assets-v1" -> 0xFF12101E.toInt()
                "orbit-halo-v1" -> 0xFFFBF8FF.toInt()
                "orbit-multi-v1" -> 0xFF12101E.toInt()
                "orbit-radar-v1" -> 0xFF0C282D.toInt()
                "pnl-segmented-ring-v1" -> 0xFF151124.toInt()
                "pnl-tide-eye-v1" -> 0xFF142D39.toInt()
                "price-fairness-v1" -> 0xFF13261E.toInt()
                "prism-yield-v1" -> 0xFF241932.toInt()
                "rwa-spread-v1" -> 0xFF0F1219.toInt()
                "trade-desk-v1" -> 0xFF141B29.toInt()
                "portfolio-honeycomb-v2" -> 0xFF12101E.toInt()
                PEG_PARITY -> 0xFFF3E2C5.toInt()
                PEG_CALIPER -> 0xFFD8DED1.toInt()
                LAUNCHYARD -> 0xFFDEE5CE.toInt()
                DEPARTURE_BOARD -> 0xFF252B2D.toInt()
                RWA_GECKO_VAULT -> 0xFFEFE3CE.toInt()
                DEPTH_COCKPIT_PANEL -> 0xFF232931.toInt()
                RWA_TICKER_RELAY -> 0xFFF4EFE6.toInt()
                RWA_VU_CONSOLE -> 0xFF1E242B.toInt()
                CONTRACT_BREAKER -> 0xFF232931.toInt()
                CONTRACT_PASSPORT_BOARD -> 0xFF272F39.toInt()
                CONTRACT_PRINTER -> 0xFFF1E3C8.toInt()
                HOT_POOLS_GRILL -> 0xFFF4EFE6.toInt()
                SEEKER_CONCH -> 0xFF073961.toInt()
                SEEKER_LIGHTHOUSE -> 0xFF17416B.toInt()
                SEEKER_REACTOR -> 0xFF225662.toInt()
                SEEKER_OBSERVATORY -> 0xFF292550.toInt()
                BUY_RADAR_SONAR -> 0xFF163033.toInt()
                HOT_POOLS_POKER -> 0xFF4D2E23.toInt()
                PNL_SMOKE_TABLE, PNL_SMOKE_TABLE_WEEKLY -> 0xFF232931.toInt()
                PNL_MARINA_DAYS -> 0xFF3FB8D9.toInt()
                PNL_NEIGHBORHOOD_DAYS, PNL_RANCH -> 0xFF8DC95A.toInt()
                PNL_SUSHI_BELT -> 0xFFE8BC85.toInt()
                PNL_BANQUET -> 0xFFA66E38.toInt()
                PORTFOLIO_ARRIVALS -> 0xFF26313B.toInt()
                SECTOR_RACE -> 0xFF9ED0D2.toInt()
                PORTFOLIO_GAP_BUILDER -> 0xFFF4EFE6.toInt()
                HOLDERS_STADIUM -> 0xFFC9CDD2.toInt()
                TOKEN_PET -> 0xFFA75D52.toInt()
                TOKEN_LIQUIDITY_DIVER -> 0xFF167589.toInt()
                PRICE_TARGET_ASCENT -> 0xFFF3CA9E.toInt()
                PRICE_TARGET_DARKROOM -> 0xFF513958.toInt()
                "wallet-protection-v1" -> 0xFF173439.toInt()
                "xray-wallet-v1" -> 0xFF3E2826.toInt()
                PNL_HARVEST -> 0xFFFAF7FD.toInt()
                "order-flow-grid-v1", "mirror-aquarium-v1" -> 0xFFFFFFFF.toInt()
                else -> 0xFF151124.toInt()
            }
        if (emptyFrame != null) paint.color = emptyWalletBackground
        if (id.isDynamicRive() && walletFrame != null) paint.color = walletFrame.getPixel(0, 0)
        if (id.usesMosaicRiveLayout()) canvas.drawRect(bounds, paint)
        else canvas.drawRoundRect(bounds, 18f, 18f, paint)
        val checkpoint = canvas.save()
        canvas.clipRect(bounds)
        if (walletFrame != null) {
            val sx = bounds.width() / walletFrame.width
            val sy = bounds.height() / walletFrame.height
            val scale = min(sx, sy)
            val width = walletFrame.width * scale / 2
            val height = walletFrame.height * scale / 2
            val fittedBounds = if (emptyFrame == null && layout?.canFill(id, bounds.width(), bounds.height()) == true &&
                (!id.isDynamicRive() || sx / sy in 0.94f..1.06f)) bounds else
                RectF(bounds.centerX() - width, bounds.centerY() - height,
                    bounds.centerX() + width, bounds.centerY() + height)
            canvas.drawBitmap(walletFrame, null, fittedBounds, paint)
        } else if (source != null || id.usesMosaicRiveLayout()) {
            paint.color = if (Color.luminance(paint.color) > 0.5f) Color.BLACK else Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = min(bounds.width() / 16f, bounds.height() / 7f)
            canvas.drawText(if (source == null) "Wallet · —" else "—", bounds.centerX(), bounds.centerY(), paint)
        }
        canvas.restoreToCount(checkpoint)
        return true
    }

}
