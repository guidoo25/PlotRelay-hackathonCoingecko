package com.example.plotrelay

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Login(busy: Boolean, connect: () -> Unit, demo: () -> Unit, browse: () -> Unit) {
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
