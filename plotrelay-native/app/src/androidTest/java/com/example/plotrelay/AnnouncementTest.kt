package com.example.plotrelay

import android.content.Intent
import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class AnnouncementTest {
    @Test fun noticesArePrivateAndConsumedOnce() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        assertNull(Announcement.take(ctx, Intent().putExtra("body", "untrusted")))
        val intent = Intent()
        Announcement.attach(ctx, intent, "Title", "Body")
        assertEquals(Announcement("Title", "Body"), Announcement.take(ctx, intent))
        assertNull(Announcement.take(ctx, intent))
    }

    @Test fun opensFromNotificationAndSurvivesRecreation() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val intent = Intent(ctx, MainActivity::class.java)
        val title = "Seis tokens de un vistazo"
        Announcement.attach(ctx, intent, title,
            "Ya puedes seguir hasta seis tokens con Duck Desk. Añádelo a tu pantalla de inicio para ver los últimos movimientos sin abrir la app.")
        fun contains(node: android.view.accessibility.AccessibilityNodeInfo?): Boolean {
            if (node == null) return false
            return node.text?.toString() == title || (0 until node.childCount).any { contains(node.getChild(it)) }
        }
        fun visible() = contains(inst.uiAutomation.rootInActiveWindow)
        fun awaitNotice() {
            repeat(40) {
                if (visible()) return
                Thread.sleep(125)
            }
            if (InstrumentationRegistry.getArguments().getString("captureNotice") == "true")
                ctx.openFileOutput("notice.png", 0).use {
                    inst.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            fail("Notice not visible")
        }
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            awaitNotice()
            scenario.recreate()
            awaitNotice()
            if (InstrumentationRegistry.getArguments().getString("captureNotice") == "true") {
                Thread.sleep(950)
                ctx.openFileOutput("notice.png", 0).use {
                    inst.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            inst.waitForIdleSync()
            assertFalse(visible())
        }
    }
}
