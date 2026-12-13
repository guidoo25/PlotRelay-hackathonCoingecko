package com.example.plotrelay

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.math.BigDecimal
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

internal data class CatalogAccess(
    val ids: Set<String> = emptySet(),
    val wallet: String = "",
    val recipient: String = "",
    val lamports: Long = 0,
    val ticket: String = "",
    val expires: Long = 0,
) {
    val price get() = BigDecimal.valueOf(lamports, 9).stripTrailingZeros().toPlainString() + " SOL"
    val owned get() = ticket.isNotBlank() && System.currentTimeMillis() < expires
    fun locked(id: String) = id in ids && !owned
    companion object {
        fun parse(data: JSONObject, sameSession: Boolean, until: Long): CatalogAccess {
            if (!data.getBoolean("enabled")) return CatalogAccess()
            val rows = data.getJSONArray("premiumIds")
            val ids = (0 until rows.length()).map { rows.getString(it) }.toSet()
            val ticket = if (sameSession && data.optBoolean("owned")) data.getString("ticket") else ""
            return CatalogAccess(ids, if (sameSession) data.optString("wallet") else "",
                data.getString("recipient"), data.getLong("priceLamports"), ticket, until)
        }
    }
}

internal object CatalogPermissions {
    private val mutex = Mutex()
    var current by mutableStateOf(CatalogAccess())
        private set
    private var initialized = false

    private fun fingerprint(repo: PanelRepository) = MessageDigest.getInstance("SHA-256")
        .digest((repo.base + "|" + repo.token.orEmpty()).toByteArray()).joinToString("") { "%02x".format(it) }

    private fun prefs(context: Context) = context.getSharedPreferences("CatalogPermissions", Context.MODE_PRIVATE)

    @Synchronized fun initialize(context: Context) {
        if (initialized) return
        val store = prefs(context)
        val same = store.getString("session", null) == fingerprint(PanelRepository(context))
        current = runCatching {
            CatalogAccess.parse(JSONObject(store.getString("snapshot", null)!!), same, store.getLong("until", 0))
        }.getOrDefault(CatalogAccess())
        initialized = true
    }

    @Synchronized fun clear(context: Context) {
        current = current.copy(wallet = "", ticket = "", expires = 0)
        prefs(context).edit().remove("session").remove("until").apply()
    }

    suspend fun refresh(context: Context, repo: PanelRepository): Boolean = mutex.withLock {
        initialize(context)
        val session = fingerprint(repo)
        try {
            val json = repo.json("catalog-pass")
            val until = System.currentTimeMillis() + 14 * 60_000L
            val access = CatalogAccess.parse(json, true, until)
            synchronized(this) {
                if (fingerprint(repo) != session) return@withLock false
                prefs(context).edit().putString("snapshot", json.toString()).putString("session", session)
                    .putLong("until", until).apply()
                current = access
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (current.expires <= System.currentTimeMillis()) clear(context)
            false
        }
    }
}
