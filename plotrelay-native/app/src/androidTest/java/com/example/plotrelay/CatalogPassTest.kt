package com.example.plotrelay

import android.util.Base64
import com.funkatronics.encoders.Base58
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CatalogPassTest {
    private val payer = ByteArray(32) { 1 }
    private val recipient = ByteArray(32) { 2 }
    private val wallet = Base58.encodeToString(payer)
    private val destination = Base58.encodeToString(recipient)
    private val ids = listOf("pnl-ranch-v1","dyn-future-v1","seeker-dyn-new-v1")
    private fun snapshot(owned: Boolean) = JSONObject()
        .put("enabled",true).put("priceLamports",5000000).put("recipient",destination)
        .put("wallet",wallet).put("owned",owned).put("ticket",if (owned) "test-only" else "")
        .put("premiumIds",JSONArray(ids))

    @Test fun onePassCoversEveryDesignButDoesNotOverrideDeviceOrSession() {
        val free = CatalogAccess.parse(JSONObject().put("enabled",false), true, 0)
        val locked = CatalogAccess.parse(snapshot(false),true,Long.MAX_VALUE)
        val owned = CatalogAccess.parse(snapshot(true),true,Long.MAX_VALUE)
        val expired = CatalogAccess.parse(snapshot(true),true,0)
        val switched = CatalogAccess.parse(snapshot(true),false,Long.MAX_VALUE)
        for (id in ids) {
            assertFalse(free.locked(id))
            assertTrue(locked.locked(id))
            assertFalse(owned.locked(id))
            assertTrue(expired.locked(id))
            assertTrue(switched.locked(id))
        }
        assertEquals("0.005 SOL",locked.price)
        assertFalse(locked.locked("balance-v1"))
        assertFalse(ids.last().availableOnDevice("Pixel 9a"))
    }

    @Test fun rejectsChangedTransactionBeforeOpeningWallet() {
        val locked = CatalogAccess.parse(snapshot(false),true,Long.MAX_VALUE)
        val bytes = ByteBuffer.allocate(248).order(ByteOrder.LITTLE_ENDIAN)
            .put(1.toByte()).put(ByteArray(64)).put(byteArrayOf(1,0,2,4)).put(payer).put(recipient)
            .put(ByteArray(32){3}).put(ByteArray(32)).put(ByteArray(32){4})
            .put(byteArrayOf(1,3,3,0,1,2,12)).putInt(2).putLong(5000000).array()
        fun quote(tx: ByteArray) = JSONObject().put("wallet",wallet).put("recipient",destination)
            .put("priceLamports",5000000).put("transaction",Base64.encodeToString(tx,Base64.NO_WRAP))
        assertArrayEquals(bytes,checkedPassTransaction(quote(bytes),locked))
        for (index in listOf(0,1,65,69,101,165,229,230,231,236,240)) {
            val changed = bytes.clone()
            changed[index] = (bytes[index]+1).toByte()
            assertTrue(runCatching { checkedPassTransaction(quote(changed),locked) }.isFailure)
        }
    }
}
