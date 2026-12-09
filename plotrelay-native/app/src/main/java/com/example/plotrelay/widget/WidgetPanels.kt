package com.example.plotrelay

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import org.json.JSONObject

internal object WidgetPanels {
    const val ID = AppWidgetManager.EXTRA_APPWIDGET_ID
    private const val LEGACY_PREFS = "PlotRelayWidget"
    private val panelKeys =
        listOf("panel_id", "panel_title", "panel_api_base", "panel_spec", "panel_cache_id", "panel_market_data")

    fun ids(context: Context): IntArray =
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, PlotRelayWidgetProvider::class.java))

    fun preferences(context: Context, id: Int): SharedPreferences =
        context.getSharedPreferences("PlotRelayWidget_$id", Context.MODE_PRIVATE)

    fun image(context: Context, id: Int): File =
        File(File(context.filesDir, "home_widget"), "panel_$id.png")

    @Synchronized
    fun migrate(context: Context) {
        val legacy = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        if (legacy.getBoolean("instances_migrated", false)) return
        val values = legacy.all
        if (values["panel_spec"] is String) {
            for (id in ids(context)) {
                val prefs = preferences(context, id)
                if (prefs.contains("panel_spec")) continue
                val editor = prefs.edit()
                for (key in panelKeys + "panel_image") {
                    editor.putString(key, values[key] as? String)
                }
                if (!editor.commit()) return
            }
        }
        legacy.edit().putBoolean("instances_migrated", true).commit()
    }

    fun stage(context: Context): File {
        val pending = File(context.filesDir, "widget_pin_requests")
        val expiry = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
        pending
            .listFiles()
            ?.filter { it.lastModified() < expiry }
            ?.forEach { it.deleteRecursively() }
        return File(pending, UUID.randomUUID().toString()).apply { check(mkdirs()) }
    }

    fun pinCallback(context: Context, request: File): PendingIntent {
        val intent =
            Intent(context, WidgetPinReceiver::class.java).apply {
                data = Uri.Builder().scheme("plotrelay-widget-pin").authority(request.name).build()
            }
        // The launcher supplies EXTRA_APPWIDGET_ID in the fill-in intent.
        val mutable = if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            mutable or PendingIntent.FLAG_ONE_SHOT,
        )
    }

    @Synchronized
    fun completePin(context: Context, id: Int, token: String): Boolean {
        if (id !in ids(context)) return false
        val request = File(File(context.filesDir, "widget_pin_requests"), token)
        val panel =
            runCatching { JSONObject(File(request, "panel.json").readText()) }.getOrNull()
                ?: return false
        val target = image(context, id)
        target.parentFile?.mkdirs()
        val preview = File(request, "preview.png")
        val hasImage = preview.isFile && preview.renameTo(target)
        val editor = preferences(context, id).edit().clear()
        for (key in panelKeys) {
            if (panel.has(key)) editor.putString(key, panel.getString(key))
        }
        if (hasImage) editor.putString("panel_image", target.absolutePath)
        val saved = editor.commit()
        if (saved) request.deleteRecursively()
        return saved
    }

    @Synchronized
    fun remove(context: Context, id: Int) {
        preferences(context, id).edit().clear().commit()
        image(context, id).delete()
    }

    fun findPanel(context: Context, panelId: String): JSONObject? {
        for (id in ids(context)) {
            val prefs = preferences(context, id)
            if (prefs.getString("panel_id", null) != panelId) continue
            val specRaw = prefs.getString("panel_spec", null) ?: continue
            val spec = runCatching { JSONObject(specRaw) }.getOrNull() ?: continue
            val title = prefs.getString("panel_title", null)?.takeIf { it.isNotBlank() }
                ?: Intl.text(context, R.string.panel)
            return JSONObject()
                .put("id", panelId)
                .put("title", title)
                .put("spec", spec)
                .put("author", JSONObject().put("name", "Demo"))
        }
        return null
    }

    @Synchronized
    fun saveRefresh(
        context: Context,
        id: Int,
        panelId: String?,
        spec: String,
        marketData: String,
        temporaryImage: File,
    ): Boolean {
        val prefs = preferences(context, id)
        if (!prefs.contains("panel_spec") || prefs.getString("panel_id", null) != panelId)
            return false
        val output = image(context, id)
        check(temporaryImage.renameTo(output)) { "Could not replace widget image for $id" }
        val saved =
            prefs
                .edit()
                .putString("panel_spec", spec)
                .putString("panel_cache_id", panelId)
                .putString("panel_market_data", marketData)
                .putString("panel_image", output.absolutePath)
                .commit()
        check(saved) { "Could not save widget settings for $id" }
        return true
    }
}

class WidgetPinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = intent.data?.encodedAuthority ?: return
        if (runCatching { UUID.fromString(token).toString() }.getOrNull() != token) return
        val id = intent.getIntExtra(WidgetPanels.ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (!WidgetPanels.completePin(context, id, token)) return
        PlotRelayPriceWorker.triggerWidgetRedraw(context, intArrayOf(id))
        PlotRelayWidgetProvider.refresh(context, id)
    }
}
