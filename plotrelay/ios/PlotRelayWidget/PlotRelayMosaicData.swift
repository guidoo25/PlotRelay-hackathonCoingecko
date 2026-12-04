import Foundation
import SwiftUI
import UIKit
import WidgetKit

let plotRelayAppGroupId = "group.com.example.plotrelay"

struct PRStickerItem: Decodable {
    let assetId: String
    let x: Double
    let y: Double
}

struct PRChartSpec: Decodable {
    let pool: String
    let metric: String
    let preset: String
    let chartType: String?
    let textureId: String?
    let textureMode: String?
    let lineWidth: Double?
    let colors: [String]?
    let stickers: [PRStickerItem]?
    let moodStickers: [String: String]?

    var resolvedColors: [Color] {
        if let colors, colors.count >= 2 {
            let parsed = colors.compactMap { Color(hex: $0) }
            if parsed.count >= 2 { return parsed }
        }
        if preset == "lava-v1" {
            return [Color(hex: "#FFD166")!, Color(hex: "#FF7518")!, Color(hex: "#BA2449")!]
        }
        return [Color(hex: "#B6A8FF")!, Color(hex: "#7761ED")!]
    }
}

struct PRCellSpec: Decodable {
    let id: String
    let span: Int?
    let split: String?
    let splitRatio: Int?
    let chart: PRChartSpec
    let miniChart: PRChartSpec?
}

struct PRBlockSpec: Decodable {
    let id: String
    let mode: String
    let cells: [PRCellSpec]
}

struct PRPanelSpec: Decodable {
    let blocks: [PRBlockSpec]?
}

struct PRCompareAttrs {
    let name: String?
    let priceUsd: String?
    let reserveInUsd: String?
    let volume24h: String?
    let trades24h: Int?
}

struct PRDeltaAnalysis {
    let pctChange: Double?
    let volMultiple: Double?
    let closedTimestamp: Int64
    let mood: String
}

struct PlotRelayEntry: TimelineEntry {
    let date: Date
    let panelId: String?
    let panelTitle: String
    let blocks: [PRBlockSpec]
    let ohlcvByPool: [String: [[Double]]]
    let compareByPool: [String: PRCompareAttrs]
    let imagesByKey: [String: UIImage]
    let defaultMoodStickers: [String: String]
    let fallbackSnapshot: UIImage?
    let hasLiveNetwork: Bool
    let isEnglish: Bool
}

enum PlotRelayDataLoader {
    static func placeholderEntry() -> PlotRelayEntry {
        PlotRelayEntry(
            date: Date(),
            panelId: nil,
            panelTitle: "PlotRelay",
            blocks: [],
            ohlcvByPool: [:],
            compareByPool: [:],
            imagesByKey: [:],
            defaultMoodStickers: [:],
            fallbackSnapshot: nil,
            hasLiveNetwork: false,
            isEnglish: Locale.current.language.languageCode?.identifier == "en"
        )
    }

    static func loadCurrentEntry() async -> PlotRelayEntry {
        let defaults = UserDefaults(suiteName: plotRelayAppGroupId)
        let panelId = defaults?.string(forKey: "panel_id")
        let panelTitle = defaults?.string(forKey: "panel_title") ?? "PlotRelay"
        var specRaw = defaults?.string(forKey: "panel_spec")
        let apiBaseRaw = defaults?.string(forKey: "panel_api_base")?.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        let savedLocale = defaults?.string(forKey: "panel_locale")
        let isEnglish = (savedLocale ?? Locale.current.language.languageCode?.identifier ?? "es") == "en"

        let fallbackSnapshot: UIImage? = {
            if let path = defaults?.string(forKey: "panel_image"), !path.isEmpty {
                return UIImage(contentsOfFile: path)
            }
            return nil
        }()

        // Optional spec refresh from backend
        if let apiBase = apiBaseRaw, let panelId, !panelId.isEmpty,
           let panelJson = await fetchJsonObject("\(apiBase)/dashboards/\(panelId)"),
           let freshSpec = panelJson["spec"],
           let specData = try? JSONSerialization.data(withJSONObject: freshSpec),
           let freshStr = String(data: specData, encoding: .utf8) {
            specRaw = freshStr
            defaults?.set(freshStr, forKey: "panel_spec")
        }

        var blocks: [PRBlockSpec] = []
        if let specRaw, let data = specRaw.data(using: .utf8),
           let decoded = try? JSONDecoder().decode(PRPanelSpec.self, from: data),
           let parsedBlocks = decoded.blocks {
            blocks = parsedBlocks
        }

        let charts = blocks.flatMap { block in
            block.cells.flatMap { cell in
                [cell.chart, cell.miniChart].compactMap { $0 }
            }
        }

        guard let apiBase = apiBaseRaw, !charts.isEmpty else {
            return PlotRelayEntry(
                date: Date(),
                panelId: panelId,
                panelTitle: panelTitle,
                blocks: blocks,
                ohlcvByPool: [:],
                compareByPool: [:],
                imagesByKey: [:],
                defaultMoodStickers: [:],
                fallbackSnapshot: fallbackSnapshot,
                hasLiveNetwork: false,
                isEnglish: isEnglish
            )
        }

        var ohlcvPools = Set<String>()
        var comparePools = Set<String>()
        var textureIds = Set<String>()
        var stickerIds = Set<String>()

        for chart in charts {
            if !chart.pool.isEmpty {
                switch chart.metric {
                case "base_token_price_usd", "volume_interval_usd":
                    ohlcvPools.insert(chart.pool)
                case "pool_delta_summary":
                    ohlcvPools.insert(chart.pool)
                    comparePools.insert(chart.pool)
                default:
                    comparePools.insert(chart.pool)
                }
            }
            if let tex = chart.textureId, !tex.isEmpty {
                textureIds.insert(tex)
            }
            if let moodMap = chart.moodStickers {
                for (_, val) in moodMap where !val.isEmpty {
                    stickerIds.insert(val)
                }
            }
            if let stickers = chart.stickers {
                for st in stickers where !st.assetId.isEmpty {
                    stickerIds.insert(st.assetId)
                }
            }
        }

        var ohlcvByPool: [String: [[Double]]] = [:]
        var compareByPool: [String: PRCompareAttrs] = [:]
        var anyNetworkSuccess = false

        await withTaskGroup(of: (String, [[Double]]?).self) { group in
            for pool in ohlcvPools {
                group.addTask {
                    guard let json = await fetchJsonObject("\(apiBase)/market/pools/\(pool)/ohlcv"),
                          let dataObj = json["data"] as? [String: Any],
                          let attrs = dataObj["attributes"] as? [String: Any],
                          let list = attrs["ohlcv_list"] as? [[Any]] else {
                        return (pool, nil)
                    }
                    // Store chronologically (oldest -> newest)
                    var rows: [[Double]] = []
                    for item in list.reversed() {
                        if item.count >= 6 {
                            let doubles = (0..<6).compactMap { (item[$0] as? NSNumber)?.doubleValue }
                            if doubles.count == 6 {
                                rows.append(doubles)
                            }
                        }
                    }
                    return (pool, rows.count >= 2 ? rows : nil)
                }
            }
            for await (pool, rows) in group {
                if let rows {
                    ohlcvByPool[pool] = rows
                    anyNetworkSuccess = true
                }
            }
        }

        if !comparePools.isEmpty {
            let addresses = comparePools.joined(separator: ",")
            if let json = await fetchJsonObject("\(apiBase)/market/compare?addresses=\(addresses)"),
               let dataArr = json["data"] as? [[String: Any]] {
                anyNetworkSuccess = true
                for (idx, item) in dataArr.enumerated() {
                    guard let attrs = item["attributes"] as? [String: Any] else { continue }
                    let addr = (attrs["address"] as? String) ?? ""
                    let volumeObj = attrs["volume_usd"] as? [String: Any]
                    let txObj = (attrs["transactions"] as? [String: Any])?["h24"] as? [String: Any]
                    let buys = (txObj?["buys"] as? NSNumber)?.intValue
                    let sells = (txObj?["sells"] as? NSNumber)?.intValue
                    let parsed = PRCompareAttrs(
                        name: attrs["name"] as? String,
                        priceUsd: attrs["base_token_price_usd"] as? String,
                        reserveInUsd: attrs["reserve_in_usd"] as? String,
                        volume24h: volumeObj?["h24"] as? String,
                        trades24h: (buys != nil && sells != nil) ? (buys! + sells!) : nil
                    )
                    if !addr.isEmpty {
                        compareByPool[addr] = parsed
                    }
                    if idx == 0 && comparePools.count == 1, let only = comparePools.first {
                        compareByPool[only] = parsed
                    }
                }
            }
        }

        // Demo fallback data if backend wasn't reachable so native SwiftUI blocks still fill the widget
        if !anyNetworkSuccess {
            let nowSec = Date().timeIntervalSince1970 - 3700
            for pool in ohlcvPools where ohlcvByPool[pool] == nil {
                let seed = pool.utf8.reduce(0) { $0 + Int($1) } % 7
                let baseVal = seed % 2 == 0 ? 184.2 : 0.0000314
                let step = baseVal * 0.018
                let latestDown = seed % 2 == 1
                var rows: [[Double]] = []
                for i in stride(from: 25, through: 0, by: -1) {
                    let wave = Double((i % 5) - 2) * step + Double(26 - i) * (step * 0.22)
                    let close = baseVal + wave
                    let open = i == 0 ? close * (latestDown ? 1.033 : 0.962) : close
                    let vol = i == 0 ? 28800.0 : Double(10000 + (i % 5) * 1000)
                    rows.append([nowSec - Double(i * 3600), open, close, close, close, vol])
                }
                ohlcvByPool[pool] = rows
            }
            for pool in comparePools where compareByPool[pool] == nil {
                let knownName: String = switch pool {
                case "58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2": "SOL / USDC"
                case "HVNwzt7Pxfu76KHCMQPTLuTCLTm6WnQ1esLv4eizseSv": "BONK / SOL"
                case "EYj9xKw6ZszwpyNibHY7JD5o3QgTVrSdcBp1fMJhrR9o": "JUP / SOL"
                case "EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKkirfPm5eyMx": "WIF / SOL"
                default: "SOL / USDC"
                }
                compareByPool[pool] = PRCompareAttrs(
                    name: knownName,
                    priceUsd: "186.42",
                    reserveInUsd: pool.contains("HVNw") ? "184000" : "48920410",
                    volume24h: "192450800",
                    trades24h: 12450
                )
            }
        }

        var defaultMoodStickers: [String: String] = [:]
        for chart in charts where chart.metric == "pool_delta_summary" {
            let analysis = analyzeDelta(ohlcvByPool[chart.pool])
            if let custom = chart.moodStickers?[analysis.mood], !custom.isEmpty {
                continue
            }
            let key = "\(chart.pool):\(analysis.mood)"
            if defaultMoodStickers[key] != nil { continue }
            let rawSeed = "\(chart.pool):\(analysis.closedTimestamp):\(analysis.mood)"
            let encodedSeed = rawSeed.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? rawSeed
            var chosenId = defaultStickerId(forMood: analysis.mood)
            if let resp = await fetchJsonObject("\(apiBase)/market/mood-sticker?mood=\(analysis.mood)&seed=\(encodedSeed)"),
               let id = resp["id"] as? String, !id.isEmpty {
                chosenId = id
            }
            defaultMoodStickers[key] = chosenId
            stickerIds.insert(chosenId)
        }

        var imagesByKey: [String: UIImage] = [:]
        if let cacheDir = sharedCacheDirectory() {
            await withTaskGroup(of: (String, UIImage?).self) { group in
                for id in textureIds {
                    group.addTask {
                        let img = await loadOrDownloadImage(
                            cacheDir: cacheDir,
                            fileName: "tex_\(id).png",
                            urlStr: "\(apiBase)/texture-assets/\(id).png"
                        )
                        return ("tex:\(id)", img)
                    }
                }
                for id in stickerIds {
                    group.addTask {
                        let img = await loadOrDownloadImage(
                            cacheDir: cacheDir,
                            fileName: "stk_\(id).png",
                            urlStr: "\(apiBase)/sticker-assets/\(id).png"
                        )
                        return ("stk:\(id)", img)
                    }
                }
                for await (key, img) in group {
                    if let img { imagesByKey[key] = img }
                }
            }
        }

        return PlotRelayEntry(
            date: Date(),
            panelId: panelId,
            panelTitle: panelTitle,
            blocks: blocks,
            ohlcvByPool: ohlcvByPool,
            compareByPool: compareByPool,
            imagesByKey: imagesByKey,
            defaultMoodStickers: defaultMoodStickers,
            fallbackSnapshot: fallbackSnapshot,
            hasLiveNetwork: anyNetworkSuccess,
            isEnglish: isEnglish
        )
    }

    static func analyzeDelta(_ ohlcv: [[Double]]?) -> PRDeltaAnalysis {
        let nowSec = Date().timeIntervalSince1970
        let closed: [[Double]]
        if let ohlcv, ohlcv.count >= 2,
           let lastRow = ohlcv.last,
           lastRow[0] > 1_000_000_000,
           (nowSec - lastRow[0]) < 3600 {
            closed = Array(ohlcv.dropLast())
        } else {
            closed = ohlcv ?? []
        }

        var pctChange: Double?
        var volMultiple: Double?
        var closedTs: Int64 = 0

        if let latest = closed.last {
            closedTs = Int64(latest[0])
            let open = latest[1]
            let close = latest[4]
            let lastVol = latest[5]
            if open > 0 {
                pctChange = ((close - open) / open) * 100.0
            }
            let history = closed.dropLast().suffix(24).map { $0[5] }.sorted()
            if history.count >= 6 {
                let mid = history.count / 2
                let median = history.count % 2 == 1 ? history[mid] : (history[mid - 1] + history[mid]) / 2.0
                if median > 0 {
                    volMultiple = lastVol / median
                }
            }
        }

        let pct = pctChange ?? 0.0
        let vol = volMultiple ?? 1.0
        let mood: String
        if pct >= 1.5 || (pct >= 0.3 && vol >= 1.5) {
            mood = "bullish"
        } else if pct <= -1.5 {
            mood = "bearish"
        } else {
            mood = "neutral"
        }
        return PRDeltaAnalysis(pctChange: pctChange, volMultiple: volMultiple, closedTimestamp: closedTs, mood: mood)
    }

    static func defaultStickerId(forMood mood: String) -> String {
        switch mood {
        case "bullish": return "rocket-v1"
        case "bearish": return "this-is-fine-v1"
        default: return "do-something-v1"
        }
    }

    private static func sharedCacheDirectory() -> URL? {
        guard let container = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: plotRelayAppGroupId) else {
            return nil
        }
        let dir = container.appendingPathComponent("plotrelay_widget_cache", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    private static func fetchJsonObject(_ urlString: String) async -> [String: Any]? {
        guard let url = URL(string: urlString) else { return nil }
        var req = URLRequest(url: url, timeoutInterval: 5)
        req.httpMethod = "GET"
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse,
              (200..<300).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return nil
        }
        return json
    }

    private static func loadOrDownloadImage(cacheDir: URL, fileName: String, urlStr: String) async -> UIImage? {
        let fileUrl = cacheDir.appendingPathComponent(fileName)
        if FileManager.default.fileExists(atPath: fileUrl.path),
           let data = try? Data(contentsOf: fileUrl),
           let img = UIImage(data: data) {
            return img
        }
        guard let url = URL(string: urlStr),
              let (data, resp) = try? await URLSession.shared.data(from: url),
              let http = resp as? HTTPURLResponse,
              (200..<300).contains(http.statusCode),
              let img = UIImage(data: data) else {
            return nil
        }
        try? data.write(to: fileUrl, options: .atomic)
        return img
    }
}

extension Color {
    init?(hex: String) {
        let cleaned = hex.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        guard cleaned.count == 6, let int = UInt64(cleaned, radix: 16) else { return nil }
        let r = Double((int >> 16) & 0xFF) / 255.0
        let g = Double((int >> 8) & 0xFF) / 255.0
        let b = Double(int & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: 1.0)
    }
}
