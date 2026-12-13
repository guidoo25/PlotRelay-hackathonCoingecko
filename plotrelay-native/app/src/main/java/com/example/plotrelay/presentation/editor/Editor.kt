package com.example.plotrelay
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
internal val metrics =
    linkedMapOf(
        "base_token_price_usd" to R.string.metric_price,
        "reserve_in_usd" to R.string.metric_liquidity,
        "volume_usd.h24" to R.string.metric_volume_usd,
        "transactions.h24" to R.string.metric_trades,
        "volume_interval_usd" to R.string.metric_hour_volume,
        "pool_delta_summary" to R.string.metric_delta,
    )
internal val linePalettes =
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
    val blocks = remember(spec) { PanelRepository.layout(spec) }
    val grid = blocks.optJSONObject(0)?.takeIf { it.optString("mode") == MosaicGrid.MODE }
    var adjusting by rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    var gridSelection by rememberSaveable { mutableStateOf<String?>(null) }
    var quickAction by remember { mutableStateOf<Triple<Int, Int, String>?>(null) }
    var pieceSelection by remember { mutableStateOf<Triple<Int, Int, String>?>(null) }
    var wheelAnchor by remember { mutableStateOf(Offset.Zero) }
    var wheel by remember { mutableStateOf("actions") }
    var removing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val editableGrid = remember(blocks, grid, adjusting) {
        grid ?: if (adjusting && blocks.length() > 0) MosaicGrid.fromBlocks(blocks) else null
    }
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var editField by remember { mutableStateOf("chart") }
    var distribution by remember { mutableIntStateOf(-1) }
    var splitChoice by remember { mutableStateOf<String?>(null) }
    var catalog by remember { mutableStateOf("") }
    var walletPicker by remember { mutableStateOf(false) }
    var tokensPicker by remember { mutableStateOf(false) }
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
    LaunchedEffect(blocks, state.draftTitle) {
        if (blocks.targetCharts().isNotEmpty()) {
            val layout = JSONArray(blocks.toString())
            if (layout.targetCharts().initializeTargets(bloc.repository.walletData)) update(layout)
        }
    }
    fun addRow() {
        val chart = PanelRepository.starter().getJSONArray("charts").getJSONObject(0)
        val row = PanelRepository.layout(JSONObject().put("charts", JSONArray().put(chart)))
        update(JSONArray(blocks.toString()).put(row.getJSONObject(0)))
    }
    fun changeCellAt(address: Pair<Int, Int>, edit: (JSONObject) -> Unit) {
        val layout = JSONArray(blocks.toString())
        edit(layout.getJSONObject(address.first).getJSONArray("cells").getJSONObject(address.second))
        update(layout)
    }
    fun changeCell(edit: (JSONObject) -> Unit) {
        val address = selected ?: return
        changeCellAt(address, edit)
    }
    fun openActions(blockIndex: Int, cellIndex: Int, field: String, anchor: Offset) {
        wheelAnchor = anchor
        wheel = "actions"
        quickAction = Triple(blockIndex, cellIndex, field)
    }
    fun removePiece(address: Pair<Int, Int>) {
        val layout = JSONArray(blocks.toString())
        val block = layout.optJSONObject(address.first) ?: return
        val cells = block.getJSONArray("cells")
        if (layout.length() == 1 && cells.length() == 1) return
        cells.remove(address.second)
        if (cells.length() == 0) {
            layout.remove(address.first)
        } else if (block.optString("mode") != MosaicGrid.MODE) {
            block.put("mode", when (cells.length()) {
                1 -> "full1"
                2 -> "row2"
                3 -> "heroTop3"
                else -> "mosaic4"
            })
            cells.objects().forEach { it.put("span", if (cells.length() == 1) 2 else 1) }
        }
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
    val trSearchUnavailable = tr(R.string.panel_data_error)
    val noTokenData = tr(R.string.token_no_data)
    LaunchedEffect(query) {
        pools = emptyList()
        searchError = null
        if (query.trim().length > 1) {
            kotlinx.coroutines.delay(350)
            runCatching {
                    pools =
                        bloc.repository
                            .json("market/search?q=${PanelRepository.encode(query.trim())}")
                            .getJSONArray("data")
                            .objects()
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    searchError = trSearchUnavailable
                }
            if (pools.isEmpty() && searchError == null) searchError = noTokenData
        } else pools = emptyList()
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 96.dp),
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
                val activeAddress = selected ?: pieceSelection?.let { it.first to it.second }
                val targetChart = activeAddress?.let { (block, index) ->
                    blocks.optJSONObject(block)?.optJSONArray("cells")?.optJSONObject(index)?.optJSONObject(editField)
                } ?: blocks.optJSONObject(0)?.optJSONArray("cells")?.optJSONObject(0)?.optJSONObject("chart")
                if (targetChart?.optString("visualization")?.acceptsAsset() == true && targetChart.optString("visualization") != CART) {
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
                                val target = activeAddress ?: (0 to 0)
                                changeCellAt(target) {
                                    it.getJSONObject(editField).useSearchResult(pool)
                                }
                                query = ""
                            }
                        ) {
                            Text(attrs.optString("name") + " · " + (pool.baseMint() ?: attrs.optString("address")).shortMint())
                        }
                    }
                }
            }
        }
        if (editableGrid == null && blocks.length() <= 1) Row(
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
        if (editableGrid != null) {
            val cells = editableGrid.getJSONArray("cells").objects()
            val index = cells.indexOfFirst { it.optString("id") == gridSelection }.coerceAtLeast(0)
            val cellId = cells[index].optString("id")
            fun addressOf(cellId: String) = blocks.objects().mapIndexedNotNull { blockIndex, block ->
                val cellIndex = block.getJSONArray("cells").objects()
                    .indexOfFirst { it.optString("id") == cellId }
                if (cellIndex >= 0) blockIndex to cellIndex else null
            }.first()
            val address = addressOf(cellId)
            val vacancy = MosaicGrid.firstVacancy(editableGrid)
            val canAdd = (spec.optJSONArray("charts")?.length() ?: 0) < 12
            fun addPiece() {
                val space = vacancy ?: return
                val cell = PanelRepository.layout(PanelRepository.starter())
                    .getJSONObject(0).getJSONArray("cells").getJSONObject(0)
                cell.put("placement", space.json())
                gridSelection = cell.getString("id")
                moving = false
                pieceSelection = null
                val updated = editableGrid.copyJson()
                updated.getJSONArray("cells").put(cell)
                update(JSONArray().put(updated))
            }
            if (adjusting) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.End) {
                    if (canAdd && vacancy != null) {
                        PieceTool(Icons.Outlined.Add, R.string.mosaic_add_piece, background = Violet) {
                            addPiece()
                        }
                    }
                    if (cells.size > 1) {
                        PieceTool(Icons.Outlined.DeleteOutline, R.string.mosaic_remove_piece) {
                            removing = address
                        }
                    }
                    PieceTool(Icons.Outlined.Check, R.string.apply) {
                        adjusting = false
                        moving = false
                    }
                }
                Text(
                    tr(if (moving) R.string.mosaic_move_hint else R.string.mosaic_resize_hint),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = Ink,
                    fontSize = 12.sp,
                )
            }
            MosaicGridEditor(
                spec = spec,
                grid = editableGrid,
                repository = bloc.repository,
                adjusting = adjusting,
                pieceTools = { index, cell ->
                    val target = Triple(0, index, "chart")
                    EditablePieceTools(cell, pieceSelection?.takeIf { it.second == index }?.third,
                        onSelect = { pieceSelection = target.copy(third = it); editField = it },
                        onTools = { field, anchor -> openActions(0, index, field, anchor) },
                        onRemove = { removing = 0 to index }.takeIf { cells.size > 1 },
                    )
                },
                onResize = {
                    update(JSONArray().put(it))
                    pieceSelection = Triple(0, index, "chart")
                    moving = false
                },
                selectedIndex = index,
                onSelect = { cellIndex, field ->
                    val id = cells[cellIndex].getString("id")
                    val (block, cell) = addressOf(id)
                    gridSelection = id
                    pieceSelection = Triple(block, cell, field)
                    selected = block to cell
                    editField = field
                    moving = false
                },
                vacancy = vacancy.takeIf { canAdd && !adjusting },
                onAdd = ::addPiece,
                moving = moving,
            )
        } else {
            blocks.objects().forEachIndexed { blockIndex, block ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    listOf(
                            Icons.Outlined.DashboardCustomize,
                            Icons.Outlined.ArrowUpward,
                            Icons.Outlined.ArrowDownward,
                        )
                        .forEachIndexed { action, icon ->
                            IconButton(
                                onClick = {
                                    when (action) {
                                        0 -> distribution = blockIndex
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
                    pieceTools = { index, cell ->
                        val address = blockIndex to index
                        EditablePieceTools(cell,
                            pieceSelection?.takeIf { it.first to it.second == address }?.third,
                            onSelect = { pieceSelection = Triple(blockIndex, index, it); editField = it },
                            onTools = { field, anchor -> openActions(blockIndex, index, field, anchor) },
                            onRemove = { removing = address }.takeIf {
                                blocks.length() > 1 || block.getJSONArray("cells").length() > 1
                            },
                        )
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
                )
            }
        }
        if (editableGrid == null) {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                OutlinedIconButton(
                    onClick = ::addRow,
                    enabled = (spec.optJSONArray("charts")?.length() ?: 0) < 12 && blocks.length() < 12,
                ) {
                    Icon(Icons.Outlined.Add, tr(R.string.add_mosaic_row))
                }
            }
        }
    }
    removing?.let { address ->
        BlackDialog(
            onDismissRequest = { removing = null },
            title = tr(R.string.mosaic_remove_piece),
            subtitle = tr(R.string.mosaic_remove_confirmation),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BlackRobustButton(
                    text = tr(R.string.mosaic_remove_action),
                    containerColor = Color(0xFFDC2626),
                    contentColor = Color.White,
                    onClick = { removePiece(address); removing = null; pieceSelection = null },
                )
                BlackSecondaryButton(
                    text = tr(R.string.cancel),
                    onClick = { removing = null },
                )
            }
        }
    }
    val actionTarget = quickAction
    EditorPieceActions(actionTarget, wheel, wheelAnchor, blocks, spec.optJSONArray("charts")?.length() ?: 0,
        ::changeCellAt,
        { address, field -> selected = address; editField = field },
        { id -> gridSelection = id; adjusting = true; moving = true },
        { id -> gridSelection = id; adjusting = true; moving = false },
        { address -> removing = address },
        { menu -> wheel = menu; quickAction = actionTarget },
        { quickAction = null })
    selected?.let { (blockIndex, cellIndex) ->
        blocks.optJSONObject(blockIndex)?.optJSONArray("cells")?.optJSONObject(cellIndex)?.let { cell ->
            val viz = cell.getJSONObject(editField).optString("visualization")
            val walletChart = viz.acceptsWalletSource() && !viz.discoveryOnly()
            val showWallet = if (viz == CART || viz == DIP || viz == WHAT_IF) false else if (walletChart) state.walletSourceAddress() != null else state.publicWallet != null
            EditChartSheet(cell, editField, ::changeCell, { selected = null }, { kind -> catalog = kind },
                { axis -> splitChoice = axis }, {
                    if (walletChart) changeCell { it.getJSONObject(editField).apply { resetSelection(); useWalletPortfolio(state.walletSourceAddress()) } }
                    else walletPicker = true
                }.takeIf { showWallet && (walletChart || viz.acceptsAsset()) },
                { tokensPicker = true }.takeIf { viz.acceptsAsset() || viz.rwaSelector() || viz.holdingsFilter() && state.walletSourceAddress() != null })
        }
    }
    EditorLayoutDialogs(spec, blocks, splitChoice, distribution, ::changeCell, ::update,
        { splitChoice = null }, { selected = null }, { distribution = -1 })
    if (walletPicker) state.publicWallet?.let { wallet ->
        WalletAssetPicker(wallet, bloc.repository.walletData, { walletPicker = false }) { asset ->
            changeCell { it.getJSONObject(editField).useWalletAsset(asset) }
            walletPicker = false
        }
    }
    if (tokensPicker) selected?.let { (blockIndex, cellIndex) ->
        blocks.optJSONObject(blockIndex)?.optJSONArray("cells")?.optJSONObject(cellIndex)?.let { cell ->
            val target = cell.getJSONObject(editField)
            val singleSearch = target.optString("visualization").tokenLimit() == 0
            WalletTokensSheet(
                chart = target,
                onSearchResult = if (singleSearch) { pool ->
                    changeCell { it.getJSONObject(editField).useSearchResult(pool) }
                    tokensPicker = false
                } else null,
                repository = bloc.repository,
                wallet = state.publicWallet,
                walletAddress = state.walletSourceAddress(),
                onDismiss = { tokensPicker = false },
                onSave = { customTokens ->
                    changeCell { target ->
                        val chart = target.getJSONObject(editField)
                        chart.resetSelection()
                        if (customTokens == null) {
                            chart.useWalletPortfolio(state.walletSourceAddress())
                        } else {
                            if (chart.optString("visualization").holdingsFilter()) chart.useWalletPortfolio(state.walletSourceAddress())
                            else chart.remove("portfolioWallet")
                            chart.put("customTokens", customTokens)
                            val first = customTokens.getJSONObject(0)
                            chart.put("pool", first.getString("mint"))
                            chart.put("tokenMint", first.getString("mint"))
                            chart.put("tokenSymbol", first.optString("symbol"))
                        }
                    }
                    tokensPicker = false
                },
            )
        }
    }
    if (catalog.isNotEmpty())
        CatalogSheet(catalog, bloc.repository, onDismiss = { catalog = "" }) { choice ->
            val id = choice.getString("id")
            changeCell { cell ->
                val chart = cell.getJSONObject(editField)
                if (catalog == "visualizations") {
                    chart.selectVisualization(id, state.walletSourceAddress())
                    if (id == CART) tokensPicker = true
                } else if (catalog == "textures")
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
