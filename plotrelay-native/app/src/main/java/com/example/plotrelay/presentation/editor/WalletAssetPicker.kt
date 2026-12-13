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
            else optString("address")
    return mint.takeIf { it.matches(Regex("[1-9A-HJ-NP-Za-km-z]{32,44}")) }
}

internal fun JSONObject.useWalletAsset(asset: JSONObject) {
    val mint = asset.walletAssetMint() ?: return
    put("pool", mint)
    put("tokenMint", mint)
    put("tokenSymbol", asset.optString("symbol").take(24))
    put("metric", "base_token_price_usd")
    val price = asset.optDouble("price_usd", 0.0)
    if (price.isFinite() && price > 0.0) {
        put("entryPriceUsd", price)
        put("createdAtMs", System.currentTimeMillis())
    }
    if (optString("visualization").acceptsWalletSource()) {
        remove("visualization")
    }
    remove("portfolioWallet")
}

internal fun JSONObject.useMarketPool(address: String) {
    put("pool", address)
    remove("tokenMint")
    remove("tokenSymbol")
}

internal fun JSONObject.useWalletPortfolio(address: String?) {
    if (!address.isNullOrBlank()) put("portfolioWallet", address)
}

internal fun JSONObject.selectVisualization(id: String, walletAddress: String?) {
    if (!id.availableOnDevice()) return
    put("visualization", id)
    if (id.acceptsWalletSource()) useWalletPortfolio(walletAddress)
    if (id == "balance-v1" || id == "prism-yield-v1") put("metric", "transactions.h24")
    if (id == "prism-yield-v1") {
        put("stakingProgress", 64)
        put("stakingDays", 21)
        put("stakingRewardsSol", 0.84)
        put("isUnstaking", false)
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
                                asset.optString("symbol") + " · " + asset.optString("name"),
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
