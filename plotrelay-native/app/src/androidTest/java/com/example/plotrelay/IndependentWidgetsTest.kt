package com.example.plotrelay

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IndependentWidgetsTest {
    @Test
    fun pinCallbacksKeepTwoPanelsAndTheirApiDataIndependent() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val manager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context, PlotRelayWidgetProvider::class.java)
        val host = AppWidgetHost(context, 42_174)
        WidgetPanels.migrate(context)
        val first = host.allocateAppWidgetId()
        val second = host.allocateAppWidgetId()
        val requests = LinkedBlockingQueue<String>()
        val pools = mapOf("panel-a" to "pool-a", "panel-b" to "pool-b")
        val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val thread =
            thread(name = "widget-fixture-api") {
                while (!server.isClosed) {
                    val socket =
                        try {
                            server.accept()
                        } catch (_: java.net.SocketException) {
                            break
                        }
                    socket.use {
                        it.soTimeout = 5000
                        val reader = it.getInputStream().bufferedReader()
                        val path = reader.readLine().split(" ")[1]
                        while (!reader.readLine().isNullOrEmpty()) Unit
                        requests.add(path)
                        val body =
                            when {
                                    path.startsWith("/dashboards/") ->
                                        JSONObject()
                                            .put(
                                                "spec",
                                                spec(pools.getValue(path.substringAfterLast('/'))),
                                            )
                                    path.startsWith("/market/compare?addresses=") -> {
                                        val pool = path.substringAfter('=')
                                        val liquidity = if (pool == "pool-a") "111" else "222"
                                        JSONObject()
                                            .put(
                                                "data",
                                                JSONArray()
                                                    .put(
                                                        JSONObject()
                                                            .put(
                                                                "attributes",
                                                                JSONObject()
                                                                    .put("address", pool)
                                                                    .put(
                                                                        "reserve_in_usd",
                                                                        liquidity,
                                                                    ),
                                                            )
                                                    ),
                                            )
                                    }
                                    else -> JSONObject()
                                }
                                .toString()
                                .toByteArray()
                        it.getOutputStream().apply {
                            write(
                                "HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                                    .toByteArray()
                            )
                            write(body)
                            flush()
                        }
                    }
                }
            }
        try {
            assertTrue(
                "Grant widget binding to the debug app with appwidget grantbind",
                manager.bindAppWidgetIdIfAllowed(first, provider),
            )
            assertTrue(manager.bindAppWidgetIdIfAllowed(second, provider))
            val callbacks =
                pools.map { (panel, pool) ->
                    val dir = WidgetPanels.stage(context)
                    File(dir, "panel.json")
                        .writeText(
                            JSONObject()
                                .put("panel_id", panel)
                                .put("panel_api_base", "http://127.0.0.1:${server.localPort}")
                                .put("panel_spec", spec(pool).toString())
                                .toString()
                        )
                    WidgetPanels.pinCallback(context, dir)
                }

            callbacks[1].send(context, 0, Intent().putExtra(WidgetPanels.ID, second))
            callbacks[0].send(context, 0, Intent().putExtra(WidgetPanels.ID, first))
            assertMarketData(context, first, "panel-a", "pool-a", "111")
            assertMarketData(context, second, "panel-b", "pool-b", "222")
            assertFalse(
                WidgetPanels.image(context, first)
                    .readBytes()
                    .contentEquals(WidgetPanels.image(context, second).readBytes())
            )

            requests.clear()
            val workManager = WorkManager.getInstance(context)
            val job =
                OneTimeWorkRequestBuilder<PlotRelayPriceWorker>()
                    .setInputData(workDataOf(WidgetPanels.ID to first))
                    .build()
            workManager.enqueue(job).result.get(5, TimeUnit.SECONDS)
            await {
                workManager.getWorkInfoById(job.id).get(5, TimeUnit.SECONDS)?.state ==
                    WorkInfo.State.SUCCEEDED
            }
            assertTrue("/dashboards/panel-a" in requests)
            assertTrue("/market/compare?addresses=pool-a" in requests)
            assertFalse(requests.any { it.contains("panel-b") || it.contains("pool-b") })
            assertMarketData(context, second, "panel-b", "pool-b", "222")
        } finally {
            host.deleteAppWidgetId(first)
            host.deleteAppWidgetId(second)
            server.close()
            thread.join(5000)
        }
    }

    private fun spec(pool: String): JSONObject {
        val spec =
            JSONObject()
                .put(
                    "charts",
                    JSONArray().put(JSONObject().put("pool", pool).put("metric", "reserve_in_usd")),
                )
        return spec.put("blocks", PanelRepository.layout(spec))
    }

    private fun assertMarketData(
        context: android.content.Context,
        id: Int,
        panel: String,
        pool: String,
        liquidity: String,
    ) {
        val prefs = WidgetPanels.preferences(context, id)
        await { prefs.contains("panel_market_data") }
        assertEquals(panel, prefs.getString("panel_id", null))
        val comparisons =
            JSONObject(prefs.getString("panel_market_data", null)!!).getJSONObject("comparisons")
        assertEquals(setOf(pool), comparisons.keys().asSequence().toSet())
        assertEquals(liquidity, comparisons.getJSONObject(pool).getString("reserve_in_usd"))
    }

    private fun await(condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 15_000
        while (SystemClock.elapsedRealtime() < end) {
            if (condition()) return
            SystemClock.sleep(50)
        }
        assertTrue("Timed out waiting for widget update", condition())
    }
}
