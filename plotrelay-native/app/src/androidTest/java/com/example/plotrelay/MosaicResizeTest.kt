package com.example.plotrelay

import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MosaicResizeTest {
    @Test
    fun draggingACornerSavesTheNewSizeForRendering() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val chart = JSONObject().put("pool", "test").put("visualization", "prism-yield-v1")
        val charts = JSONArray().put(chart).put(chart.copyJson())
        val spec = JSONObject().put("charts", charts)
        val grid = MosaicGrid.fromBlocks(PanelRepository.layout(spec))
        grid
            .getJSONArray("cells")
            .getJSONObject(1)
            .put("placement", MosaicPlacement(0, 2, 2, 1).json())
        spec.put("blocks", JSONArray().put(grid))
        val result = AtomicReference<JSONObject>()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val repository = PanelRepository(context).apply { preview = true }
                activity.setContent {
                    Box(Modifier.padding(top = 56.dp)) {
                        MosaicGridEditor(
                            spec, grid, repository, true, { _, _ -> }, result::set,
                            vacancy = null, onAdd = {},
                        )
                    }
                }
            }
            val automation = instrumentation.uiAutomation
            val label = context.getString(R.string.mosaic_resize_handle)
            var handles = emptyList<Rect>()
            val deadline = SystemClock.elapsedRealtime() + 5000
            while (handles.size < 4 && SystemClock.elapsedRealtime() < deadline) {
                SystemClock.sleep(100)
                handles = findHandles(automation.rootInActiveWindow, label)
            }
            assertEquals(4, handles.size)
            val from = handles.maxBy { it.centerX() + it.centerY() }
            val left = handles.minOf { it.centerX() }
            val step = (from.centerX() - left + from.width()) / 2
            val command =
                "input swipe ${from.centerX()} ${from.centerY()} " +
                    "${from.centerX() + step} ${from.centerY() + step * 4 / 5} 500"
            ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use {
                it.readBytes()
            }
            instrumentation.waitForIdleSync()
            val saved = checkNotNull(result.get()) { "The resize gesture did not save" }
            val updated = MosaicGrid.placement(saved.getJSONArray("cells").getJSONObject(0))
            assertEquals(MosaicPlacement(0, 0, 3, 2), updated)
            assertEquals(listOf(490, 735), MosaicGrid.visibleBottoms(saved))
            val renderer = PlotRelayMosaicRenderer(emptyMap(), emptyMap(), emptyMap())
            val slots = renderer.chartSlots(JSONArray().put(saved), 900, 735)
            assertEquals(2, slots.size)
            assertEquals(480.0, slots.first().bounds.bottom.toDouble(), 1.0)
        }
    }

    private fun findHandles(node: AccessibilityNodeInfo?, label: String): List<Rect> {
        if (node == null) return emptyList()
        if (node.contentDescription?.toString() == label) {
            return listOf(Rect().also(node::getBoundsInScreen))
        }
        return (0 until node.childCount).flatMap { findHandles(node.getChild(it), label) }
    }
}
