package com.example.plotrelay

import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class TradePreviewTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation = instrumentation.uiAutomation
    private val context = LanguageSettings.context(instrumentation.targetContext)

    private fun find(node: AccessibilityNodeInfo?, value: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isVisibleToUser && (node.contentDescription?.contains(value) == true ||
                node.text?.toString() == value)) return node
        for (i in 0 until node.childCount) find(node.getChild(i), value)?.let { return it }
        return null
    }

    private fun await(value: String): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 6500
        do {
            find(automation.rootInActiveWindow, value)?.let { return it }
            SystemClock.sleep(100)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("Missing $value")
    }

    private fun tap(node: AccessibilityNodeInfo, x: Float = .5f, y: Float = .5f) {
        val bounds = Rect().also(node::getBoundsInScreen)
        val command = "input tap ${bounds.left+(bounds.width()*x).toInt()} ${bounds.top+(bounds.height()*y).toInt()}"
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
        instrumentation.waitForIdleSync()
    }

    @Test fun quoteMustMatchAmountTokenAndMinimum() {
        val payload = org.json.JSONObject().put("inputMint", USDC_MINT).put("outputMint", "SOL")
            .put("inAmount","50000000").put("outAmount","18339696")
            .put("otherAmountThreshold","18247998").put("slippageBps",50)
        val data = payload.copyJson().put("quoteResponse",payload).put("outputDecimals",8)
        check(parseJupiterQuote(data,"SOL","50000000",50)?.outAmount?.toPlainString() == "0.18339696")
        check(parseJupiterQuote(data,"SOL","10000000",50) == null)
        check(parseJupiterQuote(data,"other","50000000",50) == null)
        val preview = checkNotNull(parseJupiterQuote(data,"SOL","50000000",50))
        check(preview.refreshMs == 30_000L && preview.protects(preview))
        check(!preview.copy(minOutAmount = "0.1".toBigDecimal()).protects(preview))
        check(!preview.copy(outAmount = "0.18".toBigDecimal()).protects(preview))
        val cost = checkNotNull(parseJupiterQuote(data,"SOL","50000000",50)?.cost("272.33".toBigDecimal(),null))
        check(cost.difference.compareTo("0.0555058832".toBigDecimal()) == 0)
        check(cost.worst!!.compareTo("0.3052270466".toBigDecimal()) == 0)
        payload.put("otherAmountThreshold","1")
        check(parseJupiterQuote(data,"SOL","50000000",50) == null)
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("capture") != "true") return
        SystemClock.sleep(500)
        val screen = checkNotNull(automation.takeScreenshot())
        instrumentation.targetContext.cacheDir.resolve("trade-$name.png").outputStream().use {
            screen.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        screen.recycle()
    }

    @Test fun rejectedQuoteCanRetryWithoutShowingReferenceEstimate() {
        val token = org.json.JSONObject().put("symbol", "SOL").put("token_type", "native").put("price_usd", "2")
        val calls = java.util.concurrent.atomic.AtomicInteger()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val repository = PanelRepository(activity)
                val lang = LanguageBloc(activity.application)
                activity.setContent {
                    LanguageProvider(lang) {
                        TradePreviewSheet(repository, token, loadQuote = { _, _ ->
                            calls.incrementAndGet()
                            error("The API returned an error (400).")
                        }) {}
                    }
                }
            }
            await(context.getString(R.string.trade_quote_missing))
            check(find(automation.rootInActiveWindow, "The API returned an error (400).") == null)
            check(find(automation.rootInActiveWindow, "≈ 25 SOL") == null)
            capture("unavailable")
            tap(await(context.getString(R.string.retry_action)))
            SystemClock.sleep(850)
            await(context.getString(R.string.trade_quote_missing))
            check(calls.get() == 2)
            SystemClock.sleep(10_000)
            check(calls.get() == 2)
            SystemClock.sleep(20_500)
            check(calls.get() == 3)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            SystemClock.sleep(30_500)
            check(calls.get() == 3)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            SystemClock.sleep(1500)
            check(calls.get() == 4)
        }
    }

    @Test fun liveReadOnlyQuoteAndTabs() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("liveTrade") == "true")
        val sol = org.json.JSONObject().put("symbol","SOL").put("token_type","native")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val repository = PanelRepository(activity)
                val lang = LanguageBloc(activity.application)
                // No LocalWallet provider. This screen cannot open a signing session.
                activity.setContent { LanguageProvider(lang) { TradePreviewSheet(repository, sol) {} } }
            }
            val pool = "SOL. " + context.getString(R.string.smart_price)
            val change = "SOL. " + context.getString(R.string.smart_move)
            await(pool)
            SystemClock.sleep(2500)
            await(context.getString(R.string.smart_sizes))
            if (InstrumentationRegistry.getArguments().getString("capture") == "true") SystemClock.sleep(6000)
            capture("price")
            tap(await(pool), .15f, .12f)
            await(change)
            capture("move")
            fun routeText(node: AccessibilityNodeInfo?): String? {
                if (node == null) return null
                val text = node.text?.toString().orEmpty()
                if (text.contains("Jupiter") && text.contains("SOL") && text.contains("USDC")) return text
                for (i in 0 until node.childCount) routeText(node.getChild(i))?.let { return it }
                return null
            }
            val end = SystemClock.elapsedRealtime()+15000
            while (SystemClock.elapsedRealtime()<end) {
                if (routeText(automation.rootInActiveWindow) != null) return@use
                SystemClock.sleep(200)
            }
            error("No live Jupiter price")
        }
    }

    @Test fun tabsAndAmountsRespondToSingleTaps() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val repository = PanelRepository(activity)
                val lang = LanguageBloc(activity.application)
                activity.setContent { LanguageProvider(lang) { TradePreviewSheet(repository, null) {} } }
            }
            val pool = "SOL. " + context.getString(R.string.smart_price)
            val change = "SOL. " + context.getString(R.string.smart_move)
            await(pool)
            SystemClock.sleep(650)
            tap(await(pool), .15f, .12f)
            tap(await(change), .38f, .12f)
            tap(await(pool), .15f, .12f)
            tap(await(change), .61f, .12f)
            await(context.getString(R.string.smart_mint))
            capture("safety")
            tap(await("SOL. " + context.getString(R.string.smart_safety)), .85f, .12f)
            await(context.getString(R.string.smart_activity))
            capture("liquidity")
            tap(await("SOL. " + context.getString(R.string.smart_liquidity)), .15f, .12f)
            await(change)
            val currency = java.text.NumberFormat.getCurrencyInstance(context.resources.configuration.locales[0])
                .apply { currency = java.util.Currency.getInstance("USD") }
            for (amount in listOf(10,100,50)) {
                tap(await(currency.format(amount)))
                await(amount.toString())
            }
        }
    }
}
