package com.example.plotrelay

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeVisualizationsTest {
    @Test
    fun catalogVisualizationsRenderOnPinAndRefresh() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val manager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context, PlotRelayWidgetProvider::class.java)
        assertTrue(
            "Needs a PlotRelay widget on the emulator launcher",
            manager.getAppWidgetIds(provider).isNotEmpty(),
        )
        WidgetPanels.migrate(context)
        val widgetId = manager.getAppWidgetIds(provider).first()
        val prefs = WidgetPanels.preferences(context, widgetId)
        val image = WidgetPanels.image(context, widgetId)
        val originalImage = image.takeIf { it.isFile }?.readBytes()
        val keys =
            listOf(
                "panel_spec",
                "panel_id",
                "panel_api_base",
                "panel_image",
                "panel_cache_id",
                "panel_market_data",
            )
        val original = keys.associateWith { prefs.getString(it, null) }
        val fixture = File(context.filesDir, "widget-visualization-checks").apply { mkdirs() }
        val repository = PanelRepository(context).apply { preview = true }
        val work = WorkManager.getInstance(context)
        val ids = listOf("balance-v1", "prism-yield-v1") + WidgetVisualizations.portfolioPreviews
        try {
            instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_HOME").use {
                ParcelFileDescriptor.AutoCloseInputStream(it.dup()).use { stream ->
                    stream.readBytes()
                }
            }
            for (id in ids) {
                val chart =
                    PanelRepository.starter()
                        .getJSONArray("charts")
                        .getJSONObject(0)
                        .put("visualization", id)
                        .put("metric", "transactions.h24")
                val spec = JSONObject().put("charts", JSONArray().put(chart))
                spec.put("blocks", PanelRepository.layout(spec))
                val bitmap = checkNotNull(repository.render(spec))
                assertTrue(id, bitmap.width > 0 && bitmap.height > 0)
                bitmap.recycle()

                val cache =
                    if (id == "balance-v1") {
                        val attributes =
                            JSONObject()
                                .put(
                                    "transactions",
                                    JSONObject()
                                        .put("h24", JSONObject().put("buys", 62).put("sells", 38)),
                                )
                        JSONObject()
                            .put(
                                "comparisons",
                                JSONObject().put(chart.getString("pool"), attributes),
                            )
                    } else JSONObject()
                prefs
                    .edit()
                    .putString("panel_api_base", "http://127.0.0.1:1/api")
                    .putString("panel_spec", spec.toString())
                    .putString("panel_id", "widget-test")
                    .putString("panel_cache_id", "widget-test")
                    .putString("panel_market_data", cache.toString())
                    .commit()
                val request =
                    OneTimeWorkRequestBuilder<PlotRelayPriceWorker>()
                        .setInputData(workDataOf("render_cached" to true, WidgetPanels.ID to widgetId))
                        .build()
                work.enqueue(request).result.get(15, TimeUnit.SECONDS)
                val deadline = SystemClock.elapsedRealtime() + 15_000
                var info = work.getWorkInfoById(request.id).get(5, TimeUnit.SECONDS)
                while (!info.state.isFinished && SystemClock.elapsedRealtime() < deadline) {
                    SystemClock.sleep(100)
                    info = work.getWorkInfoById(request.id).get(5, TimeUnit.SECONDS)
                }
                assertEquals(id, WorkInfo.State.SUCCEEDED, info.state)
                val rendered = BitmapFactory.decodeFile(image.absolutePath)
                assertNotNull(id, rendered)
                assertTrue(id, rendered.width > 0 && rendered.height > 0)
                rendered.recycle()
                instrumentation.waitForIdleSync()
                SystemClock.sleep(500)
                val screen = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                File(fixture, "launcher-$id.png").outputStream().use {
                    screen.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                screen.recycle()
            }
        } finally {
            prefs
                .edit()
                .apply { original.forEach { (key, value) -> putString(key, value) } }
                .commit()
            if (originalImage == null) image.delete() else image.writeBytes(originalImage)
            PlotRelayPriceWorker.triggerWidgetRedraw(context)
        }
    }
}
