package com.example.plotrelay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CommentsBg = Color(0xFF121420)
private val CommentsBarBg = Color(0xFF0B0D14)
private val CommentsInputBg = Color(0xFFF3F4F6)
private val CommentsInputText = Color(0xFF0E0E12)

@Composable
internal fun Comments(state: PanelState, bloc: PanelBloc) {
    var body by rememberSaveable { mutableStateOf("") }
    val locale = LocalAppLanguage.current.locale
    val post = state.selected
    val author = post?.optJSONObject("author")
    var barVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { barVisible = true }
    val sendComment = {
        val trimmed = body.trim()
        if (trimmed.isNotEmpty() && !state.busy) {
            bloc.dispatch(PanelEvent.Comment(trimmed))
            body = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CommentsBg)
            .imePadding()
    ) {
        if (post != null) {
            Surface(
                color = Color(0xFF1A1D2B),
                shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Avatar(
                        author?.optString("name") ?: "PL",
                        38,
                        avatarUrl = author?.optString("avatarUrl"),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = panelTitle(post),
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = author?.optString("name") ?: "Plotter",
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (author?.optBoolean("verified") == true) {
                                VerifiedWalletIcon(size = 12.dp)
                            }
                            Text(
                                text = "· ${state.comments.size}",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }

        if (state.comments.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        tr(R.string.comments),
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 13.5.sp,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(state.comments, key = { it.optString("id", it.toString()) }) { comment ->
                    val commenterId = comment.optString("actor")
                    val commenterName = comment.optString("name").ifBlank { "Plotter" }
                    val canOpenProfile = runCatching { java.util.UUID.fromString(commenterId) }.isSuccess
                    val created = Intl.date(comment.optString("created"), locale)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = if (canOpenProfile) {
                                Modifier.clickable { bloc.dispatch(PanelEvent.Profile(commenterId)) }
                            } else Modifier,
                        ) {
                            Avatar(
                                commenterName,
                                36,
                                avatarUrl = comment.optString("avatarUrl"),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = commenterName,
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (comment.optBoolean("verified")) {
                                    VerifiedWalletIcon(size = 12.dp)
                                }
                                if (!created.isNullOrBlank()) {
                                    Text(
                                        text = "· $created",
                                        color = Color.White.copy(alpha = 0.38f),
                                        fontSize = 11.5.sp,
                                    )
                                }
                            }
                            Text(
                                text = comment.optString("body"),
                                color = Color.White,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = barVisible,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 2 },
        ) {
        Surface(
            color = CommentsBarBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it.take(1500) },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            tr(R.string.comment),
                            color = Color(0xFF6B7280),
                            fontSize = 14.sp,
                        )
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendComment() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CommentsInputBg,
                        unfocusedContainerColor = CommentsInputBg,
                        focusedTextColor = CommentsInputText,
                        unfocusedTextColor = CommentsInputText,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        cursorColor = CommentsInputText,
                    ),
                )
                FilledIconButton(
                    onClick = sendComment,
                    enabled = body.isNotBlank() && !state.busy,
                    modifier = Modifier.size(46.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Lime,
                        contentColor = Ink,
                        disabledContainerColor = Color.White.copy(alpha = 0.12f),
                        disabledContentColor = Color.White.copy(alpha = 0.35f),
                    ),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Send,
                        contentDescription = tr(R.string.send),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        }
    }
}
