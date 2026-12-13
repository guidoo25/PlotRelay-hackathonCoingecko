package com.example.plotrelay

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.test.core.app.ActivityScenario
import app.rive.runtime.kotlin.RiveAnimationView
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DynamicRiveTest {
    private val id = "dyn-news-demo-v1"

    @Test fun liveMarketPreview() = runBlocking {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("livePreview") == "true")
        val repo = PanelRepository(InstrumentationRegistry.getInstrumentation().targetContext)
        val row = repo.catalog("visualizations").first { it.optString("id") == "dyn-market-heartbeat-v1" }
        val bitmap = checkNotNull(dynamicThumbnail("https://unused.invalid", row.getString("thumbnailUrl"),
            row.getString("asset"), row.getString("sha256")))
        assertEquals(900, bitmap.width)
        assertEquals(490, bitmap.height)
    }

    @Test fun routingAndLimits() {
        val chart = JSONObject().put("visualization", id).put("portfolioWallet", "../invalid")
        assertEquals("market/rive-v1/$id", WalletPanelSource.from(chart)?.path)
        val list = (1..7).map { it.toString().repeat(32) }
        val multi = JSONObject().put("customTokens", org.json.JSONArray().apply {
            list.forEach { put(JSONObject().put("mint", it)) }
        })
        val uri = android.net.Uri.parse(checkNotNull(dynamicSource("dyn-trade-radar-v1", multi)).path)
        assertEquals(list.take(6).joinToString(","), uri.getQueryParameter("mints"))
        assertNull(previewUrl("../foo.riv"))
        assertNull(previewUrl("https://other.test/test.riv"))
        assertNull(dynamicSource("dyn-../bad-v1", chart))
        assertTrue(id.usesMosaicRiveLayout())
        assertFalse("seeker-dyn-private-v1".availableOnDevice("Pixel 9a"))
        assertTrue(runCatching { DynamicScene.parse(id, JSONObject().put("id", id).put("disabled", true)) }.isFailure)
        assertFalse(byteArrayOf(1,2,3).matchesRiveDigest("0".repeat(64)))
    }

    @Test fun renderBackendFixture() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = context.cacheDir
        val fixture = File(dir, "dyn-frame.json")
        org.junit.Assume.assumeTrue("Requires local demo files", fixture.exists())
        val snapshot = JSONObject(fixture.readText())
        val id = snapshot.getString("id")
        val scene = DynamicScene.parse(id, snapshot)
        val bytes = File(dir, "$id.riv").readBytes()
        assertTrue(bytes.matchesRiveDigest(scene.sha))
        assertFalse(bytes.copyOf(bytes.size - 1).matchesRiveDigest(scene.sha))
        val samples = List(25) {
            val start = System.nanoTime()
            assertTrue(bytes.matchesRiveDigest(scene.sha))
            (System.nanoTime() - start) / 1000
        }.sorted()
        android.util.Log.i("DynamicAudit", "sha256 median_us=${samples[12]} bytes=${bytes.size}")
        val origin = MessageDigest.getInstance("SHA-256").digest(BuildConfig.RIVE_ASSETS_BASE_URL.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val cached = File(dir, "rive/$origin/$id.riv")
        cached.parentFile!!.mkdirs()
        cached.writeBytes(bytes)
        val chart = JSONObject().put("visualization", id)
        val source = checkNotNull(WalletPanelSource.from(chart))
        val key = WalletWidgetFrames.key(chart)
        val images = mutableMapOf<String, android.graphics.Bitmap>()
        val icons = PanelRepository(context).walletData
        val payload = scene.payload(icons, false)
        if (id == "dyn-trade-radar-v1" || id == "dyn-duck-desk-v1") {
            assertEquals("SOL", payload.strings["slot1Symbol"])
            assertEquals("USDC", payload.strings["slot6Symbol"])
        } else assertEquals("SOLANA OPENS A NEW CHAPTER", payload.strings["headlineText"])
        WalletWidgetFrames.load(context, listOf(chart), JSONObject().put(source.path, snapshot),
            images, icons, false, mapOf(key to WhalePanelLayout.entries.toSet()))
        for (layout in WhalePanelLayout.entries) {
            val bitmap = checkNotNull(images["$key:${layout.artboard}"])
            assertEquals(layout.width, bitmap.width)
            assertEquals(layout.height, bitmap.height)
            File(dir, "$id-${layout.artboard}.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
            val colors = mutableSetOf<Int>()
            for (y in 0 until bitmap.height step 5) {
                for (x in 0 until bitmap.width step 5) colors.add(bitmap.getPixel(x,y))
            }
            assertTrue("Blank ${layout.artboard}", colors.size > 8)
        }
    }
    @Test fun liveCatalogAndRollback() = runBlocking {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("dynamicDevice") == "true")
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val context = object : android.content.ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("device-test-$name", mode)
        }
        val repo = PanelRepository(context).apply {
            base = "http://127.0.0.1:38129/api"
            token = "device-test"
        }
        val item = repo.catalog("visualizations").single { it.optString("id").startsWith("dyn-device-") }
        val liveId = item.getString("id")
        val chart = JSONObject().apply { selectVisualization(liveId, null) }
        val source = checkNotNull(WalletPanelSource.from(chart))
        val frame = repo.walletData.panelSource(source)
        val scene = DynamicScene.parse(liveId, frame)
        assertEquals("LIVE CATALOG TEST", scene.payload(repo.walletData, false).strings["headlineText"])
        assertNotNull(dynamicThumbnail(repo.base, scene.thumbnail))
        assertNotNull(RiveAssets.verified(context, liveId, scene.asset))
        assertTrue(runCatching { DynamicScene.parse(liveId, frame.copyJson().put("asset","../bad.riv")) }.isFailure)
        assertTrue(runCatching { DynamicScene.parse(liveId, frame.copyJson().put("minVersionCode", Int.MAX_VALUE)) }.isFailure)
        // The feed and editor both render this board. Read the actual native instance.
        val spec = JSONObject().put("charts", org.json.JSONArray().put(chart))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val language = LanguageBloc(activity.application)
                activity.setContent {
                    LanguageProvider(language) {
                        Board(spec, repo, androidx.compose.ui.Modifier.fillMaxSize(), single = true)
                    }
                }
            }
            fun find(view: android.view.View): RiveAnimationView? {
                if (view is RiveAnimationView) return view
                if (view is android.view.ViewGroup) {
                    for (i in 0 until view.childCount) find(view.getChildAt(i))?.let { return it }
                }
                return null
            }
            var headline: String? = null
            val end = android.os.SystemClock.elapsedRealtime() + 12000
            while (headline == null && android.os.SystemClock.elapsedRealtime() < end) {
                android.os.SystemClock.sleep(150)
                scenario.onActivity { activity ->
                    headline = find(activity.window.decorView)?.stateMachines?.firstOrNull()
                        ?.viewModelInstance?.getStringProperty("headlineText")?.value
                }
            }
            assertEquals("LIVE CATALOG TEST", headline)
        }
        val revision = frame.copyJson()
            .put("previous", JSONObject().put("asset", scene.asset.name).put("sha256", scene.sha))
            .put("sha256", "0".repeat(64))
            .put("supportedSizes", org.json.JSONArray().put("2x1")).put("recommendedSize","2x1")
        val images = mutableMapOf<String, android.graphics.Bitmap>()
        WalletWidgetFrames.load(context, listOf(chart), JSONObject().put(source.path, revision),
            images, repo.walletData, false)
        val key = WalletWidgetFrames.key(chart)
        val bitmap = checkNotNull(images["$key:Card_4x2"])
        assertEquals(WhalePanelLayout.Wide.width, bitmap.width)
        assertEquals(WhalePanelLayout.Wide.height, bitmap.height)
        images.clear()
        WalletWidgetFrames.load(context, listOf(chart), JSONObject().put(source.path,
            JSONObject().put("id",liveId).put("disabled",true)), images, repo.walletData, false)
        assertTrue(images.isEmpty())
    }
}
