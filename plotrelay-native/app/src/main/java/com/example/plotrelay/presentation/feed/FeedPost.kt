package com.example.plotrelay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private val VerifiedGreen = Color(0xFF15803D)
private val VerifiedTint = Color(0xFFECFDF5)
private val VerifiedBorder = Color(0xFFBBF7D0)

@Composable
internal fun VerifiedWalletIcon(size: Dp = 15.dp) {
    Icon(
        imageVector = Icons.Filled.Verified,
        contentDescription = tr(R.string.verified_wallet),
        tint = VerifiedGreen,
        modifier = Modifier.size(size),
    )
}

@Composable
internal fun VerifiedWalletPill(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = VerifiedTint,
        border = BorderStroke(1.dp, VerifiedBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VerifiedWalletIcon(size = 13.dp)
            Text(
                text = text,
                color = VerifiedGreen,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun isVerifiedWalletAddress(wallet: String): Boolean =
    wallet.matches(Regex("([1-9A-HJ-NP-Za-km-z]{32,44}|0x[0-9a-fA-F]{40})"))

internal fun shortWalletAddress(wallet: String): String =
    if (wallet.length > 12) wallet.take(5) + "…" + wallet.takeLast(4) else wallet

internal fun panelMatchesAuthorWallet(spec: JSONObject, authorWallet: String): Boolean {
    if (authorWallet.isBlank()) return false
    val wallets = mutableListOf<String>()
    spec.optJSONArray("charts")?.objects()?.forEach { chart ->
        chart.optString("portfolioWallet").takeIf { it.isNotBlank() }?.let(wallets::add)
    }
    spec.optJSONArray("blocks")?.objects()?.forEach { block ->
        block.optJSONArray("cells")?.objects()?.forEach { cell ->
            cell.optJSONObject("chart")?.optString("portfolioWallet")
                ?.takeIf { it.isNotBlank() }?.let(wallets::add)
            cell.optJSONObject("miniChart")?.optString("portfolioWallet")
                ?.takeIf { it.isNotBlank() }?.let(wallets::add)
        }
    }
    return wallets.isNotEmpty() && wallets.all { it == authorWallet }
}

@Composable
internal fun Post(post: JSONObject, bloc: PanelBloc, expanded: Boolean) {
    val context = LocalContext.current
    val postId = post.optString("id")
    val spec = post.optJSONObject("spec") ?: PanelRepository.starter()
    val mosaic = spec.optJSONArray("blocks")?.takeIf { it.length() > 0 }
    val rawCharts = spec.optJSONArray("charts")?.objects().orEmpty()
    val charts =
        remember(spec.toString()) {
            if (rawCharts.isNotEmpty()) rawCharts
            else mosaic?.objects()?.flatMap { block ->
                block.optJSONArray("cells")?.objects().orEmpty().mapNotNull { it.optJSONObject("chart") }
            }.orEmpty()
        }
    val showCarousel = mosaic == null
    val mosaicHeight = mosaic?.let { PlotRelayMosaicRenderer.blockBottoms(it).lastOrNull() }
    val mediaSize =
        if (!showCarousel && mosaic != null && mosaicHeight != null &&
            (mosaic.length() > 1 || mosaic.optJSONObject(0)?.optString("mode") == MosaicGrid.MODE)) {
            Modifier.aspectRatio(PlotRelayMosaicRenderer.MOSAIC_WIDTH.toFloat() / mosaicHeight)
        } else Modifier.height(276.dp)
    var page by remember(postId) { mutableIntStateOf(0) }
    var burst by remember { mutableStateOf(false) }
    LaunchedEffect(burst) {
        if (burst) {
            kotlinx.coroutines.delay(600)
            burst = false
        }
    }
    val chartGestures =
        (if (!showCarousel || charts.size <= 1) Modifier else
            Modifier.pointerInput(postId, charts.size) {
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
            })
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
            "transactions.h24" -> tr(R.string.metric_trades)
            else -> tr(R.string.metric_price)
        }
    Surface(
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        color = Color(0xFF14161D),
        contentColor = Color.White,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            val author = post.optJSONObject("author")
            val authorId = author?.optString("id").orEmpty()
            val authorWallet =
                if (author == null || author.isNull("wallet")) "" else author.optString("wallet")
            val authorVerified =
                author != null &&
                    !author.optBoolean("isGuest") &&
                    (author.optBoolean("verified") || isVerifiedWalletAddress(authorWallet))
            val ownsPanelWallet = authorVerified && panelMatchesAuthorWallet(spec, authorWallet)
            val openAuthor = runCatching { java.util.UUID.fromString(authorId) }.isSuccess

            // Full-bleed mosaic/chart occupying maximum width & height of the card
            Box(
                Modifier.fillMaxWidth()
                    .then(mediaSize)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(Color(0xFF0C0E13))
                    .then(chartGestures)
            ) {
                val display =
                    if (!showCarousel) spec
                    else JSONObject().put("charts", JSONArray().put(chart ?: JSONObject()))
                Board(
                    display,
                    bloc.repository,
                    Modifier.fillMaxSize(),
                    single = showCarousel,
                    preview = postId.startsWith("demo-"),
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
                if (showCarousel && charts.size > 1) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                    ) {
                        Text(
                            "${page + 1}/${charts.size}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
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

            // Compact bottom info + actions row
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).then(
                            if (openAuthor) Modifier.clickable { bloc.dispatch(PanelEvent.Profile(authorId)) }
                            else Modifier
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(
                            author?.optString("name") ?: "PL",
                            30,
                            avatarUrl = author?.optString("avatarUrl"),
                        )
                        Column(
                            Modifier.padding(start = 9.dp, end = 6.dp).clickable {
                                bloc.dispatch(PanelEvent.Open(post.getString("id")))
                            }
                        ) {
                            Text(
                                panelTitle(post),
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    author?.optString("name") ?: "Plotter",
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (authorVerified) VerifiedWalletIcon(size = 12.dp)
                                val publishedAt = if (post.isNull("publishedAt")) "" else post.optString("publishedAt")
                                Text(
                                    "· " + (if (publishedAt.isBlank()) tr(R.string.draft)
                                    else Intl.date(
                                        publishedAt,
                                        LocalAppLanguage.current.locale,
                                    ) ?: tr(R.string.just_now)),
                                    fontSize = 11.sp,
                                    color = if (ownsPanelWallet) Color(0xFF86EFAC) else Color.White.copy(alpha = 0.48f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { bloc.dispatch(PanelEvent.React(post, "save")) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            if (post.optBoolean("saved")) Icons.Outlined.Bookmark
                            else Icons.Outlined.BookmarkBorder,
                            tr(R.string.save),
                            tint = if (post.optBoolean("saved")) Lime else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val actionTint = Color.White.copy(alpha = 0.58f)
                    IconButton(
                        onClick = { bloc.dispatch(PanelEvent.React(post, "like")) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            if (post.optBoolean("liked")) Icons.Outlined.Favorite
                            else Icons.Outlined.FavoriteBorder,
                            tr(R.string.like),
                            tint = if (post.optBoolean("liked")) Color(0xFFFF4D6D) else actionTint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    val likes = post.optInt("likeCount")
                    if (likes > 0) {
                        Text(
                            Intl.number(likes, LocalAppLanguage.current.locale),
                            fontSize = 11.5.sp,
                            color = actionTint,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                    IconButton(
                        onClick = { bloc.dispatch(PanelEvent.Comments(post)) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Outlined.ChatBubbleOutline,
                            tr(R.string.comments),
                            tint = actionTint,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    val comments = post.optInt("commentCount")
                    if (comments > 0) {
                        Text(
                            Intl.number(comments, LocalAppLanguage.current.locale),
                            fontSize = 11.5.sp,
                            color = actionTint,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText(
                                    "PlotRelay",
                                    "plotrelay://panel/${post.optString("id")}",
                                )
                            )
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Outlined.NearMe,
                            tr(R.string.share),
                            tint = actionTint,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { bloc.dispatch(PanelEvent.Remix(post)) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Tune,
                            tr(R.string.reuse_panel),
                            tint = actionTint,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    IconButton(
                        onClick = { bloc.task { pin(context, post, bloc.repository) } },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Outlined.PushPin,
                            tr(R.string.pin_home),
                            tint = actionTint,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}
