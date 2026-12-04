import AppIntents
import SwiftUI
import WidgetKit

@available(iOS 17.0, *)
struct RefreshPlotRelayIntent: AppIntent {
    static var title: LocalizedStringResource = "Refresh PlotRelay Widget"

    func perform() async throws -> some IntentResult {
        WidgetCenter.shared.reloadTimelines(ofKind: "PlotRelayWidget")
        return .result()
    }
}

struct PlotRelayTimelineProvider: TimelineProvider {
    func placeholder(in context: Context) -> PlotRelayEntry {
        PlotRelayDataLoader.placeholderEntry()
    }

    func getSnapshot(in context: Context, completion: @escaping (PlotRelayEntry) -> Void) {
        if context.isPreview {
            completion(PlotRelayDataLoader.placeholderEntry())
            return
        }
        Task {
            completion(await PlotRelayDataLoader.loadCurrentEntry())
        }
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<PlotRelayEntry>) -> Void) {
        Task {
            let entry = await PlotRelayDataLoader.loadCurrentEntry()
            let nextUpdate = Calendar.current.date(byAdding: .minute, value: 15, to: Date()) ?? Date().addingTimeInterval(900)
            completion(Timeline(entries: [entry], policy: .after(nextUpdate)))
        }
    }
}

struct PlotRelayWidgetEntryView: View {
    let entry: PlotRelayEntry

    private var deepLinkUrl: URL? {
        if let id = entry.panelId, !id.isEmpty {
            return URL(string: "plotrelay://panel/\(id)")
        }
        return nil
    }

    var body: some View {
        ZStack(alignment: .topTrailing) {
            contentView
                .frame(maxWidth: .infinity, maxHeight: .infinity)

            if entry.panelId != nil {
                if #available(iOS 17.0, *) {
                    Button(intent: RefreshPlotRelayIntent()) {
                        refreshCircle
                    }
                    .buttonStyle(.plain)
                    .padding(6)
                }
            }
        }
        .widgetURL(deepLinkUrl)
    }

    @ViewBuilder
    private var contentView: some View {
        if !entry.blocks.isEmpty {
            VStack(spacing: 4) {
                ForEach(Array(entry.blocks.enumerated()), id: \.offset) { _, block in
                    PRBlockView(block: block, entry: entry)
                }
            }
            .padding(4)
        } else if let snapshot = entry.fallbackSnapshot {
            Image(uiImage: snapshot)
                .resizable()
                .scaledToFill()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .clipped()
        } else {
            VStack(spacing: 6) {
                Image(systemName: "chart.line.uptrend.xyaxis")
                    .font(.system(size: 24, weight: .bold))
                    .foregroundColor(Color(hex: "#B8FF8D")!)
                Text(entry.isEnglish ? "Pin a board in PlotRelay" : "Fija un tablón en PlotRelay")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(.white.opacity(0.85))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Color(hex: "#161616")!)
            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
            .padding(4)
        }
    }

    private var refreshCircle: some View {
        ZStack {
            Circle()
                .fill(Color.black.opacity(0.62))
                .overlay(Circle().stroke(Color.white.opacity(0.22), lineWidth: 1))
                .frame(width: 28, height: 28)
            Image(systemName: "arrow.clockwise")
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(.white)
        }
    }
}

struct PRBlockView: View {
    let block: PRBlockSpec
    let entry: PlotRelayEntry

    var body: some View {
        let cells = block.cells
        let count = cells.count

        switch block.mode {
        case "full1" where count >= 1:
            PRCellView(cell: cells[0], entry: entry)
        case "row2" where count >= 2,
             "asymLeft2" where count >= 2,
             "asymRight2" where count >= 2:
            GeometryReader { geo in
                let f0: CGFloat = block.mode == "asymLeft2" ? 2 : 1
                let f1: CGFloat = block.mode == "asymRight2" ? 2 : 1
                let total = f0 + f1
                let w0 = (geo.size.width - 4) * (f0 / total)
                HStack(spacing: 4) {
                    PRCellView(cell: cells[0], entry: entry).frame(width: w0)
                    PRCellView(cell: cells[1], entry: entry)
                }
            }
        case "row3" where count == 3:
            HStack(spacing: 4) {
                ForEach(0..<3, id: \.self) { idx in
                    PRCellView(cell: cells[idx], entry: entry)
                }
            }
        case "bentoLeft3" where count == 3,
             "bentoRight3" where count == 3:
            let tallIdx = block.mode == "bentoLeft3" ? 0 : 2
            let stackAIdx = block.mode == "bentoLeft3" ? 1 : 0
            let stackBIdx = block.mode == "bentoLeft3" ? 2 : 1
            let stackCol = VStack(spacing: 4) {
                PRCellView(cell: cells[stackAIdx], entry: entry)
                PRCellView(cell: cells[stackBIdx], entry: entry)
            }
            HStack(spacing: 4) {
                if block.mode == "bentoLeft3" {
                    PRCellView(cell: cells[tallIdx], entry: entry)
                    stackCol
                } else {
                    stackCol
                    PRCellView(cell: cells[tallIdx], entry: entry)
                }
            }
        case "heroTop3" where count == 3:
            VStack(spacing: 4) {
                PRCellView(cell: cells[0], entry: entry)
                HStack(spacing: 4) {
                    PRCellView(cell: cells[1], entry: entry)
                    PRCellView(cell: cells[2], entry: entry)
                }
            }
        case "bento4" where count == 4:
            VStack(spacing: 4) {
                PRCellView(cell: cells[0], entry: entry)
                HStack(spacing: 4) {
                    PRCellView(cell: cells[1], entry: entry)
                    PRCellView(cell: cells[2], entry: entry)
                    PRCellView(cell: cells[3], entry: entry)
                }
            }
        default:
            // mosaic4 2x2
            VStack(spacing: 4) {
                let rows = rowGroups(for: cells)
                ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                    HStack(spacing: 4) {
                        ForEach(Array(row.enumerated()), id: \.offset) { _, c in
                            PRCellView(cell: c, entry: entry)
                        }
                    }
                }
            }
        }
    }

    private func rowGroups(for cells: [PRCellSpec]) -> [[PRCellSpec]] {
        var result: [[PRCellSpec]] = []
        var i = 0
        while i < cells.count {
            let c0 = cells[i]
            if (c0.span ?? 1) == 2 || i + 1 >= cells.count {
                result.append([c0])
                i += 1
            } else {
                result.append([c0, cells[i + 1]])
                i += 2
            }
        }
        return result
    }
}

struct PRCellView: View {
    let cell: PRCellSpec
    let entry: PlotRelayEntry

    var body: some View {
        if let mini = cell.miniChart, let split = cell.split, split != "none" {
            let ratio = CGFloat(min(75, max(25, cell.splitRatio ?? 50))) / 100.0
            GeometryReader { geo in
                if split == "vertical" {
                    let h0 = max(20, (geo.size.height - 4) * ratio)
                    VStack(spacing: 4) {
                        PRChartCardView(chart: cell.chart, entry: entry).frame(height: h0)
                        PRChartCardView(chart: mini, entry: entry)
                    }
                } else {
                    let w0 = max(20, (geo.size.width - 4) * ratio)
                    HStack(spacing: 4) {
                        PRChartCardView(chart: cell.chart, entry: entry).frame(width: w0)
                        PRChartCardView(chart: mini, entry: entry)
                    }
                }
            }
        } else {
            PRChartCardView(chart: cell.chart, entry: entry)
        }
    }
}

struct PRChartCardView: View {
    let chart: PRChartSpec
    let entry: PlotRelayEntry
    @Environment(\.widgetFamily) private var family

    private var isMedium: Bool { family == .systemMedium }

    private var metricLabel: String {
        switch chart.metric {
        case "base_token_price_usd": return entry.isEnglish ? "Price (USD)" : "Precio (USD)"
        case "volume_interval_usd": return entry.isEnglish ? "Hourly Vol" : "Volumen/h"
        case "pool_delta_summary": return entry.isEnglish ? "What changed" : "Qué cambió"
        case "transactions.h24": return entry.isEnglish ? "24h Trades" : "Operaciones 24 h"
        case "volume_usd.h24": return entry.isEnglish ? "24h Volume" : "Volumen 24 h"
        case "reserve_in_usd": return entry.isEnglish ? "Liquidity (USD)" : "Liquidez (USD)"
        default: return entry.isEnglish ? "Metric" : "Métrica"
        }
    }

    private func formattedHeaderValue(ohlcv: [[Double]]?) -> String? {
        guard (chart.metric == "base_token_price_usd" || chart.metric == "volume_interval_usd"),
              let latest = ohlcv?.last else { return nil }
        if chart.metric == "volume_interval_usd" {
            return formatCompactUsd(String(latest[5]), isEnglish: entry.isEnglish)
        }
        return formatPriceValue(latest[4], isCurrency: true)
    }

    var body: some View {
        let colors = chart.resolvedColors
        let ohlcv = entry.ohlcvByPool[chart.pool]
        let compare = entry.compareByPool[chart.pool]
        let headerVal = formattedHeaderValue(ohlcv: ohlcv)

        VStack(alignment: .leading, spacing: isMedium ? 2 : 4) {
            HStack(spacing: 5) {
                Text(metricLabel)
                    .font(.system(size: isMedium ? 8.5 : 9.5, weight: .bold))
                    .foregroundColor(.white)
                    .lineLimit(1)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2)
                    .background(Color.white.opacity(0.11))
                    .clipShape(Capsule())
                if let headerVal {
                    Text(headerVal)
                        .font(.system(size: isMedium ? 9 : 10, weight: .bold))
                        .foregroundColor(colors[0])
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
                Spacer(minLength: 0)
            }

            if chart.metric == "pool_delta_summary" {
                PRPoolDeltaCardView(
                    chart: chart,
                    ohlcv: ohlcv,
                    compare: compare,
                    entry: entry,
                    accent: colors[0]
                )
            } else if (chart.metric == "base_token_price_usd" || chart.metric == "volume_interval_usd"),
                      let ohlcv, ohlcv.count >= 2 {
                let idx = chart.metric == "volume_interval_usd" ? 5 : 4
                let values = ohlcv.map { $0[idx] }
                ZStack {
                    PRSeriesCanvasView(values: values, chart: chart, colors: colors)
                    PRStickersOverlayView(stickers: chart.stickers, entry: entry)
                }
            } else {
                Spacer(minLength: 0)
                HStack {
                    Spacer()
                    Text(singleMetricValue(compare: compare, metric: chart.metric) ?? (entry.isEnglish ? "No data" : "Sin datos"))
                        .font(.system(size: isMedium ? 12.5 : 14, weight: .heavy))
                        .foregroundColor(colors[0])
                        .lineLimit(1)
                        .minimumScaleFactor(0.6)
                    Spacer()
                }
                Spacer(minLength: 0)
            }

            if !isMedium {
                Text(entry.isEnglish ? "CoinGecko Data" : "Datos de CoinGecko")
                    .font(.system(size: 8.5, weight: .medium))
                    .foregroundColor(.white.opacity(0.48))
                    .lineLimit(1)
            }
        }
        .padding(isMedium ? 5.5 : 7)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color(hex: "#161616")!)
        .overlay(
            RoundedRectangle(cornerRadius: 15, style: .continuous)
                .stroke(Color.white.opacity(0.08), lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 15, style: .continuous))
    }

    private func singleMetricValue(compare: PRCompareAttrs?, metric: String) -> String? {
        guard let compare else { return nil }
        switch metric {
        case "transactions.h24":
            return compare.trades24h.map { "\($0)" }
        case "volume_usd.h24":
            return compare.volume24h.map { formatCompactUsd($0, isEnglish: entry.isEnglish) }
        case "reserve_in_usd":
            return compare.reserveInUsd.map { formatCompactUsd($0, isEnglish: entry.isEnglish) }
        default:
            return compare.priceUsd.map { "$\($0)" }
        }
    }
}

struct PRPoolDeltaCardView: View {
    let chart: PRChartSpec
    let ohlcv: [[Double]]?
    let compare: PRCompareAttrs?
    let entry: PlotRelayEntry
    let accent: Color
    @Environment(\.widgetFamily) private var family

    private var isMedium: Bool { family == .systemMedium }

    var body: some View {
        let analysis = PlotRelayDataLoader.analyzeDelta(ohlcv)
        let pct = analysis.pctChange
        let pctColor: Color = {
            guard let pct else { return .white.opacity(0.75) }
            if pct >= 0.5 { return Color(hex: "#B8FF8D")! }
            if pct <= -0.5 { return Color(hex: "#E5AFAF")! }
            return .white
        }()

        let rawPair = compare?.name ?? ""
        let pairName: String = {
            if !rawPair.isEmpty {
                if let paren = rawPair.firstIndex(of: "(") {
                    return String(rawPair[..<paren]).trimmingCharacters(in: .whitespaces)
                }
                return rawPair
            }
            return chart.pool.count > 10 ? "\(chart.pool.prefix(4))…\(chart.pool.suffix(4))" : chart.pool
        }()

        let liqText = compare?.reserveInUsd.map { formatCompactUsd($0, isEnglish: entry.isEnglish) }
        let customMood = chart.moodStickers?[analysis.mood]
        let moodId = (customMood?.isEmpty == false ? customMood! : nil)
            ?? entry.defaultMoodStickers["\(chart.pool):\(analysis.mood)"]
            ?? PlotRelayDataLoader.defaultStickerId(forMood: analysis.mood)

        let hourLabel = isMedium
            ? "1h"
            : (entry.isEnglish ? "Last closed hour" : "Última hora cerrada")
        let boxSize: CGFloat = isMedium ? 26 : 36

        HStack(spacing: 5) {
            VStack(alignment: .leading, spacing: 1.5) {
                Text("\(pairName) · \(hourLabel)")
                    .font(.system(size: isMedium ? 8.5 : 9, weight: .semibold))
                    .foregroundColor(.white.opacity(0.68))
                    .lineLimit(1)
                Text(headlineSentence(pct: analysis.pctChange, vol: analysis.volMultiple, isEnglish: entry.isEnglish))
                    .font(.system(size: isMedium ? 9.2 : 10.5, weight: .bold))
                    .foregroundColor(pctColor)
                    .lineLimit(isMedium ? 2 : 3)
                    .minimumScaleFactor(0.62)
                if let liqText {
                    Text("\(entry.isEnglish ? "Liquidity" : "Liquidez"): \(liqText)")
                        .font(.system(size: isMedium ? 8.5 : 9.5, weight: .semibold))
                        .foregroundColor(.white.opacity(0.86))
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                }
            }
            Spacer(minLength: 0)
            ZStack {
                RoundedRectangle(cornerRadius: isMedium ? 8 : 10, style: .continuous)
                    .fill(Color.white.opacity(0.08))
                    .frame(width: boxSize, height: boxSize)
                if let uiImg = entry.imagesByKey["stk:\(moodId)"] {
                    Image(uiImage: uiImg)
                        .interpolation(.high)
                        .antialiased(true)
                        .resizable()
                        .scaledToFit()
                        .frame(width: boxSize - 6, height: boxSize - 6)
                } else {
                    Text(glyphFallback(moodId))
                        .font(.system(size: isMedium ? 14 : 18))
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private func headlineSentence(pct: Double?, vol: Double?, isEnglish: Bool) -> String {
        guard let pct else {
            return isEnglish ? "No recent closed-hour data" : "Sin datos recientes de la última hora cerrada"
        }
        let rawPct = String(format: "%.1f", abs(pct))
        let absStr = isEnglish ? rawPct : rawPct.replacingOccurrences(of: ".", with: ",")
        let pricePart: String
        if isEnglish {
            pricePart = pct >= 0.1 ? "Price rose \(absStr)%" : pct <= -0.1 ? "Price dropped \(absStr)%" : "Price stayed flat"
        } else {
            pricePart = pct >= 0.1 ? "El precio subió \(absStr) %" : pct <= -0.1 ? "El precio bajó \(absStr) %" : "El precio se mantuvo estable"
        }
        guard let vol else { return pricePart }
        let rawVol = String(format: "%.1f", vol)
        let volStr = isEnglish ? rawVol : rawVol.replacingOccurrences(of: ".", with: ",")
        let volPart: String
        if isEnglish {
            if vol >= 3.0 { volPart = "on over 3× normal volume (\(volStr)×)" }
            else if vol >= 2.0 { volPart = "on more than 2× normal volume" }
            else if vol >= 1.3 { volPart = "on higher volume than usual (\(volStr)×)" }
            else if vol <= 0.6 { volPart = "on low volume (\(volStr)× normal)" }
            else { volPart = "on normal volume" }
        } else {
            if vol >= 3.0 { volPart = "con más del triple del volumen habitual (\(volStr)×)" }
            else if vol >= 2.0 { volPart = "con más del doble del volumen habitual" }
            else if vol >= 1.3 { volPart = "con más volumen de lo habitual (\(volStr)×)" }
            else if vol <= 0.6 { volPart = "con poco volumen (\(volStr)× de lo habitual)" }
            else { volPart = "con volumen habitual" }
        }
        return "\(pricePart) \(volPart)"
    }
}

struct PRSeriesCanvasView: View {
    let values: [Double]
    let chart: PRChartSpec
    let colors: [Color]

    var body: some View {
        Canvas { context, size in
            guard values.count >= 2, size.width > 4, size.height > 4 else { return }
            let type = chart.chartType ?? "area"
            let strokeWidth = CGFloat(min(4.5, max(1.6, chart.lineWidth ?? 2.0)))

            let series: [Double] = {
                if type == "bars" && size.width < 170 && values.count > 16 {
                    let strideSize = max(1, values.count / 16)
                    var sampled = stride(from: 0, to: values.count, by: strideSize).map { values[$0] }
                    if let last = values.last, sampled.last != last {
                        sampled[sampled.count - 1] = last
                    }
                    return sampled
                }
                return values
            }()

            let low = series.min() ?? 0
            let high = series.max() ?? 0
            let range = high - low

            if type == "bars" {
                let maxV = max(high, 0)
                let step = size.width / CGFloat(series.count)
                for (i, v) in series.enumerated() {
                    let h = maxV <= 0 ? 0 : CGFloat(min(1, max(0, v / maxV))) * size.height
                    let rect = CGRect(
                        x: CGFloat(i) * step,
                        y: size.height - h,
                        width: max(2.0, step * 0.72),
                        height: h
                    )
                    context.fill(Path(roundedRect: rect, cornerRadius: 2.5), with: .color(colors[0]))
                }
                return
            }

            let pts: [CGPoint] = series.enumerated().map { (i, v) in
                let x = size.width * CGFloat(i) / CGFloat(series.count - 1)
                let norm = range == 0 ? 0.5 : (0.85 - 0.70 * (v - low) / range)
                let y = size.height * CGFloat(norm)
                return CGPoint(x: x, y: y)
            }

            var path = Path()
            path.move(to: pts[0])
            if pts.count == 2 {
                path.addLine(to: pts[1])
            } else {
                for i in 1..<pts.count {
                    let prev = pts[i - 1]
                    let curr = pts[i]
                    let mid = CGPoint(x: (prev.x + curr.x) / 2, y: (prev.y + curr.y) / 2)
                    path.addQuadCurve(to: mid, control: prev)
                }
                if let last = pts.last {
                    path.addLine(to: last)
                }
            }

            if type == "area" {
                var fillPath = path
                fillPath.addLine(to: CGPoint(x: size.width, y: size.height))
                fillPath.addLine(to: CGPoint(x: 0, y: size.height))
                fillPath.closeSubpath()
                let grad = Gradient(colors: colors.map { $0.opacity(0.32) } + [.clear])
                context.fill(
                    fillPath,
                    with: .linearGradient(grad, startPoint: .zero, endPoint: CGPoint(x: 0, y: size.height))
                )
            }

            context.stroke(
                path,
                with: .color(colors[0]),
                style: StrokeStyle(lineWidth: strokeWidth, lineCap: .round, lineJoin: .round)
            )
        }
    }
}

struct PRStickersOverlayView: View {
    let stickers: [PRStickerItem]?
    let entry: PlotRelayEntry

    var body: some View {
        if let stickers, !stickers.isEmpty {
            GeometryReader { geo in
                ForEach(Array(stickers.enumerated()), id: \.offset) { _, st in
                    let x = geo.size.width * CGFloat(st.x)
                    let y = geo.size.height * CGFloat(st.y)
                    Group {
                        if let img = entry.imagesByKey["stk:\(st.assetId)"] {
                            Image(uiImage: img)
                                .interpolation(.high)
                                .antialiased(true)
                                .resizable()
                                .scaledToFit()
                                .frame(width: 24, height: 24)
                        } else {
                            Text(glyphFallback(st.assetId))
                                .font(.system(size: 16))
                        }
                    }
                    .position(x: x, y: y)
                }
            }
        }
    }
}

private func glyphFallback(_ id: String) -> String {
    switch id {
    case "flame-v1": return "🔥"
    case "cobweb-v1": return "🕸️"
    case "rocket-v1", "stonks-v1", "chart-up-v1": return "🚀"
    case "this-is-fine-v1", "chart-down-v1": return "🐶"
    default: return "👀"
    }
}

private func formatCompactUsd(_ raw: String, isEnglish: Bool) -> String {
    let cleaned = raw.replacingOccurrences(of: ",", with: "").trimmingCharacters(in: .whitespaces)
    guard let num = Double(cleaned) else { return "$\(raw)" }
    if num >= 1_000_000_000 { return String(format: "$%.2f B", num / 1_000_000_000) }
    if num >= 1_000_000 { return String(format: "$%.1f M", num / 1_000_000) }
    if num >= 1_000 {
        let k = Int((num / 1_000.0).rounded())
        return isEnglish ? "$\(k)K" : "$\(k) mil"
    }
    return formatPriceValue(num, isCurrency: true)
}

private func formatPriceValue(_ value: Double, isCurrency: Bool) -> String {
    let prefix = isCurrency ? "$" : ""
    if value >= 100 { return String(format: "%@%.2f", prefix, value) }
    if value >= 1 { return String(format: "%@%.3f", prefix, value) }
    return String(format: "%@%.6f", prefix, value)
}

struct PlotRelayWidget: Widget {
    let kind: String = "PlotRelayWidget"

    var body: some WidgetConfiguration {
        let config = StaticConfiguration(kind: kind, provider: PlotRelayTimelineProvider()) { entry in
            if #available(iOS 17.0, *) {
                PlotRelayWidgetEntryView(entry: entry)
                    .containerBackground(Color(hex: "#0C0C0F")!, for: .widget)
            } else {
                PlotRelayWidgetEntryView(entry: entry)
                    .background(Color(hex: "#0C0C0F")!)
            }
        }
        .configurationDisplayName("PlotRelay")
        .description("Live Solana pool charts & deltas from CoinGecko.")
        .supportedFamilies([.systemMedium, .systemLarge])

        if #available(iOS 17.0, *) {
            return config.contentMarginsDisabled()
        }
        return config
    }
}

@main
struct PlotRelayWidgetBundle: WidgetBundle {
    var body: some Widget {
        PlotRelayWidget()
    }
}
