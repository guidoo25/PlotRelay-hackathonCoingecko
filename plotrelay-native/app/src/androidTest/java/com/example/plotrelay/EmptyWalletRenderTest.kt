package com.example.plotrelay

import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class EmptyWalletRenderTest {
    @Test fun emptyAndLegacyRowsRenderWithoutSampleAssets() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val data = PanelRepository(context).walletData
        for (json in listOf(
            """{"items":[],"slots":[],"totalUsd":0}""",
            """{"emptyWallet":true,"items":[{"symbol":"—","placeholder":true,"valueUsd":0}],"slots":[],"totalUsd":0}"""
        )) {
            for (id in listOf(PNL_SUSHI_BELT, PORTFOLIO_ARRIVALS, DEPTH_COCKPIT_PANEL, CONTRACT_PASSPORT_BOARD)) {
                val payload = checkNotNull(buildExtendedRivePayload(id, JSONObject(json), data, Locale.US, false))
                when (id) {
                    PNL_SUSHI_BELT -> assertEquals("—", payload.strings["moverSymbol"])
                    PORTFOLIO_ARRIVALS -> assertEquals("$0", payload.strings["totalBalanceText"])
                    DEPTH_COCKPIT_PANEL -> assertEquals("NO POSITIONS", payload.strings["summaryText"])
                    CONTRACT_PASSPORT_BOARD -> for (n in 1..4) {
                        assertEquals("—", payload.strings["row${n}VerdictText"])
                        assertTrue(android.graphics.BitmapFactory.decodeByteArray(
                            payload.logos.getValue("row${n}Logo"), 0, payload.logos.getValue("row${n}Logo").size
                        ) != null)
                    }
                }
            }
        }
    }
}
