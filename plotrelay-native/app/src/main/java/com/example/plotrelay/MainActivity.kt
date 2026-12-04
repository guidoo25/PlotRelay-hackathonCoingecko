package com.example.plotrelay

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.funkatronics.encoders.Base58
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import com.solana.mobilewalletadapter.clientlib.ConnectionIdentity
import com.solana.mobilewalletadapter.clientlib.MobileWalletAdapter
import com.solana.mobilewalletadapter.clientlib.TransactionResult
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val bloc: PanelBloc by viewModels()
    private val languageBloc: LanguageBloc by viewModels()
    private val wallet =
        MobileWalletAdapter(
            connectionIdentity =
                ConnectionIdentity(
                    identityUri = Uri.parse("https://plotrelay.app"),
                    iconUri = Uri.parse("favicon.ico"),
                    identityName = "PlotRelay",
                )
        )
    private lateinit var sender: ActivityResultSender

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sender = ActivityResultSender(this)
        setContent { LanguageProvider(languageBloc) { PlotRelayApp(bloc, ::connect) } }
        openLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openLink(intent)
    }

    private fun openLink(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "plotrelay" && uri.host == "panel")
            uri.lastPathSegment?.let { bloc.dispatch(PanelEvent.Open(it)) }
    }

    private fun connect() {
        bloc.task {
            var session: JSONObject? = null
            val result =
                wallet.transact(sender) { auth ->
                    val account = auth.accounts.first().publicKey
                    val challenge =
                        bloc.repository.request(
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
                    session =
                        bloc.repository.request(
                            "auth/verify",
                            "POST",
                            JSONObject()
                                .put("challengeId", challenge.getString("challengeId"))
                                .put("signature", Base64.encodeToString(signature, Base64.NO_WRAP)),
                        ) as JSONObject
                }
            when (result) {
                is TransactionResult.Success -> bloc.authenticated(checkNotNull(session))
                is TransactionResult.NoWalletFound ->
                    error(Intl.text(applicationContext,R.string.wallet_missing))
                is TransactionResult.Failure -> throw result.e
            }
        }
    }
}
