package com.example.plotrelay

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ShellHeader(
    state: PanelState,
    onBack: () -> Unit,
    onAgent: () -> Unit,
    onSearch: () -> Unit,
    onWallet: () -> Unit,
    onSettings: () -> Unit,
    onAlertSettings: () -> Unit = {},
) {
    val section = if (state.route == "user") "profile" else state.route
    val darkHeader = state.route in listOf("profile", "user", "saved", "detail")
    val background by animateColorAsState(
        targetValue = when {
            darkHeader -> Color(0xFF0A0B0F)
            section == "explore" -> lerp(Color(0xFF037EF3), Color(0xFF0D0F1C), .58f)
            else -> Ink
        },
        animationSpec = tween(280),
        label = "section color",
    )
    Surface(
        color = background,
        contentColor = Color.White,
        shape = RoundedCornerShape(
            bottomStart = if (darkHeader) 0.dp else 20.dp,
            bottomEnd = if (darkHeader) 0.dp else 20.dp,
        ),
    ) {
        Crossfade(state.route, animationSpec = tween(220), label = "section header") { route ->
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (route in listOf("editor", "detail", "comments", "user", "wallet", "alerts", "alert-settings")) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr(R.string.back))
                    }
                } else if (route == "home") {
                    Image(painterResource(R.drawable.plotrelay_logo), null, Modifier.size(29.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    when (route) {
                        "home" -> "PlotRelay"
                        "saved" -> tr(R.string.saved)
                        "explore" -> tr(R.string.community)
                        "profile" -> tr(R.string.my_profile)
                        "wallet" -> tr(R.string.my_wallet)
                        "alerts" -> tr(R.string.alerts_title)
                        "alert-settings" -> tr(R.string.my_alerts)
                        "user" -> state.viewedProfile?.optString("name").orEmpty().ifBlank { tr(R.string.my_profile) }
                        "editor" -> tr(if (state.selected != null) R.string.reuse_panel else R.string.create_panel)
                        "comments" -> tr(R.string.comments)
                        else -> tr(R.string.panel)
                    },
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                when (route) {
                    "home" -> {
                        IconButton(onClick = onAgent) {
                            Icon(Icons.Outlined.AutoAwesome, tr(R.string.agent), tint = Lime)
                        }
                        IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, tr(R.string.search)) }
                        IconButton(onClick = onWallet) {
                            Icon(Icons.Outlined.AccountBalanceWallet, tr(R.string.wallet))
                        }
                    }
                    "editor" -> {
                        IconButton(onClick = onAgent) {
                            Icon(Icons.Outlined.AutoAwesome, tr(R.string.agent), tint = Lime)
                        }
                        LanguagePicker(compact = true, contentColor = Color.White)
                    }
                    "alerts" -> IconButton(onClick = onAlertSettings) {
                        Icon(Icons.Outlined.Settings, tr(R.string.my_alerts))
                    }
                    "alert-settings" -> Unit
                    else -> IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Settings, tr(R.string.settings))
                    }
                }
            }
        }
    }
}
