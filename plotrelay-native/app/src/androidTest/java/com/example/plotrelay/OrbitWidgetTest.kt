package com.example.plotrelay

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.rive.Artboard
import app.rive.RiveFile
import app.rive.RiveFileSource
import app.rive.SoftwareRenderBuffer
import app.rive.StateMachine
import app.rive.core.CommandQueue
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrbitWidgetTest {
    @Test
    fun publishesTwoDifferentRiveFramesToTheHomeWidget(): Unit = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val manager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context, PlotRelayWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(provider).take(1).toIntArray()
        assertTrue("Add a PlotRelay widget to the emulator launcher first", ids.isNotEmpty())

        instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_HOME").use {
            ParcelFileDescriptor.AutoCloseInputStream(it.dup()).use { stream -> stream.readBytes() }
        }
        WidgetPanels.migrate(context)
        val preferences = WidgetPanels.preferences(context, ids.first())
        val previousImage = preferences.getString("panel_image", null)
        val evidence = File(context.cacheDir, "orbit-widget-check").apply { mkdirs() }
        val bytes =
            instrumentation.context.assets.open("orbit-assets-v1.riv").use { it.readBytes() }
        val worker = CommandQueue()
        try {
            withTimeout(20_000) {
                RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                    Artboard.create(file, "AssetOrbit").use { artboard ->
                        StateMachine.create(artboard, "Orbit").use { machine ->
                            SoftwareRenderBuffer(360, 360, worker).use { buffer ->
                                val first = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888)
                                val second = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888)
                                try {
                                    repeat(120) { machine.advance(16.milliseconds) }
                                    buffer.renderInto(first, artboard, machine)
                                    repeat(75) { machine.advance(16.milliseconds) }
                                    buffer.renderInto(second, artboard, machine)
                                    assertFalse("The orbit must move between frames", first.sameAs(second))
                                    listOf(first, second).forEachIndexed { index, frame ->
                                        val png = File(evidence, "frame-$index.png")
                                        png.outputStream().use {
                                            check(frame.compress(Bitmap.CompressFormat.PNG, 100, it))
                                        }
                                        check(preferences.edit().putString("panel_image", png.path).commit())
                                        PlotRelayWidgetProvider().onUpdate(context, manager, ids)
                                        instrumentation.waitForIdleSync()
                                        SystemClock.sleep(750)
                                        val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                                        try {
                                            File(evidence, "launcher-$index.png").outputStream().use {
                                                check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                                            }
                                        } finally {
                                            screenshot.recycle()
                                        }
                                    }
                                } finally {
                                    first.recycle()
                                    second.recycle()
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            preferences.edit().putString("panel_image", previousImage).commit()
            PlotRelayWidgetProvider().onUpdate(context, manager, ids)
            worker.release("orbit widget test")
        }
    }
}
