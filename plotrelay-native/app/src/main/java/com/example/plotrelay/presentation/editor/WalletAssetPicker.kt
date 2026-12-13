package com.example.plotrelay

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

internal fun JSONObject.walletAssetMint(): String? {
    val mint =
            if (optString("token_type") == "native") "So11111111111111111111111111111111111111112"
            else optString("mint").takeIf(::isValidSolanaAddress) ?: optString("address")
    return mint.takeIf { it.matches(Regex("[1-9A-HJ-NP-Za-km-z]{32,44}")) }
}

internal const val DIP = "dyn-buy-the-dip-v1"
internal const val WHAT_IF = "dyn-what-if-v1"

internal fun String.tokenLimit(): Int = when {
    this == WHAT_IF || this == "dyn-market-heartbeat-v1" || this == "dyn-news-demo-v1" || this == "news-flash-v1" || this == SEEKER_CONCH -> 1
    isDynamicRive() || usesWhaleLayout() || this == "whale-share-v1" || this == "mirror-aquarium-v1" -> 6
    this == ORDER_FLOW_GRID || this == CART -> 6
    this == "orbit-assets-v1" -> 3
    this == "orbit-radar-v1" || this == "portfolio-honeycomb-v2" -> 5
    this == "wallet-clock-v1" || this == PORTFOLIO_ARRIVALS || this == DEPTH_COCKPIT_PANEL -> 4
    this in portfolioRiveScenes -> 12
    this in walletRichScenes && this !in setOf(PORTFOLIO_GAP_BUILDER, PEG_PARITY, PEG_CALIPER, SEEKER_REACTOR) -> 12
    else -> 0
}

// A data endpoint may accept a wallet as a convenient watchlist without needing balances.
internal fun String.holdingsFilter() = this in portfolioRiveScenes || this in positionScenes
internal fun String.rwaSelector() = extendedRiveScenes[this]?.kind == ExtendedRiveKind.RWA_VAULT_INSPECTION
internal const val HARBOR = "dyn-whale-harbor-v1"
internal const val BAKERY = "dyn-market-bakery-v1"
internal fun String.autoMarket() = this == HARBOR || this == BAKERY
internal fun String.discoveryOnly() = autoMarket() || this == RWA_SPREAD || extendedRiveScenes[this]?.kind in setOf(
    ExtendedRiveKind.HOT_POOLS, ExtendedRiveKind.LAUNCHYARD_SNAPSHOT,
    ExtendedRiveKind.DEPARTURE_BOARD_SNAPSHOT, ExtendedRiveKind.SECTOR_RACE,
) && this != SEEKER_CONCH

internal fun String.acceptsAsset() = !holdingsFilter() && !rwaSelector() && !discoveryOnly() &&
    (tokenLimit() > 0 || this == "balance-v1" || this == "classic" || isBlank() ||
        extendedRiveScenes[this]?.kind == ExtendedRiveKind.TOKEN_PULSE && !startsWith("buy-"))

internal fun String.shortMint() = if (length < 12) this else take(5) + "…" + takeLast(5)
internal fun JSONObject.baseMint() = optJSONObject("relationships")?.optJSONObject("base_token")
    ?.optJSONObject("data")?.optString("id")?.takeIf { it.startsWith("solana_") }
    ?.removePrefix("solana_")?.takeIf(::isValidSolanaAddress)

internal fun JSONObject.resetSelection() {
    for (key in listOf("customTokens", "tokenMint", "tokenSymbol", "entryPriceUsd", "createdAtMs")) remove(key)
}

internal fun JSONObject.useSearchResult(result: JSONObject) {
    val attrs = result.getJSONObject("attributes")
    val mint = result.baseMint()
    if (!optString("visualization").acceptsAsset() && !optString("visualization").rwaSelector()) return
    if (mint == null) {
        useMarketPool(attrs.getString("address"))
        return
    }
    useWalletAsset(JSONObject().put("address", mint)
        .put("symbol", attrs.optString("name").substringBefore("/").trim())
        .put("price_usd", attrs.opt("base_token_price_usd")))
    if (result.optString("type") != "token") put("pool", attrs.getString("address"))
}

internal fun JSONObject.useWalletAsset(asset: JSONObject) {
    val mint = asset.walletAssetMint() ?: return
    resetSelection()
    put("pool", mint)
    put("tokenMint", mint)
    put("tokenSymbol", asset.optString("symbol").take(24))
    put("metric", "base_token_price_usd")
    val price = asset.optDouble("price_usd", 0.0)
    if (!optString("visualization").isPriceTarget() && price.isFinite() && price > 0.0) {
        put("entryPriceUsd", price)
        put("createdAtMs", System.currentTimeMillis())
    }
    val id = optString("visualization")
    if (id.tokenLimit() > 0) {
        put("customTokens", org.json.JSONArray().put(JSONObject().put("mint", mint)
            .put("symbol", optString("tokenSymbol"))))
    }
    if (id == "balance-v1") put("metric", "transactions.h24")
}

internal fun JSONObject.useMarketPool(address: String) {
    resetSelection()
    put("pool", address)
}

internal fun JSONObject.useWalletPortfolio(address: String?) {
    if (!address.isNullOrBlank()) put("portfolioWallet", address)
}

internal fun JSONObject.selectVisualization(id: String, walletAddress: String?) {
    if (!id.availableOnDevice()) return
    if (id.isPriceTarget() && !optString("visualization").isPriceTarget()) {
        remove("entryPriceUsd")
        remove("createdAtMs")
    }
    val previous = optString("visualization")
    if (previous != id && (previous == CART || id == CART || id == DIP)) resetSelection()
    if (previous != id && (id.discoveryOnly() || id.rwaSelector() && !previous.rwaSelector() ||
            id.holdingsFilter() && !previous.holdingsFilter() ||
            id.acceptsWalletSource() && id.tokenLimit() == 0 && !id.acceptsAsset() && !id.rwaSelector())) {
        resetSelection()
    }
    put("visualization", id)
    if (id == DIP || id == WHAT_IF || id == CART || id.discoveryOnly() || id.rwaSelector()) remove("portfolioWallet")
    else if (id.acceptsWalletSource()) useWalletPortfolio(walletAddress)
    if (id == "balance-v1" || id == "prism-yield-v1") put("metric", "transactions.h24")
    val mint = optString("tokenMint")
    val limit = id.tokenLimit()
    val selected = optJSONArray("customTokens")?.objects().orEmpty()
    if (limit > 0 && selected.size > limit && (!id.isDynamicRive() || id == WHAT_IF)) {
        put("customTokens", org.json.JSONArray(selected.take(limit)))
    }
    if (id.tokenLimit() > 0 && isValidSolanaAddress(mint) && !has("customTokens")) {
        put("customTokens", org.json.JSONArray().put(JSONObject().put("mint", mint)
            .put("symbol", optString("tokenSymbol"))))
    }
}

@Composable
internal fun WalletAssetPicker(
        wallet: JSONObject,
        data: WalletSessionData,
        dismiss: () -> Unit,
        select: (JSONObject) -> Unit
) {
    val assets =
            remember(wallet) {
                wallet.optJSONArray("balances")
                        ?.objects()
                        .orEmpty()
                        .filter { it.walletAssetMint() != null }
                        .sortedByDescending { it.optDouble("value_usd", 0.0) }
            }
    val address = wallet.optString("wallet_address")
    val label = tr(R.string.wallet_choose_asset)
    var query by remember { mutableStateOf("") }
    val filtered =
            remember(assets, query) {
                val needle = query.trim().lowercase()
                if (needle.isEmpty()) assets
                else
                        assets.filter { asset ->
                            asset.optString("symbol").lowercase().contains(needle) ||
                                    asset.optString("name").lowercase().contains(needle) ||
                                    asset.walletAssetMint().orEmpty().lowercase().contains(needle)
                        }
            }
    BlackDialog(
            onDismissRequest = dismiss,
            title = label,
            subtitle = address.take(6) + "…" + address.takeLast(6),
    ) {
        BlackModalCard {
            OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(60) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(tr(R.string.search_pool), fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, tint = BlackMuted) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Outlined.Close, tr(R.string.close), tint = BlackMuted)
                            }
                        }
                    },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    colors = blackTextFieldColors(),
            )
            LazyColumn(
                Modifier.heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (filtered.isEmpty()) {
                    item { Text(tr(R.string.wallet_empty), color = BlackMuted, fontSize = 13.sp) }
                }
                items(filtered) { asset ->
                    Surface(
                        onClick = { select(asset) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        color = BlackButtonBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BlackBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WalletTokenIcon(data, asset)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                asset.optString("symbol") + " · " + asset.optString("name") + "\n" + asset.walletAssetMint().orEmpty().shortMint(),
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        BlackSecondaryButton(text = tr(R.string.close), onClick = dismiss)
    }
}
