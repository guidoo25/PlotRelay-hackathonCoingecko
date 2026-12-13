package com.example.plotrelay

import android.app.Application
import android.util.Base64
import androidx.activity.ComponentActivity
import com.funkatronics.encoders.Base58
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectPresenter
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.WalletAvailability
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import org.json.JSONObject

internal class WalletAuthenticator(application: Application) {
    val dialogs = SeekerConnectDialogState()
    private val wallet = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("PlotRelay", "https://plotrelay.593ec.net", "media/plotrelay.png"),
            chain = "solana:mainnet",
        ),
        MwaSeekerLink(application),
        // The SDK dialog copy always names Seeker Wallet, including on Phantom.
        presenter = object : SeekerConnectPresenter {
            override fun interactionStarted(cancel: () -> Unit): () -> Unit =
                if (hasCertifiedWallet) dialogs.interactionStarted(cancel) else ({})

            override fun interactionFailed(error: SeekerConnectException) {
                if (hasCertifiedWallet) dialogs.interactionFailed(error)
            }
        },
    )

    val hasCertifiedWallet: Boolean get() = wallet.walletAvailability() == WalletAvailability.CERTIFIED

    suspend fun disconnect() = wallet.disconnect()

    suspend fun authenticate(host: ComponentActivity, repository: PanelRepository): JSONObject {
        if (wallet.walletAvailability() == WalletAvailability.NONE) {
            error(Intl.text(host, R.string.wallet_missing))
        }
        // A new login can follow logout or an account switch.
        wallet.disconnect()
        val proof = wallet.transact(host) { auth ->
            val address = auth.accounts.first().address
            val challenge = repository.request(
                "auth/challenge",
                "POST",
                JSONObject().put("wallet", address),
            ) as JSONObject
            val message = challenge.getString("message").encodeToByteArray()
            val signed = signMessages(listOf(address), listOf(message)).singleOrNull()
            val signature = signed?.let { walletLoginSignature(message, it) }
                ?: error(Intl.text(host, R.string.wallet_invalid_signature))
            JSONObject()
                .put("challengeId", challenge.getString("challengeId"))
                .put("signature", Base64.encodeToString(signature, Base64.NO_WRAP))
        }
        if (repository.isGuest) {
            repository.deviceSecret?.takeIf { it.length >= 32 }?.let {
                proof.put("deviceSecret", it)
            }
        }
        return repository.request("auth/verify", "POST", proof) as JSONObject
    }

    suspend fun buyCatalogPass(host: ComponentActivity, access: CatalogAccess, quote: JSONObject) {
        val bytes = checkedPassTransaction(quote, access)
        wallet.transact(host) { auth ->
            require(auth.accounts.first().address == access.wallet)
            signAndSendTransactions(listOf(bytes)).single()
        }
    }

    suspend fun signAndSendSwap(
        host: ComponentActivity,
        repository: PanelRepository,
        quoteResponse: JSONObject,
    ): String = wallet.transact(host) { auth ->
        val swapBody = JSONObject()
            .put("userPublicKey", auth.accounts.first().address)
            .put("quoteResponse", quoteResponse)
        val swapResponse = repository.request("market/jupiter/swap", "POST", swapBody) as JSONObject
        val txBytes = Base64.decode(swapResponse.getString("swapTransaction"), Base64.DEFAULT)
        Base58.encodeToString(signAndSendTransactions(listOf(txBytes)).single())
    }
}

// Check the complete single-instruction legacy message before asking the connected wallet to sign.
internal fun checkedPassTransaction(quote: JSONObject, access: CatalogAccess): ByteArray {
    require(!access.owned && access.lamports > 0 && access.wallet.isNotBlank())
    require(quote.getLong("priceLamports") == access.lamports && quote.getString("wallet") == access.wallet &&
        quote.getString("recipient") == access.recipient)
    val bytes = Base64.decode(quote.getString("transaction"), Base64.DEFAULT)
    require(bytes.size == 248 && bytes[0] == 1.toByte() && bytes.copyOfRange(1,65).all { it == 0.toByte() })
    require(bytes.copyOfRange(65,69).contentEquals(byteArrayOf(1,0,2,4)))
    require(Base58.encodeToString(bytes.copyOfRange(69,101)) == access.wallet)
    require(Base58.encodeToString(bytes.copyOfRange(101,133)) == access.recipient)
    require(bytes.copyOfRange(165,197).all { it == 0.toByte() })
    require(bytes.copyOfRange(229,240).contentEquals(byteArrayOf(1,3,3,0,1,2,12,2,0,0,0)))
    require(java.nio.ByteBuffer.wrap(bytes,240,8).order(java.nio.ByteOrder.LITTLE_ENDIAN).long == access.lamports)
    return bytes
}
