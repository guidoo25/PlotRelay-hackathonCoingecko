package com.example.plotrelay

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun FeedScreen(state: PanelState, bloc: PanelBloc) {
    LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "feed-filters") {
            Row(
                    Modifier.padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (filter in listOf(false, true)) {
                    FilterChip(
                            selected = state.homeFollowing == filter,
                            onClick = {
                                bloc.dispatch(
                                        PanelEvent.Load("home", if (filter) "@following" else "")
                                )
                            },
                            label = {
                                Text(tr(if (filter) R.string.following else R.string.community))
                            },
                    )
                }
            }
        }
        if (state.posts.isEmpty() && !state.busy) {
            item { Text(tr(R.string.no_panels), Modifier.padding(20.dp)) }
        }
        items(state.posts, key = { it.optString("id") }) { post ->
            Box(Modifier.padding(horizontal = 14.dp)) { Post(post, bloc, false) }
        }
    }
}
