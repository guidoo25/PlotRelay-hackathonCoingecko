package com.example.plotrelay

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentChatSheet(bloc: PanelBloc, dismiss: () -> Unit) {
    val chat: AgentChatBloc = viewModel()
    val state by chat.state.collectAsState()
    val list = rememberLazyListState()
    var voiceError by remember { mutableStateOf(false) }
    val language = LocalAppLanguage.current
    val focusManager = LocalFocusManager.current
    val filePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { chat.dispatch(AgentChatEvent.Attach(it)) }
        }
    val microphone =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result
            ->
            if (result.resultCode == Activity.RESULT_OK)
                result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                    ?.let { chat.dispatch(AgentChatEvent.Prompt(it)) }
        }
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) list.animateScrollToItem(state.messages.lastIndex)
    }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        containerColor = Color(0xFFF6F7F9),
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .fillMaxHeight(.87f)
                .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
                .imePadding()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = Violet)
                Text(
                    tr(R.string.ai_agent),
                    Modifier.weight(1f).padding(start = 10.dp),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                LanguagePicker(compact = true, contentColor = Violet)
                IconButton(onClick = dismiss) { Icon(Icons.Outlined.Close, tr(R.string.close)) }
            }
            if (state.messages.isEmpty())
                Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(tr(R.string.chat_title), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text(
                        tr(R.string.agent_description),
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
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = Color(0xFFECE3FB),
                                    modifier = Modifier.widthIn(max = 300.dp),
                                ) {
                                    Text(message.prompt, Modifier.padding(14.dp), fontSize = 14.sp)
                                }
                            }
                        else
                            message.draft?.let { draft ->
                                Surface(shape = RoundedCornerShape(20.dp), color = Color.White) {
                                    Column(
                                        Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            tr(R.string.chat_draft_ready),
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(draft.getString("title"), fontSize = 14.sp)
                                        Text(
                                            plural(
                                                R.plurals.chart_count,
                                                draft
                                                    .getJSONObject("spec")
                                                    .getJSONArray("charts")
                                                    .length(),
                                            ),
                                            fontSize = 12.sp,
                                            color = Color.Gray,
                                        )
                                        Button(
                                            onClick = {
                                                bloc.dispatch(
                                                    PanelEvent.Draft(
                                                        draft.getJSONObject("spec").copyJson(),
                                                        draft.getString("title"),
                                                    )
                                                )
                                                bloc.dispatch(PanelEvent.Navigate("editor"))
                                                dismiss()
                                            }
                                        ) {
                                            Text(tr(R.string.chat_open_editor))
                                        }
                                    }
                                }
                            }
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
            if (voiceError)
                Text(
                    tr(R.string.chat_voice_missing),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                )
            ChatComposer(
                state,
                onEvent = chat::dispatch,
                onAttach = { filePicker.launch(arrayOf("text/plain", "application/json")) },
                onVoice = {
                    voiceError = false
                    runCatching {
                            microphone.launch(
                                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                    .putExtra(
                                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                    )
                                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
                            )
                        }
                        .onFailure { voiceError = true }
                },
            )
            Text(
                tr(R.string.agent_local),
                Modifier.fillMaxWidth().padding(top = 10.dp),
                fontSize = 10.sp,
                color = Color.Gray,
            )
        }
    }
}

@Composable
private fun ChatComposer(
    state: AgentChatState,
    onEvent: (AgentChatEvent) -> Unit,
    onAttach: () -> Unit,
    onVoice: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var suggestion by remember { mutableIntStateOf(0) }
    val expanded = focused || state.prompt.isNotEmpty()
    val hints =
        listOf(
            tr(R.string.agent_example),
            tr(R.string.chat_hint_volume),
            tr(R.string.chat_hint_meme),
        )
    LaunchedEffect(focused, state.prompt) {
        while (isActive && !focused && state.prompt.isEmpty()) {
            delay(3000)
            suggestion = (suggestion + 1) % hints.size
        }
    }
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = Color.White,
        shadowElevation = if (expanded) 8.dp else 2.dp,
        modifier =
            Modifier.fillMaxWidth()
                .animateContentSize(spring(stiffness = 120f, dampingRatio = .85f)),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onAttach, enabled = !state.busy) {
                    Icon(Icons.Outlined.AttachFile, tr(R.string.chat_attach), Modifier.size(20.dp))
                }
                TextField(
                    state.prompt,
                    { onEvent(AgentChatEvent.Prompt(it)) },
                    Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
                    enabled = !state.busy,
                    minLines = 1,
                    maxLines = 3,
                    placeholder = {
                        AnimatedContent(
                            targetState = hints[suggestion],
                            transitionSpec = {
                                fadeIn() + slideInVertically { it / 3 } togetherWith
                                    fadeOut() + slideOutVertically { -it / 3 }
                            },
                            label = "chat-placeholder",
                        ) { hint ->
                            Text(hint, fontSize = 14.sp, maxLines = 2, color = Color(0xFF9498A5))
                        }
                    },
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            disabledContainerColor = Color.White,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                )
                IconButton(onClick = onVoice, enabled = !state.busy) {
                    Icon(Icons.Outlined.Mic, tr(R.string.chat_voice), Modifier.size(20.dp))
                }
                FilledIconButton(
                    onClick = { onEvent(AgentChatEvent.Send) },
                    enabled = !state.busy && state.prompt.isNotBlank(),
                    colors =
                        IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.Black,
                            contentColor = Color.White,
                        ),
                    modifier = Modifier.size(42.dp),
                ) {
                    if (state.busy)
                        CircularProgressIndicator(
                            Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    else Icon(Icons.Outlined.ArrowUpward, tr(R.string.send), Modifier.size(20.dp))
                }
            }
            AnimatedVisibility(
                expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Row(
                    Modifier.padding(start = 8.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = state.think,
                        onClick = { onEvent(AgentChatEvent.ToggleThink) },
                        label = { Text(tr(R.string.chat_think)) },
                        leadingIcon = {
                            Icon(Icons.Outlined.Lightbulb, null, Modifier.size(18.dp))
                        },
                        shape = CircleShape,
                    )
                    Surface(
                        onClick = { onEvent(AgentChatEvent.ToggleSearch) },
                        shape = CircleShape,
                        color = if (state.deepSearch) Color(0xFFE5EBFF) else Color(0xFFF0F2F6),
                        modifier = Modifier.animateContentSize(),
                    ) {
                        Row(
                            Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.Language,
                                tr(R.string.chat_deep_search),
                                Modifier.size(18.dp),
                            )
                            if (state.deepSearch)
                                Text(
                                    tr(R.string.chat_deep_search),
                                    Modifier.padding(start = 6.dp),
                                    fontSize = 12.sp,
                                )
                        }
                    }
                }
            }
        }
    }
}
