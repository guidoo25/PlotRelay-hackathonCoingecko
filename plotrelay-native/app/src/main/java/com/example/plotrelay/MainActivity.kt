package com.example.plotrelay

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender

class MainActivity : ComponentActivity() {
    private val bloc: PanelBloc by viewModels()
    private val languageBloc: LanguageBloc by viewModels()
    private val authenticator = WalletAuthenticator()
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
            bloc.authenticated(authenticator.authenticate(applicationContext, sender, bloc.repository))
        }
    }
}
