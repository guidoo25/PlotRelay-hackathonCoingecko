package com.example.plotrelay

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Violet = Color(0xFF7552CC)
internal val Lime = Color(0xFFB8FF8D)
internal val Ink = Color(0xFF252630)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.text.ExperimentalTextApi::class)
@Composable
fun PlotRelayApp(bloc: PanelBloc, connect: () -> Unit) {
        val state by bloc.state.collectAsState()
        val snackbar = remember { SnackbarHostState() }
        var settings by remember { mutableStateOf(false) }
        var agent by remember { mutableStateOf(false) }
        var editProfile by remember { mutableStateOf(false) }
        val feedListState = rememberLazyListState()
        LaunchedEffect(state.error) {
                state.error?.let {
                        snackbar.showSnackbar(it)
                        bloc.clearError()
                }
        }
        val colors =
                lightColorScheme(
                        primary = Violet,
                        background = Color(0xFFF6F7F9),
                        surface = Color(0xFFFCFCFF),
                        onSurface = Color(0xFF0D0F1C),
                        primaryContainer = Color(0xFFF4F0FC),
                )
        val font =
                FontFamily(
                        *listOf(400, 500, 600, 700, 800)
                                .map { weight ->
                                        Font(
                                                R.font.manrope,
                                                FontWeight(weight),
                                                variationSettings =
                                                        FontVariation.Settings(
                                                                FontVariation.weight(weight)
                                                        ),
                                        )
                                }
                                .toTypedArray()
                )
        val typography =
                Typography().let {
                        it.copy(
                                bodyLarge = it.bodyLarge.copy(fontFamily = font),
                                bodyMedium = it.bodyMedium.copy(fontFamily = font),
                                bodySmall = it.bodySmall.copy(fontFamily = font),
                                titleLarge = it.titleLarge.copy(fontFamily = font),
                                titleMedium = it.titleMedium.copy(fontFamily = font),
                                labelLarge = it.labelLarge.copy(fontFamily = font),
                                labelSmall = it.labelSmall.copy(fontFamily = font),
                                headlineLarge = it.headlineLarge.copy(fontFamily = font),
                        )
                }
        val darkRoute = state.route in listOf("home", "profile", "user", "saved", "detail", "comments")
        val activity = androidx.activity.compose.LocalActivity.current
        SideEffect {
                activity?.let {
                        androidx.core.view.WindowCompat.getInsetsController(
                                        it.window,
                                        it.window.decorView
                                )
                                .apply {
                                        isAppearanceLightStatusBars = false
                                        isAppearanceLightNavigationBars = state.route != "login" && !darkRoute
                                }
                }
        }
        MaterialTheme(colorScheme = colors, typography = typography) {
                BackHandler(state.route !in listOf("home", "login")) {
                        bloc.dispatch(PanelEvent.Load("home"))
                }
                Box(
                        Modifier.fillMaxSize()
                                .background(
                                        when {
                                                state.route == "login" -> Color(0xFF25443A)
                                                darkRoute -> Color(0xFF0A0B0F)
                                                else -> colors.background
                                        }
                                )
                ) {
                        Column(Modifier.fillMaxSize()) {
                                if (state.route == "login")
                                        Login(
                                                state.busy,
                                                connect,
                                                { wallet ->
                                                        bloc.dispatch(PanelEvent.Demo(wallet))
                                                },
                                        )
                                else {
                                        if (state.route != "home") {
                                                ShellHeader(
                                                        state,
                                                        onBack = {
                                                                bloc.dispatch(
                                                                        PanelEvent.Load("home")
                                                                )
                                                        },
                                                        onAgent = { agent = true },
                                                        onSearch = {
                                                                bloc.dispatch(
                                                                        PanelEvent.Load("explore")
                                                                )
                                                        },
                                                        onWallet = {
                                                                if (state.profile != null)
                                                                        bloc.dispatch(
                                                                                PanelEvent.Load(
                                                                                        "profile"
                                                                                )
                                                                        )
                                                                else connect()
                                                        },
                                                        onSettings = { settings = true },
                                                )
                                                if (state.busy)
                                                        LinearProgressIndicator(
                                                                Modifier.fillMaxWidth().height(2.dp)
                                                        )
                                        }
                                        when (state.route) {
                                                "home" ->
                                                        FeedScreen(
                                                                state = state,
                                                                bloc = bloc,
                                                                listState = feedListState,
                                                                onAgent = { agent = true },
                                                        )
                                                "editor" -> Editor(state, bloc)
                                                "comments" -> Comments(state, bloc)
                                                "detail" ->
                                                        state.selected?.let { post ->
                                                                LazyColumn(
                                                                        contentPadding =
                                                                                PaddingValues(
                                                                                        start =
                                                                                                14.dp,
                                                                                        end = 14.dp,
                                                                                        top = 18.dp,
                                                                                        bottom =
                                                                                                110.dp,
                                                                                )
                                                                ) {
                                                                        item {
                                                                                Post(
                                                                                        post,
                                                                                        bloc,
                                                                                        true
                                                                                )
                                                                        }
                                                                }
                                                        }
                                                "explore" -> Explore(state, bloc)
                                                "wallet" ->
                                                        LazyColumn(
                                                                contentPadding =
                                                                        PaddingValues(
                                                                                start = 16.dp,
                                                                                end = 16.dp,
                                                                                top = 16.dp,
                                                                                bottom = 108.dp,
                                                                        )
                                                        ) { walletExplorer(bloc) }
                                                else ->
                                                        LazyColumn(
                                                                contentPadding =
                                                                        PaddingValues(
                                                                                start = 14.dp,
                                                                                end = 14.dp,
                                                                                top = 20.dp,
                                                                                bottom = 112.dp,
                                                                        ),
                                                                verticalArrangement =
                                                                        Arrangement.spacedBy(16.dp),
                                                        ) {
                                                                if (state.route == "profile" ||
                                                                                state.route ==
                                                                                        "user"
                                                                )
                                                                        item {
                                                                                Profile(
                                                                                        if (state.route ==
                                                                                                        "user"
                                                                                        )
                                                                                                state.viewedProfile
                                                                                        else
                                                                                                state.profile,
                                                                                        bloc,
                                                                                        state.route ==
                                                                                                "profile",
                                                                                        connect,
                                                                                )
                                                                        }
                                                                if (state.posts.isEmpty() &&
                                                                                !state.busy
                                                                )
                                                                        item {
                                                                                Text(
                                                                                        tr(
                                                                                                R.string
                                                                                                        .no_panels
                                                                                        ),
                                                                                        color = if (darkRoute) BlackMuted else Color.Unspecified,
                                                                                        modifier = Modifier.padding(
                                                                                                20.dp
                                                                                        )
                                                                                )
                                                                        }
                                                                items(
                                                                        state.posts,
                                                                        key = { it.optString("id") }
                                                                ) {
                                                                        Post(
                                                                                it,
                                                                                bloc,
                                                                                state.route in
                                                                                        listOf(
                                                                                                "saved",
                                                                                                "profile",
                                                                                                "user"
                                                                                        ),
                                                                        )
                                                                }
                                                        }
                                        }
                                }
                        }
                        AnimatedVisibility(
                                visible = state.route != "login" && state.route != "comments",
                                modifier = Modifier.align(Alignment.BottomCenter)
                                        .navigationBarsPadding(),
                                enter = fadeIn() + slideInVertically { it / 2 } + scaleIn(initialScale = 0.92f),
                                exit = fadeOut() + slideOutVertically { it / 2 } + scaleOut(targetScale = 0.92f),
                        ) {
                                FloatingNavigation(
                                        state,
                                        bloc,
                                        Modifier,
                                        onAgent = { agent = true },
                                        onEditProfile = { editProfile = true },
                                )
                        }
                        SnackbarHost(
                                snackbar,
                                Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp)
                        )
                }
                if (settings)
                        BlackDialog(
                                onDismissRequest = { settings = false },
                                title = tr(R.string.settings),
                        ) {
                                BlackModalCard {
                                        CompositionLocalProvider(LocalContentColor provides Color.White) {
                                                LanguagePicker()
                                        }
                                }
                                BlackRobustButton(
                                        text = tr(R.string.close),
                                        containerColor = Color.White,
                                        contentColor = Ink,
                                        onClick = { settings = false },
                                )
                        }
                if (agent) AgentChatSheet(bloc) { agent = false }
                if (editProfile && state.profile != null) {
                        EditProfileSheet(state.profile, bloc) { editProfile = false }
                }
        }
}
