package com.example.plotrelay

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

@Composable
internal fun Profile(profile: JSONObject?, bloc: PanelBloc, own: Boolean, connect: () -> Unit) {
    val state by bloc.state.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var name by
        remember(profile?.toString()) { mutableStateOf(profile?.optString("name").orEmpty()) }
    var bio by remember(profile?.toString()) { mutableStateOf(profile?.optString("bio").orEmpty()) }
    Column(
        Modifier.fillMaxWidth().padding(top = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.clickable { if (own) editing = true }) {
            Avatar(name.ifBlank { "PH" }, 88)
            if (own)
                Icon(
                    Icons.Outlined.Edit,
                    tr(R.string.edit_profile),
                    Modifier.align(Alignment.BottomEnd)
                        .background(Ink, CircleShape)
                        .padding(6.dp)
                        .size(14.dp),
                    tint = Color.White,
                )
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
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
            )
            if (isVerified) VerifiedWalletIcon(size = 20.dp)
        }
        val bioLine =
            if (profile?.has("demoBioResource") == true) tr(profile.getInt("demoBioResource"))
            else bio.ifBlank { tr(R.string.creator) }
        Text(
            if (short.isNotBlank()) "@$short · $bioLine" else bioLine,
            fontSize = 12.5.sp,
            color = Color.Gray,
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
                color = Color(0xFFF3F4F6),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB)),
            ) {
                Text(
                    tr(R.string.unverified_guest_account),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    fontSize = 11.sp,
                    color = Color(0xFF625C71),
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
                color = Violet,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (profile == null) Button(connect) { Text(tr(R.string.connect_wallet)) }
        else if (own && state.demo)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(connect) { Text(tr(R.string.link_real_wallet)) }
                OutlinedButton(onClick = { bloc.dispatch(PanelEvent.Logout) }) {
                    Text(tr(R.string.sign_out), color = MaterialTheme.colorScheme.error)
                }
            }
        else if (!own)
            Button(
                onClick = { bloc.dispatch(PanelEvent.Follow(profile)) },
                colors = ButtonDefaults.buttonColors(containerColor = Ink),
            ) {
                Text(
                    if (profile.optBoolean("isFollowing")) tr(R.string.following)
                    else tr(R.string.follow)
                )
            }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E4EC)),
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
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(label, fontSize = 12.sp, color = Color.Gray)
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
                            .border(2.dp, Violet, CircleShape)
                            .padding(5.dp)
                            .background(Ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.StackedLineChart, null, tint = Lime)
                    }
                    Text(
                        panelTitle(post),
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
                            Modifier.size(62.dp).background(Color.White, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Add, null)
                        }
                        Text(
                            tr(R.string.new_panel),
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
                color = Color(0xFF718096),
            )
            if (own)
                TextButton(onClick = { bloc.dispatch(PanelEvent.Navigate("editor")) }) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
                    Text(tr(R.string.create_panel), fontSize = 12.sp)
                }
        }
        if (own && profile != null)
            TextButton(onClick = { bloc.dispatch(PanelEvent.Logout) }) {
                Icon(
                    Icons.Outlined.Logout,
                    null,
                    Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    tr(R.string.sign_out),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                )
            }
    }
    if (editing)
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(tr(R.string.edit_profile)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(tr(R.string.name)) })
                    OutlinedTextField(bio, { bio = it }, label = { Text(tr(R.string.bio)) })
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        bloc.dispatch(PanelEvent.EditProfile(name, bio))
                        editing = false
                    }
                ) {
                    Text(tr(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text(tr(R.string.cancel)) }
            },
        )
}
