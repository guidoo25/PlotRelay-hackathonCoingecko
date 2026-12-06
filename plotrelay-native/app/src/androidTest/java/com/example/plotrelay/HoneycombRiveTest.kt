package com.example.plotrelay

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.rive.Artboard
import app.rive.RiveFile
import app.rive.RiveFileSource
import app.rive.SoftwareRenderBuffer
import app.rive.StateMachine
import app.rive.ViewModelInstance
import app.rive.ViewModelSource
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
class HoneycombRiveTest {
    @Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
    @Test
    fun fillLossAndDropRenderInAndroid(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = context.assets.open("pnl-honeycomb-v1.riv").use { it.readBytes() }
        val worker = CommandQueue()
        try {
            withTimeout(20_000) {
                RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                    Artboard.create(file, "Honeycomb PnL").use { artboard ->
                        StateMachine.create(artboard, "Hive motion").use { machine ->
                            ViewModelInstance.create(
                                file, ViewModelSource.DefaultForArtboard(artboard).defaultInstance(),
                            ).use { model ->
                                machine.bindViewModels(model, emptyMap())
                                SoftwareRenderBuffer(480, 480, worker).use { buffer ->
                                    val baseline = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
                                    val actual = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
                                    try {
                                        repeat(240) { machine.advance(16.milliseconds) }
                                        model.setNumber("filledCells", 0f)
                                        repeat(3) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(baseline, artboard, machine)
                                        model.setNumber("filledCells", 1f)
                                        repeat(3) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        assertTrue(actual.getPixel(240, 182) != baseline.getPixel(240, 182))
                                        assertTrue(actual.getPixel(120, 182) == baseline.getPixel(120, 182))

                                        model.setNumber("filledCells", 19f)
                                        repeat(3) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        assertTrue(actual.getPixel(120, 182) != baseline.getPixel(120, 182))

                                        model.setNumber("filledCells", 6f)
                                        model.setBoolean("isNegative", true)
                                        model.setString("mainMetricText", "−\$120.50")
                                        model.setString("subLabel", "6/19 CELLS · 7D")
                                        repeat(6) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(baseline, artboard, machine)
                                        val outer = baseline.getPixel(120, 182)
                                        assertTrue(Color.red(outer) > Color.green(outer) + 10)
                                        File(context.cacheDir, "pnl-honeycomb-loss.png").outputStream().use {
                                            baseline.compress(Bitmap.CompressFormat.PNG, 100, it)
                                        }

                                        model.fireTrigger("dripTrigger")
                                        repeat(22) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        assertFalse(baseline.sameAs(actual))
                                        repeat(70) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        assertTrue(baseline.sameAs(actual))
                                    } finally {
                                        baseline.recycle()
                                        actual.recycle()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            worker.release("honeycomb audit")
        }
    }
}
