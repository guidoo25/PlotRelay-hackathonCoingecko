import 'dart:math' as math;

import '../../../l10n/l10n.dart';

enum PoolMood { bullish, bearish, neutral }

class PoolDeltaSummary {
  const PoolDeltaSummary({
    required this.pairName,
    required this.priceChangePct,
    required this.volumeMultiple,
    required this.liquidityUsd,
    required this.lastClosePrice,
    required this.lastClosedTimestamp,
    required this.mood,
  });

  final String pairName;
  final double? priceChangePct;
  final double? volumeMultiple;
  final double? liquidityUsd;
  final double? lastClosePrice;
  final int? lastClosedTimestamp;
  final PoolMood mood;

  static const int minMedianHours = 6;

  String stickerSeed(String pool) =>
      '$pool:${lastClosedTimestamp ?? 0}:${mood.name}';

  String? formattedLiquidity([AppLocalizations? l10n]) =>
      formatCompactUsdValue(liquidityUsd, english: l10n?.localeName == 'en');

  String headlineSentence([AppLocalizations? l10n]) {
    final loc = l10n ?? AppLocalizationsEs();
    final isEn = loc.localeName == 'en';
    final pct = priceChangePct;
    if (pct == null) return loc.noRecentClosedHour;

    final rawPct = pct.abs().toStringAsFixed(1);
    final absStr = isEn ? rawPct : rawPct.replaceAll('.', ',');
    final pricePart = pct >= 0.1
        ? loc.priceUpPct(absStr)
        : pct <= -0.1
        ? loc.priceDownPct(absStr)
        : loc.priceFlat;

    final vol = volumeMultiple;
    if (vol == null) return pricePart;

    final rawVol = vol.toStringAsFixed(1);
    final volStr = isEn ? rawVol : rawVol.replaceAll('.', ',');
    if (vol >= 3.0) return loc.deltaWithTripleVol(pricePart, volStr);
    if (vol >= 2.0) return loc.deltaWithDoubleVol(pricePart);
    if (vol >= 1.3) return loc.deltaWithHighVol(pricePart, volStr);
    if (vol <= 0.6) return loc.deltaWithLowVol(pricePart, volStr);
    return loc.deltaWithNormalVol(pricePart);
  }

  String? liquiditySentence([AppLocalizations? l10n]) {
    final loc = l10n ?? AppLocalizationsEs();
    final text = formattedLiquidity(loc);
    return text == null ? null : loc.currentLiquidity(text);
  }

  static PoolDeltaSummary compute({
    required List<dynamic> ohlcvList,
    required Map<String, dynamic> compareAttrs,
    required String fallbackPoolLabel,
    DateTime? now,
  }) {
    final nowSec = (now ?? DateTime.now()).millisecondsSinceEpoch ~/ 1000;
    final parsed = <List<double>>[];
    for (final raw in ohlcvList) {
      if (raw is List && raw.length >= 6) {
        final ts = (raw[0] as num?)?.toDouble();
        final open = (raw[1] as num?)?.toDouble();
        final high = (raw[2] as num?)?.toDouble();
        final low = (raw[3] as num?)?.toDouble();
        final close = (raw[4] as num?)?.toDouble();
        final vol = (raw[5] as num?)?.toDouble();
        if (ts != null &&
            open != null &&
            high != null &&
            low != null &&
            close != null &&
            vol != null) {
          parsed.add([ts, open, high, low, close, vol]);
        }
      }
    }

    // CoinGecko returns newest candle first; skip the active forming hour if < 3600s old.
    var closed = parsed;
    if (parsed.length >= 2 &&
        parsed.first[0] > 1000000000 &&
        (nowSec - parsed.first[0]) < 3600) {
      closed = parsed.sublist(1);
    }

    double? priceChangePct;
    double? lastClosePrice;
    double? volumeMultiple;
    int? lastClosedTimestamp;

    if (closed.isNotEmpty) {
      final latest = closed.first;
      lastClosedTimestamp = latest[0].round();
      final open = latest[1];
      final close = latest[4];
      final lastVol = latest[5];
      lastClosePrice = close;
      if (open > 0) {
        priceChangePct = ((close - open) / open) * 100.0;
      }

      final history = closed.skip(1).take(24).map((c) => c[5]).toList();
      if (history.length >= minMedianHours) {
        history.sort();
        final mid = history.length ~/ 2;
        final median = history.length.isOdd
            ? history[mid]
            : (history[mid - 1] + history[mid]) / 2.0;
        if (median > 0) {
          volumeMultiple = lastVol / median;
        }
      }
    }

    final rawName = compareAttrs['name'] as String?;
    final pairName = _cleanPairName(rawName) ?? fallbackPoolLabel;
    final rawLiq = compareAttrs['reserve_in_usd'];
    final double? liquidityUsd = rawLiq is num
        ? rawLiq.toDouble()
        : rawLiq == null
        ? null
        : double.tryParse(rawLiq.toString().replaceAll(',', '').trim());

    final mood = classifyMood(
      priceChangePct: priceChangePct,
      volumeMultiple: volumeMultiple,
    );

    return PoolDeltaSummary(
      pairName: pairName,
      priceChangePct: priceChangePct,
      volumeMultiple: volumeMultiple,
      liquidityUsd: liquidityUsd,
      lastClosePrice: lastClosePrice,
      lastClosedTimestamp: lastClosedTimestamp,
      mood: mood,
    );
  }

  static PoolMood classifyMood({
    required double? priceChangePct,
    required double? volumeMultiple,
  }) {
    final pct = priceChangePct ?? 0.0;
    final vol = volumeMultiple ?? 1.0;
    if (pct >= 1.5 || (pct >= 0.3 && vol >= 1.5)) {
      return PoolMood.bullish;
    }
    if (pct <= -1.5) {
      return PoolMood.bearish;
    }
    return PoolMood.neutral;
  }

  static String? _cleanPairName(String? raw) {
    if (raw == null || raw.trim().isEmpty) return null;
    final trimmed = raw.trim();
    final paren = trimmed.indexOf('(');
    return (paren > 2 ? trimmed.substring(0, paren) : trimmed).trim();
  }

  static String? formatCompactUsdValue(double? v, {bool english = false}) {
    if (v == null) return null;
    if (v >= 1e9) return '\$${(v / 1e9).toStringAsFixed(2)} B';
    if (v >= 1e6) return '\$${(v / 1e6).toStringAsFixed(1)} M';
    if (v >= 1e3) {
      final k = (v / 1e3).round();
      return english ? '\$${k}K' : '\$$k mil';
    }
    return '\$${v.toStringAsFixed(math.max(0, v < 10 ? 2 : 0))}';
  }

  static String defaultStickerIdForMood(PoolMood mood) => switch (mood) {
    PoolMood.bullish => 'rocket-v1',
    PoolMood.bearish => 'this-is-fine-v1',
    PoolMood.neutral => 'do-something-v1',
  };

  static String? customStickerForMood(Map<String, dynamic> chart, PoolMood mood) {
    final map = chart['moodStickers'];
    if (map is Map) {
      final id = map[mood.name] as String?;
      if (id != null && id.isNotEmpty) return id;
    }
    return null;
  }
}
