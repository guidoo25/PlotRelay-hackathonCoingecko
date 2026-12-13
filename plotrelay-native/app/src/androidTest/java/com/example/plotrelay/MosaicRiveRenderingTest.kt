package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.rive.Artboard
import app.rive.RiveFile
import app.rive.RiveFileSource
import app.rive.core.CommandQueue
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MosaicRiveRenderingTest {
    @Test
    fun widgetDrawsBoundRivesAtAllFiveCellSizes() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val images = mutableMapOf<String, Bitmap>()
        val captures = File(context.cacheDir, "mosaic-rive-audit").apply { mkdirs() }
        val repository = PanelRepository(context)
        val scenarios = listOf(
            Triple(WhalePanelLayout.Small, MosaicPlacement(0, 0, 1, 1), 215 to 235),
            Triple(WhalePanelLayout.Wide, MosaicPlacement(0, 0, 2, 1), 440 to 235),
            Triple(WhalePanelLayout.Strip, MosaicPlacement(0, 0, 4, 1), 900 to 235),
            Triple(WhalePanelLayout.Large, MosaicPlacement(0, 0, 4, 2), 900 to 480),
            Triple(WhalePanelLayout.Tall, MosaicPlacement(0, 0, 2, 2), 440 to 480),
        )
        val charts = recomposedMosaicRives.filter { it.availableOnDevice() }.map { id ->
            JSONObject().put("visualization", id).put("portfolioWallet", "So11111111111111111111111111111111111111112")
                .put("pool", "fixture-pool").put("tokenSymbol", "SOL")
        }
        val snapshots = JSONObject()
        val items = JSONArray((1..12).map { index ->
            JSONObject().put("ticker", "TOKEN$index").put("symbol", "TOKEN$index")
                .put("value_usd", 20000 - index * 1500).put("price_usd", 123.45)
                .put("h24_price_change_percentage", if (index % 2 == 0) -25.39 else 19.99)
                .put("spreadPct", if (index % 2 == 0) -25.39 else 19.99)
                .put("gtScore", index * 8).put("liquidityHealth", index * 8)
        })
        charts.forEach { chart ->
            val snapshot = JSONObject()
                .put("balances", items).put("items", items).put("slots", items)
                .put("period", "all_time").put("realizedUsd", 12500.43).put("unrealizedUsd", -1899.61)
                .put("profitableRealizedTokens", 14).put("liquidCount", 6).put("dustCount", 39)
                .put("liquidValueUsd", 71000.25)
                .put("dna", JSONObject().put("headerTitle", "65% RWA · 35% MEME")
                    .put("gainerText", "TOKEN1 +19.99%").put("loserText", "TOKEN12 −25.39%"))
                .put("positions", JSONArray().put(JSONObject().put("stakeSol", 120.5067)
                    .put("status", "delegated").put("rewardSol", 0.841).put("rewardEpoch", 778)))
                .put("tokenSymbol", "SOL").put("headlineText", "Network activity climbs as several major funds increase exposure to Solana")
                .put("priceDeltaText", "+105.38%").put("sourceText", "SOLANA MARKET NEWS")
            WalletPanelSource.from(chart)?.let { snapshots.put(it.path, snapshot) }
        }
        val layouts = charts.associate { WalletWidgetFrames.key(it) to WhalePanelLayout.entries.toSet() }
        try {
            val worker = CommandQueue()
            try {
                for (chart in charts) {
                    val id = chart.getString("visualization")
                    val bytes = checkNotNull(RiveAssets.load(context, id))
                    RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                        for (layout in listOf(WhalePanelLayout.Tall, WhalePanelLayout.Strip)) {
                            Artboard.create(file, layout.artboard).use { artboard ->
                                val size = artboard.getSize()
                                assertEquals("$id source width", layout.width, size.width.toInt())
                                assertEquals("$id source height", layout.height, size.height.toInt())
                            }
                        }
                    }
                }
            } finally {
                worker.release("mosaic artboard audit")
            }

            val balance = JSONObject().put("transactions",
                JSONObject().put("h24", JSONObject().put("buys", 610).put("sells", 390)))
            WalletWidgetFrames.load(context, charts, snapshots, images, repository.walletData,
                allowIconNetwork = false, whaleLayouts = layouts,
                balanceComparisons = mapOf("fixture-pool" to balance))
            val missing = charts.flatMap { chart ->
                WhalePanelLayout.entries.map { "${WalletWidgetFrames.key(chart)}:${it.artboard}" }
            }.filterNot(images::containsKey)
            assertTrue("Missing Rive frames: $missing", missing.isEmpty())

            for ((layout, placement, dimensions) in scenarios) {
                val (width, height) = dimensions
                assertEquals(layout, WhalePanelLayout.from(placement))
                val bounds = mosaicCellBounds(RectF(0f, 0f, 900f, 735f), 3, placement)
                assertEquals(width, bounds.width().toInt())
                assertEquals(height, bounds.height().toInt())

                for (chart in charts) {
                    val id = chart.getString("visualization")
                    val frame = checkNotNull(images["${WalletWidgetFrames.key(chart)}:${layout.artboard}"]) {
                        "$id ${layout.artboard} did not render"
                    }
                    assertEquals("$id width", width, frame.width)
                    assertEquals("$id height", height, frame.height)
                    val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        assertTrue(WidgetVisualizations.draw(Canvas(result), chart, RectF(0f, 0f,
                            width.toFloat(), height.toFloat()), images, placement))
                        for (x in listOf(0, width / 2, width - 1)) {
                            for (y in listOf(0, height / 2, height - 1)) {
                                assertEquals("$id ${layout.artboard} transparent at $x,$y", 255, Color.alpha(frame.getPixel(x, y)))
                                assertEquals("$id ${layout.artboard} modified at $x,$y", frame.getPixel(x,y), result.getPixel(x,y))
                            }
                        }
                        val span = "${placement.width}x${placement.height}"
                        File(captures, "$id-$span.png").outputStream().use {
                            check(result.compress(Bitmap.CompressFormat.PNG, 100, it))
                        }
                    } finally {
                        result.recycle()
                    }
                }
            }

            val chart = charts.first { it.getString("visualization") == "orbit-halo-v1" }
            val spec = JSONObject().put("charts", JSONArray().put(chart))
            for ((layout, placement, _) in scenarios) {
                val bitmap = images.getValue("${WalletWidgetFrames.key(chart)}:${layout.artboard}")
                instrumentation.runOnMainSync {
                    val views = RemoteViews(context.packageName, R.layout.plotrelay_widget)
                    views.setImageViewBitmap(R.id.widget_image, bitmap)
                    val hostWidth = bitmap.width
                    val hostHeight = bitmap.height
                    with(PlotRelayWidgetProvider) {
                        views.reserveRiveRefreshArea(context, spec, hostWidth, hostHeight)
                    }
                    val host = views.apply(context, FrameLayout(context))
                    val width = View.MeasureSpec.makeMeasureSpec(hostWidth, View.MeasureSpec.EXACTLY)
                    val height = View.MeasureSpec.makeMeasureSpec(hostHeight, View.MeasureSpec.EXACTLY)
                    host.measure(width, height)
                    host.layout(0, 0, hostWidth, hostHeight)
                    val image = host.findViewById<ImageView>(R.id.widget_image)
                    val button = host.findViewById<View>(R.id.widget_refresh)
                    val hasClearance = if (image.paddingRight > 0) {
                        image.right - image.paddingRight <= button.left
                    } else {
                        image.top + image.paddingTop >= button.bottom
                    }
                    assertTrue("refresh overlaps ${layout.artboard}", hasClearance)
                }
            }
        } finally {
            images.values.forEach(Bitmap::recycle)
        }
    }
}
