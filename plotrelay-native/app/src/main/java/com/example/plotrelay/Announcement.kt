package com.example.plotrelay

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.json.JSONObject
import java.util.UUID

internal data class Announcement(val title: String, val body: String) {
    fun encode() = JSONObject().put("title", title).put("body", body).toString()

    companion object {
        private const val EXTRA = "plotrelay.notice.id"
        private fun store(context: Context) = context.getSharedPreferences("notices", Context.MODE_PRIVATE)
        fun decode(raw: String) = runCatching {
            val data = JSONObject(raw)
            Announcement(data.getString("title"), data.getString("body"))
        }.getOrNull()

        // MainActivity is exported. Only display text received by our messaging service.
        fun attach(context: Context, intent: Intent, title: String, body: String) {
            val prefs = store(context)
            val id = UUID.randomUUID().toString()
            val edit = prefs.edit()
            val ids = prefs.getString("queue", "").orEmpty().split(",").filter { it.isNotBlank() } + id
            ids.dropLast(50.coerceAtMost(ids.size)).forEach { edit.remove(it) }
            edit.putString("queue", ids.takeLast(50).joinToString(","))
                .putString(id, Announcement(title.take(240), body.take(1000)).encode()).apply()
            intent.putExtra(EXTRA, id)
        }

        fun take(context: Context, intent: Intent?): Announcement? {
            val id = intent?.getStringExtra(EXTRA) ?: return null
            if (runCatching { UUID.fromString(id) }.isFailure) return null
            val prefs = store(context)
            val raw = prefs.getString(id, null) ?: return null
            prefs.edit().remove(id).apply()
            return decode(raw)
        }
    }
}

private val ink = Color(0xFF141923)
private val pine = Color(0xFF25443A)
private val lime = Color(0xFFCDE88A)

@Composable
internal fun AnnouncementDialog(notice: Announcement, close: () -> Unit) {
    Dialog(onDismissRequest = close) {
        Surface(
            shape = RoundedCornerShape(26.dp), color = Color(0xFFFFFAED),
            border = BorderStroke(2.dp, ink), modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    LetterArt()
                    Column(Modifier.padding(22.dp, 18.dp, 22.dp, 12.dp)) {
                        Text("PLOTRELAY", color = pine, fontSize = 12.sp, letterSpacing = 2.sp,
                            fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(notice.title, fontSize = 24.sp, lineHeight = 28.sp,
                            fontWeight = FontWeight.ExtraBold, color = ink)
                        Spacer(Modifier.height(10.dp))
                        Text(notice.body, fontSize = 16.sp, lineHeight = 23.sp, color = Color(0xFF35443F))
                    }
                }
                Button(
                    onClick = close, colors = ButtonDefaults.buttonColors(containerColor = pine, contentColor = lime),
                    modifier = Modifier.padding(20.dp, 6.dp, 20.dp, 18.dp).fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(tr(R.string.close), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun LetterArt() {
    val lift = remember { Animatable(0f) }
    LaunchedEffect(Unit) { lift.animateTo(1f, tween(520)) }
    Canvas(Modifier.fillMaxWidth().height(134.dp).background(pine)) {
        withTransform({
            translate(size.width / 2, size.height / 2)
            scale(size.height / 134, size.height / 134, Offset.Zero)
        }) {
            fun shape(color: Color, vararg points: Int) {
                val path = Path().apply {
                    moveTo(points[0].toFloat(), points[1].toFloat())
                    for (i in 2 until points.size step 2) lineTo(points[i].toFloat(), points[i+1].toFloat())
                    close()
                }
                drawPath(path, color)
                drawPath(path, ink, style = Stroke(2.5f))
            }
            val gold = Color(0xFFFFC65D)
            shape(Color(0xFFE79147), -54,-11, 0,-53, 54,-11, 54,49, -54,49)
            withTransform({ translate(0f, 24f * (1 - lift.value)) }) {
                shape(Color(0xFFFFFAED), -38,-40, 38,-40, 38,20, -38,20)
                shape(lime, -5,-30, 5,-30, 5,-23, 12,-23, 12,-13, 5,-13, 5,-6, -5,-6, -5,-13, -12,-13, -12,-23, -5,-23)
            }
            shape(gold, -54,-11, 0,23, 54,-11, 54,49, -54,49)
            shape(Color(0xFFFFDD80), -54,49, -6,15, 6,15, 54,49)
            for ((x,y) in listOf(-85 to -22, 89 to 9, 66 to -37, -72 to 30)) {
                shape(if (x > 70 || x < -80) lime else Color(0xFFC6B8FF),
                    x,y-11, x+3,y-3, x+10,y, x+3,y+3, x,y+11, x-3,y+3, x-10,y, x-3,y-3)
            }
        }
    }
}
