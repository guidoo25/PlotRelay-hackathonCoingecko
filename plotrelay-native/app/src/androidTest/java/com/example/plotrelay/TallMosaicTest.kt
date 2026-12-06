package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TallMosaicTest {
    @Test
    fun resizeRevealsWholeRowsAndSocialLayoutKeepsEveryChart() {
        val blocks = JSONArray()
        val charts = JSONArray()
        val rowColors = listOf(Color.RED, Color.GREEN, Color.BLUE)
        rowColors.indices.forEach { row ->
            val chart = JSONObject().put("pool", "pool-$row")
            charts.put(chart)
            val rowSpec = JSONObject().put("charts", JSONArray().put(chart))
            blocks.put(PanelRepository.layout(rowSpec).getJSONObject(0))
        }
        val spec = JSONObject().put("blocks", blocks).put("charts", charts)
        val width = PlotRelayMosaicRenderer.MOSAIC_WIDTH
        val bottoms = PlotRelayMosaicRenderer.blockBottoms(blocks)
        val renderer = PlotRelayMosaicRenderer(emptyMap(), emptyMap(), emptyMap())
        val slots = renderer.chartSlots(blocks, width, bottoms.last())
        assertEquals(listOf("pool-0", "pool-1", "pool-2"), slots.map { it.chart.getString("pool") })
        assertEquals(bottoms, slots.map { it.bounds.bottom.toInt() })

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("tall_mosaic", ".png", context.cacheDir)
        val source = Bitmap.createBitmap(width, bottoms.last(), Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(source)
            val paint = Paint()
            slots.forEachIndexed { index, slot ->
                paint.color = rowColors[index]
                canvas.drawRect(slot.bounds, paint)
            }
            file.outputStream().use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val launcherWidth = 360
            val launcherHeights = listOf(180, 275, 410)
            launcherHeights.forEachIndexed { index, height ->
                val bitmap =
                    checkNotNull(
                        PlotRelayWidgetProvider.decodeWidgetImage(
                            file.path,
                            spec,
                            launcherWidth,
                            height,
                        )
                    )
                try {
                    assertEquals(
                        rowColors[index],
                        bitmap.getPixel(bitmap.width / 2, bitmap.height - 4),
                    )
                    assertEquals(
                        bottoms[index],
                        PlotRelayWidgetProvider.visibleMosaicHeight(spec, launcherWidth, height),
                    )
                } finally {
                    bitmap.recycle()
                }
            }
        } finally {
            source.recycle()
            file.delete()
        }
    }
}
