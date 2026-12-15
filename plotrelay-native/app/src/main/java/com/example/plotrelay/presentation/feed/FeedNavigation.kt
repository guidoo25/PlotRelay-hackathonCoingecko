package com.example.plotrelay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PillSurface = Color(0xFF17191F).copy(alpha = 0.96f)
private val PillBorder = Color.White.copy(alpha = 0.08f)
private val BoltYellow = Color(0xFFFACC15)

@Composable
internal fun FloatingNavigation(
    state: PanelState,
    bloc: PanelBloc,
    modifier: Modifier = Modifier,
    onAgent: () -> Unit = {},
    onEditProfile: () -> Unit = {},
) {
    var createExpanded by remember { mutableStateOf(false) }
    var profileExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(state.route) {
        createExpanded = false
        profileExpanded = false
    }

    val boltScale by animateFloatAsState(
        targetValue = if (createExpanded) 1.15f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "bolt scale",
    )
    val createRotation by animateFloatAsState(
        targetValue = if (createExpanded) 45f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "create rotation",
    )

    Column(
        modifier = modifier.padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedVisibility(
            visible = profileExpanded && state.route != "editor",
            enter = fadeIn(tween(160)) +
                slideInVertically(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { it / 2 },
                ) +
                scaleIn(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    initialScale = 0.88f,
                ),
            exit = fadeOut(tween(120)) +
                slideOutVertically(
                    animationSpec = tween(120),
                    targetOffsetY = { it / 2 },
                ) +
                scaleOut(
                    animationSpec = tween(120),
                    targetScale = 0.9f,
                ),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = PillSurface,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.11f)),
                shadowElevation = 12.dp,
                modifier = Modifier.widthIn(min = 190.dp, max = 230.dp),
            ) {
                Column(
                    modifier = Modifier.padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ProfileMenuRow(
                        icon = Icons.Outlined.Person,
                        label = tr(R.string.my_profile),
                        tint = Color.White,
                        onClick = {
                            profileExpanded = false
                            bloc.dispatch(PanelEvent.Load("profile"))
                        },
                    )
                    ProfileMenuRow(
                        icon = Icons.Outlined.AccountBalanceWallet,
                        label = tr(R.string.my_wallet),
                        tint = Color.White,
                        onClick = {
                            profileExpanded = false
                            bloc.dispatch(PanelEvent.Navigate("wallet"))
                        },
                    )
                    ProfileMenuRow(
                        icon = Icons.Outlined.Notifications,
                        label = tr(R.string.alerts_title),
                        tint = Color.White,
                        onClick = {
                            profileExpanded = false
                            bloc.dispatch(PanelEvent.Navigate("alerts"))
                        },
                    )
                    if (state.profile != null) {
                        ProfileMenuRow(
                            icon = Icons.Outlined.Edit,
                            label = tr(R.string.edit_profile),
                            tint = Color.White,
                            onClick = {
                                profileExpanded = false
                                onEditProfile()
                            },
                        )
                        ProfileMenuRow(
                            icon = Icons.AutoMirrored.Outlined.Logout,
                            label = tr(R.string.sign_out),
                            tint = Color(0xFFFF6B6B),
                            onClick = {
                                profileExpanded = false
                                bloc.dispatch(PanelEvent.Logout)
                            },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = createExpanded && state.route != "editor",
            enter = fadeIn(tween(160)) +
                slideInVertically(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { it / 2 },
                ) +
                scaleIn(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    initialScale = 0.86f,
                ),
            exit = fadeOut(tween(120)) +
                slideOutVertically(
                    animationSpec = tween(120),
                    targetOffsetY = { it / 2 },
                ) +
                scaleOut(
                    animationSpec = tween(120),
                    targetScale = 0.88f,
                ),
        ) {
            Surface(
                shape = CircleShape,
                color = PillSurface,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.11f)),
                shadowElevation = 12.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CreateModeIconButton(
                        icon = Icons.Outlined.AutoAwesome,
                        contentDescription = tr(R.string.agent),
                        tint = Lime,
                        onClick = {
                            createExpanded = false
                            onAgent()
                        },
                    )
                    CreateModeIconButton(
                        icon = Icons.Outlined.DashboardCustomize,
                        contentDescription = tr(R.string.create_panel),
                        tint = Color.White,
                        onClick = {
                            createExpanded = false
                            bloc.createDiscoveryPanel()
                        },
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .then(
                    if (state.route == "editor") Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp).fillMaxWidth()
                    else Modifier.wrapContentWidth()
                )
                .height(60.dp),
            shape = CircleShape,
            color = PillSurface,
            border = BorderStroke(1.dp, PillBorder),
            shadowElevation = 10.dp,
        ) {
            Crossfade(
                targetState = state.route == "editor",
                animationSpec = tween(220),
                label = "navigation actions",
            ) { editing ->
                if (editing) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { bloc.dispatch(PanelEvent.Load("home")) }) {
                            Icon(Icons.Outlined.ChevronLeft, tr(R.string.back), tint = Color.White)
                        }
                        Text(
                            if (state.selected != null) tr(R.string.reuse_panel)
                            else tr(R.string.create_panel),
                            Modifier.weight(1f),
                            fontSize = 14.sp,
                            color = Color.White,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalIconButton(
                                onClick = { bloc.dispatch(PanelEvent.SaveDraft) },
                                enabled = !state.busy,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.14f),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Outlined.BookmarkAdd, tr(R.string.save_draft))
                            }
                            FilledIconButton(
                                onClick = { bloc.dispatch(PanelEvent.Publish) },
                                enabled = !state.busy,
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Lime),
                            ) {
                                Icon(Icons.Outlined.Check, tr(R.string.publish), tint = Ink)
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp).fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PillNavIcon(
                            icon = if (state.tab == "home") Icons.Filled.Home else Icons.Outlined.Home,
                            contentDescription = tr(R.string.home),
                            selected = state.tab == "home" && state.route == "home",
                            onClick = {
                                createExpanded = false
                                profileExpanded = false
                                bloc.dispatch(PanelEvent.Load("home"))
                            },
                        )
                        PillNavIcon(
                            icon = if (state.tab == "saved") Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = tr(R.string.saved),
                            selected = state.tab == "saved" && state.route == "saved",
                            onClick = {
                                createExpanded = false
                                profileExpanded = false
                                bloc.dispatch(PanelEvent.Load("saved"))
                            },
                        )
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    profileExpanded = false
                                    createExpanded = !createExpanded
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddCircle,
                                contentDescription = tr(R.string.create_panel),
                                tint = BoltYellow,
                                modifier = Modifier
                                    .size(28.dp)
                                    .scale(boltScale)
                                    .rotate(createRotation),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .then(
                                    if (state.route == "profile" || profileExpanded) {
                                        Modifier.border(1.5.dp, Color.White, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable {
                                    createExpanded = false
                                    profileExpanded = !profileExpanded
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Avatar(
                                state.profile?.optString("name") ?: "PH",
                                30,
                                avatarUrl = state.profile?.optString("avatarUrl"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillNavIcon(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
        animationSpec = tween(160),
        label = "pill icon tint",
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun CreateModeIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.08f),
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = tint,
            fontSize = 13.5.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
