package com.example.plotrelay

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt
import org.json.JSONObject

class PlotRelayWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        schedulePeriodicRefresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val id = intent.getIntExtra(WidgetPanels.ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            if (id in WidgetPanels.ids(context)) {
                refresh(context.applicationContext, id)
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        schedulePeriodicRefresh(context)
        val localized = LanguageSettings.context(context)
        WidgetPanels.migrate(context)

        for (appWidgetId in appWidgetIds) {
            val widgetData = WidgetPanels.preferences(context, appWidgetId)
            val panelId = widgetData.getString("panel_id", null)
            val imagePath = widgetData.getString("panel_image", null)
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val landscape =
                context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val width =
                options.getInt(
                    if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                    else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
                )
            val height =
                options.getInt(
                    if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                    else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
                )
            val spec =
                widgetData.getString("panel_spec", null)?.let {
                    runCatching { JSONObject(it) }.getOrNull()
                }
            val bitmap = imagePath?.let { decodeWidgetImage(it, spec, width, height) }
            val views =
                RemoteViews(context.packageName, R.layout.plotrelay_widget).apply {
                    setTextViewText(R.id.widget_empty, localized.getString(R.string.widget_empty))
                    setContentDescription(
                        R.id.widget_image,
                        localized.getString(R.string.widget_panel),
                    )
                    setContentDescription(
                        R.id.widget_refresh,
                        localized.getString(R.string.widget_refresh),
                    )
                    reserveRiveRefreshArea(context, spec, width, height)
                    removeAllViews(R.id.widget_products)
                    if (bitmap != null) {
                        if (spec != null) {
                            cartButtons(context,appWidgetId,spec,bitmap,width,height)
                        }
                        setImageViewBitmap(R.id.widget_image, bitmap)
                        setViewVisibility(R.id.widget_image, View.VISIBLE)
                        setViewVisibility(R.id.widget_empty, View.GONE)
                    } else {
                        setViewVisibility(R.id.widget_image, View.GONE)
                        setViewVisibility(R.id.widget_empty, View.VISIBLE)
                    }

                    val launchIntent =
                        Intent(context, MainActivity::class.java).apply {
                            action = "es.antonborri.home_widget.action.LAUNCH"
                            if (!panelId.isNullOrEmpty()) {
                                data = Uri.parse("plotrelay://panel/$panelId")
                            }
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                    val launchPending =
                        PendingIntent.getActivity(
                            context,
                            appWidgetId,
                            launchIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                    setOnClickPendingIntent(R.id.widget_root, launchPending)

                    val refreshIntent =
                        Intent(context, PlotRelayWidgetProvider::class.java).apply {
                            action = ACTION_REFRESH
                            putExtra(WidgetPanels.ID, appWidgetId)
                        }
                    val refreshPending =
                        PendingIntent.getBroadcast(
                            context,
                            appWidgetId + 1000,
                            refreshIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                    setOnClickPendingIntent(R.id.widget_refresh, refreshPending)
                }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            WorkManager.getInstance(context).cancelUniqueWork(refreshWorkName(id))
            WidgetPanels.remove(context, id)
        }
    }

    override fun onDisabled(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private fun schedulePeriodicRefresh(context: Context) {
        val constraints =
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val periodic =
            PeriodicWorkRequestBuilder<PlotRelayPriceWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, periodic)
    }

    companion object {
        internal fun RemoteViews.reserveRiveRefreshArea(
            context: Context, spec: JSONObject?, widthDp: Int = 0, heightDp: Int = 0,
        ) {
            val blocks = spec?.let { PanelRepository.layout(it) }
            val hasMosaicRive = blocks?.objects()?.any { block ->
                block.optJSONArray("cells")?.objects().orEmpty().any { cell ->
                    listOfNotNull(cell.optJSONObject("chart"), cell.optJSONObject("miniChart")).any {
                        it.optString("visualization").usesMosaicRiveLayout()
                    }
                }
            } == true
            val gap = if (hasMosaicRive) (48 * context.resources.displayMetrics.density).roundToInt() else 0
            val landscape = if (widthDp > 0 && heightDp > 0) widthDp >= 2 * heightDp else {
                val designHeight = blocks?.let { PlotRelayMosaicRenderer.blockBottoms(it).lastOrNull() }
                designHeight != null && PlotRelayMosaicRenderer.MOSAIC_WIDTH >= 2 * designHeight
            }
            val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            setViewPadding(
                R.id.widget_image,
                if (landscape && rtl) gap else 0,
                if (landscape) 0 else gap,
                if (landscape && !rtl) gap else 0,
                0,
            )
        }

        internal fun visibleMosaicHeight(spec: JSONObject?, widthDp: Int, heightDp: Int): Int? = null

        internal fun decodeWidgetImage(
            path: String,
            spec: JSONObject?,
            widthDp: Int = 0,
            heightDp: Int = 0,
        ): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return null
            val visibleHeight =
                visibleMosaicHeight(spec, widthDp, heightDp)?.coerceAtMost(height) ?: height
            val options = BitmapFactory.Options()
            while (max(width, visibleHeight) / options.inSampleSize.coerceAtLeast(1) > 1920) {
                options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
            }
            val bitmap =
                if (visibleHeight < height) {
                    decodeTopRegion(path, width, visibleHeight, options)
                } else BitmapFactory.decodeFile(path, options)
            if (bitmap == null) return null
            val largest = max(bitmap.width, bitmap.height)
            if (largest <= 960) return bitmap
            val scale = 960f / largest
            return Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                .also { if (it !== bitmap) bitmap.recycle() }
        }

        @Suppress("DEPRECATION")
        private fun decodeTopRegion(
            path: String,
            width: Int,
            height: Int,
            options: BitmapFactory.Options,
        ): Bitmap? =
            runCatching {
                    val decoder = BitmapRegionDecoder.newInstance(path, false) ?: return null
                    try {
                        decoder.decodeRegion(Rect(0, 0, width, height), options)
                    } finally {
                        decoder.recycle()
                    }
                }
                .getOrNull()

        private fun refreshWorkName(id: Int) = "plotrelay_widget_refresh_$id"

        internal fun refresh(context: Context, id: Int) {
            val work =
                OneTimeWorkRequestBuilder<PlotRelayPriceWorker>()
                    .setInputData(workDataOf(WidgetPanels.ID to id))
                    .setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(refreshWorkName(id), ExistingWorkPolicy.REPLACE, work)
        }

        private const val ACTION_REFRESH = "com.example.plotrelay.ACTION_REFRESH_WIDGET"
        private const val WORK_NAME = "plotrelay_widget_price_sync"
    }
}
