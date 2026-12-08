package com.example.plotrelay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import app.rive.Artboard
import app.rive.ImageAsset
import app.rive.RiveFile
import app.rive.RiveFileSource
import app.rive.SoftwareRenderBuffer
import app.rive.StateMachine
import app.rive.ViewModelInstance
import app.rive.ViewModelSource
import app.rive.core.CommandQueue
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

internal object WalletWidgetFrames {
    fun key(chart: JSONObject): String =
            "wallet:${chart.optString("visualization")}:${chart.optString("portfolioWallet")}"

    suspend fun load(
            context: Context,
            charts: List<JSONObject>,
            snapshots: JSONObject,
            images: MutableMap<String, Bitmap>,
            icons: WalletSessionData,
            allowIconNetwork: Boolean = true,
    ) {
        val locale = LanguageSettings.current(context).locale
        for (chart in charts.distinctBy(::key)) {
            val id = chart.optString("visualization")
            val source = WalletPanelSource.from(chart)
            val snapshot = source?.let { snapshots.optJSONObject(it.path) }
                ?: if (id == GM_REKT_CLOCK) JSONObject() else continue
            val frame =
                    try {
                        when (id) {
                            in marketGridScenes -> {
                                val grid = prepareMarketGrid(id, snapshot, icons, locale, allowIconNetwork)
                                val scene = marketGridScenes.getValue(id)
                                renderRive(context, id, scene.artboard to scene.machine, grid.logos) { model ->
                                    grid.labels.forEach(model::setString)
                                    grid.states.forEach(model::setBoolean)
                                    if (id == GM_REKT_CLOCK) clockFields(locale).forEach(model::setString)
                                    else grid.hiddenSlots.forEach { index -> model.setNumber("slot${index}Visible", 0f) }
                                }.also { bitmap ->
                                    if (id == GM_REKT_CLOCK) drawClockEmptySlots(Canvas(bitmap), grid.hiddenSlots)
                                }
                            }
                            in pnlScenes -> {
                                if (id == XRAY_WALLET) {
                                    val xray = WalletXRayData.from(snapshot) ?: continue
                                    renderRive(context, id, pnlScenes.getValue(id)) { model ->
                                        model.setString("headerTitle", xray.headerTitle)
                                        model.setString("clockText", xray.clockText)
                                        model.setString("liquidValueText", xray.liquidValueText)
                                        model.setString("liquidCountText", xray.liquidCountText)
                                        model.setString("dustCountText", xray.dustCountText)
                                        model.setNumber("cleanRatio", xray.cleanRatio)
                                        model.setBoolean("hasDustOverflow", xray.hasDustOverflow)
                                        for (n in 1..6) {
                                            model.setBoolean("realCoin${n}Visible", n <= xray.realVisibleCount)
                                            model.setBoolean("dustCoin${n}Visible", n <= xray.dustVisibleCount)
                                        }
                                    }
                                    continue
                                }
                                if (id == WALLET_PROTECTION) {
                                    val prot = WalletProtectionData.from(snapshot) ?: continue
                                    renderRive(context, id, pnlScenes.getValue(id)) { model ->
                                        model.setString("headerTitle", prot.headerTitle)
                                        model.setString("clockText", prot.clockText)
                                        prot.slots.forEachIndexed { idx, slot ->
                                            val n = idx + 1
                                            model.setString("slot${n}Ticker", slot.ticker)
                                            model.setNumber("slot${n}GtScore", slot.gtScore)
                                            model.setString("slot${n}ScoreText", slot.scoreText)
                                            model.setBoolean("slot${n}IsBroken", slot.isBroken)
                                        }
                                    }
                                    continue
                                }
                                if (id == RWA_SPREAD) {
                                    val rwa = RwaSpreadData.from(snapshot) ?: continue
                                    renderRive(context, id, pnlScenes.getValue(id)) { model ->
                                        model.setString("clockText", rwa.clockText)
                                        model.setString("marketStatusText", rwa.marketStatusText)
                                        model.setBoolean("isBullishMood", rwa.isBullishMood)
                                        rwa.slots.forEachIndexed { idx, slot ->
                                            val n = idx + 1
                                            model.setString("slot${n}Ticker", slot.ticker)
                                            model.setString("slot${n}Spread", slot.spreadText)
                                            model.setBoolean("slot${n}IsPremium", slot.isPremium)
                                        }
                                    }
                                    continue
                                }
                                val pnl = WalletPnl.from(snapshot) ?: continue
                                if (id == PNL_HIVE && pnl.profitableTokens == null) continue
                                renderRive(context, id, pnlScenes.getValue(id)) { model ->
                                    if (id == PNL_HARVEST) {
                                        model.setNumber("winCount", pnl.winCount.toFloat())
                                        model.setNumber("lossCount", pnl.lossCount.toFloat())
                                        model.setBoolean("hasStreakBonus", pnl.hasStreakBonus)
                                        model.setString(
                                                "pnlSummaryText",
                                                pnl.pnlSummaryText
                                                        ?: "${pnl.winCount}W/${pnl.lossCount}L",
                                        )
                                    } else {
                                        pnl.labels(id, locale).forEach(model::setString)
                                        if (id == PNL_HIVE) {
                                            model.setNumber(
                                                    "filledCells",
                                                    pnl.filledCells.toFloat()
                                            )
                                            model.setBoolean("isNegative", pnl.net < 0)
                                        }
                                    }
                                }
                            }
                            "prism-yield-v1" -> {
                                val stake = WalletStake.from(snapshot)
                                if (stake == null) {
                                    messageFrame(Intl.text(context, R.string.wallet_no_staking))
                                } else {
                                    renderRive(context, id, "PrismaYield" to "Prism motion") { model
                                        ->
                                        model.setNumber("progress", stake.progress.toFloat())
                                        model.setNumber(
                                                "rewardsSol",
                                                (stake.reward ?: 0.0).toFloat()
                                        )
                                        model.setBoolean(
                                                "isUnstaking",
                                                stake.status == "deactivating"
                                        )
                                    }
                                            .also { bitmap ->
                                                val paint =
                                                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                                            color = Color.WHITE
                                                            textSize = 18f
                                                            textAlign = Paint.Align.CENTER
                                                        }
                                                val canvas = Canvas(bitmap)
                                                canvas.drawText(
                                                        stake.caption(locale),
                                                        bitmap.width / 2f,
                                                        376f,
                                                        paint
                                                )
                                                stake.rewardCaption(locale)?.let {
                                                    canvas.drawText(
                                                            it,
                                                            bitmap.width / 2f,
                                                            400f,
                                                            paint
                                                    )
                                                }
                                            }
                                }
                            }
                            else ->
                                    drawPortfolio(
                                            portfolioAssets(snapshot, id),
                                            icons,
                                            locale,
                                            allowIconNetwork
                                    )
                        }
                    } catch (_: TimeoutCancellationException) {
                        null
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
            if (frame != null) images[key(chart)] = frame
        }
    }

    private fun messageFrame(message: String): Bitmap {
        val bitmap = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888)
        val paint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 25f
                    textAlign = Paint.Align.CENTER
                }
        Canvas(bitmap).apply {
            drawColor(0xFF151124.toInt())
            drawText(message, 240f, 188f, paint)
        }
        return bitmap
    }

    private suspend fun drawPortfolio(
            assets: List<JSONObject>,
            icons: WalletSessionData,
            locale: Locale,
            allowIconNetwork: Boolean,
    ): Bitmap? {
        if (assets.isEmpty()) return null
        val sum = assets.sumOf { it.optDouble("value_usd") }
        val bitmap = Bitmap.createBitmap(480, 420, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint =
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                }
        canvas.drawColor(0xFF151124.toInt())
        paint.color = Color.WHITE
        paint.textSize = 29f
        canvas.drawText(walletUsd(sum, locale, signed = false), 240f, 221f, paint)
        assets.forEachIndexed { index, asset ->
            val angle = 2 * PI * index / assets.size - PI / 2
            val radius = if (assets.size > 8 && index % 2 == 1) .76 else 1.0
            val x = (240 + 157 * radius * cos(angle)).toFloat()
            val y = (210 + 142 * radius * sin(angle)).toFloat()
            paint.color = 0xFF35304F.toInt()
            canvas.drawCircle(x, y, 26f, paint)
            val bytes = if (allowIconNetwork) icons.icon(asset) else null
            val logo = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            if (logo != null) {
                canvas.drawBitmap(logo, null, RectF(x - 21, y - 21, x + 21, y + 21), paint)
                logo.recycle()
            }
            paint.color = Color.WHITE
            paint.textSize = 16f
            if (logo == null) canvas.drawText(asset.optString("symbol").take(3), x, y + 5f, paint)
            val weight = "%.1f%%".format(locale, 100 * asset.optDouble("value_usd") / sum)
            canvas.drawText("${asset.optString("symbol")} · $weight", x, y + 46f, paint)
        }
        return bitmap
    }

    @Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
    private suspend fun renderRive(
            context: Context,
            asset: String,
            scene: Pair<String, String>,
            logos: Map<String, ByteArray> = emptyMap(),
            bind: (ViewModelInstance) -> Unit,
    ): Bitmap {
        val bytes = RiveAssets.load(context, asset) ?: throw java.io.FileNotFoundException("$asset.riv")
        return withTimeout(6_000) {
                val worker = CommandQueue()
                val imageAssets = mutableListOf<ImageAsset>()
                try {
                    RiveFile.load(RiveFileSource.Bytes(bytes), worker).use { file ->
                        Artboard.create(file, scene.first).use { artboard ->
                            StateMachine.create(artboard, scene.second).use { machine ->
                                ViewModelInstance.create(
                                                file,
                                                ViewModelSource.DefaultForArtboard(artboard)
                                                        .defaultInstance()
                                        )
                                        .use { model ->
                                            machine.bindViewModels(model, emptyMap())
                                            bind(model)
                                            for ((name, bytes) in logos) {
                                                val image = ImageAsset.create(worker, bytes)
                                                imageAssets.add(image)
                                                model.setImage(name, image)
                                            }
                                            // Let the exported startup splash clear before taking
                                            // the static frame.
                                            repeat(240) { machine.advance(16.milliseconds) }
                                            val gridScene = marketGridScenes[asset]
                                            val width = gridScene?.width ?: if (asset == PNL_TIDE) 640 else 480
                                            val height =
                                                    gridScene?.height ?: if (asset == PNL_TIDE) 352
                                                    else if (asset == PNL_HIVE) 480 else 420
                                            SoftwareRenderBuffer(width, height, worker).use { buffer
                                                ->
                                                Bitmap.createBitmap(
                                                                width,
                                                                height,
                                                                Bitmap.Config.ARGB_8888
                                                        )
                                                        .also {
                                                            buffer.renderInto(it, artboard, machine)
                                                        }
                                            }
                                        }
                            }
                        }
                    }
                } finally {
                    imageAssets.forEach(ImageAsset::close)
                    worker.release("wallet widget frame")
                }
            }
    }
}
