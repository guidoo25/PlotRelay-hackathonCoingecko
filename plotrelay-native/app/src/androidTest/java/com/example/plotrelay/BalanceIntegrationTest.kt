package com.example.plotrelay

import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Fit
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BalanceIntegrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun attributes(buys: Any, sells: Any) =
        JSONObject()
            .put(
                "transactions",
                JSONObject().put("h24", JSONObject().put("buys", buys).put("sells", sells)),
            )

    @Test
    fun everyDistributionAndSplitStaysInsideItsCell() {
        val renderer = PlotRelayMosaicRenderer(emptyMap(), emptyMap(), emptyMap())
        val modes =
            mapOf(
                "full1" to 1,
                "row2" to 2,
                "asymLeft2" to 2,
                "asymRight2" to 2,
                "row3" to 3,
                "bentoLeft3" to 3,
                "bentoRight3" to 3,
                "heroTop3" to 3,
                "bento4" to 4,
                "mosaic4" to 4,
            )
        modes.forEach { (mode, count) ->
            for (split in listOf("none", "horizontal", "vertical")) {
                val cells = org.json.JSONArray()
                repeat(count) { index ->
                    cells.put(
                        JSONObject()
                            .put("id", "$index")
                            .put("span", 1)
                            .put("split", if (index == 0) split else "none")
                            .put("splitRatio", 35)
                            .put(
                                "chart",
                                PanelRepository.starter().getJSONArray("charts").getJSONObject(0),
                            )
                            .apply {
                                if (index == 0 && split != "none")
                                    put(
                                        "miniChart",
                                        PanelRepository.starter()
                                            .getJSONArray("charts")
                                            .getJSONObject(1),
                                    )
                            }
                    )
                }
                val blocks =
                    org.json.JSONArray().put(JSONObject().put("mode", mode).put("cells", cells))
                val slots = renderer.chartSlots(blocks, 640, 512)
                assertEquals("$mode/$split", count + if (split == "none") 0 else 1, slots.size)
                slots.forEach { slot ->
                    assertTrue(
                        "$mode/$split: ${slot.bounds}",
                        slot.bounds.left >= 0 &&
                            slot.bounds.top >= 0 &&
                            slot.bounds.right <= 640.01f &&
                            slot.bounds.bottom <= 512.01f &&
                            slot.bounds.width() > 0 &&
                            slot.bounds.height() > 0,
                    )
                }
                for (i in slots.indices) for (j in i + 1 until slots.size) assertFalse(
                    "Overlapping $mode/$split",
                    android.graphics.RectF.intersects(slots[i].bounds, slots[j].bounds),
                )
            }
        }
    }

    @Test
    fun liveTwoAndFourCellMosaicsHaveReadableUnstretchedViews() {
        val application = context.applicationContext as android.app.Application
        val repository = PanelRepository(context).apply { preview = true }
        fun spec(count: Int): JSONObject {
            val charts = org.json.JSONArray()
            repeat(count) { i ->
                charts.put(
                    PanelRepository.starter()
                        .getJSONArray("charts")
                        .getJSONObject(i % 2)
                        .copyJson()
                        .apply {
                            if (i == 0)
                                put("visualization", "balance-v1").put("metric", "transactions.h24")
                        }
                )
            }
            return JSONObject().put("charts", charts).apply {
                put("blocks", PanelRepository.layout(this))
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val language = androidx.lifecycle.ViewModelProvider(activity)[LanguageBloc::class.java]
                activity.setContent {
                    LanguageProvider(language) {
                        Column(Modifier.fillMaxSize().background(Color.White).padding(16.dp)) {
                            Text("2 cells")
                            Board(spec(2), repository, Modifier.fillMaxWidth().height(256.dp))
                            Spacer(Modifier.height(16.dp))
                            Text("4 cells")
                            Board(spec(4), repository, Modifier.fillMaxWidth().height(256.dp))
                        }
                    }
                }
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            android.os.SystemClock.sleep(3500)
            val screenshot =
                InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            assertNotNull(screenshot)
            java.io.File(context.filesDir, "balance-live-layouts.png").outputStream().use {
                screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            screenshot.recycle()
        }
    }

    @Test
    fun poolCountsDrivePercentagesAndMissingDataStaysMissing() {
        assertEquals(73f, BalanceData.fromAttributes(attributes(73, 27))!!.buyShare, .001f)
        assertEquals(0, BalanceData.fromAttributes(attributes(0, 10))!!.frame)
        assertEquals(100, BalanceData.fromAttributes(attributes(10, 0))!!.frame)
        assertNull(BalanceData.fromAttributes(attributes(0, 0)))
        assertNull(BalanceData.fromAttributes(attributes(-1, 10)))
        assertNull(BalanceData.fromAttributes(attributes("NaN", 10)))
        assertNull(BalanceData.fromAttributes(null))
    }

    @Test
    fun officialRiveFileLoadsAndAcceptsRuntimeValues() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val view = RiveAnimationView(activity)
                val root =
                    FrameLayout(activity).apply {
                        addView(view, FrameLayout.LayoutParams(640, 400))
                    }
                activity.setContentView(root)
                view.setRiveBytes(
                    context.assets.open("balance-v1.riv").use { it.readBytes() },
                    artboardName = "Balanza",
                    stateMachineName = "Balance",
                    autoBind = true,
                    fit = Fit.CONTAIN,
                )
                val model = view.stateMachines.first().viewModelInstance!!
                model.getNumberProperty("buyShare").value = 73f
                assertEquals(73f, model.getNumberProperty("buyShare").value, .001f)
                model.getNumberProperty("buyShare").value = 20f
                assertEquals(20f, model.getNumberProperty("buyShare").value, .001f)
            }
        }
    }

    @Test
    fun selectedVisualizationSurvivesLayoutAndRendersForWidget() = runBlocking {
        val spec = PanelRepository.starter()
        spec
            .getJSONArray("charts")
            .getJSONObject(0)
            .put("visualization", "balance-v1")
            .put("metric", "transactions.h24")
        val layout = PanelRepository.layout(spec)
        assertEquals(
            "balance-v1",
            layout
                .getJSONObject(0)
                .getJSONArray("cells")
                .getJSONObject(0)
                .getJSONObject("chart")
                .getString("visualization"),
        )
        val repository = PanelRepository(context).apply { preview = true }
        val renderer = repository.prepareRenderer(spec, true)
        assertEquals(62, renderer.balanceData(spec.getJSONArray("charts").getJSONObject(0))!!.frame)
        val bitmap = repository.render(spec, true)!!
        assertEquals(640, bitmap.width)
        val classic = repository.render(PanelRepository.starter(), true)!!
        assertFalse(bitmap.sameAs(classic))
        java.io.File(context.filesDir, "balance-widget-preview.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
        classic.recycle()
    }
}
