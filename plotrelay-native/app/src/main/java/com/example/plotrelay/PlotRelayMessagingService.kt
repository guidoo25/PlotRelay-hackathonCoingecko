package com.example.plotrelay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.json.JSONObject

internal object FcmTokenSync {
    suspend fun unregisterCurrent(repository: PanelRepository) {
        val token = withTimeoutOrNull(2000L) {
            suspendCancellableCoroutine<String?> { continuation ->
                FirebaseMessaging.getInstance().token.addOnCompleteListener {
                    continuation.resume(if (it.isSuccessful) it.result else null)
                }
            }
        } ?: return
        repository.request("notifications/token", "DELETE", JSONObject().put("token", token))
    }

    fun registerCurrent(repository: PanelRepository) {
        if (repository.token.isNullOrBlank()) return
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (token.isNotBlank()) {
                    CoroutineScope(Dispatchers.IO).launch {
                        runCatching {
                            repository.request(
                                "notifications/token",
                                "POST",
                                JSONObject().put("token", token).put("platform", "android"),
                            )
                        }
                    }
                }
            }
        }
    }
}

class PlotRelayMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val repository = PanelRepository(applicationContext)
        if (!repository.token.isNullOrBlank() && token.isNotBlank()) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    repository.request(
                        "notifications/token",
                        "POST",
                        JSONObject().put("token", token).put("platform", "android"),
                    )
                }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: "PlotRelay"
        val body = message.notification?.body ?: message.data["body"] ?: return
        val panelId = message.data["panelId"]
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!panelId.isNullOrBlank()) {
                action = Intent.ACTION_VIEW
                data = Uri.parse("plotrelay://panel/$panelId")
            } else if (message.data["type"] == "info") {
                Announcement.attach(this@PlotRelayMessagingService, this, title, body)
            }
        }
        val pending = PendingIntent.getActivity(
            this,
            System.currentTimeMillis().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PlotRelay Updates",
                NotificationManager.IMPORTANCE_DEFAULT,
            )
            manager.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.plotrelay_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        manager.notify(System.currentTimeMillis().toInt(), notification)
    }

    companion object {
        private const val CHANNEL_ID = "plotrelay_updates"
    }
}
