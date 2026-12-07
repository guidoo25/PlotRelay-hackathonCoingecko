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
class MirrorAquariumRiveTest {
    @Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
    @Test
    fun independentTankBindingsAndSwimRenderInAndroid(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = context.assets.open("mirror-aquarium-v1.riv").use { it.readBytes() }
        val worker = CommandQueue()
        try {
            withTimeout(20_000) {
                RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                    Artboard.create(file, "Mirror Aquarium").use { artboard ->
                        StateMachine.create(artboard, "Aquarium motion").use { machine ->
                            ViewModelInstance.create(
                                file, ViewModelSource.DefaultForArtboard(artboard).defaultInstance(),
                            ).use { model ->
                                machine.bindViewModels(model, emptyMap())
                                SoftwareRenderBuffer(660, 490, worker).use { buffer ->
                                    val baseline = Bitmap.createBitmap(660, 490, Bitmap.Config.ARGB_8888)
                                    val actual = Bitmap.createBitmap(660, 490, Bitmap.Config.ARGB_8888)
                                    try {
                                        repeat(240) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(baseline, artboard, machine)
                                        model.setNumber("slot1BackingPercent", 58f)
                                        repeat(8) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        assertFalse(baseline.sameAs(actual))
                                        model.setNumber("slot1BackingPercent", 90f)
                                        repeat(8) { machine.advance(16.milliseconds) }

                                        model.setBoolean("slot1IsWhale", false)
                                        model.setBoolean("slot1IsPositive", false)
                                        model.setString("slot1Metric", "−4.5%")
                                        model.setString("footerText", "3 WHALE-BACKED · 3 LOW LIQ")
                                        repeat(8) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        val green = baseline.getPixel(126, 37)
                                        val red = actual.getPixel(126, 37)
                                        assertTrue(Color.green(green) > Color.red(green))
                                        assertTrue(Color.red(red) > Color.green(red))
                                        assertTrue(baseline.getPixel(78, 144) != actual.getPixel(78, 144))
                                        assertTrue(baseline.getPixel(510, 144) == actual.getPixel(510, 144))
                                        buffer.renderInto(baseline, artboard, machine)

                                        model.fireTrigger("swimTrigger")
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
            worker.release("mirror aquarium audit")
        }
    }
}
