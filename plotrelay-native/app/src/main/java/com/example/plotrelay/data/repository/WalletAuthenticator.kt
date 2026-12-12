package com.example.plotrelay

import android.net.Uri
import android.content.Context
import android.util.Base64
import com.funkatronics.encoders.Base58
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import com.solana.mobilewalletadapter.clientlib.ConnectionIdentity
import com.solana.mobilewalletadapter.clientlib.MobileWalletAdapter
import com.solana.mobilewalletadapter.clientlib.Solana
import com.solana.mobilewalletadapter.clientlib.TransactionResult
import org.json.JSONObject

internal class WalletAuthenticator {
    private val wallet =
        MobileWalletAdapter(
            connectionIdentity =
                ConnectionIdentity(
                    identityUri = Uri.parse("https://plotrelay.app"),
                    iconUri = Uri.parse("favicon.ico"),
                    identityName = "PlotRelay",
                )
        ).apply {
            blockchain = Solana.Mainnet
        }
    suspend fun authenticate(
        context: Context,
        sender: ActivityResultSender,
        repository: PanelRepository,
    ): JSONObject {
        var session: JSONObject? = null
        val result =
            wallet.transact(sender) { auth ->
                val account = auth.accounts.first().publicKey
                val challenge =
                    repository.request(
                        "auth/challenge",
                        "POST",
                        JSONObject().put("wallet", Base58.encodeToString(account)),
                    ) as JSONObject
                val signed =
                    signMessagesDetached(
                        arrayOf(challenge.getString("message").toByteArray()),
                        arrayOf(account),
                    )
                val signature = signed.messages.first().signatures.first()
                val verifyBody =
                    JSONObject()
                        .put("challengeId", challenge.getString("challengeId"))
                        .put("signature", Base64.encodeToString(signature, Base64.NO_WRAP))
                if (repository.isGuest) {
                    repository.deviceSecret?.takeIf { it.length >= 32 }?.let {
                        verifyBody.put("deviceSecret", it)
                    }
                }
                session = repository.request("auth/verify", "POST", verifyBody) as JSONObject
            }
        return when (result) {
            is TransactionResult.Success -> checkNotNull(session)
            is TransactionResult.NoWalletFound ->
                error(Intl.text(context, R.string.wallet_missing))
            is TransactionResult.Failure -> throw result.e
        }
    }

    suspend fun signAndSendSwap(
        context: Context,
        sender: ActivityResultSender,
        repository: PanelRepository,
        quoteResponse: JSONObject,
    ): String {
        var signature: String? = null
        val result =
            wallet.transact(sender) { auth ->
                val account = auth.accounts.first().publicKey
                val userPublicKey = Base58.encodeToString(account)
                val swapBody =
                    JSONObject()
                        .put("userPublicKey", userPublicKey)
                        .put("quoteResponse", quoteResponse)
                val swapResponse =
                    repository.request("market/jupiter/swap", "POST", swapBody) as JSONObject
                val txBytes = Base64.decode(swapResponse.getString("swapTransaction"), Base64.DEFAULT)
                val sent = signAndSendTransactions(arrayOf(txBytes))
                signature = Base58.encodeToString(sent.signatures.first())
            }
        return when (result) {
            is TransactionResult.Success -> checkNotNull(signature)
            is TransactionResult.NoWalletFound ->
                error(Intl.text(context, R.string.wallet_missing))
            is TransactionResult.Failure -> throw result.e
        }
    }
}
