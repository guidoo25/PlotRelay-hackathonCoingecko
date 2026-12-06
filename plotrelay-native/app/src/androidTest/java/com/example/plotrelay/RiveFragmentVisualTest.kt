package com.example.plotrelay

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RiveFragmentVisualTest {
    @Test
    fun captureFragmentsAtCardSizes() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val activity =
            instrumentation.startActivitySync(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ) as MainActivity
        try {
            instrumentation.runOnMainSync {
                activity.setContent {
                    Column(Modifier.fillMaxSize().background(Color(0xFF12101E)).padding(12.dp)) {
                        Row(Modifier.fillMaxWidth().height(140.dp)) {
                            YieldPrismPanel(JSONObject(), Modifier.weight(1f).fillMaxHeight())
                            PortfolioRivePanel(
                                "orbit-multi-v1",
                                Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        Row(Modifier.fillMaxWidth().height(180.dp)) {
                            PortfolioRivePanel(
                                "orbit-assets-v1",
                                Modifier.weight(1f).fillMaxHeight(),
                            )
                            PortfolioRivePanel("orbit-halo-v1", Modifier.weight(1f).fillMaxHeight())
                        }
                        Row(Modifier.fillMaxWidth().height(180.dp)) {
                            PortfolioRivePanel(
                                "orbit-radar-v1",
                                Modifier.weight(1f).fillMaxHeight(),
                            )
                            PortfolioRivePanel(
                                "portfolio-honeycomb-v2",
                                Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                }
            }
            SystemClock.sleep(4000)
            val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            try {
                File(context.cacheDir, "rive-fragments.png").outputStream().use {
                    check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally {
                screenshot.recycle()
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
