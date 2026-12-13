package com.example.plotrelay

import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class FeedRefreshTest {
    @Test fun swipeRefreshesCommunityOnce() {
        val device = InstrumentationRegistry.getInstrumentation().uiAutomation
        lateinit var bloc: PanelBloc
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                bloc = PanelBloc(activity.application)
                val language = LanguageBloc(activity.application)
                bloc.dispatch(PanelEvent.Load("home"))
                activity.setContent {
                    LanguageProvider(language) {
                        FeedScreen(bloc.state.collectAsState().value, bloc)
                    }
                }
            }
            fun awaitIdle(minRevision: Long) {
                val until = SystemClock.elapsedRealtime() + 30_000
                while (SystemClock.elapsedRealtime() < until) {
                    val state = bloc.state.value
                    if (!state.busy && state.feedRevision >= minRevision) return
                    SystemClock.sleep(100)
                }
                fail("Feed did not refresh. Busy=${bloc.state.value.busy}, error=${bloc.state.value.error}")
            }
            awaitIdle(0)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            SystemClock.sleep(2000)
            val screen = checkNotNull(device.takeScreenshot())
            val x = screen.width / 2
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.filesDir.resolve("feed-before.png").outputStream().use {
                screen.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            val h = screen.height
            screen.recycle()
            android.os.ParcelFileDescriptor.AutoCloseInputStream(
                device.executeShellCommand("input swipe $x ${h/4} $x ${h*4/5} 600")
            ).use { it.readBytes() }
            awaitIdle(1)
            assertEquals(1L, bloc.state.value.feedRevision)
            assertFalse(bloc.state.value.homeFollowing)
            assertFalse(bloc.state.value.refreshingFeed)
        }
    }
}
