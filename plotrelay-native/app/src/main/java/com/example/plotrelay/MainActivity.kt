package com.example.plotrelay

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender

class MainActivity : ComponentActivity() {
    private val bloc: PanelBloc by viewModels()
    private val languageBloc: LanguageBloc by viewModels()
    private val authenticator = WalletAuthenticator()
    private lateinit var sender: ActivityResultSender
    private var showBackgroundPermissionDialog by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sender = ActivityResultSender(this)
        setContent {
            LanguageProvider(languageBloc) {
                PlotRelayApp(bloc, ::connect)
                if (showBackgroundPermissionDialog) {
                    AlertDialog(
                        onDismissRequest = { dismissBackgroundPermissionPrompt() },
                        title = { Text(stringResource(R.string.widget_bg_permission_title)) },
                        text = { Text(stringResource(R.string.widget_bg_permission_body)) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    dismissBackgroundPermissionPrompt()
                                    openBatteryOptimizationSettings()
                                }
                            ) {
                                Text(stringResource(R.string.widget_bg_permission_allow))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { dismissBackgroundPermissionPrompt() }) {
                                Text(stringResource(R.string.widget_bg_permission_later))
                            }
                        },
                    )
                }
            }
        }
        openLink(intent)
        requestBatteryOptimizationIfNeeded()
        if (WidgetPanels.ids(this).isNotEmpty()) {
            PlotRelayWidgetProvider.refresh(this, AppWidgetManager.INVALID_APPWIDGET_ID)
        }
    }

    private fun requestBatteryOptimizationIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val prefs = getSharedPreferences("plotrelay_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("battery_opt_prompted", false)) return
        val powerManager = getSystemService(PowerManager::class.java) ?: return
        if (powerManager.isIgnoringBatteryOptimizations(packageName)) {
            prefs.edit().putBoolean("battery_opt_prompted", true).apply()
            return
        }
        showBackgroundPermissionDialog = true
    }

    private fun dismissBackgroundPermissionPrompt() {
        showBackgroundPermissionDialog = false
        getSharedPreferences("plotrelay_prefs", MODE_PRIVATE)
            .edit()
            .putBoolean("battery_opt_prompted", true)
            .apply()
    }

    private fun openBatteryOptimizationSettings() {
        val requestIntent =
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName"),
            )
        runCatching { startActivity(requestIntent) }.onFailure {
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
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
