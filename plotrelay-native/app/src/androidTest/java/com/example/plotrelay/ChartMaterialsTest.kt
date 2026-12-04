package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChartMaterialsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun bundledCatalogsContainDecodableAssetsAndLossCategories() {
        for (kind in listOf("stickers", "textures", "chart-effects")) {
            val entries =
                context.assets.open("$kind-catalog.json").bufferedReader().use {
                    JSONArray(it.readText()).objects()
                }
            assertTrue(entries.isNotEmpty())
            entries.forEach { row ->
                val file = row.getString("assetUrl").substringAfterLast('/')
                val image = context.assets.open(file).use(BitmapFactory::decodeStream)
                assertNotNull("Bundled asset $file must decode offline", image)
                image?.recycle()
            }
            if (kind == "stickers") {
                assertTrue(entries.any { it.getString("id") == "biden-v1" })
                assertTrue(
                    entries.any {
                        it.optJSONArray("moods")?.toString()?.contains("bearish") == true
                    }
                )
            }
        }
    }

    @Test
    fun animatedEffectsAndAnchorsChangePixelsWithoutAnotherMarketRequest() = runBlocking {
        val repository = PanelRepository(context).apply { preview = true }
        val spec = PanelRepository.starter()
        val chart = spec.getJSONArray("charts").getJSONObject(0)
        chart.put("textureId", "carbon-v1").put("textureMode", "tile")
        chart.put(
            "stickers",
            JSONArray()
                .put(
                    JSONObject()
                        .put("assetId", "ronnie-coleman-v1")
                        .put("anchor", "high")
                        .put("x", .8)
                        .put("y", .25)
                ),
        )
        chart.put(
            "effects",
            JSONArray().put(JSONObject().put("kind", "fire").put("anchor", "high")),
        )
        val renderer = repository.prepareRenderer(spec, true)
        fun frame(phase: Float): Bitmap =
            Bitmap.createBitmap(640, 520, Bitmap.Config.ARGB_8888).also {
                renderer.drawCarouselFrame(Canvas(it), chart, 640, 520, phase)
            }
        val first = frame(0f)
        val second = frame(.25f)
        assertFalse("An effect must animate with cached data", first.sameAs(second))
        chart.getJSONArray("stickers").getJSONObject(0).put("anchor", "low")
        val anchored = frame(0f)
        assertFalse("High and low anchors must use different data points", first.sameAs(anchored))
        first.recycle()
        second.recycle()
        anchored.recycle()
    }

    @Test
    fun materialsProduceDistinctChartsAndExportPreview() = runBlocking {
        val repository = PanelRepository(context).apply { preview = true }
        val textures =
            listOf("carbon-v1", "metal-v1", "hex-v1", "scales-v1", "fabric-v1", "diamonds-v1")
        val preview = Bitmap.createBitmap(1280, 1680, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(preview)
        canvas.drawColor(Color.parseColor("#F2F1F6"))
        var previous: Bitmap? = null
        textures.forEachIndexed { index, id ->
            val spec = PanelRepository.starter()
            val chart = spec.getJSONArray("charts").getJSONObject(0)
            chart.put("textureId", id).put("textureMode", "tile")
            chart.put("stickers", JSONArray())
            chart.put(
                "effects",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("kind", listOf("fire", "radioactive", "electric")[index % 3])
                            .put("anchor", "high")
                    ),
            )
            val image = repository.render(spec, true)!!
            previous?.let {
                assertFalse("Materials must change chart pixels", it.sameAs(image))
                it.recycle()
            }
            canvas.drawBitmap(image, (index % 2) * 640f, (index / 2) * 560f, null)
            canvas.drawText(
                id,
                (index % 2) * 640f + 20,
                (index / 2) * 560f + 550,
                Paint().apply {
                    color = Color.BLACK
                    textSize = 22f
                },
            )
            previous = image
        }
        previous?.recycle()
        File(context.filesDir, "materials-preview.png").outputStream().use {
            preview.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        preview.recycle()
    }

    @Test
    fun draftComposerDoesNotSelectStickersOrEffects() {
        val charts =
            PanelRepository.draft("SOL BONK Ronnie fire pérdidas")
                .getJSONObject("spec")
                .getJSONArray("charts")
                .objects()
        assertTrue(charts.size >= 2)
        assertTrue(charts.none { it.has("stickers") || it.has("effects") })
    }
}
