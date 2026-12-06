package com.example.plotrelay

import android.graphics.Bitmap
import android.util.Log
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
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RiveMotionAuditTest {
    @Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
    @Test
    fun publishedFilesHaveTheExpectedMotion(): Unit = runBlocking {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val scenes =
            listOf(
                listOf("orbit-assets-v1", "AssetOrbit", "Orbit", "true"),
                listOf("orbit-multi-v1", "Constellation", "Orbit", "true"),
                listOf("orbit-halo-v1", "Halo", "Halo", "true"),
                listOf("orbit-radar-v1", "Sonar Radar", "Radar", "true"),
                listOf("prism-yield-v1", "PrismaYield", "Prism motion", "true"),
                listOf("portfolio-honeycomb-v2", "Voronoi Modular", "Mosaic", "true"),
            )
        val worker = CommandQueue()
        try {
            for ((id, artboardName, machineName, expected) in scenes) {
                withTimeout(20_000) {
                    val bytes = assets.open("$id.riv").use { it.readBytes() }
                    RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                        Artboard.create(file, artboardName).use { artboard ->
                            StateMachine.create(artboard, machineName).use { machine ->
                                ViewModelInstance.create(
                                        file,
                                        ViewModelSource.DefaultForArtboard(artboard)
                                            .defaultInstance(),
                                    )
                                    .use { model ->
                                        machine.bindViewModels(model, emptyMap())
                                        SoftwareRenderBuffer(480, 480, worker).use { buffer ->
                                            val first =
                                                Bitmap.createBitmap(
                                                    480,
                                                    480,
                                                    Bitmap.Config.ARGB_8888,
                                                )
                                            val second =
                                                Bitmap.createBitmap(
                                                    480,
                                                    480,
                                                    Bitmap.Config.ARGB_8888,
                                                )
                                            try {
                                                repeat(240) { machine.advance(16.milliseconds) }
                                                buffer.renderInto(first, artboard, machine)
                                                repeat(47) { machine.advance(16.milliseconds) }
                                                buffer.renderInto(second, artboard, machine)
                                                val moves = !first.sameAs(second)
                                                Log.i("RiveMotionAudit", "$id moves=$moves")
                                                assertEquals(id, expected.toBoolean(), moves)
                                            } finally {
                                                first.recycle()
                                                second.recycle()
                                            }
                                        }
                                    }
                            }
                        }
                    }
                }
            }
        } finally {
            worker.release("motion audit")
        }
    }
}
