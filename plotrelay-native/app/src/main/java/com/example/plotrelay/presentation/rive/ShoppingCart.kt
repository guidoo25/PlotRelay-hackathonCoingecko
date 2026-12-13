package com.example.plotrelay

import android.graphics.RectF
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import org.json.JSONObject

internal const val CART = "shopping-cart-v1"
internal fun JSONObject.cartItems() = optJSONArray("customTokens")?.objects().orEmpty().take(6)
internal fun JSONObject.cartBudget() = optString("budgetUsdc").takeIf { it.matches(Regex("[0-9]{1,8}([.][0-9]{1,2})?")) }
    ?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
internal fun JSONObject.cartGoal() = optString("targetUsd").takeIf { it.matches(Regex("[0-9]{1,12}([.][0-9]{1,18})?")) }
    ?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
internal fun JSONObject.cartValid() = walletAssetMint()?.let { it != USDC_MINT } == true &&
    cartBudget() != null && (optString("targetUsd").isBlank() || cartGoal() != null)

internal fun cartPayload(chart: JSONObject, snapshot: JSONObject): RiveBindPayload {
    val items = chart.cartItems()
    val quotes = snapshot.optJSONArray("items")?.objects().orEmpty().associateBy { it.optString("mint") }
    val strings = mutableMapOf<String,String>()
    val colors = mutableMapOf<String,Int>()
    strings["totalText"] = items.sumOf { it.cartBudget() ?: BigDecimal.ZERO }.stripTrailingZeros().toPlainString() + " USDC"
    for (i in 0..5) {
        val key = "slot${i+1}"
        val item = items.getOrNull(i)
        val quote = item?.walletAssetMint()?.let(quotes::get)
        val price = quote?.optDouble("priceUsd")?.takeIf { it.isFinite() && it > 0 }
        val goal = item?.cartGoal()?.toDouble()
        strings[key+"Symbol"] = quote?.optString("symbol")?.takeUnless { it.isBlank() || it == "null" }
            ?.take(12) ?: item?.optString("symbol")?.take(12) ?: "—"
        strings[key+"Price"] = price?.let(::formatPriceCompact) ?: if (item == null) "" else "—"
        strings[key+"Goal"] = goal?.let { "≤ " + formatPriceCompact(it) }.orEmpty()
        strings[key+"Cash"] = item?.cartBudget()?.let { it.toPlainString() + " USDC" }.orEmpty()
        colors[key+"Tint"] = when {
            price == null || goal == null -> 0xffcdd6df
            price <= goal -> 0xff68e6ab
            price <= goal * 1.05 -> 0xffffcd50
            else -> 0xffff847c
        }.toInt()
    }
    return RiveBindPayload(strings = strings, colors = colors)
}

internal fun cartRect(layout: WhalePanelLayout, width: Float, height: Float, i: Int): RectF {
    val cols = when (layout) {
        WhalePanelLayout.Small, WhalePanelLayout.Tall -> 1
        WhalePanelLayout.Strip -> 6
        else -> 3
    }
    val scale = minOf(width/layout.width, height/layout.height)
    val w = layout.width * scale
    val h = layout.height * scale
    val x = (width-w)/2 + i%cols*w/cols
    val y = (height-h)/2 + h*.16f + (i/cols)*h*.84f/(6/cols)
    return RectF(x,y,x+w/cols,y+h*.84f/(6/cols))
}

@Composable
internal fun CartFields(item: JSONObject, update: (JSONObject) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((name,label) in listOf("budgetUsdc" to R.string.cart_cash, "targetUsd" to R.string.cart_goal)) {
            val raw = item.optString(name)
            OutlinedTextField(raw, { input ->
                val next = input.replace(',', '.')
                val pattern = if (name == "budgetUsdc") "[0-9]{0,8}([.][0-9]{0,2})?" else "[0-9]{0,12}([.][0-9]{0,18})?"
                if (next.matches(Regex(pattern))) {
                    val copy = item.copyJson()
                    if (next.isEmpty()) copy.remove(name) else copy.put(name,next)
                    update(copy)
                }
            }, label = { Text(tr(label)) }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                isError = raw.isNotEmpty() && (if (name == "budgetUsdc") item.cartBudget() == null else item.cartGoal() == null))
        }
    }
}

@Composable
internal fun CartTouches(chart: JSONObject, placement: MosaicPlacement?, repository: PanelRepository) {
    var chosen by remember(chart) { mutableStateOf<JSONObject?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = WhalePanelLayout.from(placement,maxWidth.value,maxHeight.value)
        chart.cartItems().forEachIndexed { i,item ->
            val box = cartRect(layout,maxWidth.value,maxHeight.value,i)
            if (item.cartValid()) Box(Modifier.absoluteOffset(box.left.dp,box.top.dp)
                .size(box.width().dp,box.height().dp).clickable { chosen = item })
        }
    }
    chosen?.let { TradePreviewSheet(repository,it,initialAmount = it.getString("budgetUsdc")) { chosen = null } }
}

// Same geometry as the five Rive boards. Keep budgets readable if R2 is unavailable.
internal fun cartFallback(layout: WhalePanelLayout, data: RiveBindPayload): Bitmap {
    val width = layout.width * 2
    val height = layout.height * 2
    val bitmap = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    fun label(value: String, x: Float, y: Float, w: Float, h: Float) {
        paint.color = 0xff141923.toInt()
        paint.textSize = h*.72f
        if (paint.measureText(value) > w) paint.textSize *= w/paint.measureText(value)
        canvas.drawText(value,x+w/2,y+(h-paint.ascent()-paint.descent())/2,paint)
    }
    canvas.drawColor(0xff193c42.toInt())
    paint.color = 0xffffbe46.toInt()
    canvas.drawRect(0f,0f,width.toFloat(),height*.16f,paint)
    label("MY SHOPPING CART  ·  " + data.strings["totalText"],8f,0f,width-16f,height*.16f)
    for (i in 0..5) {
        val key = "slot"+(i+1)
        val box = cartRect(layout,width.toFloat(),height.toFloat(),i)
        box.inset(4f,4f)
        paint.color = data.colors.getValue(key+"Tint")
        canvas.drawRoundRect(box,10f,10f,paint)
        val row = box.width() > box.height()*3
        val w = box.width() / if (row) 4 else 1
        val h = box.height() / if (row) 1 else 4
        listOf("Symbol","Price","Goal","Cash").forEachIndexed { n,field ->
            label(data.strings.getValue(key+field),box.left+4+(if (row) w*n else 0f),
                box.top+(if (row) 0f else h*n),w-8,h)
        }
    }
    return bitmap
}

internal fun JSONObject.discoveryProducts(): List<JSONObject> {
    val rows = optJSONArray("products") ?: return emptyList()
    if (rows.length() > 6) return emptyList()
    return (0 until rows.length()).map { i ->
        val item = rows.optJSONObject(i) ?: return emptyList()
        if (!isValidSolanaAddress(item.optString("mint")) || item.optString("symbol").isBlank() ||
            optJSONObject("bindings")?.optJSONObject("strings")?.optString("symbol"+(i+1)) != item.optString("symbol"))
            return emptyList()
        JSONObject().put("mint",item.getString("mint")).put("symbol",item.getString("symbol"))
    }
}

internal fun discoveryRect(layout: WhalePanelLayout, width: Float, height: Float, index: Int): RectF {
    val cols = if (layout == WhalePanelLayout.Small || layout == WhalePanelLayout.Tall) 1 else 3
    val w = width / cols
    val h = height * .82f / (6 / cols)
    val x = index % cols * w
    val y = height * .18f + index / cols * h
    return RectF(x,y,x+w,y+h)
}

@Composable
internal fun DiscoveryTouches(products: List<JSONObject>, placement: MosaicPlacement?, repository: PanelRepository) {
    var chosen by remember { mutableStateOf<JSONObject?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = WhalePanelLayout.from(placement,maxWidth.value,maxHeight.value)
        products.forEachIndexed { i,item ->
            val box = discoveryRect(layout,maxWidth.value,maxHeight.value,i)
            if (item.walletAssetMint() != USDC_MINT) Box(Modifier.absoluteOffset(box.left.dp,box.top.dp)
                .size(box.width().dp,box.height().dp).clickable { chosen = item })
        }
    }
    chosen?.let { TradePreviewSheet(repository,it,initialAmount = "") { chosen = null } }
}
