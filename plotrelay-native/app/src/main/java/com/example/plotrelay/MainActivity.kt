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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
                    BatteryOptimizationModal(
                        onAllow = {
                            dismissBackgroundPermissionPrompt()
                            openBatteryOptimizationSettings()
                        },
                        onLater = { dismissBackgroundPermissionPrompt() },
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

@Composable
private fun BatteryOptimizationModal(
    onAllow: () -> Unit,
    onLater: () -> Unit,
) {
    Dialog(
        onDismissRequest = onLater,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFFFCFCFF),
            shadowElevation = 18.dp,
            border = BorderStroke(1.dp, Color(0xFFE6E8F0)),
        ) {
            Column {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .background(Color(0xFF252630))
                            .padding(horizontal = 22.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF7552CC).copy(alpha = 0.24f),
                        border = BorderStroke(1.dp, Color(0xFFB8FF8D).copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bolt,
                                contentDescription = null,
                                tint = Color(0xFFB8FF8D),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = tr(R.string.widget_bg_permission_badge),
                                color = Color(0xFFB8FF8D),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(46.dp),
                            shape = RoundedCornerShape(15.dp),
                            color = Color(0xFF7552CC),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Widgets,
                                    contentDescription = null,
                                    tint = Color(0xFFB8FF8D),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Text(
                            text = tr(R.string.widget_bg_permission_title),
                            color = Color.White,
                            fontSize = 19.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Text(
                        text = tr(R.string.widget_bg_permission_body),
                        color = Color(0xFF474A59),
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onLater,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color(0xFFD9DCE6)),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = tr(R.string.widget_bg_permission_later),
                                color = Color(0xFF252630),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Button(
                            onClick = onAllow,
                            modifier = Modifier.weight(1f),
                            shape = CircleShape,
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF7552CC),
                                    contentColor = Color.White,
                                ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = tr(R.string.widget_bg_permission_allow),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
