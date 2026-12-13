package com.example.plotrelay

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun CatalogPassDialog(repository: PanelRepository, dismiss: () -> Unit) {
    val access = CatalogPermissions.current
    val host = LocalActivity.current as? ComponentActivity
    val wallet = LocalWallet.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableIntStateOf(0) }
    val connected = access.wallet.isNotEmpty() && host != null && wallet != null && !repository.isGuest
    fun submit(buy: Boolean) {
        if (busy || !connected) return
        busy = true
        message = 0
        scope.launch {
            try {
                suspend fun post(action: String) =
                    repository.request("catalog-pass/$action", "POST", JSONObject()) as JSONObject
                if (buy) {
                    val quote = post("quote")
                    if (!quote.optBoolean("owned")) {
                        wallet!!.buyCatalogPass(host!!, access, quote)
                        message = R.string.pass_pending
                    }
                }
                repeat(if (buy) 12 else 1) {
                    if (buy) delay(3000)
                    val result = post("restore")
                    if (result.optBoolean("owned")) {
                        check(CatalogPermissions.refresh(host!!, repository) && CatalogPermissions.current.owned)
                        PlotRelayWidgetProvider.refresh(host, android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID)
                        dismiss()
                        return@launch
                    }
                    message = if (result.optBoolean("pending")) R.string.pass_pending else R.string.pass_missing
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = R.string.pass_failed
            } finally { busy = false }
        }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("PlotRelay Premium") },
        text = {
            Column {
                Text(tr(R.string.pass_description))
                Text(access.price, style = MaterialTheme.typography.headlineSmall)
                if (connected) {
                    Text(tr(R.string.pass_recipient))
                    Text(access.recipient, style = MaterialTheme.typography.bodySmall)
                } else Text(tr(R.string.pass_login))
                if (message != 0) Text(tr(message))
                if (busy) LinearProgressIndicator()
            }
        },
        confirmButton = {
            if (connected && !access.owned) Button(enabled = !busy && message != R.string.pass_pending,
                onClick = { submit(true) }) { Text(tr(R.string.pass_purchase)) }
        },
        dismissButton = {
            if (connected) TextButton(enabled = !busy, onClick = { submit(false) }) { Text(tr(R.string.pass_restore)) }
            TextButton(onClick = dismiss) { Text(tr(R.string.pass_close)) }
        },
    )
}
