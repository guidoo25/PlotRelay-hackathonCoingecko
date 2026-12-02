package com.example.plotrelay

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import es.antonborri.home_widget.HomeWidgetPlugin
import es.antonborri.home_widget.HomeWidgetProvider
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.max

class PlotRelayWidgetProvider : HomeWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        schedulePeriodicRefresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val oneTime = OneTimeWorkRequestBuilder<PlotRelayPriceWorker>().build()
            WorkManager.getInstance(context).enqueue(oneTime)
        }
    }

    override fun onUpdate(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
            widgetData: SharedPreferences,
    ) {
        schedulePeriodicRefresh(context)

        val panelId = widgetData.getString("panel_id", null)
        val imagePath = widgetData.getString("panel_image", null)
        val bitmap = imagePath?.let { decodeScaledBitmap(it, maxDim = 960) }

        for (appWidgetId in appWidgetIds) {
            val views =
                    RemoteViews(context.packageName, R.layout.plotrelay_widget).apply {
                        if (bitmap != null) {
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
                                    flags =
                                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                                }
                        val launchPending =
                                PendingIntent.getActivity(
                                        context,
                                        appWidgetId,
                                        launchIntent,
                                        PendingIntent.FLAG_UPDATE_CURRENT or
                                                PendingIntent.FLAG_IMMUTABLE,
                                )
                        setOnClickPendingIntent(R.id.widget_root, launchPending)

                        val refreshIntent =
                                Intent(context, PlotRelayWidgetProvider::class.java).apply {
                                    action = ACTION_REFRESH
                                }
                        val refreshPending =
                                PendingIntent.getBroadcast(
                                        context,
                                        appWidgetId + 1000,
                                        refreshIntent,
                                        PendingIntent.FLAG_UPDATE_CURRENT or
                                                PendingIntent.FLAG_IMMUTABLE,
                                )
                        setOnClickPendingIntent(R.id.widget_refresh, refreshPending)
                    }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    private fun schedulePeriodicRefresh(context: Context) {
        val constraints =
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val periodic =
                PeriodicWorkRequestBuilder<PlotRelayPriceWorker>(15, TimeUnit.MINUTES)
                        .setConstraints(constraints)
                        .build()
        WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(
                        WORK_NAME,
                        ExistingPeriodicWorkPolicy.KEEP,
                        periodic,
                )
    }

    private fun decodeScaledBitmap(path: String, maxDim: Int): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val largest = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (largest / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    companion object {
        private const val ACTION_REFRESH = "com.example.plotrelay.ACTION_REFRESH_WIDGET"
        private const val WORK_NAME = "plotrelay_widget_price_sync"
    }
}
