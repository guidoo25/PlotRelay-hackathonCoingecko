package com.example.plotrelay

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.RemoteViews
import org.json.JSONObject
import kotlin.math.roundToInt

private fun slots(spec: JSONObject, height: Int) =
    PlotRelayMosaicRenderer(emptyMap(),emptyMap(),emptyMap()).chartSlots(
        PanelRepository.layout(spec), PlotRelayMosaicRenderer.MOSAIC_WIDTH, height)

internal fun RemoteViews.cartButtons(context: Context, widget: Int, spec: JSONObject, bitmap: Bitmap,
    widthDp: Int, heightDp: Int) {
    if (widthDp <= 0 || heightDp <= 0) return
    val density = context.resources.displayMetrics.density
    val width = widthDp*density
    val height = heightDp*density
    val strip = widthDp >= 2*heightDp
    val gap = 48*density
    val availableWidth = width - if (strip) gap else 0f
    val availableHeight = height - if (strip) 0f else gap
    if (availableWidth <= 0 || availableHeight <= 0) return
    val designHeight = (900f*bitmap.height/bitmap.width).roundToInt()
    val scale = minOf(availableWidth/900,availableHeight/designHeight)
    val rtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
    val left = (availableWidth-900*scale)/2 + if (strip && rtl) gap else 0f
    val top = (availableHeight-designHeight*scale)/2 + if (strip) 0f else gap
    slots(spec,designHeight).forEachIndexed { index,slot ->
        val id = slot.chart.optString("visualization")
        if ((id != CART && !id.autoMarket()) || CatalogPermissions.current.locked(id)) return@forEachIndexed
        val items = if (id == CART) slot.chart.cartItems() else widgetDiscovery(context,widget,id)
        val bounds = slot.bounds
        val layout = WhalePanelLayout.from(slot.placement,bounds.width(),bounds.height())
        for ((i,item) in items.withIndex()) {
            if ((id == CART && !item.cartValid()) || item.walletAssetMint() == USDC_MINT) continue
            val box = if (id.autoMarket()) discoveryRect(layout,bounds.width(),bounds.height(),i) else cartRect(layout,bounds.width(),bounds.height(),i)
            box.offset(bounds.left,bounds.top)
            val button = RemoteViews(context.packageName,R.layout.cart_product)
            button.setViewPadding(R.id.product_wrapper,
                (left+box.left*scale).roundToInt(), (top+box.top*scale).roundToInt(),
                (width-left-box.right*scale).roundToInt(), (height-top-box.bottom*scale).roundToInt())
            val uri = Uri.Builder().scheme("plotrelay").authority(if (id == CART) "cart" else "token")
                .appendPath(widget.toString()).appendPath(index.toString()).appendPath(i.toString())
                .appendPath(item.walletAssetMint()!!).appendPath(if (id == CART) item.getString("budgetUsdc") else id).build()
            val intent = Intent(context,MainActivity::class.java).setData(uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            button.setContentDescription(R.id.product_button,item.optString("symbol") + if (id == CART) " · "+item.getString("budgetUsdc")+" USDC" else "")
            button.setOnClickPendingIntent(R.id.product_button,PendingIntent.getActivity(context,widget,intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            addView(R.id.widget_products,button)
        }
    }
}

// Resolve the saved item again so stale shortcuts cannot change the token or budget.
internal fun cartFromWidget(context: Context, uri: Uri): JSONObject? {
    val p = uri.pathSegments
    if (p.size != 5) return null
    val widget = p[0].toIntOrNull() ?: return null
    if (widget !in WidgetPanels.ids(context)) return null
    val raw = WidgetPanels.preferences(context,widget).getString("panel_spec",null) ?: return null
    return runCatching {
        val chart = slots(JSONObject(raw),900)[p[1].toInt()].chart
        val id = chart.optString("visualization")
        require(!CatalogPermissions.current.locked(id))
        if (uri.host == "token") {
            require(id.autoMarket() && id == p[4])
            return@runCatching widgetDiscovery(context,widget,id)[p[2].toInt()].takeIf {
                it.walletAssetMint() == p[3] && p[3] != USDC_MINT
            }
        }
        require(id == CART)
        chart.cartItems()[p[2].toInt()].takeIf {
            it.cartValid() && it.walletAssetMint() == p[3] && it.getString("budgetUsdc") == p[4]
        }
    }.getOrNull()
}

private fun widgetDiscovery(context: Context, widget: Int, id: String): List<JSONObject> = runCatching {
    val prefs = WidgetPanels.preferences(context,widget)
    JSONObject(prefs.getString("panel_market_data",null) ?: "{}").optJSONObject("walletSources")
        ?.optJSONObject("market/rive-v1/$id")?.discoveryProducts().orEmpty()
}.getOrDefault(emptyList())
