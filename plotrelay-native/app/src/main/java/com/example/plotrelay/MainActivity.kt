package com.example.plotrelay

import androidx.lifecycle.repeatOnLifecycle
import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

internal val LocalWallet = staticCompositionLocalOf<WalletAuthenticator?> { null }

class MainActivity : ComponentActivity() {
    private val bloc: PanelBloc by viewModels()
    private val languageBloc: LanguageBloc by viewModels()
    private var showBackgroundPermissionDialog by mutableStateOf(false)
    private var cartProduct by mutableStateOf<org.json.JSONObject?>(null)
    private var announcement by mutableStateOf<Announcement?>(null)
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CatalogPermissions.initialize(this)
        announcement = savedInstanceState?.getString("notice")?.let { Announcement.decode(it) }
        setContent {
            androidx.compose.runtime.LaunchedEffect(bloc) {
                lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                    while (true) {
                        CatalogPermissions.refresh(this@MainActivity, bloc.repository)
                        kotlinx.coroutines.delay(10 * 60_000L)
                    }
                }
            }
            CompositionLocalProvider(LocalWallet provides bloc.authenticator) {
                LanguageProvider(languageBloc) {
                    PlotRelayApp(bloc, ::connect)
                    SeekerConnectDialogs(bloc.authenticator.dialogs)
                    val notice = announcement
                    val product = cartProduct
                    if (product != null) {
                        androidx.compose.runtime.key(product) {
                            TradePreviewSheet(bloc.repository,product,initialAmount = product.optString("budgetUsdc","")) {
                                cartProduct = null
                            }
                        }
                    } else if (notice != null) {
                        AnnouncementDialog(notice) { announcement = null }
                    } else if (showBackgroundPermissionDialog) {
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
        }
        if (savedInstanceState == null) openLink(intent)
        requestNotificationPermissionIfNeeded()
        requestBatteryOptimizationIfNeeded()
        if (WidgetPanels.ids(this).isNotEmpty()) {
            PlotRelayWidgetProvider.refresh(this, AppWidgetManager.INVALID_APPWIDGET_ID)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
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

    override fun onSaveInstanceState(outState: Bundle) {
        announcement?.let { outState.putString("notice", it.encode()) }
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openLink(intent)
    }

    private fun openLink(intent: Intent?) {
        Announcement.take(this, intent)?.let {
            announcement = it
            return
        }
        val uri = intent?.data
        if (uri?.scheme == "plotrelay" && (uri.host == "cart" || uri.host == "token")) {
            cartProduct = cartFromWidget(this,uri)
            return
        }
        val panelId = when {
            uri?.scheme == "plotrelay" && uri.host == "panel" -> uri.lastPathSegment
            uri == null -> intent?.getStringExtra("panelId")?.takeIf {
                runCatching { java.util.UUID.fromString(it) }.isSuccess
            }
            else -> null
        }
        panelId?.let { announcement = null; bloc.dispatch(PanelEvent.Open(it)) }
    }

    private fun connect() {
        bloc.task {
            bloc.authenticated(bloc.authenticator.authenticate(this@MainActivity, bloc.repository))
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = RoundedCornerShape(26.dp),
            color = BlackSheetBg,
            shadowElevation = 18.dp,
            border = BorderStroke(1.dp, BlackBorder),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = BlackCardBg,
                    border = BorderStroke(1.dp, BlackBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bolt,
                            contentDescription = null,
                            tint = Lime,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = tr(R.string.widget_bg_permission_badge),
                            color = Lime,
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
                        shape = RoundedCornerShape(14.dp),
                        color = BlackCardBg,
                        border = BorderStroke(1.dp, BlackBorder),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Widgets,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Text(
                        text = tr(R.string.widget_bg_permission_title),
                        color = Color.White,
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                BlackModalCard {
                    Text(
                        text = tr(R.string.widget_bg_permission_body),
                        color = BlackMuted,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BlackRobustButton(
                        text = tr(R.string.widget_bg_permission_allow),
                        icon = Icons.Outlined.Bolt,
                        containerColor = Color.White,
                        contentColor = Ink,
                        onClick = onAllow,
                    )
                    BlackSecondaryButton(
                        text = tr(R.string.widget_bg_permission_later),
                        onClick = onLater,
                    )
                }
            }
        }
    }
}
