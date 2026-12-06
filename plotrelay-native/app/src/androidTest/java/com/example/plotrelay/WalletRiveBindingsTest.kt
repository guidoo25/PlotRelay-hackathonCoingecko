package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.Color
import android.widget.FrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Fit
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WalletRiveBindingsTest {
    @Test
    fun exportedFilesAcceptWalletValuesAndIcons() {
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.MAGENTA)
        val logo = ByteArrayOutputStream().apply {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        bitmap.recycle()
        val symbols = listOf("TSLAx", "GOOGLx", "NVDAx", "USDC", "SOL", "MSTRx")
        val holdings = symbols.mapIndexed { index, symbol ->
            WalletPlanet(symbol, if (index == 0) 50.0 else 10.0, 40.0, -2.5, logo)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                for ((id, scene) in portfolioRiveScenes) {
                    val view = RiveAnimationView(activity)
                    activity.setContentView(FrameLayout(activity).apply { addView(view) })
                    view.setRiveBytes(
                        activity.assets.open("$id.riv").use { it.readBytes() },
                        artboardName = scene.first, stateMachineName = scene.second,
                        autoBind = true, autoplay = false, fit = Fit.CONTAIN,
                    )
                    view.bindWalletPortfolio(id, holdings)
                    val model = checkNotNull(view.stateMachines.first().viewModelInstance)
                    assertFalse(model.getStringProperty("totalLabel").value.contains("2,840"))
                    when (id) {
                        "orbit-assets-v1" -> {
                            assertEquals("TSLAx", model.getStringProperty("symbol1").value)
                            assertEquals(50f, model.getNumberProperty("weight1").value, .001f)
                        }
                        "portfolio-honeycomb-v2" ->
                            assertEquals("TSLAx", model.getStringProperty("cell1Symbol").value)
                        else -> {
                            val nodes = model.getListProperty("assets")
                            assertEquals("TSLAx", nodes.elementAt(0).getStringProperty("symbol").value)
                            assertEquals(6, nodes.size)
                            assertEquals(50f, nodes.elementAt(0).getNumberProperty("weight").value, .001f)
                            assertEquals("MSTRx", nodes.elementAt(5).getStringProperty("symbol").value)
                        }
                    }
                    view.play()
                    view.stop()
                }
            }
        }
    }
}
