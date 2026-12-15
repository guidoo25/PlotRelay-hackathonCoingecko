package com.example.plotrelay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedScreen(
        state: PanelState,
        bloc: PanelBloc,
        listState: LazyListState = rememberLazyListState(),
        onAgent: () -> Unit = {},
        onAgentBoundsChanged: (Rect) -> Unit = {},
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, bloc) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) bloc.refreshFeed(onResume = true)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val myProfileId = state.profile?.optString("id").orEmpty()
    var feedCarouselMode by rememberSaveable { mutableStateOf(false) }
    var lastFollowing by rememberSaveable { mutableStateOf(state.homeFollowing) }
    LaunchedEffect(state.homeFollowing) {
        if (lastFollowing != state.homeFollowing) {
            lastFollowing = state.homeFollowing
            if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                listState.scrollToItem(0)
            }
        }
    }

    val topHeaderHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 56.dp

    Box(
            Modifier.fillMaxSize()
                    .background(
                            Brush.verticalGradient(
                                    listOf(Color(0xFF141320), Color(0xFF0E1018), Color(0xFF12131D))
                            )
                    )
    ) {
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = state.refreshingFeed,
            onRefresh = { bloc.refreshFeed() },
            state = pull,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                Box(Modifier.align(Alignment.TopCenter).padding(top = topHeaderHeight)) {
                    if (state.refreshingFeed) {
                        PlotRelayLogoLoader(size = 36.dp)
                    } else {
                        PullToRefreshDefaults.Indicator(
                            state = pull, isRefreshing = false,
                            containerColor = Color(0xFF232433), color = Color(0xFFBAF776),
                        )
                    }
                }
            },
        ) {
            if (state.posts.isEmpty()) {
                Box(
                        Modifier.fillMaxSize().padding(top = topHeaderHeight, bottom = 96.dp).verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center,
                ) {
                    if (state.busy) {
                        PlotRelayLogoLoader(size = 34.dp)
                    } else {
                        Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(horizontal = 32.dp),
                        ) {
                            Text(
                                    tr(R.string.no_panels),
                                    color = Color.White.copy(alpha = .85f),
                                    fontSize = 15.sp,
                            )
                            if (state.homeFollowing) {
                                OutlinedButton(
                                        onClick = { bloc.dispatch(PanelEvent.Load("home", "")) },
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = .45f)),
                                        colors =
                                                ButtonDefaults.outlinedButtonColors(
                                                        contentColor = Color.White
                                                ),
                                ) { Text(tr(R.string.community)) }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topHeaderHeight + 4.dp, bottom = 110.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(
                            items = state.posts,
                            key = { it.optString("id").ifBlank { it.hashCode().toString() } },
                    ) { post ->
                        key(state.feedRevision) {
                            InstagramMosaicPost(
                                post = post,
                                bloc = bloc,
                                myProfileId = myProfileId,
                                feedCarouselMode = feedCarouselMode,
                            )
                        }
                    }
                }
            }

        }

        FeedTopOverlay(
                homeFollowing = state.homeFollowing,
                busy = state.busy,
                onSelectScope = { following ->
                    bloc.dispatch(PanelEvent.Load("home", if (following) "@following" else ""))
                },
                carouselMode = feedCarouselMode,
                onToggleLayout = { feedCarouselMode = !feedCarouselMode },
                onAgent = onAgent,
                onAgentBoundsChanged = onAgentBoundsChanged,
                modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun FeedTopOverlay(
        homeFollowing: Boolean,
        busy: Boolean,
        onSelectScope: (Boolean) -> Unit,
        carouselMode: Boolean,
        onToggleLayout: () -> Unit,
        onAgent: () -> Unit,
        onAgentBoundsChanged: (Rect) -> Unit = {},
        modifier: Modifier = Modifier,
) {
    Column(
            modifier.fillMaxWidth()
                    .background(
                            Brush.verticalGradient(
                                    listOf(
                                            Color(0xFF0E1018).copy(alpha = .94f),
                                            Color(0xFF0E1018).copy(alpha = .82f),
                                            Color.Transparent,
                                    )
                            )
                    )
                    .statusBarsPadding()
    ) {
        Row(
                Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.plotrelay_logo), null, Modifier.size(24.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                    "PlotRelay",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
            ) {
                TopFeedTab(
                        label = tr(R.string.following),
                        selected = homeFollowing,
                        onClick = { onSelectScope(true) },
                )
                TopFeedTab(
                        label = tr(R.string.community),
                        selected = !homeFollowing,
                        onClick = { onSelectScope(false) },
                )
            }
            Spacer(Modifier.width(6.dp))
            IconButton(
                    onClick = onAgent,
                    modifier = Modifier.size(34.dp).onGloballyPositioned {
                        onAgentBoundsChanged(it.boundsInRoot())
                    },
            ) {
                Icon(
                        Icons.Outlined.AutoAwesome,
                        tr(R.string.agent),
                        tint = Lime,
                        modifier = Modifier.size(20.dp)
                )
            }
            Surface(
                    onClick = onToggleLayout,
                    modifier = Modifier.size(40.dp, 36.dp),
                    shape = RoundedCornerShape(11.dp),
                    color = Lime,
                    contentColor = Color(0xFF151C11),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                            if (carouselMode) Icons.Outlined.GridView else Icons.Outlined.ViewCarousel,
                            tr(if (carouselMode) R.string.view_mosaic else R.string.view_carousel),
                            modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        if (busy) {
            LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = Lime,
                    trackColor = Color.Transparent,
            )
        }
    }
}

@Composable
private fun TopFeedTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
            modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
                text = label,
                color = if (selected) Color.White else Color.White.copy(alpha = .66f),
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Box(
                Modifier.width(24.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White else Color.Transparent)
        )
    }
}

@Composable
private fun InstagramMosaicPost(
        post: JSONObject,
        bloc: PanelBloc,
        myProfileId: String,
        feedCarouselMode: Boolean,
) {
    val context = LocalContext.current
    val spec = post.optJSONObject("spec") ?: PanelRepository.starter()
    val mosaic = spec.optJSONArray("blocks")?.takeIf { it.length() > 0 }
    val charts = spec.optJSONArray("charts")?.objects().orEmpty().ifEmpty {
        mosaic?.objects()?.flatMap { block ->
            block.optJSONArray("cells")?.objects().orEmpty().mapNotNull { it.optJSONObject("chart") }
        }.orEmpty()
    }
    val showCarousel = mosaic == null || (feedCarouselMode && charts.isNotEmpty())
    val mosaicHeight = mosaic?.let { PlotRelayMosaicRenderer.blockBottoms(it).lastOrNull() }
    val mosaicRatio =
            if (mosaic != null &&
                            mosaicHeight != null &&
                            mosaicHeight > 0 &&
                            (mosaic.length() > 1 ||
                                    mosaic.optJSONObject(0)?.optString("mode") == MosaicGrid.MODE)
            ) {
                PlotRelayMosaicRenderer.MOSAIC_WIDTH.toFloat() / mosaicHeight
            } else 1.15f

    var page by remember(post.optString("id"), feedCarouselMode) { mutableIntStateOf(0) }
    var burst by remember { mutableStateOf(false) }
    LaunchedEffect(burst) {
        if (burst) {
            kotlinx.coroutines.delay(600)
            burst = false
        }
    }

    val chartGestures =
            (if (!showCarousel || charts.size <= 1) Modifier
                    else
                            Modifier.pointerInput(post.optString("id"), charts.size) {
                                var displacement = 0f
                                detectHorizontalDragGestures(
                                        onDragStart = { displacement = 0f },
                                        onDragEnd = {
                                            if (kotlin.math.abs(displacement) > 24.dp.toPx()) {
                                                page =
                                                        (page + if (displacement < 0) 1 else -1)
                                                                .coerceIn(
                                                                        0,
                                                                        (charts.size - 1)
                                                                                .coerceAtLeast(0)
                                                                )
                                            }
                                        },
                                ) { change, amount ->
                                    change.consume()
                                    displacement += amount
                                }
                            })
                    .pointerInput(post.toString()) {
                        detectTapGestures(
                                onTap = { bloc.dispatch(PanelEvent.Open(post.getString("id"))) },
                                onDoubleTap = {
                                    if (!post.optBoolean("liked"))
                                            bloc.dispatch(PanelEvent.React(post, "like"))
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
                "transactions.h24" -> tr(R.string.metric_trades)
                else -> tr(R.string.metric_price)
            }

    val author = post.optJSONObject("author")
    val authorId = author?.optString("id").orEmpty()
    val authorName = author?.optString("name").orEmpty().ifBlank { "Plotter" }
    val authorAvatar = author?.optString("avatarUrl")?.takeIf { it.isNotBlank() && it != "null" }
    val authorWallet =
            if (author == null || author.isNull("wallet")) "" else author.optString("wallet")
    val authorVerified =
            author != null &&
                    !author.optBoolean("isGuest") &&
                    (author.optBoolean("verified") || isVerifiedWalletAddress(authorWallet))
    val ownsPanelWallet = authorVerified && panelMatchesAuthorWallet(spec, authorWallet)
    val openAuthor = runCatching { java.util.UUID.fromString(authorId) }.isSuccess
    val canFollow =
            openAuthor &&
                    myProfileId.isNotBlank() &&
                    myProfileId != "demo" &&
                    authorId != myProfileId
    val isFollowing = author?.optBoolean("isFollowing") == true

    Column(Modifier.fillMaxWidth()) {
        // Instagram-style author header row
        Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                    Modifier.weight(1f)
                            .then(
                                    if (openAuthor)
                                            Modifier.clickable {
                                                bloc.dispatch(PanelEvent.Profile(authorId))
                                            }
                                    else Modifier
                            ),
                    verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(authorName, 34, avatarUrl = authorAvatar)
                Column(Modifier.padding(start = 10.dp)) {
                    Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                                authorName,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                        )
                        if (authorVerified) VerifiedWalletIcon(size = 15.dp)
                    }
                    Text(
                            listOfNotNull(
                                            if (ownsPanelWallet)
                                                    "${tr(R.string.own_verified_wallet)} · ${shortWalletAddress(authorWallet)}"
                                            else if (authorVerified)
                                                    "${tr(R.string.verified_wallet)} · ${shortWalletAddress(authorWallet)}"
                                            else null,
                                            Intl.date(
                                                    post.optString("publishedAt"),
                                                    LocalAppLanguage.current.locale,
                                            )
                                                    ?: tr(R.string.just_now),
                                    )
                                    .joinToString(" · "),
                            color =
                                    if (ownsPanelWallet) Color(0xFF86EFAC)
                                    else Color.White.copy(alpha = .68f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (canFollow && author != null) {
                Surface(
                        onClick = { bloc.dispatch(PanelEvent.Follow(author)) },
                        shape = RoundedCornerShape(8.dp),
                        color =
                                if (isFollowing) Color.White.copy(alpha = .16f)
                                else Color.Transparent,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = .45f)),
                ) {
                    Text(
                            tr(if (isFollowing) R.string.following else R.string.follow),
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Full-width mosaic media keeping exact aspect ratio
        Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF171924),
                border = BorderStroke(1.dp, Color.White.copy(alpha = .12f)),
                modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp).aspectRatio(if (showCarousel) 1.15f else mosaicRatio),
        ) {
            Box(Modifier.fillMaxSize().then(chartGestures)) {
                val display =
                        if (!showCarousel) spec
                        else JSONObject().put("charts", JSONArray().put(chart ?: JSONObject()))
                Board(
                        display,
                        bloc.repository,
                        Modifier.fillMaxSize(),
                        single = showCarousel,
                        preview = post.optString("id").startsWith("demo-"),
                )
                androidx.compose.animation.AnimatedVisibility(
                        visible = burst,
                        modifier = Modifier.align(Alignment.Center),
                ) {
                    Icon(
                            Icons.Outlined.Favorite,
                            null,
                            tint = Color.White,
                            modifier = Modifier.size(64.dp),
                    )
                }
                if (showCarousel && charts.size > 1) {
                    Surface(
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = .55f),
                    ) {
                        Text(
                                "${page + 1}/${charts.size}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        // Minimalist Instagram-style action bar
        val actionTint = Color(0xFFE2E4EC)
        Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
        ) {
            val liked = post.optBoolean("liked")
            IconButton(
                    onClick = { bloc.dispatch(PanelEvent.React(post, "like")) },
                    modifier = Modifier.size(38.dp),
            ) {
                Icon(
                        if (liked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                        tr(R.string.like),
                        tint = if (liked) Color(0xFFFF4D6D) else actionTint,
                        modifier = Modifier.size(21.dp),
                )
            }
            val likes = post.optInt("likeCount")
            if (likes > 0) {
                Text(
                        Intl.number(likes, LocalAppLanguage.current.locale),
                        fontSize = 12.sp,
                        color = actionTint,
                        modifier = Modifier.padding(end = 4.dp),
                )
            }
            IconButton(
                    onClick = { bloc.dispatch(PanelEvent.Comments(post)) },
                    modifier = Modifier.size(38.dp),
            ) {
                Icon(
                        Icons.Outlined.ChatBubbleOutline,
                        tr(R.string.comments),
                        tint = actionTint,
                        modifier = Modifier.size(20.dp),
                )
            }
            val comments = post.optInt("commentCount")
            if (comments > 0) {
                Text(
                        Intl.number(comments, LocalAppLanguage.current.locale),
                        fontSize = 12.sp,
                        color = actionTint,
                        modifier = Modifier.padding(end = 4.dp),
                )
            }
            IconButton(
                    onClick = {
                        val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as
                                        ClipboardManager
                        clipboard.setPrimaryClip(
                                ClipData.newPlainText(
                                        "PlotRelay",
                                        "plotrelay://panel/${post.optString("id")}",
                                )
                        )
                    },
                    modifier = Modifier.size(38.dp),
            ) {
                Icon(
                        Icons.Outlined.NearMe,
                        tr(R.string.share),
                        tint = actionTint,
                        modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                    onClick = { bloc.dispatch(PanelEvent.Remix(post)) },
                    modifier = Modifier.size(38.dp),
            ) {
                Icon(
                        Icons.Outlined.Tune,
                        tr(R.string.reuse_panel),
                        tint = actionTint,
                        modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                    onClick = { bloc.task { pin(context, post, bloc.repository) } },
                    modifier = Modifier.size(38.dp),
            ) {
                Icon(
                        Icons.Outlined.PushPin,
                        tr(R.string.pin_home),
                        tint = actionTint,
                        modifier = Modifier.size(19.dp),
                )
            }
            val saved = post.optBoolean("saved")
            IconButton(
                    onClick = { bloc.dispatch(PanelEvent.React(post, "save")) },
                    modifier = Modifier.size(38.dp),
            ) {
                Icon(
                        if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        tr(R.string.save),
                        tint = if (saved) Lime else actionTint,
                        modifier = Modifier.size(20.dp),
                )
            }
        }

        // Caption row (title + optional remix/metric info)
        Column(
                modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp).clickable {
                            bloc.dispatch(PanelEvent.Open(post.getString("id")))
                        },
                verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                    panelTitle(post),
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
            )
            val sub =
                    listOfNotNull(
                                    if (!post.isNull("originalId")) "Remix" else null,
                                    metric.takeIf { mosaic == null },
                            )
                            .joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(
                        sub,
                        color = Color.White.copy(alpha = .58f),
                        fontSize = 11.sp,
                )
            }
        }

        HorizontalDivider(
                modifier = Modifier.padding(top = 12.dp),
                color = Color.White.copy(alpha = .08f),
        )
    }
}
