package com.example.plotrelay

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import app.rive.*
import app.rive.core.CommandQueue
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SeekerScenesTest {
    @Test fun gateAndMetrics() {
        for (id in listOf(SEEKER_REACTOR, SEEKER_OBSERVATORY, SEEKER_LIGHTHOUSE, SEEKER_CONCH)) {
            assertTrue(id.availableOnDevice("Seeker"))
            assertFalse(id.availableOnDevice("Pixel 9a"))
        }
        val wallet = JSONObject("""{"balances":[{"token_type":"native","value_usd":"75"},{"symbol":"SKR","address":"fake","value_usd":300},{"address":"SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3","value_usd":"25"}]}""")
        val payload = checkNotNull(seekerPayload(SEEKER_REACTOR, wallet, "09:00"))
        assertEquals("$100.00", payload.strings["metric1"])
        assertEquals(25f, payload.numbers["skrPct"])
        assertEquals(75f, payload.numbers["solPct"])
        val empty = checkNotNull(seekerPayload(SEEKER_OBSERVATORY, JSONObject("""{"slots":[]}"""), "09:00"))
        assertEquals("—", empty.strings["metric3"])
    }

    @Test fun deviceOnlyVariants() = runBlocking {
        fun draft() = JSONObject("""{"spec":{"charts":[{"visualization":"buy-radar-sonar-v1","tokenSymbol":"SKR"}],"blocks":[{"cells":[{"chart":{"visualization":"buy-radar-sonar-v1"},"miniChart":{"visualization":"hot-pools-marquee-v1"}}]}]}}""")
        val pixel = draft()
        adaptGeneratedMosaic(pixel, "Pixel 9a") { error("No Seeker download on Pixel") }
        assertEquals(draft().toString(), pixel.toString())
        val offline = draft()
        adaptGeneratedMosaic(offline, "Seeker") { false }
        assertEquals(draft().toString(), offline.toString())
        val seeker = draft()
        val requests = mutableListOf<String>()
        adaptGeneratedMosaic(seeker, "Seeker") { requests.add(it); true }
        assertEquals(listOf(SEEKER_LIGHTHOUSE, SEEKER_OBSERVATORY), requests)
        assertFalse(seeker.toString().contains(BUY_RADAR_SONAR))
        assertTrue(seeker.toString().contains(SEEKER_OBSERVATORY))
        val empty = checkNotNull(seekerPayload(SEEKER_LIGHTHOUSE, JSONObject("""{"slots":[]}"""), "09:00"))
        assertEquals(3f, empty.numbers["signal"])
        assertEquals("NO MATCH", empty.strings["symbol"])
    }

    // Push the four .riv fixtures into the debug app's cache before the offscreen audit.
    @Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
    @Test fun renderSeekerArtboards() = runBlocking {
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val worker = CommandQueue()
        try {
            for (id in listOf(SEEKER_REACTOR, SEEKER_OBSERVATORY, SEEKER_LIGHTHOUSE, SEEKER_CONCH)) {
                val bytes = File(dir, "$id.riv")
                org.junit.Assume.assumeTrue("Missing $id fixture", bytes.exists())
                val data = JSONObject("""{"headlineText":"SOLANA MOBILE OPENS A NEW CHAPTER","tokenSymbol":"SOL","priceDeltaText":"+5.8%","sourceText":"COINGECKO NEWS","sentimentState":1,"balances":[{"token_type":"native","value_usd":456}],"slots":[{"symbol":"SOL","priceText":"$145 · +4%","scoreText":"GT 93 · 66% BUYS","liqText":"LIQ $2M","state":1,"h6VolumeUsd":1234567}]}""")
                val payload = checkNotNull(seekerPayload(id, data, "09:00"))
                RiveFile.load(RiveFileSource.Bytes(bytes.readBytes()), worker).use { file ->
                    for (cell in WhalePanelLayout.entries) {
                        Artboard.create(file, cell.artboard).use { art ->
                            StateMachine.create(art, extendedRiveScenes.getValue(id).machine).use { sm ->
                                ViewModelInstance.create(file, ViewModelSource.DefaultForArtboard(art).defaultInstance()).use { vm ->
                                    sm.bindViewModels(vm, emptyMap())
                                    payload.strings.forEach { (key, value) -> vm.setString(key, value) }
                                    payload.numbers.forEach { (key, value) -> vm.setNumber(key, value) }
                                    sm.advance(0.milliseconds)
                                    SoftwareRenderBuffer(cell.width, cell.height, worker).use { buffer ->
                                        val bmp = Bitmap.createBitmap(cell.width, cell.height, Bitmap.Config.ARGB_8888)
                                        buffer.renderInto(bmp, art, sm, Fit.Fill)
                                        assertTrue((0 until cell.width step 4).map { bmp.getPixel(it, cell.height/2) }.distinct().size > 4)
                                        File(dir, "$id-${cell.artboard}.png").outputStream().use {
                                            bmp.compress(Bitmap.CompressFormat.PNG,100,it)
                                        }
                                        bmp.recycle()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } finally { worker.release("Seeker scene audit") }
    }
}
