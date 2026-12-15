package com.example.plotrelay

import androidx.compose.animation.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentChatSheet(
        bloc: PanelBloc,
        tutorialActive: Boolean = false,
        onCompleteTutorial: () -> Unit = {},
        dismiss: () -> Unit,
) {
    val chat: AgentChatBloc = viewModel()
    val state by chat.state.collectAsState()
    val panelState by bloc.state.collectAsState()
    val list = rememberLazyListState()
    val language = LocalAppLanguage.current
    val context = LocalContext.current
    val repository = remember(context) { PanelRepository(context) }

    val activeWallet =
            remember(panelState.previewWallet, panelState.profile, panelState.publicWallet) {
                panelState.previewWallet?.takeIf { it.isNotBlank() }
                        ?: panelState.profile?.optString("wallet")?.takeIf { it.isNotBlank() }
                                ?: panelState.publicWallet?.optString("wallet_address")?.takeIf {
                            it.isNotBlank()
                        }
            }

    LaunchedEffect(state.messages.size, state.busy) {
        val last = if (state.busy) state.messages.size else state.messages.lastIndex
        if (last >= 0) list.animateScrollToItem(last)
    }
    val closeSheet = {
        if (tutorialActive) onCompleteTutorial()
        dismiss()
    }
    var sheetCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var generateButtonBounds by remember { mutableStateOf<Rect?>(null) }
    val autoLabel =
            tr(
                    if (activeWallet != null) R.string.ai_generate_wallet
                    else R.string.ai_generate_market
            )
    val triggerAutoGenerate = {
        if (tutorialActive) onCompleteTutorial()
        chat.generate(MosaicPreset.AUTO, activeWallet, language.tag, autoLabel)
    }
    ModalBottomSheet(
            onDismissRequest = closeSheet,
            containerColor = Color(0xFFF6F7F9),
            dragHandle = null,
    ) {
        Box(
                Modifier.fillMaxWidth()
                        .fillMaxHeight(.87f)
                        .onGloballyPositioned { sheetCoords = it },
        ) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = Violet)
                Text(
                        tr(R.string.ai_agent),
                        Modifier.weight(1f).padding(start = 10.dp),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                )
                LanguagePicker(compact = true, contentColor = Violet)
                IconButton(onClick = closeSheet) { Icon(Icons.Outlined.Close, tr(R.string.close)) }
            }
            if (state.messages.isEmpty() && !state.busy)
                    Column(
                            Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                                tr(R.string.chat_title),
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold
                        )
                        Text(
                                tr(R.string.ai_choose_preset),
                                Modifier.padding(vertical = 12.dp),
                                color = Color.Gray,
                        )
                    }
            else
                    LazyColumn(
                            Modifier.weight(1f),
                            state = list,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(vertical = 20.dp),
                    ) {
                        items(state.messages) { message ->
                            if (message.prompt != null)
                                    Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                    ) {
                                        Surface(
                                                shape = RoundedCornerShape(22.dp),
                                                color = Color(0xFFECE3FB),
                                                modifier = Modifier.widthIn(max = 300.dp),
                                        ) {
                                            Text(
                                                    message.prompt,
                                                    Modifier.padding(14.dp),
                                                    fontSize = 14.sp
                                            )
                                        }
                                    }
                            else
                                    message.draft?.let { draft ->
                                        val spec = draft.getJSONObject("spec")
                                        val layout = remember(spec) { PanelRepository.layout(spec) }
                                        val mosaicHeight =
                                                remember(layout) {
                                                    (PlotRelayMosaicRenderer.blockBottoms(layout)
                                                                    .lastOrNull()
                                                                    ?: 276).coerceAtLeast(245)
                                                }
                                        Surface(
                                                shape = RoundedCornerShape(20.dp),
                                                color = Color.White
                                        ) {
                                            Column(
                                                    Modifier.padding(16.dp),
                                                    verticalArrangement =
                                                            Arrangement.spacedBy(10.dp),
                                            ) {
                                                Text(
                                                        tr(R.string.chat_draft_ready),
                                                        fontWeight = FontWeight.Bold,
                                                )
                                                Text(
                                                        draft.optString("title"),
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                )
                                                draft.optString("summary")
                                                        .takeIf { it.isNotBlank() }
                                                        ?.let { summary ->
                                                            Text(
                                                                    summary,
                                                                    fontSize = 12.sp,
                                                                    color = Color(0xFF5A5E6B)
                                                            )
                                                        }
                                                Box(
                                                        Modifier.fillMaxWidth()
                                                                .aspectRatio(
                                                                        PlotRelayMosaicRenderer
                                                                                .MOSAIC_WIDTH
                                                                                .toFloat() /
                                                                                mosaicHeight
                                                                )
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .background(Color(0xFF14161D))
                                                ) {
                                                    Board(
                                                            spec = spec,
                                                            repository = repository,
                                                            modifier = Modifier.fillMaxSize(),
                                                    )
                                                }
                                                Button(
                                                        onClick = {
                                                            bloc.dispatch(
                                                                    PanelEvent.Draft(
                                                                            spec.copyJson(),
                                                                            draft.optString(
                                                                                    "title"
                                                                            ),
                                                                    )
                                                            )
                                                            bloc.dispatch(
                                                                    PanelEvent.Navigate("editor")
                                                            )
                                                            dismiss()
                                                        },
                                                        modifier = Modifier.fillMaxWidth(),
                                                ) { Text(tr(R.string.chat_open_editor)) }
                                            }
                                        }
                                    }
                        }
                        if (state.busy) {
                            item { PlotRelayLogoFillLoader() }
                        }
                    }
            state.error?.let {
                Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Button(
                    onClick = triggerAutoGenerate,
                    enabled = !state.busy,
                    modifier =
                            Modifier.fillMaxWidth().onGloballyPositioned { btnCoords ->
                                sheetCoords?.let { root ->
                                    generateButtonBounds = root.localBoundingBoxOf(btnCoords, false)
                                }
                            },
                    colors = ButtonDefaults.buttonColors(containerColor = Violet),
                    shape = CircleShape,
            ) {
                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(autoLabel)
            }
            var expanded by remember { mutableStateOf<MosaicPreset?>(null) }
            val presets =
                    listOf(
                            MosaicPreset.PNL to tr(R.string.ai_preset_pnl),
                            MosaicPreset.SCENARIOS to tr(R.string.ai_scenarios),
                            MosaicPreset.STAKING to tr(R.string.ai_preset_staking),
                            MosaicPreset.NEWS to tr(R.string.ai_preset_news),
                    )
            presets.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (preset, label) ->
                        val menu = preset == MosaicPreset.PNL || preset == MosaicPreset.SCENARIOS
                        OutlinedButton(
                                onClick = {
                                    if (menu) expanded = if (expanded == preset) null else preset
                                    else {
                                        expanded = null
                                        chat.generate(preset, activeWallet, language.tag, label)
                                    }
                                },
                                enabled =
                                        !state.busy &&
                                                (!preset.needsWallet || activeWallet != null),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Text(label, fontSize = 13.sp)
                            if (menu)
                                    Icon(
                                            if (expanded == preset) Icons.Outlined.ExpandLess
                                            else Icons.Outlined.ExpandMore,
                                            null
                                    )
                        }
                    }
                }
            }
            AnimatedVisibility(expanded != null) {
                Column {
                    if (expanded == MosaicPreset.PNL) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(7, 15).forEach { days ->
                                val label = tr(R.string.ai_preset_days, days)
                                OutlinedButton(
                                        onClick = {
                                            expanded = null
                                            chat.generate(
                                                    MosaicPreset.PNL,
                                                    activeWallet,
                                                    language.tag,
                                                    "P&L · $label",
                                                    days
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                ) { Text(label) }
                            }
                        }
                    } else if (expanded == MosaicPreset.SCENARIOS) {
                        Text(tr(R.string.ai_history_hint), fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                            MosaicPreset.WHAT_IF to "What If",
                                            MosaicPreset.DIP to "Buy the Dip",
                                            MosaicPreset.SCENARIOS to tr(R.string.ai_choose)
                                    )
                                    .forEach { (preset, label) ->
                                        TextButton(
                                                onClick = {
                                                    expanded = null
                                                    chat.generate(
                                                            preset,
                                                            activeWallet,
                                                            language.tag,
                                                            label
                                                    )
                                                },
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(0.dp)
                                        ) { Text(label, fontSize = 12.sp) }
                                    }
                        }
                    }
                }
            }
            if (activeWallet == null) {
                Text(tr(R.string.ai_preset_wallet_needed), fontSize = 11.sp, color = Color.Gray)
            }
            Text(
                    tr(R.string.ai_powered_by),
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    fontSize = 10.sp,
                    color = Color.Gray,
            )
        }
        if (tutorialActive && state.messages.isEmpty() && !state.busy && generateButtonBounds != null) {
            BlackGlassSpotlightOverlay(
                    targetBounds = generateButtonBounds!!,
                    badge = tr(R.string.tutorial_step_2_badge),
                    title = tr(R.string.tutorial_step_2_title),
                    body = tr(R.string.tutorial_step_2_body),
                    actionLabel = tr(R.string.tutorial_generate_now),
                    skipLabel = tr(R.string.tutorial_skip),
                    placeCardAbove = true,
                    modifier = Modifier.matchParentSize(),
                    onAction = triggerAutoGenerate,
                    onSkip = onCompleteTutorial,
            )
        }
        }
    }
}

@Composable
private fun PlotRelayLogoFillLoader() {
    val transition = rememberInfiniteTransition(label = "logo-fill")
    val progress by
            transition.animateFloat(
                    initialValue = 0.08f,
                    targetValue = 1.0f,
                    animationSpec =
                            infiniteRepeatable(
                                    animation = tween(durationMillis = 1500, easing = LinearEasing),
                                    repeatMode = RepeatMode.Reverse,
                            ),
                    label = "logo-fill-progress",
            )
    val grayscale = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
    Column(
            Modifier.fillMaxWidth().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            Image(
                    painter = painterResource(R.drawable.plotrelay_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = grayscale,
                    alpha = 0.25f,
                    modifier = Modifier.fillMaxSize(),
            )
            Image(
                    painter = painterResource(R.drawable.plotrelay_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier =
                            Modifier.fillMaxSize().drawWithContent {
                                val top = size.height * (1f - progress)
                                clipRect(
                                        left = 0f,
                                        top = top,
                                        right = size.width,
                                        bottom = size.height
                                ) { this@drawWithContent.drawContent() }
                            },
            )
        }
        Text(
                tr(R.string.ai_generating),
                fontSize = 13.sp,
                color = Color(0xFF5A5E6B),
                fontWeight = FontWeight.Medium,
        )
    }
}
