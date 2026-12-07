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
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GmRektClockRiveTest {
    @Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
    @Test
    fun clockMoodAndTokenBadgesRenderInAndroid(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = context.assets.open("gm-rekt-clock-v1.riv").use { it.readBytes() }
        val worker = CommandQueue()
        try {
            withTimeout(20_000) {
                RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                    Artboard.create(file, "GM REKT Clock").use { artboard ->
                        StateMachine.create(artboard, "Clock motion").use { machine ->
                            ViewModelInstance.create(
                                file, ViewModelSource.DefaultForArtboard(artboard).defaultInstance(),
                            ).use { model ->
                                machine.bindViewModels(model, emptyMap())
                                SoftwareRenderBuffer(680, 385, worker).use { buffer ->
                                    val baseline = Bitmap.createBitmap(680, 385, Bitmap.Config.ARGB_8888)
                                    val actual = Bitmap.createBitmap(680, 385, Bitmap.Config.ARGB_8888)
                                    try {
                                        repeat(240) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(baseline, artboard, machine)
                                        model.setString("clockText", "18:42")
                                        model.setString("dateText", "MON · DEC 07")
                                        model.setString("marketMoodText", "REKT · −18.5%")
                                        model.setBoolean("marketIsPositive", false)
                                        model.setBoolean("slot1IsPumping", false)
                                        model.setString("slot1Pct", "−14.2%")
                                        repeat(8) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        val green = baseline.getPixel(420, 93)
                                        val red = actual.getPixel(420, 93)
                                        assertTrue(Color.green(green) > Color.red(green))
                                        assertTrue(Color.red(red) > Color.green(red))
                                        assertTrue(baseline.getPixel(270, 175) != actual.getPixel(270, 175))
                                        assertTrue(baseline.getPixel(590, 201) == actual.getPixel(590, 201))
                                        buffer.renderInto(baseline, artboard, machine)

                                        model.fireTrigger("pulseTrigger")
                                        repeat(26) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        assertFalse(baseline.sameAs(actual))
                                        repeat(90) { machine.advance(16.milliseconds) }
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
            worker.release("GM REKT clock audit")
        }
    }
}
