package com.example.plotrelay

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun FloatingNavigation(state: PanelState, bloc: PanelBloc, modifier: Modifier) {
        Surface(
                modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .height(64.dp),
                shape = RoundedCornerShape(36.dp),
                color = Color.White.copy(alpha = .97f),
                border = BorderStroke(1.dp, Ink.copy(alpha = .06f)),
                shadowElevation = 8.dp,
        ) {
                Crossfade(
                        state.route == "editor",
                        animationSpec = tween(220),
                        label = "navigation actions"
                ) { editing ->
                        if (editing)
                                Row(
                                        Modifier.fillMaxSize().padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                ) {
                                        IconButton(
                                                onClick = { bloc.dispatch(PanelEvent.Load("home")) }
                                        ) { Icon(Icons.Outlined.ChevronLeft, tr(R.string.back)) }
                                        Text(
                                                if (state.selected != null) tr(R.string.reuse_panel)
                                                else tr(R.string.create_panel),
                                                Modifier.weight(1f),
                                                fontSize = 14.sp,
                                        )
                                        FilledIconButton(
                                                onClick = { bloc.dispatch(PanelEvent.Publish) },
                                                enabled = !state.busy,
                                                colors =
                                                        IconButtonDefaults.filledIconButtonColors(
                                                                containerColor = Ink
                                                        ),
                                        ) {
                                                Icon(
                                                        Icons.Outlined.Check,
                                                        tr(R.string.publish),
                                                        tint = Color.White
                                                )
                                        }
                                }
                        else
                                Row(
                                        Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically,
                                ) {
                                        listOf(
                                                        "home" to Icons.Outlined.Home,
                                                        "saved" to Icons.Outlined.BookmarkBorder
                                                )
                                                .forEach { (tab, icon) ->
                                                        NavItem(tab, icon, state, bloc)
                                                }
                                        FilledIconButton(
                                                onClick = {
                                                        bloc.dispatch(
                                                                PanelEvent.Draft(
                                                                        PanelRepository.starter(),
                                                                        ""
                                                                )
                                                        )
                                                        bloc.dispatch(PanelEvent.Navigate("editor"))
                                                },
                                                modifier = Modifier.size(46.dp),
                                                colors =
                                                        IconButtonDefaults.filledIconButtonColors(
                                                                containerColor = Ink
                                                        ),
                                        ) {
                                                Icon(
                                                        Icons.Outlined.Add,
                                                        tr(R.string.create_panel),
                                                        tint = Color.White
                                                )
                                        }
                                        NavItem("explore", Icons.Outlined.Hexagon, state, bloc)
                                        Box(
                                                Modifier.size(48.dp).clickable {
                                                        bloc.dispatch(PanelEvent.Load("profile"))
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

@Composable
private fun NavItem(
        tab: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        state: PanelState,
        bloc: PanelBloc,
) {
        val iconColor by
                animateColorAsState(
                        if (state.tab == tab) Ink else Color(0xFF625C71),
                        label = "navigation icon"
                )
        val indicatorColor by
                animateColorAsState(
                        if (state.tab == tab) Lime else Color.Transparent,
                        label = "navigation indicator"
                )
        Column(
                Modifier.width(46.dp).clickable { bloc.dispatch(PanelEvent.Load(tab)) },
                horizontalAlignment = Alignment.CenterHorizontally,
        ) {
                Icon(
                        icon,
                        tr(
                                when (tab) {
                                        "home" -> R.string.home
                                        "saved" -> R.string.saved
                                        else -> R.string.community
                                }
                        ),
                        tint = iconColor,
                        modifier = Modifier.size(23.dp),
                )
                Spacer(Modifier.height(5.dp))
                Box(Modifier.size(4.dp).background(indicatorColor, CircleShape))
        }
}
