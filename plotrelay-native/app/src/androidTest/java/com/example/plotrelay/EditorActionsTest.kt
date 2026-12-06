package com.example.plotrelay

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorActionsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation = instrumentation.uiAutomation

    @Test
    fun quickActionsAndChartEditorStayAvailableInSizeMode() {
        val context = instrumentation.targetContext
        lateinit var bloc: PanelBloc
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                bloc = PanelBloc(activity.application)
                bloc.repository.preview = true
                bloc.dispatch(PanelEvent.Draft(PanelRepository.starter(), "Mosaic actions"))
                activity.setContent {
                    LanguageProvider(LanguageBloc(activity.application)) {
                        Box(Modifier.padding(top = 42.dp)) {
                            Editor(bloc.state.collectAsState().value, bloc)
                        }
                    }
                }
            }

            tap(R.string.mosaic_adjust_size)
            assertNotNull(awaitLabel(R.string.mosaic_resize_handle))
            tap(R.string.mosaic_quick_actions)
            awaitLabel(R.string.mosaic_chart_type)
            SystemClock.sleep(250)
            capture(File(context.cacheDir, "editor-wheel.png"))
            tap(R.string.mosaic_chart_type)
            tap(R.string.mosaic_type_bars)
            awaitLabel(R.string.mosaic_quick_actions)
            assertEquals("bars", bloc.state.value.draft.getJSONArray("charts")
                .getJSONObject(0).getString("chartType"))

            tap(R.string.edit_chart)
            assertNotNull(awaitLabel(R.string.texture_plain))
            input("input keyevent KEYCODE_BACK")
            tap(R.string.mosaic_remove_piece)
            tap(R.string.mosaic_remove_action)
            assertNotNull(awaitLabel(R.string.mosaic_resize_handle))
            assertEquals(1, bloc.state.value.draft.getJSONArray("charts").length())
            capture(File(context.cacheDir, "editor-size-mode.png"))
        }
    }

    private fun localized(id: Int): String =
        LanguageSettings.context(instrumentation.targetContext).getString(id)

    private fun awaitLabel(id: Int): AccessibilityNodeInfo {
        val label = localized(id)
        val deadline = SystemClock.elapsedRealtime() + 5000
        do {
            val node = findNode(automation.rootInActiveWindow, label)
            if (node != null) return node
            SystemClock.sleep(100)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("Missing editor control: $label")
    }

    private fun findNode(node: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isVisibleToUser &&
            (node.text?.toString() == label || node.contentDescription?.toString() == label)) {
            return node
        }
        for (index in 0 until node.childCount) {
            findNode(node.getChild(index), label)?.let { return it }
        }
        return null
    }

    private fun tap(id: Int) {
        val node = awaitLabel(id)
        val target = generateSequence(node) { it.parent }.first { it.isClickable }
        check(target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        instrumentation.waitForIdleSync()
    }

    private fun input(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use {
            it.readBytes()
        }
        instrumentation.waitForIdleSync()
    }

    private fun capture(file: File) {
        val screenshot = checkNotNull(automation.takeScreenshot())
        try {
            file.outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            screenshot.recycle()
        }
    }
}
