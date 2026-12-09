package com.example.plotrelay

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeFeedTest {
    @Test
    fun headerAndNavigationStayVisibleWhenPostsScroll() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        val context = instrumentation.targetContext
        val home = LanguageSettings.context(context).getString(R.string.home)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val bloc = PanelBloc(activity.application)
                bloc.dispatch(PanelEvent.Demo())
                activity.setContent {
                    LanguageProvider(LanguageBloc(activity.application)) {
                        PlotRelayApp(bloc, connect = {})
                    }
                }
            }
            val deadline = SystemClock.elapsedRealtime() + 5000
            while (SystemClock.elapsedRealtime() < deadline &&
                !contains(automation.rootInActiveWindow, "SolanaLab")) {
                SystemClock.sleep(75)
            }
            assertTrue(contains(automation.rootInActiveWindow, "PlotRelay"))
            assertTrue(contains(automation.rootInActiveWindow, "SolanaLab"))
            val chart = LanguageSettings.context(context).getString(R.string.market_panel)
            val chartDeadline = SystemClock.elapsedRealtime() + 5000
            while (SystemClock.elapsedRealtime() < chartDeadline &&
                !contains(automation.rootInActiveWindow, chart)) {
                SystemClock.sleep(75)
            }
            assertTrue(contains(automation.rootInActiveWindow, chart))
            val screenshot = checkNotNull(automation.takeScreenshot())
            try {
                File(context.cacheDir, "plotrelay-home-feed.png").outputStream().use {
                    check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                val x = screenshot.width / 2
                val command = "input swipe $x ${screenshot.height * 3 / 4} $x ${screenshot.height / 5} 500"
                ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use {
                    it.readBytes()
                }
            } finally {
                screenshot.recycle()
            }
            instrumentation.waitForIdleSync()
            assertTrue(contains(automation.rootInActiveWindow, "PlotRelay"))
            assertTrue(contains(automation.rootInActiveWindow, home))
        }
    }

    private fun contains(node: AccessibilityNodeInfo?, label: String): Boolean {
        if (node == null) return false
        if (node.isVisibleToUser &&
            (node.text?.toString() == label || node.contentDescription?.toString() == label)) {
            return true
        }
        return (0 until node.childCount).any { contains(node.getChild(it), label) }
    }
}
