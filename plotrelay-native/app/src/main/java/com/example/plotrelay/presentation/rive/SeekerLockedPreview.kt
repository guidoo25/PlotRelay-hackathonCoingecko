package com.example.plotrelay

import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SeekerLockedPreview(id: String, modifier: Modifier, repository: PanelRepository, thumbnail: String = "visualization-assets/$id.png", asset: String = "", sha: String = "") {
    val assets = LocalContext.current.assets
    val preview by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, id) {
        value = withContext(Dispatchers.IO) {
            runCatching { assets.open("$id.png").use(BitmapFactory::decodeStream)?.asImageBitmap() }.getOrNull()
        }
    }
    BoxWithConstraints(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF122236)),
        contentAlignment = Alignment.Center) {
        if (id.isDynamicRive()) DynamicThumbnail(id, repository, Modifier.matchParentSize(), thumbnail, asset, sha)
        preview?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.matchParentSize().background(Color(0x55041223)))
        val compact = maxWidth < 96.dp
        Row(Modifier.background(Color(0xEF101727), RoundedCornerShape(16.dp))
            .padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.size(15.dp, 22.dp)) {
                drawRoundRect(Color.White, cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                drawRoundRect(Color(0xFF101727), androidx.compose.ui.geometry.Offset(1.dp.toPx(), 1.dp.toPx()),
                    androidx.compose.ui.geometry.Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                    androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                for (i in 0..2) {
                    val x = if (i == 1) 3f else 5f
                    drawLine(if (i == 0) Color(0xFFA989FF) else Color(0xFF57EFBB),
                        androidx.compose.ui.geometry.Offset(x.dp.toPx(), (7+i*4).dp.toPx()),
                        androidx.compose.ui.geometry.Offset((x+7).dp.toPx(), (7+i*4).dp.toPx()), 2.dp.toPx())
                }
            }
            if (!compact) Text("Seeker", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Icon(Icons.Filled.Lock, "Seeker exclusive", Modifier.size(15.dp), tint = Color(0xFFC6FF83))
        }
    }
}
