package com.example.plotrelay

import android.graphics.BitmapFactory
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Fit

private val LoginSeamBg = Color(0xFF25443A)
private val LoginGradientTop = Color(0xFF315542)
private val LoginGradientMid = Color(0xFF25443A)
private val LoginGradientBottom = Color(0xFF162D2C)
private val PhantomLavender = Color(0xFFAB9FF2)
private val PhantomCream = Color(0xFFFFFDF8)
private val LoginActionBlack = Color(0xFF0E0E12)
private val LoginTestBg = Color(0xFFF3F4F6)
private val LoginMutedText = Color(0xFF6B7280)
private val LoginCardBorder = Color(0xFFE5E7EB)

@Composable
internal fun Login(busy: Boolean, connect: () -> Unit, onGuest: (String) -> Unit) {
    var guestExpanded by remember { mutableStateOf(false) }
    var guestWallet by remember { mutableStateOf("") }
    var guestInvalid by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val logo = remember {
        runCatching {
                    context.assets
                            .open("exec-8394d426-b635-4834-85ca-ef006bbc8099.png")
                            .use(BitmapFactory::decodeStream)
                }
                .getOrNull()
    }
    val riveBytes = remember {
        runCatching { context.assets.open("login-mosaic-v1.riv").use { it.readBytes() } }
                .getOrNull()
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

    BoxWithConstraints(Modifier.fillMaxSize().background(LoginSeamBg).imePadding()) {
        val heroHeight = maxHeight * 0.65f

        Column(Modifier.fillMaxSize()) {
            Box(
                    modifier =
                            Modifier.fillMaxWidth()
                                    .height(heroHeight)
                                    .background(
                                            Brush.linearGradient(
                                                    0.0f to LoginGradientTop,
                                                    0.54f to LoginGradientMid,
                                                    1.0f to LoginGradientBottom,
                                            )
                                    )
                                    .statusBarsPadding()
            ) {
                riveBytes?.let { loaded ->
                    AndroidView(
                            modifier =
                                    Modifier.fillMaxSize()
                                            .padding(
                                                    top = 52.dp,
                                                    bottom = 8.dp
                                            ),
                            factory = { ctx ->
                                RiveAnimationView(ctx).apply {
                                    setRiveBytes(
                                            loaded,
                                            artboardName = "Login_Mosaic",
                                            stateMachineName = "Login Mosaic",
                                            fit = Fit.CONTAIN,
                                            autoplay = true,
                                    )
                                }
                            },
                            onRelease = { it.stop() },
                    )
                }

                Row(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                ) {
                    logo?.let {
                        Image(it.asImageBitmap(), "PlotRelay", Modifier.size(30.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                            "PlotRelay",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    LanguagePicker(compact = true)
                }
            }

            Surface(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    color = Color.White,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    shadowElevation = 12.dp,
            ) {
                Column(
                        modifier =
                                Modifier.fillMaxSize()
                                        .navigationBarsPadding()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 24.dp, vertical = 22.dp)
                                        .animateContentSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (LocalWallet.current?.hasCertifiedWallet == true) {
                        SeekerConnectButton(
                            onClick = connect,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                        )
                    } else {
                        Button(
                                onClick = connect,
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors =
                                        ButtonDefaults.buttonColors(
                                                containerColor = PhantomLavender,
                                                contentColor = PhantomCream,
                                                disabledContainerColor =
                                                        PhantomLavender.copy(alpha = 0.55f),
                                                disabledContentColor = PhantomCream.copy(alpha = 0.75f),
                                        ),
                                contentPadding = PaddingValues(horizontal = 20.dp),
                        ) {
                            PhantomGhostMark(modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                    tr(R.string.connect_with_wallet),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.width(24.dp))
                        }
                    }

                    AnimatedContent(targetState = guestExpanded, label = "guest mode morph") {
                            expanded ->
                        if (!expanded) {
                            Button(
                                    onClick = {
                                        guestInvalid = false
                                        guestExpanded = true
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors =
                                            ButtonDefaults.buttonColors(
                                                    containerColor = LoginTestBg,
                                                    contentColor = LoginActionBlack,
                                                    disabledContainerColor =
                                                            LoginTestBg.copy(alpha = 0.6f),
                                                    disabledContentColor =
                                                            LoginActionBlack.copy(alpha = 0.5f),
                                            ),
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                            ) {
                                Icon(Icons.Outlined.Science, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        tr(R.string.guest_mode),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else {
                            Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color(0xFFF7F7F9),
                                    border = BorderStroke(1.dp, LoginCardBorder),
                                    modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                                tr(R.string.guest_mode),
                                                color = LoginActionBlack,
                                                fontSize = 13.5.sp,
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
                                                    tint = LoginActionBlack,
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
                                                            color = LoginMutedText,
                                                    )
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                keyboardOptions =
                                                        KeyboardOptions(imeAction = ImeAction.Go),
                                                keyboardActions =
                                                        KeyboardActions(
                                                                onGo = { submitGuestWallet() }
                                                        ),
                                                colors =
                                                        OutlinedTextFieldDefaults.colors(
                                                                focusedContainerColor = Color.White,
                                                                unfocusedContainerColor =
                                                                        Color.White,
                                                                errorContainerColor = Color.White,
                                                                focusedTextColor = LoginActionBlack,
                                                                unfocusedTextColor =
                                                                        LoginActionBlack,
                                                                focusedBorderColor =
                                                                        LoginActionBlack,
                                                                unfocusedBorderColor =
                                                                        LoginCardBorder,
                                                        ),
                                        )
                                        FilledIconButton(
                                                onClick = submitGuestWallet,
                                                enabled = guestWallet.isNotBlank() && !busy,
                                                modifier = Modifier.size(50.dp),
                                                colors =
                                                        IconButtonDefaults.filledIconButtonColors(
                                                                containerColor = LoginActionBlack,
                                                                contentColor = Color.White,
                                                                disabledContainerColor =
                                                                        Color(0xFFD1D5DB),
                                                                disabledContentColor = Color.White,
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
                                                color = Color(0xFFDC2626),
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
                                                shape = RoundedCornerShape(12.dp),
                                                color = Color.White,
                                                border = BorderStroke(1.dp, LoginCardBorder),
                                                modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                    modifier =
                                                            Modifier.padding(
                                                                    horizontal = 12.dp,
                                                                    vertical = 9.dp
                                                            ),
                                                    verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                            preset.label,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = LoginActionBlack,
                                                    )
                                                    Text(
                                                            "${preset.address.take(6)}…${preset.address.takeLast(5)}",
                                                            fontSize = 11.5.sp,
                                                            color = LoginMutedText,
                                                    )
                                                }
                                                Icon(
                                                        Icons.AutoMirrored.Outlined.ArrowForward,
                                                        contentDescription = null,
                                                        tint = LoginActionBlack,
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
                                                color = LoginActionBlack,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))
                    Text(
                            tr(R.string.login_footer),
                            color = LoginMutedText,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PhantomGhostMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val body =
                Path().apply {
                    moveTo(w * 0.10f, h * 0.80f)
                    cubicTo(w * 0.05f, h * 0.45f, w * 0.30f, h * 0.14f, w * 0.62f, h * 0.14f)
                    cubicTo(w * 0.88f, h * 0.14f, w * 0.96f, h * 0.38f, w * 0.92f, h * 0.68f)
                    cubicTo(w * 0.88f, h * 0.84f, w * 0.72f, h * 0.84f, w * 0.66f, h * 0.74f)
                    cubicTo(w * 0.58f, h * 0.86f, w * 0.44f, h * 0.86f, w * 0.38f, h * 0.76f)
                    cubicTo(w * 0.28f, h * 0.90f, w * 0.14f, h * 0.92f, w * 0.10f, h * 0.80f)
                    close()
                }
        drawPath(body, PhantomCream)
        drawCircle(PhantomLavender, radius = w * 0.062f, center = Offset(w * 0.58f, h * 0.44f))
        drawCircle(PhantomLavender, radius = w * 0.062f, center = Offset(w * 0.75f, h * 0.44f))
    }
}
