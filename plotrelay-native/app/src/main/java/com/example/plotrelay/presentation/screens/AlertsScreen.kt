package com.example.plotrelay

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

private val AlertTrackOn = Color(0xFF1F4E78)
private val AlertTrackOff = Color(0xFFE0E4EC)
private val AlertCardBorder = Color(0xFFE8EBF2)
private val AlertDivider = Color(0xFFF0F2F7)
private val AlertSubtitleColor = Color(0xFF5E6677)
private val AlertTitleColor = Color(0xFF141824)
private val AlertCountColor = Color(0xFF7B8394)
private val AlertChipSelectedBg = Color(0xFFDCEAFB)
private val AlertChipSelectedBorder = Color(0xFF8BBCEB)
private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

private data class AlertPrefsState(
    val general: Boolean = true,
    val priceTargets: Boolean = true,
    val newsFlash: Boolean = true,
    val tokenMoves: Boolean = true,
    val generalCount: Int = 0,
    val priceTargetsCount: Int = 0,
    val newsFlashCount: Int = 0,
    val tokenMovesCount: Int = 0,
)

private data class AlertHistoryItem(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val panelId: String?,
    val panelTitle: String?,
    val date: LocalDate?,
    val timeText: String,
)

private fun JSONObject.toAlertPrefs(): AlertPrefsState {
    val counts = optJSONObject("counts")
    return AlertPrefsState(
        general = optBoolean("general", true),
        priceTargets = optBoolean("priceTargets", true),
        newsFlash = optBoolean("newsFlash", true),
        tokenMoves = optBoolean("tokenMoves", true),
        generalCount = counts?.optInt("general", 0) ?: 0,
        priceTargetsCount = counts?.optInt("priceTargets", 0) ?: 0,
        newsFlashCount = counts?.optInt("newsFlash", 0) ?: 0,
        tokenMovesCount = counts?.optInt("tokenMoves", 0) ?: 0,
    )
}

private fun JSONObject.toAlertHistoryItem(): AlertHistoryItem {
    val rawDate = optString("createdAt")
    val zoned = runCatching {
        Instant.parse(rawDate).atZone(ZoneId.systemDefault())
    }.getOrNull()
    val panelId = optString("panelId").takeIf { it.isNotBlank() && it != "null" }
    val panelTitle = optString("panelTitle").takeIf { it.isNotBlank() && it != "null" }
    return AlertHistoryItem(
        id = optString("id"),
        type = optString("type", "general"),
        title = optString("title"),
        body = optString("body"),
        panelId = panelId,
        panelTitle = panelTitle,
        date = zoned?.toLocalDate(),
        timeText = zoned?.format(TimeFormat).orEmpty(),
    )
}

private fun matchesFilter(type: String, filter: String): Boolean =
    when (filter) {
        "" -> true
        "general" -> type !in listOf("widget_target", "widget_news", "widget_token")
        else -> type == filter
    }

@Composable
internal fun AlertsInboxScreen(
    state: PanelState,
    bloc: PanelBloc,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(!state.offlineDemo) }
    var items by remember { mutableStateOf<List<AlertHistoryItem>>(emptyList()) }
    var selectedFilter by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(state.profile?.optString("id"), state.offlineDemo) {
        if (state.offlineDemo) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        try {
            items = bloc.repository.rows("notifications/history").map { it.toAlertHistoryItem() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            onError(Intl.text(context, R.string.request_failed))
        } finally {
            loading = false
        }
    }

    val filtered = remember(items, selectedFilter, query) {
        val needle = query.trim()
        items.filter { item ->
            matchesFilter(item.type, selectedFilter) &&
                (needle.isEmpty() ||
                    item.title.contains(needle, ignoreCase = true) ||
                    item.body.contains(needle, ignoreCase = true) ||
                    item.panelTitle.orEmpty().contains(needle, ignoreCase = true))
        }
    }

    val today = remember { LocalDate.now() }
    val yesterday = remember(today) { today.minusDays(1) }
    val todayLabel = tr(R.string.alerts_group_today)
    val yesterdayLabel = tr(R.string.alerts_group_yesterday)
    val earlierLabel = tr(R.string.alerts_group_earlier)

    val grouped = remember(filtered, today, yesterday, todayLabel, yesterdayLabel, earlierLabel) {
        val buckets = linkedMapOf<String, MutableList<AlertHistoryItem>>()
        for (item in filtered) {
            val label = when (item.date) {
                today -> todayLabel
                yesterday -> yesterdayLabel
                else -> earlierLabel
            }
            buckets.getOrPut(label) { mutableListOf() }.add(item)
        }
        buckets
    }

    val filters = listOf(
        Triple("", tr(R.string.alerts_filter_all), null),
        Triple("widget_target", tr(R.string.alerts_filter_targets), Color(0xFF10B981)),
        Triple("widget_news", tr(R.string.alerts_filter_news), Color(0xFFF59E0B)),
        Triple("widget_token", tr(R.string.alerts_filter_moves), Color(0xFF6366F1)),
        Triple("general", tr(R.string.alerts_filter_general), Color(0xFF3B82F6)),
    )

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filters, key = { it.first }) { (key, label, dotColor) ->
                val selected = selectedFilter == key
                Surface(
                    onClick = { selectedFilter = key },
                    shape = CircleShape,
                    color = if (selected) AlertChipSelectedBg else Color.White,
                    border = BorderStroke(
                        1.dp,
                        if (selected) AlertChipSelectedBorder else AlertCardBorder,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (dotColor != null) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .background(dotColor, CircleShape)
                            )
                        }
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) AlertTrackOn else AlertTitleColor,
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr(R.string.alerts_search_hint), color = AlertCountColor) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = AlertCountColor) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedBorderColor = AlertTrackOn,
                unfocusedBorderColor = AlertCardBorder,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp),
        )

        if (loading) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = AlertTrackOn, strokeWidth = 2.5.dp)
            }
        } else if (filtered.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                border = BorderStroke(1.dp, AlertCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = null,
                        tint = AlertTrackOn,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        text = tr(R.string.alerts_empty),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AlertTitleColor,
                    )
                    Text(
                        text = tr(R.string.alerts_empty_hint),
                        fontSize = 13.5.sp,
                        color = AlertSubtitleColor,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                grouped.forEach { (sectionLabel, sectionItems) ->
                    item(key = "header_$sectionLabel") {
                        Text(
                            text = sectionLabel,
                            color = AlertSubtitleColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 2.dp),
                        )
                    }
                    items(sectionItems, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, AlertCardBorder),
                            shadowElevation = 0.5.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (item.panelId != null) {
                                        Modifier.clickable { bloc.dispatch(PanelEvent.Open(item.panelId)) }
                                    } else Modifier
                                ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = null,
                                    tint = AlertTrackOn,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        color = AlertTitleColor,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.body.ifBlank { item.panelTitle.orEmpty() },
                                        color = AlertSubtitleColor,
                                        fontSize = 13.5.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (item.timeText.isNotEmpty()) {
                                    Text(
                                        text = item.timeText,
                                        color = AlertCountColor,
                                        fontSize = 12.5.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AlertsSettingsScreen(
    state: PanelState,
    bloc: PanelBloc,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(!state.offlineDemo) }
    var prefs by remember { mutableStateOf(AlertPrefsState()) }
    var savingKey by remember { mutableStateOf<String?>(null) }
    val osEnabled = remember {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    LaunchedEffect(state.profile?.optString("id"), state.offlineDemo) {
        if (state.offlineDemo) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        try {
            val json = bloc.repository.json("notifications/preferences")
            prefs = json.toAlertPrefs()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            onError(Intl.text(context, R.string.request_failed))
        } finally {
            loading = false
        }
    }

    fun toggle(key: String, nextValue: Boolean) {
        if (savingKey != null) return
        val previous = prefs
        prefs = when (key) {
            "general" -> prefs.copy(general = nextValue)
            "priceTargets" -> prefs.copy(priceTargets = nextValue)
            "newsFlash" -> prefs.copy(newsFlash = nextValue)
            else -> prefs.copy(tokenMoves = nextValue)
        }
        if (state.offlineDemo) return
        scope.launch {
            savingKey = key
            try {
                val updated = bloc.repository.request(
                    "notifications/preferences",
                    "PUT",
                    JSONObject().put(key, nextValue),
                ) as? JSONObject
                if (updated != null) {
                    prefs = updated.toAlertPrefs()
                }
                if (nextValue) FcmTokenSync.registerCurrent(bloc.repository)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                prefs = previous
                onError(Intl.text(context, R.string.request_failed))
            } finally {
                savingKey = null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp)
            .padding(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = tr(R.string.alerts_subtitle),
            color = AlertSubtitleColor,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 2.dp),
        )

        if (!osEnabled) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFFFF8EB),
                border = BorderStroke(1.dp, Color(0xFFF3DFB3)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsOff,
                        contentDescription = null,
                        tint = Color(0xFF9A6700),
                    )
                    Text(
                        text = tr(R.string.alerts_os_disabled),
                        color = Color(0xFF6B4800),
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                            } else {
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                    ) {
                        Text(tr(R.string.alerts_open_settings), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (loading) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = AlertTrackOn, strokeWidth = 2.5.dp)
            }
        } else {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, AlertCardBorder),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    AlertToggleRow(
                        title = tr(R.string.alert_general_title),
                        subtitle = tr(R.string.alert_panels_count, prefs.generalCount),
                        checked = prefs.general,
                        enabled = savingKey == null,
                        onToggle = { toggle("general", it) },
                    )
                    HorizontalDivider(color = AlertDivider)
                    AlertToggleRow(
                        title = tr(R.string.alert_targets_title),
                        subtitle = tr(R.string.alert_widgets_count, prefs.priceTargetsCount),
                        checked = prefs.priceTargets,
                        enabled = savingKey == null,
                        onToggle = { toggle("priceTargets", it) },
                    )
                    HorizontalDivider(color = AlertDivider)
                    AlertToggleRow(
                        title = tr(R.string.alert_news_title),
                        subtitle = tr(R.string.alert_widgets_count, prefs.newsFlashCount),
                        checked = prefs.newsFlash,
                        enabled = savingKey == null,
                        onToggle = { toggle("newsFlash", it) },
                    )
                    HorizontalDivider(color = AlertDivider)
                    AlertToggleRow(
                        title = tr(R.string.alert_token_moves_title),
                        subtitle = tr(R.string.alert_widgets_count, prefs.tokenMovesCount),
                        checked = prefs.tokenMoves,
                        enabled = savingKey == null,
                        onToggle = { toggle("tokenMoves", it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onToggle(!checked) }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                color = AlertTitleColor,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = AlertCountColor,
                fontSize = 13.5.sp,
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AlertTrackOn,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = AlertTrackOff,
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}
