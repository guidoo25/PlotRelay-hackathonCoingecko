package com.example.plotrelay

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarketGridWidgetIntegrationTest {
    @Test
    fun actualWalletFieldsRenderAsStaticFrames() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = PanelRepository(context)
        val address = "4gtnFprfzM2CRtRZeh8BuscNFTKvkvF4Cfzb1uneuAJs"
        fun chart(id: String) = JSONObject().put("visualization", id).put("portfolioWallet", address)
        val flowChart = chart(ORDER_FLOW_GRID)
        val clockChart = chart(GM_REKT_CLOCK)
        val flow = JSONObject().put("tokens", JSONArray()
            .put(JSONObject().put("symbol", "SOL").put("buys", 68).put("sells", 32))
            .put(JSONObject().put("symbol", "WIF").put("buys", 15).put("sells", 85))
            .put(JSONObject().put("symbol", "BOME").put("buys", 9).put("sells", 9)))
        val balances = JSONObject().put("balances", JSONArray()
            .put(JSONObject().put("address", address).put("symbol", "SOL")
                .put("value_usd", 100).put("h24_price_change_percentage", -12.0)))
        val snapshots = JSONObject().put(WalletPanelSource.from(flowChart)!!.path, flow)
            .put(WalletPanelSource.from(clockChart)!!.path, balances)

        val flowModel = prepareMarketGrid(ORDER_FLOW_GRID, flow, repository.walletData, Locale.US, false)
        assertEquals("68% BUY", flowModel.labels["slot1FlowText"])
        assertEquals("85% SELL", flowModel.labels["slot2FlowText"])
        assertEquals(listOf(3, 4, 5, 6), flowModel.hiddenSlots)
        val clockModel = prepareMarketGrid(GM_REKT_CLOCK, balances, repository.walletData, Locale.US, false)
        assertEquals("−12%", clockModel.labels["slot1Pct"])
        assertEquals("REKT · −12%", clockModel.labels["marketMoodText"])
        assertEquals(listOf(2, 3, 4), clockModel.hiddenSlots)
        val frames = mutableMapOf<String, Bitmap>()
        try {
            WalletWidgetFrames.load(context, listOf(flowChart, clockChart), snapshots,
                frames, repository.walletData, allowIconNetwork = false)
            val flowFrame = frames.getValue(WalletWidgetFrames.key(flowChart))
            val clockFrame = frames.getValue(WalletWidgetFrames.key(clockChart))
            assertEquals(660, flowFrame.width)
            assertEquals(680, clockFrame.width)
            assertTrue(flowFrame.getPixel(50, 40) != flowFrame.getPixel(480, 40))
        } finally {
            frames.values.forEach(Bitmap::recycle)
        }
    }
}
