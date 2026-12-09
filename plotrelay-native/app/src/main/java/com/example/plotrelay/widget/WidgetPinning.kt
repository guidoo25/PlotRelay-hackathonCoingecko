package com.example.plotrelay

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal suspend fun pin(context: Context, post: JSONObject, repository: PanelRepository) {
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return
    WidgetPanels.migrate(context)
    val spec = post.getJSONObject("spec").copyJson()
    spec.put("blocks", PanelRepository.layout(spec))
    val panelId = post.getString("id")
    val panelTitle =
        if (post.has("demoTitleResource")) Intl.text(context, post.getInt("demoTitleResource"))
        else post.optString("title")
    val panel = JSONObject()
        .put("panel_id", panelId)
        .put("panel_title", panelTitle)
        .put("panel_api_base", repository.base)
        .put("panel_spec", spec.toString())
    val bitmap = repository.render(spec, onWidgetMarketData = { data ->
        panel.put("panel_cache_id", panelId)
        panel.put("panel_market_data", data.toString())
    })
    val request = withContext(Dispatchers.IO) {
        WidgetPanels.stage(context).also { directory ->
            File(directory, "panel.json").writeText(panel.toString())
            bitmap?.let {
                File(directory, "preview.png").outputStream().use { stream ->
                    check(it.compress(Bitmap.CompressFormat.PNG, 100, stream))
                }
            }
        }
    }
    val extras = android.os.Bundle()
    bitmap?.recycle()
    val previewBitmap = withContext(Dispatchers.IO) {
        PlotRelayWidgetProvider.decodeWidgetImage(File(request, "preview.png").absolutePath, spec)
    }
    if (previewBitmap != null) {
        val preview = android.widget.RemoteViews(context.packageName, R.layout.plotrelay_widget)
        with(PlotRelayWidgetProvider) { preview.reserveRiveRefreshArea(context, spec) }
        preview.setImageViewBitmap(R.id.widget_image, previewBitmap)
        extras.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview)
    }
    val callback = WidgetPanels.pinCallback(context, request)
    val requested = manager.requestPinAppWidget(
        ComponentName(context, PlotRelayWidgetProvider::class.java), extras, callback,
    )
    if (!requested) {
        callback.cancel()
        withContext(Dispatchers.IO) { request.deleteRecursively() }
    }
}

