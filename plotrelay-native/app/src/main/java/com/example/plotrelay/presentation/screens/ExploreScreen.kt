package com.example.plotrelay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Explore(state: PanelState, bloc: PanelBloc) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableIntStateOf(0) }
    var posts by remember { mutableStateOf(state.posts) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query, category) {
        if (category == 5) return@LaunchedEffect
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
        if (category != 5) item {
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
                items(listOf(0, 5, 1, 2, 3, 4)) { index ->
                    val label =
                        listOf(
                            tr(R.string.filter_all),
                            tr(R.string.filter_price),
                            tr(R.string.metric_volume),
                            tr(R.string.filter_liquidity),
                            tr(R.string.filter_pools),
                            tr(R.string.explore_wallet),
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
        if (category == 5) walletExplorer(bloc)
        else if (category == 4)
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
