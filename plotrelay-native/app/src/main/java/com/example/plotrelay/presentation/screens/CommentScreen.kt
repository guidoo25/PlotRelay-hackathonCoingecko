package com.example.plotrelay

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun Comments(state: PanelState, bloc: PanelBloc) {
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
