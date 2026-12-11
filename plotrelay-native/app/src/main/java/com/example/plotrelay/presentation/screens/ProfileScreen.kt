package com.example.plotrelay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.min

private suspend fun encodeAvatarDataUrl(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@runCatching null
            val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size)
                ?: return@runCatching null
            val side = min(decoded.width, decoded.height).coerceAtLeast(1)
            val left = (decoded.width - side) / 2
            val top = (decoded.height - side) / 2
            val square = Bitmap.createBitmap(decoded, left, top, side, side)
            val scaled = if (side > 256) Bitmap.createScaledBitmap(square, 256, 256, true) else square
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            if (scaled !== square) scaled.recycle()
            if (square !== decoded) square.recycle()
            decoded.recycle()
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        }.getOrNull()
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Profile(profile: JSONObject?, bloc: PanelBloc, own: Boolean, connect: () -> Unit) {
    val state by bloc.state.collectAsState()
    var editing by remember { mutableStateOf(false) }
    val name = profile?.optString("name").orEmpty()
    val bio = profile?.optString("bio").orEmpty()
    val avatarUrl = profile?.optString("avatarUrl")?.takeIf { it != "null" }.orEmpty()
    Column(
        Modifier.fillMaxWidth().padding(top = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.clickable { if (own) editing = true }) {
            Avatar(name.ifBlank { "PH" }, 88, avatarUrl = avatarUrl)
            if (own)
                Surface(
                    shape = CircleShape,
                    color = BlackButtonBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BlackBorder),
                    modifier = Modifier.align(Alignment.BottomEnd),
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        tr(R.string.edit_profile),
                        Modifier.padding(6.dp).size(14.dp),
                        tint = Color.White,
                    )
                }
        }
        val wallet = if (profile == null || profile.isNull("wallet")) "" else profile.optString("wallet")
        val short = shortWalletAddress(wallet)
        val isVerified =
            profile != null &&
                !profile.optBoolean("isGuest") &&
                (profile.optBoolean("verified") || isVerifiedWalletAddress(wallet))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                name.ifBlank { tr(R.string.your_profile) },
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            if (isVerified) VerifiedWalletIcon(size = 20.dp)
        }
        val bioLine =
            if (profile?.has("demoBioResource") == true) tr(profile.getInt("demoBioResource"))
            else bio.ifBlank { tr(R.string.creator) }
        Text(
            if (short.isNotBlank()) "@$short · $bioLine" else bioLine,
            fontSize = 13.sp,
            color = BlackMuted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (isVerified) {
            VerifiedWalletPill(
                if (short.isNotBlank()) "${tr(R.string.verified_wallet)} · $short"
                else tr(R.string.verified_wallet)
            )
        } else if (profile != null && ((own && state.demo) || profile.optBoolean("isGuest"))) {
            Surface(
                shape = CircleShape,
                color = BlackCardBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, BlackBorder),
            ) {
                Text(
                    tr(R.string.unverified_guest_account),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    fontSize = 11.5.sp,
                    color = BlackMuted,
                )
            }
        }
        val preview = state.previewWallet?.takeIf { it.isNotBlank() }
        if (own && state.demo && preview != null) {
            val previewShort =
                if (preview.length > 12) preview.take(5) + "…" + preview.takeLast(4) else preview
            Text(
                tr(R.string.preview_wallet_tag, previewShort),
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.62f),
                fontWeight = FontWeight.Medium,
            )
        }
        if (profile == null) {
            BlackRobustButton(
                text = tr(R.string.connect_wallet),
                containerColor = Color.White,
                contentColor = Ink,
                onClick = connect,
            )
        } else if (own && state.demo) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = connect,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Ink,
                    ),
                ) {
                    Text(
                        tr(R.string.link_real_wallet),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = { editing = true },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, BlackBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = BlackButtonBg,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(
                        tr(R.string.edit_profile),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        } else if (own) {
            OutlinedButton(
                onClick = { editing = true },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, BlackBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = BlackButtonBg,
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    tr(R.string.edit_profile),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        } else {
            val isFollowing = profile.optBoolean("isFollowing")
            Button(
                onClick = { bloc.dispatch(PanelEvent.Follow(profile)) },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isFollowing) BlackButtonBg else Color.White,
                    contentColor = if (isFollowing) Color.White else Ink,
                ),
                border = if (isFollowing) androidx.compose.foundation.BorderStroke(1.dp, BlackBorder) else null,
            ) {
                Text(
                    if (isFollowing) tr(R.string.following) else tr(R.string.follow),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = BlackCardBg,
            border = androidx.compose.foundation.BorderStroke(1.dp, BlackBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                listOf(
                        state.posts.size to tr(R.string.panels),
                        (profile?.optInt("followers") ?: 0) to tr(R.string.followers),
                        (profile?.optInt("following") ?: 0) to tr(R.string.following),
                    )
                    .forEach { (count, label) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                Intl.number(count, LocalAppLanguage.current.locale),
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(label, fontSize = 12.sp, color = BlackMuted)
                        }
                    }
            }
        }
        androidx.compose.foundation.lazy.LazyRow(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(state.posts.take(8)) { post ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier.width(70.dp).clickable {
                            bloc.dispatch(PanelEvent.Open(post.getString("id")))
                        },
                ) {
                    Box(
                        Modifier.size(62.dp)
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .padding(4.dp)
                            .background(BlackCardBg, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.StackedLineChart, null, tint = Lime)
                    }
                    Text(
                        panelTitle(post),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            if (own)
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier =
                            Modifier.width(70.dp).clickable {
                                bloc.dispatch(PanelEvent.Navigate("editor"))
                            },
                    ) {
                        Box(
                            Modifier.size(62.dp)
                                .border(1.dp, BlackBorder, CircleShape)
                                .background(BlackCardBg, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Add, null, tint = Color.White)
                        }
                        Text(
                            tr(R.string.new_panel),
                            color = BlackMuted,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tr(R.string.published_panels),
                Modifier.weight(1f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = BlackMuted,
            )
            if (own)
                TextButton(onClick = { bloc.dispatch(PanelEvent.Navigate("editor")) }) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(16.dp), tint = Color.White)
                    Text(tr(R.string.create_panel), fontSize = 12.sp, color = Color.White)
                }
        }
    }
    if (editing) {
        EditProfileSheet(profile = profile, bloc = bloc, onDismiss = { editing = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditProfileSheet(
    profile: JSONObject?,
    bloc: PanelBloc,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickingPhoto by remember { mutableStateOf(false) }
    var name by remember(profile?.toString()) { mutableStateOf(profile?.optString("name").orEmpty()) }
    var bio by remember(profile?.toString()) { mutableStateOf(profile?.optString("bio").orEmpty()) }
    var avatarUrl by remember(profile?.toString()) {
        mutableStateOf(profile?.optString("avatarUrl")?.takeIf { it != "null" }.orEmpty())
    }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickingPhoto = true
            scope.launch {
                val encoded = encodeAvatarDataUrl(context, uri)
                if (encoded != null) avatarUrl = encoded
                pickingPhoto = false
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BlackSheetBg,
        contentColor = Color.White,
        dragHandle = { BlackSheetHandle() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = tr(R.string.edit_profile),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(
                    Modifier.clickable(enabled = !pickingPhoto) {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    Avatar(name.ifBlank { "PH" }, 84, avatarUrl = avatarUrl)
                    Surface(
                        shape = CircleShape,
                        color = BlackButtonBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BlackBorder),
                        modifier = Modifier.align(Alignment.BottomEnd),
                    ) {
                        Icon(
                            Icons.Outlined.PhotoCamera,
                            tr(R.string.edit_profile),
                            Modifier.padding(7.dp).size(15.dp),
                            tint = Color.White,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = {
                            if (!pickingPhoto) {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        shape = CircleShape,
                        color = BlackButtonBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BlackBorder),
                    ) {
                        Text(
                            if (pickingPhoto) "..." else "Photo",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                    if (avatarUrl.isNotBlank()) {
                        Surface(
                            onClick = { if (!pickingPhoto) avatarUrl = "" },
                            shape = CircleShape,
                            color = Color.Transparent,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BlackBorder),
                        ) {
                            Text(
                                "Remove",
                                color = Color(0xFFFF6B6B),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                BlackModalCard {
                    OutlinedTextField(
                        name,
                        { name = it },
                        label = { Text(tr(R.string.name)) },
                        singleLine = true,
                        colors = blackTextFieldColors(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        bio,
                        { bio = it },
                        label = { Text(tr(R.string.bio)) },
                        colors = blackTextFieldColors(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BlackRobustButton(
                        text = tr(R.string.save),
                        enabled = !pickingPhoto && name.isNotBlank(),
                        containerColor = Color.White,
                        contentColor = Ink,
                        onClick = {
                            bloc.dispatch(PanelEvent.EditProfile(name.trim(), bio.trim(), avatarUrl))
                            onDismiss()
                        },
                    )
                    BlackSecondaryButton(
                        text = tr(R.string.cancel),
                        onClick = onDismiss,
                    )
                }
            }
        }
}
