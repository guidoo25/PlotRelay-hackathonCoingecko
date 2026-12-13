package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import java.util.Locale

internal val emptyWalletBackground = 0xFF21232F.toInt()

// A zero balance is not a measured return, trade or risk score.
@Composable
internal fun EmptyWalletTile(id: String, modifier: Modifier = Modifier) {
    val locale = LocalAppLanguage.current.locale
    val image = remember(id, locale) { emptyWalletFrame(id, locale).asImageBitmap() }
    Image(image, walletUsd(0.0, locale, false), modifier.fillMaxSize().background(Color(emptyWalletBackground)))
}

internal fun emptyWalletFrame(id: String, locale: Locale): Bitmap {
    val bitmap = Bitmap.createBitmap(400, 320, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(emptyWalletBackground)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val accent = when {
        id.startsWith("pnl-") -> 0xFFFFC477
        id.contains("whale") || id.contains("liquidity") -> 0xFF6EDFD6
        id.contains("shield") || id.contains("passport") -> 0xFFBEA0FF
        else -> 0xFFBCEB83
    }.toInt()
    paint.color = accent
    canvas.drawRoundRect(146f, 46f, 248f, 122f, 14f, 14f, paint)
    paint.color = emptyWalletBackground
    canvas.drawRoundRect(156f, 56f, 241f, 64f, 4f, 4f, paint)
    canvas.drawRoundRect(211f, 74f, 255f, 105f, 10f, 10f, paint)
    paint.color = accent
    canvas.drawCircle(226f, 89f, 6f, paint)
    paint.color = android.graphics.Color.WHITE
    paint.textSize = 78f
    val total = walletUsd(0.0, locale, false)
    paint.textSize *= minOf(1f, 355f / paint.measureText(total))
    canvas.drawText(total, 200f, 210f, paint)
    paint.textSize = 30f
    paint.color = accent
    canvas.drawText(if (locale.language == "es") "0 ACTIVOS" else "0 ASSETS", 200f, 265f, paint)
    return bitmap
}
