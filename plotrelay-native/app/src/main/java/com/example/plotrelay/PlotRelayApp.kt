package com.example.plotrelay

import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal val Violet = Color(0xFF7552CC)
internal val Lime = Color(0xFFB8FF8D)
internal val Ink = Color(0xFF252630)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.text.ExperimentalTextApi::class)
@Composable
fun PlotRelayApp(bloc: PanelBloc, connect: () -> Unit) {
    val state by bloc.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var settings by remember { mutableStateOf(false) }
    var endpoint by remember { mutableStateOf(bloc.repository.base) }
    var agent by remember { mutableStateOf(false) }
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
                        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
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
    val activity = androidx.activity.compose.LocalActivity.current
    SideEffect {
        activity?.let {
            androidx.core.view.WindowCompat.getInsetsController(it.window, it.window.decorView)
                .apply {
                    isAppearanceLightStatusBars = state.route !in listOf("home", "login")
                    isAppearanceLightNavigationBars = state.route != "login"
                }
        }
    }
    MaterialTheme(colorScheme = colors, typography = typography) {
        val editor = state.route == "editor"
        val home = state.route == "home"
        BackHandler(state.route !in listOf("home", "login")) {
            bloc.dispatch(PanelEvent.Load("home"))
        }
        Box(
            Modifier.fillMaxSize()
                .background(if (state.route == "login") Color(0xFF8C61D1) else colors.background)
        ) {
            Column(Modifier.fillMaxSize()) {
                if (state.route == "login")
                    Login(
                        state.busy,
                        connect,
                        { bloc.dispatch(PanelEvent.Demo) },
                        { bloc.dispatch(PanelEvent.Demo) },
                    )
                else {
                    if (home) CommunityHeader(state, bloc, { agent = true }, connect)
                    else
                        Row(
                            Modifier.fillMaxWidth()
                                .background(colors.surface)
                                .statusBarsPadding()
                                .height(64.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (editor || state.route in listOf("detail", "comments", "user"))
                                IconButton(onClick = { bloc.dispatch(PanelEvent.Load("home")) }) {
                                    Icon(Icons.Outlined.ChevronLeft, tr(R.string.back))
                                }
                            Text(
                                when (state.route) {
                                    "saved" -> tr(R.string.saved)
                                    "explore" -> tr(R.string.community)
                                    "profile" -> tr(R.string.my_profile)
                                    "editor" ->
                                        if (state.selected != null) tr(R.string.reuse_panel)
                                        else tr(R.string.create_panel)
                                    "comments" -> tr(R.string.comments)
                                    else -> tr(R.string.panel)
                                },
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            if (editor)
                                TextButton(onClick = { agent = true }) {
                                    Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(16.dp))
                                    Text(tr(R.string.ai_agent), fontSize = 13.sp)
                                }
                            if (editor) LanguagePicker(compact = true, contentColor = Violet)
                            else
                                IconButton(onClick = { settings = true }) {
                                    Icon(Icons.Outlined.Settings, tr(R.string.settings))
                                }
                        }
                    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                    when (state.route) {
                        "editor" -> Editor(state, bloc)
                        "comments" -> Comments(state, bloc)
                        "detail" ->
                            state.selected?.let { post ->
                                LazyColumn(
                                    contentPadding =
                                        PaddingValues(
                                            start = 14.dp,
                                            end = 14.dp,
                                            top = 18.dp,
                                            bottom = 110.dp,
                                        )
                                ) {
                                    item { Post(post, bloc, true) }
                                }
                            }
                        "explore" -> Explore(state, bloc)
                        else ->
                            LazyColumn(
                                contentPadding =
                                    PaddingValues(
                                        start = 14.dp,
                                        end = 14.dp,
                                        top = 20.dp,
                                        bottom = 112.dp,
                                    ),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                if (state.route == "profile" || state.route == "user")
                                    item {
                                        Profile(
                                            if (state.route == "user") state.viewedProfile
                                            else state.profile,
                                            bloc,
                                            state.route == "profile",
                                            connect,
                                        )
                                    }
                                if (state.posts.isEmpty() && !state.busy)
                                    item { Text(tr(R.string.no_panels), Modifier.padding(20.dp)) }
                                items(state.posts, key = { it.optString("id") }) {
                                    Post(
                                        it,
                                        bloc,
                                        state.route in listOf("saved", "profile", "user"),
                                    )
                                }
                            }
                    }
                }
            }
            if (state.route != "login")
                FloatingNavigation(
                    state,
                    bloc,
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
                )
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp))
        }
        if (settings)
            AlertDialog(
                onDismissRequest = { settings = false },
                title = { Text(tr(R.string.settings)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        LanguagePicker()
                        HorizontalDivider()
                        Text(tr(R.string.backend), style = MaterialTheme.typography.labelLarge)
                        OutlinedTextField(
                            endpoint,
                            { endpoint = it },
                            label = { Text(tr(R.string.api_url)) },
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            bloc.repository.base = endpoint
                            settings = false
                            bloc.dispatch(PanelEvent.Load(state.tab))
                        }
                    ) {
                        Text(tr(R.string.save))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { settings = false }) { Text(tr(R.string.cancel)) }
                },
            )
        if (agent) AgentChatSheet(bloc) { agent = false }
    }
}

@Composable
private fun FloatingNavigation(state: PanelState, bloc: PanelBloc, modifier: Modifier) {
    Surface(
        modifier.padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth().height(64.dp),
        shape = RoundedCornerShape(36.dp),
        color = Color.White.copy(alpha = .97f),
        shadowElevation = 12.dp,
    ) {
        if (state.route == "editor")
            Row(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { bloc.dispatch(PanelEvent.Load("home")) }) {
                    Icon(Icons.Outlined.ChevronLeft, tr(R.string.back))
                }
                Text(
                    if (state.selected != null) tr(R.string.reuse_panel)
                    else tr(R.string.create_panel),
                    Modifier.weight(1f),
                    fontSize = 14.sp,
                )
                FilledIconButton(
                    onClick = { bloc.dispatch(PanelEvent.Publish) },
                    enabled = !state.busy,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Ink),
                ) {
                    Icon(Icons.Outlined.Check, tr(R.string.publish), tint = Color.White)
                }
            }
        else
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf("home" to Icons.Outlined.Home, "saved" to Icons.Outlined.BookmarkBorder)
                    .forEach { (tab, icon) -> NavItem(tab, icon, state, bloc) }
                FilledIconButton(
                    onClick = {
                        bloc.dispatch(PanelEvent.Draft(PanelRepository.starter(), ""))
                        bloc.dispatch(PanelEvent.Navigate("editor"))
                    },
                    modifier = Modifier.size(46.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Ink),
                ) {
                    Icon(Icons.Outlined.Add, tr(R.string.create_panel), tint = Color.White)
                }
                NavItem("explore", Icons.Outlined.Hexagon, state, bloc)
                Box(
                    Modifier.size(48.dp).clickable { bloc.dispatch(PanelEvent.Load("profile")) },
                    contentAlignment = Alignment.Center,
                ) {
                    Avatar(state.profile?.optString("name") ?: "PH", 30)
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
            tint = if (state.tab == tab) Ink else Color.LightGray,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier.size(4.dp)
                .background(if (state.tab == tab) Lime else Color.Transparent, CircleShape)
        )
    }
}

@Composable
internal fun Avatar(name: String, size: Int = 38, index: Int = 0) {
    val color = listOf(Color(0xFFC2D8BE), Color(0xFFDDD0F4), Color(0xFFFFDAB3))[index % 3]
    Box(
        Modifier.size(size.dp).background(color, CircleShape).padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.filter { it.isLetter() }.take(2).uppercase(),
            fontSize = (size * .30).sp,
            color = Ink,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun CommunityHeader(
    state: PanelState,
    bloc: PanelBloc,
    agent: () -> Unit,
    connect: () -> Unit,
) {
    var following by remember { mutableStateOf(false) }
    Surface(
        color = Color(0xFF252525),
        shape = RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp),
        shadowElevation = 10.dp,
    ) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp, bottom = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val context = LocalContext.current
                val logo = remember {
                    context.assets
                        .open("exec-8394d426-b635-4834-85ca-ef006bbc8099.png")
                        .use(BitmapFactory::decodeStream)
                }
                Box(
                    Modifier.size(38.dp).background(Color(0xFF363740), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    logo?.let { Image(it.asImageBitmap(), "PlotRelay", Modifier.size(28.dp)) }
                }
                Text(
                    "PlotRelay",
                    Modifier.weight(1f).padding(start = 10.dp),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                )
                Surface(onClick = agent, color = Violet, shape = CircleShape) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.AutoAwesome,
                            null,
                            tint = Lime,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            tr(R.string.agent),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
                HeaderButton(Icons.Outlined.Search, tr(R.string.search)) {
                    bloc.dispatch(PanelEvent.Load("explore"))
                }
                HeaderButton(Icons.Outlined.AccountBalanceWallet, tr(R.string.wallet)) {
                    if (state.profile != null) bloc.dispatch(PanelEvent.Load("profile"))
                    else connect()
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, top = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier.clickable {
                            bloc.dispatch(PanelEvent.Draft(PanelRepository.starter(), ""))
                            bloc.dispatch(PanelEvent.Navigate("editor"))
                        },
                ) {
                    Box(
                        Modifier.size(58.dp).background(Color(0xFF363740), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.StackedLineChart, null, tint = Color.White)
                    }
                    Text(
                        tr(R.string.create_panel),
                        color = Color.White,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                val authors =
                    state.posts
                        .mapNotNull { it.optJSONObject("author") }
                        .distinctBy { it.optString("name") }
                authors.take(4).forEachIndexed { index, author ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier =
                            Modifier.clickable {
                                val id = author.optString("id")
                                if (id.isNotEmpty() && !state.demo)
                                    bloc.dispatch(PanelEvent.Profile(id))
                            },
                    ) {
                        Box(Modifier.border(2.dp, Violet, CircleShape).padding(3.dp)) {
                            Avatar(author.optString("name"), 50, index)
                        }
                        Text(
                            author.optString("name"),
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 6.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(tr(R.string.community), tr(R.string.following)).forEachIndexed { index, label
                    ->
                    Column(
                        Modifier.padding(end = 20.dp).clickable {
                            following = index == 1
                            bloc.dispatch(
                                PanelEvent.Load("home", if (following) "@following" else "")
                            )
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            label,
                            color = if (following == (index == 1)) Color.White else Color.Gray,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            Modifier.width(22.dp)
                                .height(3.dp)
                                .background(
                                    if (following == (index == 1)) Lime else Color.Transparent,
                                    CircleShape,
                                )
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    tr(R.string.coingecko_data),
                    Modifier.background(Color(0xFF343434), CircleShape)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    fontSize = 10.sp,
                    color = Color.LightGray,
                )
            }
        }
    }
}

@Composable
private fun HeaderButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    click: () -> Unit,
) {
    IconButton(
        onClick = click,
        modifier =
            Modifier.padding(start = 7.dp).size(36.dp).background(Color(0xFF363740), CircleShape),
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Login(busy: Boolean, connect: () -> Unit, demo: () -> Unit, browse: () -> Unit) {
    var wallets by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val logo = remember {
        context.assets
            .open("exec-8394d426-b635-4834-85ca-ef006bbc8099.png")
            .use(BitmapFactory::decodeStream)
    }
    Column(
        Modifier.fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            logo?.let { Image(it.asImageBitmap(), "PlotRelay", Modifier.size(32.dp)) }
            Text(
                "PlotRelay",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
            )
            Spacer(Modifier.weight(1f))
            LanguagePicker(compact = true)
        }
        Spacer(Modifier.height(32.dp))
        Text(
            tr(R.string.login_title),
            fontSize = 32.sp,
            lineHeight = 35.sp,
            letterSpacing = (-1).sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            tr(R.string.login_description),
            fontSize = 15.5.sp,
            lineHeight = 21.sp,
            color = Color.White.copy(alpha = .86f),
        )
        OrbitWave(Modifier.padding(top = 18.dp).width(240.dp).height(58.dp))
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Phantom", "Solflare", "MetaMask").forEach { wallet ->
                Surface(
                    onClick = connect,
                    modifier = Modifier.weight(1f),
                    color = Color.White.copy(alpha = .2f),
                    shape = CircleShape,
                ) {
                    Row(
                        Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WalletMark(wallet)
                        Text(
                            " $wallet",
                            fontSize = 12.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Surface(
            onClick = { wallets = true },
            color = Color.White.copy(alpha = .2f),
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                tr(R.string.see_all),
                Modifier.padding(10.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = connect,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(58.dp),
            colors =
                ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Violet),
        ) {
            WalletMark("Phantom")
            Text(
                tr(R.string.connect_with_wallet),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Outlined.ArrowForward, null, Modifier.size(20.dp))
        }
        Spacer(Modifier.height(14.dp))
        TextButton(onClick = browse, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(
                tr(R.string.browse_guest),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
            )
        }
        Text(
            tr(R.string.login_footer),
            color = Color.White.copy(alpha = .62f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
        )
    }
    if (wallets)
        AlertDialog(
            onDismissRequest = { wallets = false },
            title = { Text(tr(R.string.connect_wallet)) },
            text = {
                Column {
                    listOf("Phantom", "Solflare", "MetaMask").forEach { name ->
                        TextButton(
                            onClick = {
                                wallets = false
                                connect()
                            }
                        ) {
                            WalletMark(name)
                            Text("  $name")
                        }
                    }
                    TextButton(
                        onClick = {
                            wallets = false
                            demo()
                        }
                    ) {
                        Text(tr(R.string.app_preview))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { wallets = false }) { Text(tr(R.string.close)) }
            },
        )
}

@Composable
private fun WalletMark(name: String) {
    val context = LocalContext.current
    val index = listOf("Phantom", "Solflare", "MetaMask").indexOf(name).coerceAtLeast(0)
    val paths =
        listOf(
            "wallets-icons/images.png",
            "wallets-icons/Copia de images 2.png",
            "wallets-icons/Copia de images.png",
        )
    val bitmap =
        remember(name) {
            runCatching { context.assets.open(paths[index]).use(BitmapFactory::decodeStream) }
                .getOrNull()
        }
    bitmap?.let { Image(it.asImageBitmap(), name, Modifier.size(22.dp)) }
}

@Composable
private fun OrbitWave(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        for (i in 0..23) {
            val x = size.width * i / 24
            val y = size.height * .5f - kotlin.math.sin(i / 3.8f).toFloat() * size.height * .22f
            drawCircle(
                Color.White.copy(alpha = .35f),
                if (i % 6 == 0) 4f else 2f,
                androidx.compose.ui.geometry.Offset(x, y),
            )
        }
        drawCircle(
            Lime,
            7.dp.toPx(),
            androidx.compose.ui.geometry.Offset(size.width * .72f, size.height * .4f),
        )
        drawCircle(
            Color.White,
            8.dp.toPx(),
            androidx.compose.ui.geometry.Offset(size.width * .72f, size.height * .4f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()),
        )
    }
}

@Composable
private fun Post(post: JSONObject, bloc: PanelBloc, expanded: Boolean) {
    val context = LocalContext.current
    val spec = post.optJSONObject("spec") ?: PanelRepository.starter()
    val charts = spec.optJSONArray("charts")?.objects().orEmpty()
    var page by remember(post.optString("id")) { mutableIntStateOf(0) }
    var burst by remember { mutableStateOf(false) }
    LaunchedEffect(burst) {
        if (burst) {
            kotlinx.coroutines.delay(600)
            burst = false
        }
    }
    val chartGestures =
        Modifier.pointerInput(post.optString("id"), charts.size) {
                var displacement = 0f
                detectHorizontalDragGestures(
                    onDragStart = { displacement = 0f },
                    onDragEnd = {
                        if (kotlin.math.abs(displacement) > 24.dp.toPx())
                            page =
                                (page + if (displacement < 0) 1 else -1).coerceIn(
                                    0,
                                    (charts.size - 1).coerceAtLeast(0),
                                )
                    },
                ) { change, amount ->
                    change.consume()
                    displacement += amount
                }
            }
            .pointerInput(post.toString()) {
                detectTapGestures(
                    onTap = { bloc.dispatch(PanelEvent.Open(post.getString("id"))) },
                    onDoubleTap = {
                        if (!post.optBoolean("liked")) bloc.dispatch(PanelEvent.React(post, "like"))
                        burst = true
                    },
                )
            }
    val chart = charts.getOrNull(page) ?: charts.firstOrNull()
    val metric =
        when (chart?.optString("metric")) {
            "reserve_in_usd" -> tr(R.string.metric_liquidity)
            "volume_interval_usd" -> tr(R.string.metric_hour_volume)
            "volume_usd.h24" -> tr(R.string.metric_volume)
            else -> tr(R.string.metric_price)
        }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color(0xFFFCFCFF),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp, start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val author = post.optJSONObject("author")
                Avatar(author?.optString("name") ?: "PL", 40)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(
                        author?.optString("name") ?: "Plotter",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        listOfNotNull(
                                Intl.date(
                                    post.optString("publishedAt"),
                                    LocalAppLanguage.current.locale,
                                ) ?: tr(R.string.just_now),
                                if (post.has("originalId")) "Remix" else null,
                                metric,
                            )
                            .joinToString(" · "),
                        fontSize = 11.sp,
                        color = Color(0xFF9498B8),
                        maxLines = 1,
                    )
                }
                IconButton(onClick = { bloc.dispatch(PanelEvent.React(post, "save")) }) {
                    Icon(
                        if (post.optBoolean("saved")) Icons.Outlined.Bookmark
                        else Icons.Outlined.BookmarkBorder,
                        tr(R.string.save),
                        tint = Ink,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Box(
                Modifier.fillMaxWidth()
                    .height(256.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF252525))
                    .then(chartGestures)
            ) {
                val display =
                    if (spec.has("blocks")) spec
                    else JSONObject().put("charts", JSONArray().put(chart ?: JSONObject()))
                Board(
                    display,
                    bloc.repository,
                    Modifier.fillMaxSize(),
                    single = !spec.has("blocks"),
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = burst,
                    modifier = Modifier.align(Alignment.Center),
                    enter = androidx.compose.animation.scaleIn(),
                    exit = androidx.compose.animation.scaleOut(),
                ) {
                    Icon(
                        Icons.Outlined.Favorite,
                        null,
                        tint = Color.White,
                        modifier = Modifier.size(80.dp),
                    )
                }
                if (!spec.has("blocks")) {
                    Column(
                        Modifier.align(Alignment.BottomEnd)
                            .padding(9.dp)
                            .width(44.dp)
                            .background(Color.Black.copy(alpha = .5f), RoundedCornerShape(28.dp))
                            .border(.7.dp, Color.White.copy(alpha = .3f), RoundedCornerShape(28.dp))
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        IconButton(
                            onClick = {
                                val clipboard =
                                    context.getSystemService(Context.CLIPBOARD_SERVICE)
                                        as ClipboardManager
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText(
                                        "PlotRelay",
                                        "plotrelay://panel/${post.optString("id")}",
                                    )
                                )
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                Icons.Outlined.NearMe,
                                tr(R.string.share),
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        IconButton(
                            onClick = { bloc.dispatch(PanelEvent.Comments(post)) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Outlined.ChatBubbleOutline,
                                tr(R.string.comments),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            Intl.number(
                                post.optInt("commentCount"),
                                LocalAppLanguage.current.locale,
                            ),
                            color = Color.White,
                            fontSize = 11.sp,
                        )
                        IconButton(
                            onClick = { bloc.dispatch(PanelEvent.React(post, "like")) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                if (post.optBoolean("liked")) Icons.Outlined.Favorite
                                else Icons.Outlined.FavoriteBorder,
                                tr(R.string.like),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            Intl.number(post.optInt("likeCount"), LocalAppLanguage.current.locale),
                            color = Color.White,
                            fontSize = 11.sp,
                        )
                    }
                    Row(
                        Modifier.align(Alignment.BottomStart).padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        charts.forEachIndexed { index, _ ->
                            Box(
                                Modifier.width(if (index == page) 22.dp else 6.dp)
                                    .height(5.dp)
                                    .background(
                                        if (index == page) Lime else Color.White.copy(alpha = .4f),
                                        CircleShape,
                                    )
                                    .clickable { page = index }
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    metric,
                    Modifier.background(Color(0xFFF0F2F6), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 11.sp,
                )
                Surface(
                    onClick = { bloc.dispatch(PanelEvent.Remix(post)) },
                    color = Color(0xFFF4F0FC),
                    shape = CircleShape,
                ) {
                    Row(
                        Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(12.dp), tint = Violet)
                        Text(tr(R.string.reuse_panel), fontSize = 11.sp, color = Violet)
                    }
                }
            }
            if (expanded)
                Surface(
                    onClick = { bloc.task { pin(context, post, bloc.repository) } },
                    shape = CircleShape,
                    color = Ink,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Widgets,
                            null,
                            tint = Lime,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            tr(R.string.pin_home),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            Text(
                panelTitle(post),
                Modifier.padding(start = 4.dp, end = 20.dp, top = 12.dp, bottom = 8.dp).clickable {
                    bloc.dispatch(PanelEvent.Open(post.getString("id")))
                },
                fontSize = 15.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.ChatBubbleOutline,
                    null,
                    Modifier.size(12.dp),
                    tint = Color.Gray,
                )
                Text(
                    plural(R.plurals.view_comments, post.optInt("commentCount")),
                    Modifier.weight(1f).clickable { bloc.dispatch(PanelEvent.Comments(post)) },
                    fontSize = 12.sp,
                    color = Color(0xFF9498B8),
                )
                Text(
                    plural(R.plurals.chart_count, charts.size),
                    fontSize = 11.sp,
                    color = Color(0xFF9498B8),
                )
            }
        }
    }
}

@Composable
internal fun Board(
    spec: JSONObject,
    repository: PanelRepository,
    modifier: Modifier = Modifier,
    single: Boolean = false,
) {
    BoxWithConstraints(modifier) {
        val width = (maxWidth.value * 2).toInt().coerceIn(120, 1600)
        val height =
            if (maxHeight.value.isFinite()) (maxHeight.value * 2).toInt().coerceIn(120, 1600)
            else 520
        if (single) {
            val renderer by
                produceState<PlotRelayMosaicRenderer?>(
                    null,
                    spec.toString(),
                    repository.base,
                    LocalAppLanguage.current,
                ) {
                    value = repository.prepareRenderer(spec, single = true)
                }
            val description = tr(R.string.market_panel)
            if (renderer != null) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { AnimatedChartView(it) },
                    modifier = Modifier.fillMaxSize(),
                    update = { view ->
                        view.renderer = renderer
                        view.chart = spec.optJSONArray("charts")?.optJSONObject(0) ?: JSONObject()
                        view.description = description
                        view.invalidate()
                    },
                )
            } else
                Box(
                    Modifier.fillMaxSize().background(Color(0xFF252525)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Violet, modifier = Modifier.size(24.dp))
                }
            return@BoxWithConstraints
        }
        val bitmap by
            produceState<Bitmap?>(
                null,
                spec.toString(),
                repository.base,
                width,
                height,
                LocalAppLanguage.current,
            ) {
                value = repository.render(spec, single, width, height)
            }
        bitmap?.let {
            Image(
                it.asImageBitmap(),
                tr(R.string.market_panel),
                Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        }
            ?: Box(
                Modifier.fillMaxSize().background(Color(0xFF252525)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Violet, modifier = Modifier.size(24.dp))
            }
    }
}

@Composable
private fun Comments(state: PanelState, bloc: PanelBloc) {
    var body by rememberSaveable { mutableStateOf("") }
    Column(Modifier.padding(16.dp)) {
        Row {
            OutlinedTextField(
                body,
                { body = it },
                Modifier.weight(1f),
                label = { Text(tr(R.string.comment)) },
            )
            IconButton(
                onClick = {
                    bloc.dispatch(PanelEvent.Comment(body))
                    body = ""
                }
            ) {
                Icon(Icons.Outlined.Send, tr(R.string.send))
            }
        }
        LazyColumn {
            items(state.comments) {
                Text(
                    it.optString("name") + " · " + it.optString("body"),
                    Modifier.padding(vertical = 12.dp),
                )
            }
        }
    }
}

private suspend fun pin(context: Context, post: JSONObject, repository: PanelRepository) {
    val base = repository.base
    val spec = post.getJSONObject("spec").copyJson()
    spec.put("blocks", PanelRepository.layout(spec))
    context
        .getSharedPreferences("PlotRelayWidget", Context.MODE_PRIVATE)
        .edit()
        .putString("panel_id", post.getString("id"))
        .putString("panel_api_base", base)
        .putString("panel_spec", spec.toString())
        .apply()
    repository.render(spec, cacheForWidget = true)?.let { bitmap ->
        withContext(Dispatchers.IO) {
            val file = File(context.filesDir, "pinned-panel.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            context
                .getSharedPreferences("PlotRelayWidget", Context.MODE_PRIVATE)
                .edit()
                .putString("panel_image", file.absolutePath)
                .commit()
        }
    }
    WorkManager.getInstance(context)
        .enqueue(OneTimeWorkRequestBuilder<PlotRelayPriceWorker>().build())
    val manager = AppWidgetManager.getInstance(context)
    if (manager.isRequestPinAppWidgetSupported) {
        val preview = android.widget.RemoteViews(context.packageName, R.layout.plotrelay_widget)
        val file = File(context.filesDir, "pinned-panel.png")
        if (file.exists())
            preview.setImageViewBitmap(
                R.id.widget_image,
                BitmapFactory.decodeFile(file.absolutePath),
            )
        val extras =
            android.os.Bundle().apply {
                putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview)
            }
        manager.requestPinAppWidget(
            ComponentName(context, PlotRelayWidgetProvider::class.java),
            extras,
            null,
        )
    }
}

@Composable
private fun Explore(state: PanelState, bloc: PanelBloc) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableIntStateOf(0) }
    var posts by remember { mutableStateOf(state.posts) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query, category) {
        kotlinx.coroutines.delay(300)
        if (category == 4) bloc.dispatch(PanelEvent.Load("explore", query))
        else if (state.demo)
            posts =
                state.posts.filter {
                    it.optString("title").contains(query, true) ||
                        it.optJSONObject("author")?.optString("name")?.contains(query, true) == true
                }
        else
            runCatching { posts = bloc.repository.rows("feed?q=${PanelRepository.encode(query)}") }
                .onFailure { error = it.message }
    }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            OutlinedTextField(
                query,
                { query = it.take(100) },
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                placeholder = { Text(tr(R.string.search_posts), fontSize = 14.sp) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Color.Gray) },
                shape = RoundedCornerShape(24.dp),
                colors =
                    OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.White,
                        focusedContainerColor = Color.White,
                        unfocusedBorderColor = Color(0xFFE2E4EC),
                    ),
            )
        }
        item {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(5) { index ->
                    val label =
                        listOf(
                            tr(R.string.filter_all),
                            tr(R.string.filter_price),
                            tr(R.string.metric_volume),
                            tr(R.string.filter_liquidity),
                            tr(R.string.filter_pools),
                        )[index]
                    Surface(
                        onClick = { category = index },
                        shape = CircleShape,
                        color = if (category == index) Ink else Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E4EC)),
                    ) {
                        Text(
                            label,
                            Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            fontSize = 13.sp,
                            color = if (category == index) Color.White else Ink,
                        )
                    }
                }
            }
        }
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        if (category == 4)
            items(state.pools) { pool ->
                val attrs = pool.optJSONObject("attributes") ?: pool
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E4EC)),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).background(Ink, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Bolt, null, tint = Lime)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(
                                attrs.optString("name"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                attrs.optString("address"),
                                maxLines = 1,
                                fontSize = 11.sp,
                                color = Color.Gray,
                            )
                        }
                        TextButton(
                            onClick = {
                                val spec = PanelRepository.starter()
                                spec
                                    .getJSONArray("charts")
                                    .getJSONObject(0)
                                    .put("pool", attrs.getString("address"))
                                bloc.dispatch(PanelEvent.Draft(spec, attrs.optString("name")))
                                bloc.dispatch(PanelEvent.Navigate("editor"))
                            }
                        ) {
                            Text(tr(R.string.create_panel), fontSize = 11.sp)
                        }
                    }
                }
            }
        else {
            val metric =
                when (category) {
                    1 -> "base_token_price_usd"
                    2 -> "volume_usd.h24"
                    3 -> "reserve_in_usd"
                    else -> null
                }
            val filtered =
                posts.filter { post ->
                    metric == null ||
                        post.optJSONObject("spec")?.optJSONArray("charts")?.objects()?.any {
                            it.optString("metric") == metric
                        } == true
                }
            if (filtered.isEmpty())
                item {
                    Text(
                        tr(R.string.no_matches),
                        Modifier.padding(vertical = 48.dp),
                        color = Color.Gray,
                    )
                }
            items(filtered, key = { it.optString("id") }) { Post(it, bloc, false) }
        }
    }
}

@Composable
private fun Profile(profile: JSONObject?, bloc: PanelBloc, own: Boolean, connect: () -> Unit) {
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
        Text(
            name.ifBlank { tr(R.string.your_profile) },
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
        )
        val wallet = profile?.optString("wallet").orEmpty()
        val short = if (wallet.length > 12) wallet.take(5) + "…" + wallet.takeLast(4) else wallet
        Text(
            "@$short · " +
                (if (profile?.has("demoBioResource") == true) tr(profile.getInt("demoBioResource"))
                else bio.ifBlank { tr(R.string.creator) }),
            fontSize = 12.5.sp,
            color = Color.Gray,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (profile == null) Button(connect) { Text(tr(R.string.connect_wallet)) }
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

@Composable
private fun panelTitle(post: JSONObject): String =
    if (post.has("demoTitleResource")) tr(post.getInt("demoTitleResource"))
    else post.optString("title")
