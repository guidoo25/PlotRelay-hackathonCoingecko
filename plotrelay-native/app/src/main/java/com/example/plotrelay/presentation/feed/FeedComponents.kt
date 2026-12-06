package com.example.plotrelay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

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
internal fun panelTitle(post: JSONObject): String =
    if (post.has("demoTitleResource")) tr(post.getInt("demoTitleResource"))
    else post.optString("title")
