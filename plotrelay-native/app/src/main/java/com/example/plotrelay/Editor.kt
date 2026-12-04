package com.example.plotrelay

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private val metrics =
    linkedMapOf(
        "base_token_price_usd" to R.string.metric_price,
        "reserve_in_usd" to R.string.metric_liquidity,
        "volume_usd.h24" to R.string.metric_volume_usd,
        "transactions.h24" to R.string.metric_trades,
        "volume_interval_usd" to R.string.metric_hour_volume,
        "pool_delta_summary" to R.string.metric_delta,
    )

private val linePalettes =
    linkedMapOf(
        "forest" to listOf("#BCEB83", "#408756"),
        "autumn" to listOf("#F0C477", "#AE6342"),
        "lava" to listOf("#FFD166", "#F16B38"),
        "ice" to listOf("#ACECFF", "#658ECA"),
        "orchid" to listOf("#DEAEFF", "#8965CC"),
        "coral" to listOf("#FFB6A3", "#F37689"),
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(state: PanelState, bloc: PanelBloc) {
    val spec = state.draft
    val blocks = PanelRepository.layout(spec)
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var editField by remember { mutableStateOf("chart") }
    var distribution by remember { mutableIntStateOf(-1) }
    var splitChoice by remember { mutableStateOf<String?>(null) }
    var showStickerPosition by remember { mutableStateOf(false) }
    var catalog by remember { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var pools by remember { mutableStateOf(emptyList<JSONObject>()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var agent by remember { mutableStateOf(false) }
    fun update(layout: JSONArray) {
        val next = spec.copyJson().put("blocks", layout)
        val charts = JSONArray()
        layout.objects().forEach { block ->
            block.getJSONArray("cells").objects().forEach { cell ->
                charts.put(cell.getJSONObject("chart"))
                cell.optJSONObject("miniChart")?.let { charts.put(it) }
            }
        }
        if (charts.length() in 1..12)
            bloc.dispatch(PanelEvent.Draft(next.put("charts", charts), state.draftTitle))
    }
    fun changeCell(edit: (JSONObject) -> Unit) {
        val address = selected ?: return
        val layout = JSONArray(blocks.toString())
        edit(
            layout.getJSONObject(address.first).getJSONArray("cells").getJSONObject(address.second)
        )
        update(layout)
    }
    fun count(value: Int) {
        val charts =
            spec.getJSONArray("charts").objects().take(value).map { it.copyJson() }.toMutableList()
        while (charts.size < value) {
            val chart =
                PanelRepository.starter()
                    .getJSONArray("charts")
                    .getJSONObject(charts.size % 2)
                    .copyJson()
            if (charts.size == 2) chart.put("metric", "reserve_in_usd")
            if (charts.size == 3) chart.put("metric", "transactions.h24")
            charts.add(chart)
        }
        val next = JSONObject().put("charts", JSONArray(charts))
        next.put("blocks", PanelRepository.layout(next))
        bloc.dispatch(PanelEvent.Draft(next, state.draftTitle))
    }
    LaunchedEffect(query) {
        if (query.length > 1) {
            kotlinx.coroutines.delay(350)
            runCatching {
                    pools =
                        bloc.repository
                            .json("market/search?q=${PanelRepository.encode(query)}")
                            .getJSONArray("data")
                            .objects()
                }
                .onFailure { searchError = it.message }
        } else pools = emptyList()
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            onClick = { agent = true },
            modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth(),
            shape = RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp),
            color = Color(0xFFF8F3FF),
            border = BorderStroke(1.dp, Color(0xFFE3D7FF)),
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.AutoAwesome,
                    null,
                    tint = Violet,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    tr(R.string.editor_help),
                    Modifier.weight(1f).padding(horizontal = 12.dp),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = Violet,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(Icons.Outlined.ChevronRight, null, tint = Violet)
            }
        }
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    state.draftTitle,
                    { if (it.length <= 120) bloc.dispatch(PanelEvent.Draft(spec, it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr(R.string.panel_title), fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                )
                Text(
                    "${state.draftTitle.length}/120",
                    Modifier.align(Alignment.End),
                    fontSize = 11.sp,
                    color = Color(0xFF9498B8),
                )
                OutlinedTextField(
                    query,
                    { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(tr(R.string.search_pool), fontSize = 14.sp) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(21.dp)) },
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                )
                searchError?.let {
                    Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                }
                pools.take(4).forEach { pool ->
                    val attrs = pool.getJSONObject("attributes")
                    TextButton(
                        onClick = {
                            changeCell {
                                it.getJSONObject("chart").put("pool", attrs.getString("address"))
                            }
                            if (selected == null) {
                                val layout = JSONArray(blocks.toString())
                                layout
                                    .getJSONObject(0)
                                    .getJSONArray("cells")
                                    .getJSONObject(0)
                                    .getJSONObject("chart")
                                    .put("pool", attrs.getString("address"))
                                update(layout)
                            }
                            query = ""
                        }
                    ) {
                        Text(attrs.getString("name"))
                    }
                }
            }
        }
        Row(
            Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr(R.string.mosaic), fontSize = 13.sp)
            (1..4).forEach { number ->
                Surface(
                    onClick = { count(number) },
                    shape = RoundedCornerShape(8.dp),
                    color =
                        if (spec.getJSONArray("charts").length() == number) Color(0xFFFFF0F2)
                        else Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E4EC)),
                    modifier = Modifier.size(42.dp, 36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            (if (spec.getJSONArray("charts").length() == number) "✓ " else "") +
                                number,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
        blocks.objects().forEachIndexed { blockIndex, block ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                listOf(
                        Icons.Outlined.DragHandle,
                        Icons.Outlined.ArrowUpward,
                        Icons.Outlined.ArrowDownward,
                        Icons.Outlined.DashboardCustomize,
                        Icons.Outlined.ContentCut,
                    )
                    .forEachIndexed { action, icon ->
                        IconButton(
                            onClick = {
                                when (action) {
                                    0,
                                    3 -> distribution = blockIndex
                                    1,
                                    2 -> {
                                        val target =
                                            if (action == 1) blockIndex - 1 else blockIndex + 1
                                        if (target in 0 until blocks.length()) {
                                            val list = blocks.objects().toMutableList()
                                            java.util.Collections.swap(list, blockIndex, target)
                                            update(JSONArray(list))
                                        }
                                    }
                                    4 -> {
                                        selected = blockIndex to 0
                                    }
                                }
                            }
                        ) {
                            Icon(
                                icon,
                                tr(R.string.organize_block),
                                tint = if (action == 0) Ink else Color(0xFF9295A3),
                                modifier = Modifier.size(23.dp),
                            )
                        }
                    }
            }
            EditorBlock(
                block,
                bloc.repository,
                onEdit = { index, field ->
                    selected = blockIndex to index
                    editField = field
                },
                onMove = { from, to ->
                    val layout = JSONArray(blocks.toString())
                    val list =
                        layout
                            .getJSONObject(blockIndex)
                            .getJSONArray("cells")
                            .objects()
                            .toMutableList()
                    if (to in list.indices) {
                        java.util.Collections.swap(list, from, to)
                        layout.getJSONObject(blockIndex).put("cells", JSONArray(list))
                        update(layout)
                    }
                },
                onLayout = { distribution = blockIndex },
            )
        }
    }
    if (selected != null) {
        val position = selected!!
        val cell =
            blocks
                .optJSONObject(position.first)
                ?.optJSONArray("cells")
                ?.optJSONObject(position.second)
        if (cell != null)
            ModalBottomSheet(
                onDismissRequest = { selected = null },
                containerColor = Color.White,
                dragHandle = null,
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 20.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(tr(R.string.edit_chart), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    val chart = cell.getJSONObject(editField)
                    Picker(
                        metrics.keys.toList(),
                        chart.optString("metric"),
                        { metrics[it]?.let { id -> tr(id) } ?: it },
                        Modifier.fillMaxWidth(),
                    ) { value ->
                        changeCell {
                            it.getJSONObject(editField).put("metric", value)
                            if (value == "volume_interval_usd")
                                it.getJSONObject(editField).put("chartType", "bars")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Picker(
                            listOf("plain", "leaf", "crystal", "pearl", "stitch"),
                            chart.optString("texture", "plain"),
                            {
                                when (it) {
                                    "plain" -> tr(R.string.texture_plain)
                                    "leaf" -> tr(R.string.texture_leaf)
                                    "crystal" -> tr(R.string.texture_crystal)
                                    "pearl" -> tr(R.string.texture_pearl)
                                    else -> tr(R.string.texture_stitch)
                                }
                            },
                            Modifier.weight(1f),
                        ) { value ->
                            changeCell { it.getJSONObject(editField).put("texture", value) }
                        }
                        Picker(
                            linePalettes.keys.toList(),
                            linePalettes.entries
                                .firstOrNull {
                                    JSONArray(it.value).toString() ==
                                        chart.optJSONArray("colors")?.toString()
                                }
                                ?.key ?: "palette",
                            { paletteName(it) },
                            Modifier.weight(1f),
                        ) { name ->
                            changeCell {
                                it.getJSONObject(editField)
                                    .put("colors", JSONArray(linePalettes.getValue(name)))
                            }
                        }
                        Picker(
                            listOf("2", "4", "6", "8"),
                            "width",
                            { if (it == "width") tr(R.string.line_width) else "$it px" },
                            Modifier.weight(1f),
                        ) { value ->
                            changeCell {
                                it.getJSONObject(editField).put("lineWidth", value.toInt())
                            }
                        }
                    }
                    TextButton(
                        onClick = { catalog = "textures" },
                        modifier = Modifier.align(Alignment.CenterHorizontally).height(40.dp),
                    ) {
                        Icon(Icons.Outlined.Texture, null, Modifier.size(17.dp), tint = Ink)
                        Text(tr(R.string.textures_catalog), color = Ink, fontSize = 14.sp)
                    }
                    TextButton(
                        onClick = { catalog = "stickers" },
                        modifier = Modifier.align(Alignment.CenterHorizontally).height(40.dp),
                    ) {
                        Icon(Icons.Outlined.StickyNote2, null, Modifier.size(17.dp), tint = Ink)
                        Text(tr(R.string.stickers_catalog), color = Ink, fontSize = 14.sp)
                    }
                    TextButton(
                        onClick = { catalog = "chart-effects" },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(17.dp), tint = Ink)
                        Text(tr(R.string.chart_effects), color = Ink, fontSize = 14.sp)
                    }
                    if (chart.has("effects"))
                        TextButton(
                            onClick = {
                                changeCell { it.getJSONObject(editField).remove("effects") }
                            }
                        ) {
                            Text(tr(R.string.remove_effects))
                        }
                    if (!cell.has("miniChart"))
                        listOf(
                                "vertical" to tr(R.string.split_vertical),
                                "horizontal" to tr(R.string.split_horizontal),
                            )
                            .forEach { (axis, label) ->
                                TextButton(
                                    onClick = { splitChoice = axis },
                                    modifier =
                                        Modifier.align(Alignment.CenterHorizontally)
                                            .height(40.dp)
                                            .height(40.dp),
                                ) {
                                    Text(label, color = Ink, fontSize = 14.sp)
                                }
                            }
                    if (cell.has("miniChart")) {
                        Text(tr(R.string.split_orientation), fontSize = 12.sp)
                        Row {
                            listOf(
                                    "vertical" to tr(R.string.vertical),
                                    "horizontal" to tr(R.string.horizontal),
                                )
                                .forEach { (axis, label) ->
                                    TextButton(onClick = { changeCell { it.put("split", axis) } }) {
                                        Text(label)
                                    }
                                }
                        }
                        Slider(
                            cell.optInt("splitRatio", 50).toFloat(),
                            { ratio -> changeCell { it.put("splitRatio", ratio.toInt()) } },
                            valueRange = 25f..75f,
                        )
                    }
                    if (cell.has("miniChart"))
                        TextButton(
                            onClick = {
                                changeCell {
                                    it.remove("miniChart")
                                    it.put("split", "none")
                                }
                                selected = null
                            }
                        ) {
                            Text(tr(R.string.remove_split))
                        }
                    TextButton(
                        onClick = { changeCell { it.getJSONObject(editField).remove("stickers") } }
                    ) {
                        Text(tr(R.string.random_stickers))
                    }
                    if ((chart.optJSONArray("stickers")?.length() ?: 0) > 0)
                        TextButton(
                            onClick = {
                                changeCell {
                                    it.getJSONObject(editField).put("stickers", JSONArray())
                                }
                            }
                        ) {
                            Text(tr(R.string.remove_stickers))
                        }
                    if (chart.has("textureId"))
                        TextButton(
                            onClick = {
                                changeCell {
                                    it.getJSONObject(editField).remove("textureId")
                                    it.getJSONObject(editField).remove("textureMode")
                                }
                            }
                        ) {
                            Text(tr(R.string.remove_texture))
                        }
                    if ((chart.optJSONArray("stickers")?.length() ?: 0) > 0)
                        TextButton(onClick = { showStickerPosition = !showStickerPosition }) {
                            Text(tr(R.string.sticker_position))
                        }
                    if (
                        showStickerPosition && (chart.optJSONArray("stickers")?.length() ?: 0) > 0
                    ) {
                        val stickerIndex = chart.getJSONArray("stickers").length() - 1
                        val sticker = chart.getJSONArray("stickers").getJSONObject(stickerIndex)
                        Text(tr(R.string.sticker_position), fontSize = 12.sp)
                        Picker(
                            listOf("free", "high", "low", "latest"),
                            sticker.optString("anchor", "free"),
                            { anchorLabel(it) },
                        ) { anchor ->
                            changeCell {
                                it.getJSONObject(editField)
                                    .getJSONArray("stickers")
                                    .getJSONObject(stickerIndex)
                                    .put("anchor", anchor)
                            }
                        }
                        Text(tr(R.string.sticker_size), fontSize = 12.sp)
                        Slider(
                            sticker.optDouble("scale", 1.0).toFloat(),
                            { size ->
                                changeCell {
                                    it.getJSONObject(editField)
                                        .getJSONArray("stickers")
                                        .getJSONObject(stickerIndex)
                                        .put("scale", size.toDouble())
                                }
                            },
                            valueRange = .5f..3f,
                        )
                        Slider(
                            sticker.optDouble("x", .8).toFloat(),
                            { value ->
                                changeCell {
                                    it.getJSONObject(editField)
                                        .getJSONArray("stickers")
                                        .getJSONObject(stickerIndex)
                                        .put("anchor", "free")
                                        .put("x", value.toDouble())
                                }
                            },
                            valueRange = 0f..1f,
                        )
                        Slider(
                            sticker.optDouble("y", .25).toFloat(),
                            { value ->
                                changeCell {
                                    it.getJSONObject(editField)
                                        .getJSONArray("stickers")
                                        .getJSONObject(stickerIndex)
                                        .put("anchor", "free")
                                        .put("y", value.toDouble())
                                }
                            },
                            valueRange = 0f..1f,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().height(52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { selected = null }) {
                            Icon(Icons.Outlined.ChevronLeft, tr(R.string.close))
                        }
                        Text(tr(R.string.reuse_panel), Modifier.weight(1f), fontSize = 14.sp)
                        FilledIconButton(
                            onClick = { selected = null },
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Ink),
                        ) {
                            Icon(Icons.Outlined.Check, tr(R.string.apply), tint = Color.White)
                        }
                    }
                }
            }
    }
    if (splitChoice != null)
        AlertDialog(
            onDismissRequest = { splitChoice = null },
            title = { Text(tr(R.string.second_chart)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    spec.getJSONArray("charts").objects().forEach { chart ->
                        TextButton(
                            onClick = {
                                val axis = splitChoice!!
                                changeCell {
                                    it.put("miniChart", chart.copyJson())
                                        .put("split", axis)
                                        .put("splitRatio", 50)
                                }
                                splitChoice = null
                                selected = null
                            }
                        ) {
                            Text(
                                tr(metrics[chart.optString("metric")] ?: R.string.chart) +
                                    " · " +
                                    chart.optString("pool").take(8)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { splitChoice = null }) { Text(tr(R.string.cancel)) }
            },
        )
    if (distribution >= 0) {
        val block = blocks.optJSONObject(distribution)
        if (block != null)
            ModalBottomSheet(
                onDismissRequest = { distribution = -1 },
                containerColor = Color.White,
            ) {
                Column(Modifier.padding(20.dp).navigationBarsPadding()) {
                    Text(
                        plural(R.plurals.block_charts, block.getJSONArray("cells").length()),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    val modes =
                        when (block.getJSONArray("cells").length()) {
                            1 -> listOf("full1")
                            2 -> listOf("row2", "asymLeft2", "asymRight2")
                            3 -> listOf("bentoLeft3", "bentoRight3", "row3", "heroTop3")
                            else -> listOf("mosaic4", "bento4")
                        }
                    Row(
                        Modifier.padding(top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        modes.forEach { mode ->
                            Surface(
                                onClick = {
                                    val layout = JSONArray(blocks.toString())
                                    layout.getJSONObject(distribution).put("mode", mode)
                                    update(layout)
                                    distribution = -1
                                },
                                shape = RoundedCornerShape(16.dp),
                                border =
                                    BorderStroke(
                                        2.dp,
                                        if (mode == block.getString("mode")) Violet
                                        else Color(0xFFE2E4EC),
                                    ),
                                modifier = Modifier.weight(1f).height(90.dp),
                            ) {
                                LayoutGlyph(mode)
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
    }
    if (catalog.isNotEmpty())
        CatalogSheet(catalog, bloc.repository, onDismiss = { catalog = "" }) { choice ->
            val id = choice.getString("id")
            changeCell { cell ->
                val chart = cell.getJSONObject(editField)
                if (catalog == "textures")
                    chart.put("textureId", id).put("textureMode", choice.optString("mode", "stamp"))
                else if (catalog == "chart-effects")
                    chart.put(
                        "effects",
                        JSONArray()
                            .put(
                                JSONObject()
                                    .put("kind", id)
                                    .put("anchor", choice.optString("suggestedAnchor", "high"))
                            ),
                    )
                else
                    chart.put(
                        "stickers",
                        (chart.optJSONArray("stickers") ?: JSONArray()).put(
                            JSONObject()
                                .put("assetId", id)
                                .put("x", .8)
                                .put("y", .25)
                                .put("anchor", choice.optString("suggestedAnchor", "free"))
                                .put("scale", 1.0)
                        ),
                    )
            }
            catalog = ""
        }
    if (agent) AgentChatSheet(bloc) { agent = false }
}

@Composable
private fun fieldColors() =
    OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = Color(0xFFF0F2F6),
        focusedContainerColor = Color(0xFFF0F2F6),
        unfocusedBorderColor = Color.Transparent,
        focusedBorderColor = Violet,
    )

@Composable
private fun Picker(
    values: List<String>,
    selected: String,
    label: @Composable (String) -> String,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label(selected), Modifier.weight(1f), fontSize = 14.sp)
            Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp), tint = Color.Gray)
        }
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = Color(0xFFF0F0F0))
        DropdownMenu(open, onDismissRequest = { open = false }) {
            values.forEach { value ->
                DropdownMenuItem(
                    text = { Text(label(value)) },
                    onClick = {
                        onSelect(value)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun LayoutGlyph(mode: String) {
    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (mode == "bento4")
            Box(Modifier.fillMaxWidth().weight(1f).background(Violet, RoundedCornerShape(3.dp)))
        repeat(if (mode == "bento4") 1 else 2) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(if (mode == "bento4") 3 else 2) {
                    Box(
                        Modifier.weight(1f)
                            .fillMaxHeight()
                            .background(Violet, RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorBlock(
    block: JSONObject,
    repository: PanelRepository,
    onEdit: (Int, String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onLayout: () -> Unit,
) {
    val cells = block.getJSONArray("cells").objects()
    val mode = block.optString("mode")
    @Composable
    fun Cell(index: Int, modifier: Modifier) {
        if (index >= cells.size) return
        val cell = cells[index]
        val spec = JSONObject().put("charts", JSONArray().put(cell.getJSONObject("chart")))
        Box(
            modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF161616)).pointerInput(
                block.toString(),
                index,
            ) {
                var distance = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = { distance = Offset.Zero },
                    onDragEnd = {
                        val step =
                            if (kotlin.math.abs(distance.x) > kotlin.math.abs(distance.y)) {
                                if (distance.x > 0) 1 else -1
                            } else {
                                if (distance.y > 0) 2 else -2
                            }
                        onMove(index, (index + step).coerceIn(0, cells.lastIndex))
                    },
                ) { change, delta ->
                    change.consume()
                    distance += delta
                }
            }
        ) {
            if (cell.has("miniChart")) {
                if (cell.optString("split") == "horizontal")
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Board(
                            spec,
                            repository,
                            Modifier.weight(cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f)
                                .fillMaxHeight(),
                            true,
                        )
                        Board(
                            JSONObject()
                                .put("charts", JSONArray().put(cell.getJSONObject("miniChart"))),
                            repository,
                            Modifier.weight(
                                    1f - cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f
                                )
                                .fillMaxHeight(),
                            true,
                        )
                    }
                else
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Board(
                            spec,
                            repository,
                            Modifier.weight(cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f)
                                .fillMaxWidth(),
                            true,
                        )
                        Board(
                            JSONObject()
                                .put("charts", JSONArray().put(cell.getJSONObject("miniChart"))),
                            repository,
                            Modifier.weight(
                                    1f - cell.optInt("splitRatio", 50).coerceIn(25, 75) / 100f
                                )
                                .fillMaxWidth(),
                            true,
                        )
                    }
            } else Board(spec, repository, Modifier.fillMaxSize(), true)
            if (cell.has("miniChart"))
                IconButton(
                    onClick = { onEdit(index, "miniChart") },
                    modifier =
                        Modifier.align(Alignment.CenterEnd)
                            .size(28.dp)
                            .background(Color.Black, RoundedCornerShape(6.dp)),
                ) {
                    Icon(
                        Icons.Outlined.Tune,
                        tr(R.string.edit_second_chart),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            IconButton(
                onClick = onLayout,
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .size(28.dp)
                        .padding(2.dp)
                        .background(Color.Black, RoundedCornerShape(6.dp)),
            ) {
                Icon(
                    Icons.Outlined.ViewAgenda,
                    tr(R.string.layout),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = { onEdit(index, "chart") },
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .size(28.dp)
                        .padding(2.dp)
                        .background(Color.Black, RoundedCornerShape(6.dp)),
            ) {
                Icon(
                    Icons.Outlined.Tune,
                    tr(R.string.edit_chart),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = { onEdit(index, "chart") },
                modifier =
                    Modifier.align(Alignment.BottomStart)
                        .size(28.dp)
                        .padding(2.dp)
                        .background(Color.Black, RoundedCornerShape(6.dp)),
            ) {
                Icon(
                    Icons.Outlined.DragIndicator,
                    tr(R.string.move_chart),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            cells.size == 1 -> Cell(0, Modifier.fillMaxWidth().height(220.dp))
            cells.size == 2 ->
                Row(Modifier.height(190.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Cell(0, Modifier.weight(if (mode == "asymLeft2") 2f else 1f).fillMaxHeight())
                    Cell(1, Modifier.weight(if (mode == "asymRight2") 2f else 1f).fillMaxHeight())
                }
            cells.size == 3 && mode in listOf("bentoLeft3", "bentoRight3") ->
                Row(Modifier.height(350.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (mode == "bentoLeft3") Cell(0, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Cell(if (mode == "bentoLeft3") 1 else 0, Modifier.weight(1f).fillMaxWidth())
                        Cell(if (mode == "bentoLeft3") 2 else 1, Modifier.weight(1f).fillMaxWidth())
                    }
                    if (mode == "bentoRight3") Cell(2, Modifier.weight(1f).fillMaxHeight())
                }
            cells.size == 3 && mode == "row3" ->
                Row(Modifier.height(190.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    cells.indices.forEach { Cell(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            mode in listOf("heroTop3", "bento4") -> {
                Cell(0, Modifier.fillMaxWidth().height(180.dp))
                Row(Modifier.height(170.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1 until cells.size).forEach { Cell(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
            else ->
                cells.indices.chunked(2).forEach { row ->
                    Row(
                        Modifier.height(176.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        row.forEach { Cell(it, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogSheet(
    kind: String,
    repository: PanelRepository,
    onDismiss: () -> Unit,
    onSelect: (JSONObject) -> Unit,
) {
    var rows by remember { mutableStateOf(emptyList<JSONObject>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var category by remember { mutableStateOf("all") }
    LaunchedEffect(kind) {
        runCatching { rows = repository.catalog(kind) }.onFailure { error = it.message }
        loading = false
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(
            Modifier.padding(20.dp)
                .heightIn(max = 500.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            Text(
                when (kind) {
                    "textures" -> tr(R.string.textures)
                    "chart-effects" -> tr(R.string.chart_effects)
                    else -> tr(R.string.stickers)
                },
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            error?.let { Text(it) }
            if (kind == "stickers")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("all", "bullish", "bearish", "people", "effects").forEach { key ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(categoryLabel(key)) },
                        )
                    }
                }
            val filtered =
                rows.filter { item ->
                    category == "all" ||
                        item.optString("category") == category ||
                        item.optJSONArray("moods")?.let { moods ->
                            (0 until moods.length()).any { moods.optString(it) == category }
                        } == true ||
                        (category == "people" &&
                            item.optString("id") in
                                listOf(
                                    "ronnie-coleman-v1",
                                    "trump-v1",
                                    "jensen-huang-v1",
                                    "luka-doncic-v1",
                                    "biden-v1",
                                ))
                }
            if (loading) Text(tr(R.string.catalog_loading), Modifier.padding(vertical = 16.dp))
            else if (filtered.isEmpty() && error == null) Text(tr(R.string.catalog_empty))
            filtered.chunked(3).forEach { group ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    group.forEach { item ->
                        Surface(
                            onClick = { onSelect(item) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF4F0FC),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CatalogImage(item, repository, kind)
                                Text(catalogLabel(item), fontSize = 10.sp, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogImage(item: JSONObject, repository: PanelRepository, kind: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bitmap by
        produceState<android.graphics.Bitmap?>(null, item.optString("id")) {
            value =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                            val assetName =
                                item.optString("assetUrl").substringAfterLast('/').ifBlank {
                                    item.getString("id") + ".png"
                                }
                            val bundled =
                                runCatching {
                                        context.assets
                                            .open(assetName)
                                            .use(android.graphics.BitmapFactory::decodeStream)
                                    }
                                    .getOrNull()
                            bundled
                                ?: java.net
                                    .URL(repository.base + "/" + item.getString("thumbnailUrl"))
                                    .openConnection()
                                    .apply {
                                        connectTimeout = 8000
                                        readTimeout = 8000
                                    }
                                    .getInputStream()
                                    .use(android.graphics.BitmapFactory::decodeStream)
                        }
                        .getOrNull()
                }
        }
    bitmap?.let { Image(it.asImageBitmap(), item.optString("label"), Modifier.size(70.dp)) }
}

@Composable
private fun paletteName(key: String): String =
    tr(
        when (key) {
            "forest" -> R.string.palette_forest
            "autumn" -> R.string.palette_autumn
            "lava" -> R.string.palette_lava
            "ice" -> R.string.palette_ice
            "orchid" -> R.string.palette_orchid
            "coral" -> R.string.palette_coral
            else -> R.string.palette
        }
    )

@Composable
private fun catalogLabel(item: JSONObject): String {
    val resource =
        when (item.optString("id")) {
            "flame-v1" -> R.string.asset_fire
            "orbit-v1" -> R.string.asset_orbit
            "cobweb-v1" -> R.string.asset_cobweb
            "rocket-v1" -> R.string.asset_rocket
            "money-bag-v1" -> R.string.asset_money
            "chart-up-v1" -> R.string.asset_bullish
            "chart-down-v1" -> R.string.asset_bearish
            "diamond-v1" -> R.string.asset_diamond
            "wall-street-bull-v1" -> R.string.asset_bull
            "wood-v1" -> R.string.asset_wood
            "leaf-v1" -> R.string.texture_leaf
            "lava-v1" -> R.string.palette_lava
            else -> null
        }
    return resource?.let { tr(it) }
        ?: if (LocalAppLanguage.current == AppLanguage.English)
            item.optString("labelEn", item.optString("label", item.optString("id")))
        else item.optString("label", item.optString("id"))
}

@Composable
private fun anchorLabel(key: String) =
    tr(
        when (key) {
            "high" -> R.string.anchor_high
            "low" -> R.string.anchor_low
            "latest" -> R.string.anchor_latest
            else -> R.string.anchor_free
        }
    )

@Composable
private fun categoryLabel(key: String) =
    tr(
        when (key) {
            "bullish" -> R.string.catalog_bullish
            "bearish" -> R.string.catalog_bearish
            "people" -> R.string.catalog_people
            "effects" -> R.string.catalog_effects
            else -> R.string.catalog_all
        }
    )
