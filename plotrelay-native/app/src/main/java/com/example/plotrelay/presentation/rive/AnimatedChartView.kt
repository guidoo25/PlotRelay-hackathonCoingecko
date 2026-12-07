package com.example.plotrelay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import org.json.JSONObject

/** Draws from cached market data and bitmaps. Animation never requests market data. */
class AnimatedChartView(context: Context) : View(context) {
    var renderer: PlotRelayMosaicRenderer? = null
    var chart = JSONObject()
    var description: String = ""

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val logicalWidth = (width / density * 2).toInt().coerceAtLeast(1)
        val logicalHeight = (height / density * 2).toInt().coerceAtLeast(1)
        val animate =
            chart.optJSONArray("effects")?.length()?.let { it > 0 } == true &&
                ValueAnimator.areAnimatorsEnabled()
        canvas.save()
        canvas.scale(width.toFloat() / logicalWidth, height.toFloat() / logicalHeight)
        renderer?.drawCarouselFrame(
            canvas,
            chart,
            logicalWidth,
            logicalHeight,
            if (animate) (SystemClock.uptimeMillis() % 2400) / 2400f else 0f,
        )
        canvas.restore()
        contentDescription = description
        if (animate && isShown && windowVisibility == VISIBLE) postInvalidateDelayed(50)
    }
}
