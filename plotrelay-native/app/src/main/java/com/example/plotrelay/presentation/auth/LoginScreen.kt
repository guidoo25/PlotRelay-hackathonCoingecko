package com.example.plotrelay

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Login(busy: Boolean, connect: () -> Unit, onGuest: (String) -> Unit) {
    var wallets by remember { mutableStateOf(false) }
    var guestExpanded by remember { mutableStateOf(false) }
    var guestWallet by remember { mutableStateOf("") }
    var guestInvalid by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val logo = remember {
        context.assets
            .open("exec-8394d426-b635-4834-85ca-ef006bbc8099.png")
            .use(BitmapFactory::decodeStream)
    }
    val submitGuestWallet = {
        val candidate = guestWallet.trim()
        if (isValidSolanaAddress(candidate)) {
            guestInvalid = false
            onGuest(candidate)
        } else {
            guestInvalid = true
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            Modifier.fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 22.dp)
                .animateContentSize()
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
        if (!guestExpanded) {
            OrbitWave(Modifier.padding(top = 18.dp).width(240.dp).height(58.dp))
        }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(16.dp))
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
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(20.dp))
        }
        Spacer(Modifier.height(14.dp))
        AnimatedContent(targetState = guestExpanded, label = "guest mode morph") { expanded ->
            if (!expanded) {
                OutlinedButton(
                    onClick = {
                        guestInvalid = false
                        guestExpanded = true
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = .45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) {
                    Icon(Icons.Outlined.Science, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr(R.string.guest_mode),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White.copy(alpha = .14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = .28f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                tr(R.string.guest_mode),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    guestExpanded = false
                                    guestInvalid = false
                                },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    tr(R.string.close),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = guestWallet,
                                onValueChange = {
                                    guestWallet = it.take(100)
                                    guestInvalid = false
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                isError = guestInvalid,
                                placeholder = {
                                    Text(
                                        tr(R.string.wallet_address_hint),
                                        fontSize = 13.sp,
                                        color = Color(0xFF7B7D8C),
                                    )
                                },
                                shape = RoundedCornerShape(16.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { submitGuestWallet() }),
                                colors =
                                    OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.White,
                                        unfocusedContainerColor = Color.White,
                                        errorContainerColor = Color.White,
                                        focusedTextColor = Ink,
                                        unfocusedTextColor = Ink,
                                        focusedBorderColor = Lime,
                                        unfocusedBorderColor = Color.Transparent,
                                    ),
                            )
                            FilledIconButton(
                                onClick = submitGuestWallet,
                                enabled = guestWallet.isNotBlank() && !busy,
                                modifier = Modifier.size(50.dp),
                                colors =
                                    IconButtonDefaults.filledIconButtonColors(
                                        containerColor = Lime,
                                        contentColor = Ink,
                                        disabledContainerColor = Color.White.copy(alpha = .24f),
                                        disabledContentColor = Color.White.copy(alpha = .5f),
                                    ),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowForward,
                                    tr(R.string.guest_connect_wallet),
                                )
                            }
                        }
                        if (guestInvalid) {
                            Text(
                                tr(R.string.wallet_invalid),
                                color = Color(0xFFFFD6D6),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        PRESET_TEST_WALLETS.forEach { preset ->
                            Surface(
                                onClick = {
                                    if (!busy) {
                                        guestWallet = preset.address
                                        guestInvalid = false
                                        onGuest(preset.address)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = .18f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = .25f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            preset.label,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                        Text(
                                            "${preset.address.take(6)}…${preset.address.takeLast(5)}",
                                            fontSize = 11.5.sp,
                                            color = Color.White.copy(alpha = .78f),
                                        )
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = null,
                                        tint = Lime,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        TextButton(
                            onClick = { onGuest("") },
                            enabled = !busy,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            Text(
                                tr(R.string.guest_browse_only),
                                color = Color.White.copy(alpha = .88f),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            tr(R.string.login_footer),
            color = Color.White.copy(alpha = .62f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
        )
        }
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
                            guestInvalid = false
                            guestExpanded = true
                        }
                    ) {
                        Text(tr(R.string.guest_mode))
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
