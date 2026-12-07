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
class TradeHarvestRiveTest {
    @Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
    @Test
    fun cropsLossesFlowerAndSparklesRenderInAndroid(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = context.assets.open("trade-harvest-v1.riv").use { it.readBytes() }
        val worker = CommandQueue()
        try {
            withTimeout(20_000) {
                RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                    Artboard.create(file, "Trade Harvest").use { artboard ->
                        StateMachine.create(artboard, "Harvest motion").use { machine ->
                            ViewModelInstance.create(
                                file, ViewModelSource.DefaultForArtboard(artboard).defaultInstance(),
                            ).use { model ->
                                machine.bindViewModels(model, emptyMap())
                                SoftwareRenderBuffer(560, 480, worker).use { buffer ->
                                    val baseline = Bitmap.createBitmap(560, 480, Bitmap.Config.ARGB_8888)
                                    val actual = Bitmap.createBitmap(560, 480, Bitmap.Config.ARGB_8888)
                                    try {
                                        repeat(240) { machine.advance(16.milliseconds) }
                                        model.setNumber("winCount", 0f)
                                        model.setNumber("lossCount", 0f)
                                        model.setBoolean("hasStreakBonus", false)
                                        repeat(3) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(baseline, artboard, machine)

                                        model.setNumber("winCount", 1f)
                                        model.setNumber("lossCount", 1f)
                                        model.setBoolean("hasStreakBonus", true)
                                        model.setString("pnlSummaryText", "+\$25 · 1W/1L")
                                        repeat(26) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        val win = actual.getPixel(250, 165)
                                        val loss = actual.getPixel(301, 330)
                                        assertTrue(Color.green(win) > Color.red(win) + 20)
                                        assertTrue(Color.red(loss) > Color.green(loss) + 35)
                                        assertTrue(actual.getPixel(270, 186) != baseline.getPixel(270, 186))
                                        assertTrue(actual.getPixel(321, 346) != baseline.getPixel(321, 346))
                                        assertTrue(actual.getPixel(280, 105) != baseline.getPixel(280, 105))
                                        buffer.renderInto(baseline, artboard, machine)

                                        model.fireTrigger("harvestTrigger")
                                        repeat(14) { machine.advance(16.milliseconds) }
                                        buffer.renderInto(actual, artboard, machine)
                                        assertFalse(baseline.sameAs(actual))
                                        repeat(55) { machine.advance(16.milliseconds) }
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
            worker.release("trade harvest audit")
        }
    }
}
