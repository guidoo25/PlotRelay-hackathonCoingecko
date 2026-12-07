package com.example.plotrelay

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WalletWidgetFramesTest {
    @Test
    fun walletSnapshotsProduceDistinctFramesForIndependentWidgets() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val data = PanelRepository(context).walletData
        val first = JSONObject().put("visualization", PNL_HIVE)
            .put("portfolioWallet", "4gtnFprfzM2CRtRZeh8BuscNFTKvkvF4Cfzb1uneuAJs")
        val second = JSONObject().put("visualization", PNL_HIVE)
            .put("portfolioWallet", "So11111111111111111111111111111111111111112")
        val tide = first.copyJson().put("visualization", PNL_TIDE)
        val prism = first.copyJson().put("visualization", "prism-yield-v1")
        val snapshots = JSONObject()
            .put(checkNotNull(WalletPanelSource.from(first)).path, pnl(100, -10, 5))
            .put(checkNotNull(WalletPanelSource.from(second)).path, pnl(-210, -50, 1))
            .put(checkNotNull(WalletPanelSource.from(prism)).path,
                JSONObject().put("positions", JSONArray()))
        val frames = mutableMapOf<String, Bitmap>()
        try {
            WalletWidgetFrames.load(context, listOf(first, second, tide, prism),
                snapshots, frames, data, allowIconNetwork = false)
            assertEquals(4, frames.size)
            assertFalse(frames.getValue(WalletWidgetFrames.key(first))
                .sameAs(frames.getValue(WalletWidgetFrames.key(second))))
            assertEquals(640, frames.getValue(WalletWidgetFrames.key(tide)).width)
            assertNotNull(frames[WalletWidgetFrames.key(prism)])
        } finally {
            frames.values.forEach(Bitmap::recycle)
        }
    }

    private fun pnl(realized: Int, floating: Int, winners: Int) = JSONObject()
        .put("period", "all_time")
        .put("realizedUsd", realized)
        .put("unrealizedUsd", floating)
        .put("profitableRealizedTokens", winners)
}
