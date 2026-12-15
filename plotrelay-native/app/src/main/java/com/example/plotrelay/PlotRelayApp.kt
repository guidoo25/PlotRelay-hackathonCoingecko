package com.example.plotrelay

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import kotlinx.coroutines.launch

internal val Violet = Color(0xFF7552CC)
internal val Lime = Color(0xFFB8FF8D)
internal val Ink = Color(0xFF252630)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.text.ExperimentalTextApi::class)
@Composable
fun PlotRelayApp(bloc: PanelBloc, connect: () -> Unit) {
        val state by bloc.state.collectAsState()
        val snackbar = remember { SnackbarHostState() }
        val appScope = rememberCoroutineScope()
        var settings by remember { mutableStateOf(false) }
        var agent by remember { mutableStateOf(false) }
        var editProfile by remember { mutableStateOf(false) }
        var tutorialStep by remember {
                mutableIntStateOf(if (bloc.repository.onboardingSeen) 0 else 1)
        }
        var agentButtonBounds by remember { mutableStateOf<Rect?>(null) }
        val feedListState = rememberLazyListState()
        val finishTutorial = {
                bloc.repository.onboardingSeen = true
                tutorialStep = 0
        }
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
                BackHandler(state.route == "home" && tutorialStep == 1 && !agent) {
                        finishTutorial()
                }
                BackHandler(state.route !in listOf("home", "login")) {
                        if (state.route == "alert-settings") {
                                bloc.dispatch(PanelEvent.Navigate("alerts"))
                        } else {
                                bloc.dispatch(PanelEvent.Load("home"))
                        }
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
                                                                if (state.route == "alert-settings") {
                                                                        bloc.dispatch(PanelEvent.Navigate("alerts"))
                                                                } else {
                                                                        bloc.dispatch(
                                                                                PanelEvent.Load("home")
                                                                        )
                                                                }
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
                                                        onAlertSettings = {
                                                                bloc.dispatch(PanelEvent.Navigate("alert-settings"))
                                                        },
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
                                                                onAgent = {
                                                                        if (tutorialStep == 1) tutorialStep = 2
                                                                        agent = true
                                                                },
                                                                onAgentBoundsChanged = { agentButtonBounds = it },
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
                                                "alerts" ->
                                                        AlertsInboxScreen(
                                                                state = state,
                                                                bloc = bloc,
                                                                onError = { msg ->
                                                                        appScope.launch {
                                                                                snackbar.showSnackbar(msg)
                                                                        }
                                                                },
                                                        )
                                                "alert-settings" ->
                                                        AlertsSettingsScreen(
                                                                state = state,
                                                                bloc = bloc,
                                                                onError = { msg ->
                                                                        appScope.launch {
                                                                                snackbar.showSnackbar(msg)
                                                                        }
                                                                },
                                                        )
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
                        if (state.route == "home" && tutorialStep == 1 && !agent && agentButtonBounds != null) {
                                BlackGlassSpotlightOverlay(
                                        targetBounds = agentButtonBounds!!,
                                        badge = tr(R.string.tutorial_step_1_badge),
                                        title = tr(R.string.tutorial_step_1_title),
                                        body = tr(R.string.tutorial_step_1_body),
                                        actionLabel = tr(R.string.tutorial_open_agent),
                                        skipLabel = tr(R.string.tutorial_skip),
                                        placeCardAbove = false,
                                        onAction = {
                                                tutorialStep = 2
                                                agent = true
                                        },
                                        onSkip = finishTutorial,
                                )
                        }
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
                                        text = tr(R.string.alerts_title),
                                        containerColor = Violet,
                                        contentColor = Color.White,
                                        onClick = {
                                                settings = false
                                                bloc.dispatch(PanelEvent.Navigate("alerts"))
                                        },
                                )
                                BlackRobustButton(
                                        text = tr(R.string.close),
                                        containerColor = Color.White,
                                        contentColor = Ink,
                                        onClick = { settings = false },
                                )
                        }
                if (agent) AgentChatSheet(
                        bloc = bloc,
                        tutorialActive = tutorialStep == 2,
                        onCompleteTutorial = finishTutorial,
                ) { agent = false }
                if (editProfile && state.profile != null) {
                        EditProfileSheet(state.profile, bloc) { editProfile = false }
                }
        }
}

@Composable
internal fun BlackGlassSpotlightOverlay(
        targetBounds: Rect,
        badge: String,
        title: String,
        body: String,
        actionLabel: String,
        skipLabel: String,
        placeCardAbove: Boolean = false,
        cutoutCornerRadiusDp: Dp? = null,
        modifier: Modifier = Modifier.fillMaxSize(),
        onAction: () -> Unit,
        onSkip: () -> Unit,
) {
        val density = LocalDensity.current
        val pad = with(density) { 6.dp.toPx() }
        val cardGap = with(density) { 14.dp.toPx() }
        var containerHeight by remember { mutableFloatStateOf(0f) }
        val cutout = remember(targetBounds, pad) {
                Rect(
                        left = (targetBounds.left - pad).coerceAtLeast(0f),
                        top = (targetBounds.top - pad).coerceAtLeast(0f),
                        right = targetBounds.right + pad,
                        bottom = targetBounds.bottom + pad,
                )
        }
        val cornerPx = cutoutCornerRadiusDp?.let { with(density) { it.toPx() } } ?: (cutout.height / 2f)
        Box(
                modifier.onGloballyPositioned { containerHeight = it.size.height.toFloat() }
                        .pointerInput(cutout) {
                                detectTapGestures { offset ->
                                        if (cutout.contains(offset)) onAction()
                                        else onSkip()
                                }
                        }
        ) {
                Canvas(
                        Modifier.fillMaxSize()
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                ) {
                        drawRect(Color.Black.copy(alpha = 0.72f))
                        drawRoundRect(
                                color = Color.Transparent,
                                topLeft = Offset(cutout.left, cutout.top),
                                size = Size(cutout.width, cutout.height),
                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                                blendMode = BlendMode.Clear,
                        )
                        drawRoundRect(
                                color = Color.White.copy(alpha = 0.65f),
                                topLeft = Offset(cutout.left, cutout.top),
                                size = Size(cutout.width, cutout.height),
                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                                style = Stroke(width = 1.5.dp.toPx()),
                        )
                }
                val cardModifier =
                        if (placeCardAbove && containerHeight > 0f) {
                                val bottomDp = with(density) {
                                        (containerHeight - cutout.top + cardGap).coerceAtLeast(16f).toDp()
                                }
                                Modifier.align(Alignment.BottomCenter)
                                        .padding(bottom = bottomDp, start = 16.dp, end = 16.dp)
                        } else {
                                val topDp = with(density) { (cutout.bottom + cardGap).toDp() }
                                Modifier.align(Alignment.TopCenter)
                                        .padding(top = topDp, start = 16.dp, end = 16.dp)
                        }
                Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF0A0B0F).copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        shadowElevation = 14.dp,
                        modifier = cardModifier.fillMaxWidth(),
                ) {
                        Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                                Text(
                                        text = badge,
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                        text = title,
                                        color = Color.White,
                                        fontSize = 16.5.sp,
                                        fontWeight = FontWeight.Bold,
                                )
                                Text(
                                        text = body,
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp,
                                )
                                Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically,
                                ) {
                                        TextButton(onClick = onSkip) {
                                                Text(skipLabel, color = Color.White.copy(alpha = 0.65f))
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Button(
                                                onClick = onAction,
                                                colors = ButtonDefaults.buttonColors(
                                                        containerColor = Color.White,
                                                        contentColor = Color(0xFF0A0B0F),
                                                ),
                                                shape = CircleShape,
                                        ) {
                                                Text(actionLabel, fontWeight = FontWeight.Bold)
                                        }
                                }
                        }
                }
        }
}
