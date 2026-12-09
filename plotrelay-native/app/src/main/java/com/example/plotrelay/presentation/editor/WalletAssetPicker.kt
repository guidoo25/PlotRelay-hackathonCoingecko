package com.example.plotrelay

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    remove("visualization")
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
    AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(label) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    item { Text(address.take(6) + "…" + address.takeLast(6)) }
                    if (assets.isEmpty()) item { Text(tr(R.string.wallet_empty)) }
                    items(assets) { asset ->
                        TextButton(
                                onClick = { select(asset) },
                                modifier = Modifier.fillMaxWidth()
                        ) {
                            WalletTokenIcon(data, asset)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                    asset.optString("symbol") + " · " + asset.optString("name"),
                                    Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = dismiss) { Text(tr(R.string.close)) } },
    )
}
