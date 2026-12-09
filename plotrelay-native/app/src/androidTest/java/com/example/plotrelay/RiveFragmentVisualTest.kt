package com.example.plotrelay

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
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
        var fixtureBounds = Rect.Zero
        try {
            instrumentation.runOnMainSync {
                activity.setContent {
                    Column(Modifier.statusBarsPadding()) {
                        Column(Modifier.fillMaxWidth().background(Color(0xFF12101E))
                            .onGloballyPositioned { fixtureBounds = it.boundsInWindow() }.padding(8.dp)
                        ) {
                            val small = MosaicPlacement(0, 0, 1, 1)
                            val wide = MosaicPlacement(1, 0, 2, 1)
                            val strip = MosaicPlacement(0, 1, 4, 1)
                            val large = MosaicPlacement(0, 0, 4, 2)
                            val tall = MosaicPlacement(0, 0, 2, 2)
                            Row(Modifier.fillMaxWidth().height(92.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                PortfolioRivePanel("orbit-halo-v1", Modifier.size(84.dp, 92.dp), placement = small)
                                PortfolioRivePanel("orbit-multi-v1", Modifier.size(172.dp, 92.dp), placement = wide)
                            }
                            Spacer(Modifier.height(4.dp))
                            PortfolioRivePanel("orbit-halo-v1", Modifier.size(344.dp, 90.dp), placement = strip)
                            Spacer(Modifier.height(4.dp))
                            PortfolioRivePanel("orbit-multi-v1", Modifier.size(344.dp, 183.dp), placement = large)
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                PortfolioRivePanel("orbit-halo-v1", Modifier.size(172.dp, 187.dp), placement = tall)
                                PortfolioRivePanel("orbit-multi-v1", Modifier.size(172.dp, 187.dp), placement = tall)
                            }
                        }
                    }
                }
            }
            SystemClock.sleep(4000)
            val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            try {
                check(!fixtureBounds.isEmpty)
                val fixture = Bitmap.createBitmap(screenshot, fixtureBounds.left.toInt(), fixtureBounds.top.toInt(),
                    fixtureBounds.width.toInt(), fixtureBounds.height.toInt())
                try {
                    File(context.cacheDir, "rive-fragments.png").outputStream().use {
                        check(fixture.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                } finally {
                    fixture.recycle()
                }
            } finally {
                screenshot.recycle()
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
