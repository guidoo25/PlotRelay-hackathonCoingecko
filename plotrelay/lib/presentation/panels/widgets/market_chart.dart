import 'dart:ui' as ui;
import 'line_material.dart';
import 'pool_delta_summary.dart';
import 'dart:math' as math;
import 'package:flutter/material.dart';
import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../../l10n/l10n.dart';

List<Json> panelCharts(Json panel) =>
    ((panel['spec'] as Json?)?['charts'] as List? ?? []).cast<Json>();

const metricNames = {
  'base_token_price_usd': 'Precio (USD)',
  'volume_interval_usd': 'Volumen por hora (USD)',
  'pool_delta_summary': 'Qué cambió en mi pool',
  'transactions.h24': 'Operaciones 24 h',
  'volume_usd.h24': 'Volumen 24 h (USD)',
  'reserve_in_usd': 'Liquidez del pool (USD)',
};

class MarketChart extends StatefulWidget {
  const MarketChart({
    super.key,
    required this.api,
    required this.chart,
    required this.height,
    this.borderRadius = 24,
  });

  final PlotRelayApi api;
  final Json chart;
  final double height;
  final double borderRadius;

  @override
  State<MarketChart> createState() => _MarketChartState();
}

class _MarketChartState extends State<MarketChart> {
  late Future<Json> market = load();

  Future<Json> load() async {
    final pool = widget.chart['pool'] as String;
    final metric = widget.chart['metric'] as String?;
    if (metric == 'pool_delta_summary') {
      final results = await Future.wait<dynamic>([
        widget.api.request('market/pools/$pool/ohlcv'),
        widget.api.request('market/compare', query: {'addresses': pool}),
      ]);
      final ohlcv =
          (results[0]?['data']?['attributes']?['ohlcv_list'] as List?) ??
          const [];
      final rows = ((results[1]?['data'] as List?) ?? const []).cast<Json>();
      final compareAttrs = rows.isEmpty
          ? <String, dynamic>{}
          : ((rows.first['attributes'] as Json?) ?? <String, dynamic>{});
      final shortPool = pool.length > 10
          ? '${pool.substring(0, 4)}…${pool.substring(pool.length - 4)}'
          : pool;
      final summary = PoolDeltaSummary.compute(
        ohlcvList: ohlcv,
        compareAttrs: compareAttrs,
        fallbackPoolLabel: shortPool,
      );
      final customStickerId = PoolDeltaSummary.customStickerForMood(
        widget.chart,
        summary.mood,
      );
      String moodStickerId =
          customStickerId ??
          PoolDeltaSummary.defaultStickerIdForMood(summary.mood);
      if (customStickerId == null) {
        try {
          final moodResp = await widget.api.request(
            'market/mood-sticker',
            query: {
              'mood': summary.mood.name,
              'seed': summary.stickerSeed(pool),
            },
          );
          if (moodResp is Map && moodResp['id'] is String) {
            moodStickerId = moodResp['id'] as String;
          }
        } catch (_) {}
      }
      return {
        '_deltaSummary': summary,
        '_moodStickerId': moodStickerId,
      };
    }
    if (['volume_interval_usd', 'base_token_price_usd'].contains(metric)) {
      final result =
          await widget.api.request('market/pools/$pool/ohlcv') as Json;
      return (result['data']?['attributes'] as Json?) ?? {};
    }
    final result =
        await widget.api.request('market/compare', query: {'addresses': pool})
            as Json;
    final rows = ((result['data'] as List?) ?? []).cast<Json>();
    return rows.isEmpty ? {} : ((rows.first['attributes'] as Json?) ?? {});
  }

  @override
  Widget build(BuildContext context) {
    final preset = widget.chart['preset'] == 'lava-v1';
    final colors =
        (widget.chart['colors'] as List?)
            ?.map(
              (hex) => Color(
                int.parse('ff${(hex as String).substring(1)}', radix: 16),
              ),
            )
            .toList() ??
        (preset
            ? const [Color(0xffffd166), Color(0xffff7518), Color(0xffba2449)]
            : const [Color(0xffb6a8ff), Color(0xff7761ed)]);
    final metric = widget.chart['metric'] as String? ?? 'base_token_price_usd';
    final l10n = context.l10n;
    final label = metric == 'pool_delta_summary'
        ? l10n.metricPoolDelta
        : (metricNames[metric] ?? 'Métrica del pool');
    final pool = widget.chart['pool'] as String? ?? '';
    final shortPool = pool.length > 10
        ? '${pool.substring(0, 4)}…${pool.substring(pool.length - 4)}'
        : pool;

    return Container(
      decoration: BoxDecoration(
        color: const Color(0xFF161616),
        borderRadius: BorderRadius.circular(widget.borderRadius),
      ),
      padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Wrap(
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 4,
                ),
                decoration: BoxDecoration(
                  color: Colors.white.withValues(alpha: 0.1),
                  borderRadius: BorderRadius.circular(20),
                ),
                child: Text(
                  label,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 11,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
              const SizedBox(width: 8),
              if (shortPool.isNotEmpty)
                Text(
                  shortPool,
                  style: TextStyle(
                    color: Colors.white.withValues(alpha: 0.55),
                    fontSize: 11,
                    fontWeight: FontWeight.w500,
                  ),
                ),
            ],
          ),
          const SizedBox(height: 10),
          SizedBox(
            height: widget.height,
            width: double.infinity,
            child: FutureBuilder<Json>(
              future: market,
              builder: (context, snap) {
                if (snap.connectionState != ConnectionState.done) {
                  return const Center(
                    child: CircularProgressIndicator(
                      strokeWidth: 2,
                      color: Colors.white70,
                    ),
                  );
                }
                if (snap.hasError) {
                  return Center(
                    child: TextButton.icon(
                      onPressed: () => setState(() => market = load()),
                      icon: const Icon(
                        Icons.refresh_rounded,
                        color: Colors.white70,
                        size: 18,
                      ),
                      label: const Text(
                        'Reintentar datos',
                        style: TextStyle(color: Colors.white70),
                      ),
                    ),
                  );
                }
                final data = snap.data ?? {};
                final deltaSummary = data['_deltaSummary'];
                if (metric == 'pool_delta_summary' &&
                    deltaSummary is PoolDeltaSummary) {
                  return _PoolDeltaBody(
                    api: widget.api,
                    chart: widget.chart,
                    summary: deltaSummary,
                    moodStickerId:
                        data['_moodStickerId'] as String? ??
                        PoolDeltaSummary.defaultStickerIdForMood(
                          deltaSummary.mood,
                        ),
                    accent: colors.first,
                  );
                }
                final candles = (data['ohlcv_list'] as List? ?? []).reversed
                    .map(
                      (row) =>
                          (row as List)[metric == 'volume_interval_usd' ? 5 : 4]
                              as num,
                    )
                    .toList();
                if (candles.length >= 2) {
                  return Stack(
                    fit: StackFit.expand,
                    children: [
                      _TextureCanvas(
                        url: widget.chart['textureId'] == null
                            ? null
                            : '${widget.api.base}/texture-assets/${widget.chart['textureId']}.png',
                        painter: (image) => AreaPlot(
                          candles,
                          colors,
                          image: image,
                          mode: widget.chart['textureMode'] ?? 'tile',
                          type: widget.chart['chartType'] ?? 'area',
                          texture: widget.chart['texture'] ?? 'plain',
                          width:
                              (widget.chart['lineWidth'] as num?)?.toDouble() ??
                              2.2,
                        ),
                      ),
                      for (final item
                          in (widget.chart['stickers'] as List? ?? [])
                              .cast<Json>())
                        Align(
                          alignment: Alignment(
                            (item['x'] as num).toDouble() * 2 - 1,
                            (item['y'] as num).toDouble() * 2 - 1,
                          ),
                          child: IgnorePointer(
                            child: _StickerOverlay(api: widget.api, item: item),
                          ),
                        ),
                      Align(
                        alignment: Alignment.topRight,
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 8,
                            vertical: 4,
                          ),
                          decoration: BoxDecoration(
                            color: Colors.black.withValues(alpha: 0.45),
                            borderRadius: BorderRadius.circular(12),
                          ),
                          child: Text(
                            '\$${candles.last}',
                            style: TextStyle(
                              color: colors.first,
                              fontWeight: FontWeight.w700,
                              fontSize: 12,
                            ),
                          ),
                        ),
                      ),
                    ],
                  );
                }
                final value = metric == 'volume_usd.h24'
                    ? ((data['volume_usd'] as Json?)?['h24'])
                    : data[metric];
                final trades = data['transactions']?['h24'];
                final count =
                    trades is Map &&
                        trades['buys'] is num &&
                        trades['sells'] is num
                    ? trades['buys'] + trades['sells']
                    : null;
                final display = metric == 'transactions.h24'
                    ? count?.toString()
                    : (value == null ? null : '\$$value');
                return Center(
                  child: Text(
                    display ?? 'Sin datos para este pool',
                    style: Theme.of(context).textTheme.titleLarge?.copyWith(
                      color: colors.first,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                );
              },
            ),
          ),
          const SizedBox(height: 6),
          Text(
            'Datos de CoinGecko',
            style: TextStyle(
              fontSize: 10.5,
              color: Colors.white.withValues(alpha: 0.48),
            ),
          ),
        ],
      ),
    );
  }
}

class _StickerOverlay extends StatelessWidget {
  const _StickerOverlay({required this.api, required this.item});

  final PlotRelayApi api;
  final Json item;

  String get _fallbackGlyph {
    if (item['glyph'] is String && (item['glyph'] as String).isNotEmpty) {
      return item['glyph'] as String;
    }
    return switch (item['assetId']) {
      'flame-v1' => '🔥',
      'cobweb-v1' => '🕸️',
      'rocket-v1' => '🚀',
      'this-is-fine-v1' => '🐶',
      'stonks-v1' => '📈',
      'chart-up-v1' => '📈',
      'chart-down-v1' => '📉',
      'wall-street-bull-v1' => '🐂',
      'diamond-v1' => '💎',
      'do-something-v1' => '👀',
      _ => '🪐',
    };
  }

  @override
  Widget build(BuildContext context) {
    final assetId = item['assetId'] as String? ?? 'orbit-v1';
    final assetUrl =
        item['assetUrl'] as String? ?? 'sticker-assets/$assetId.png';
    return Image.network(
      '${api.base}/$assetUrl',
      width: 34,
      height: 34,
      fit: BoxFit.contain,
      errorBuilder: (_, _, _) =>
          Text(_fallbackGlyph, style: const TextStyle(fontSize: 20)),
    );
  }
}

class _PoolDeltaBody extends StatelessWidget {
  const _PoolDeltaBody({
    required this.api,
    required this.chart,
    required this.summary,
    required this.moodStickerId,
    required this.accent,
  });

  final PlotRelayApi api;
  final Json chart;
  final PoolDeltaSummary summary;
  final String moodStickerId;
  final Color accent;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final pct = summary.priceChangePct;
    final pctColor = pct == null
        ? Colors.white70
        : pct >= 0.5
        ? AppColors.electricLime
        : pct <= -0.5
        ? AppColors.dustyRose
        : Colors.white;
    final liqLine = summary.liquiditySentence(l10n);

    return Stack(
      children: [
        Row(
          crossAxisAlignment: CrossAxisAlignment.center,
          children: [
            Expanded(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    l10n.poolLastClosedHour(summary.pairName),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: Colors.white.withValues(alpha: 0.68),
                      fontSize: 11,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Flexible(
                    child: Text(
                      summary.headlineSentence(l10n),
                      maxLines: 3,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: pctColor,
                        fontSize: 12.5,
                        height: 1.24,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  if (liqLine != null) ...[
                    const SizedBox(height: 4),
                    Text(
                      liqLine,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: Colors.white.withValues(alpha: 0.86),
                        fontSize: 11.5,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ],
              ),
            ),
            const SizedBox(width: 8),
            Container(
              width: 44,
              height: 44,
              padding: const EdgeInsets.all(5),
              decoration: BoxDecoration(
                color: Colors.white.withValues(alpha: 0.08),
                borderRadius: BorderRadius.circular(14),
                border: Border.all(
                  color: Colors.white.withValues(alpha: 0.14),
                ),
              ),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(10),
                child: _StickerOverlay(
                  api: api,
                  item: {'assetId': moodStickerId},
                ),
              ),
            ),
          ],
        ),
        for (final item in (chart['stickers'] as List? ?? []).cast<Json>())
          Align(
            alignment: Alignment(
              (item['x'] as num).toDouble() * 2 - 1,
              (item['y'] as num).toDouble() * 2 - 1,
            ),
            child: IgnorePointer(
              child: _StickerOverlay(api: api, item: item),
            ),
          ),
      ],
    );
  }
}

class _TextureCanvas extends StatefulWidget {
  const _TextureCanvas({required this.url, required this.painter});
  final String? url;
  final AreaPlot Function(ui.Image?) painter;
  @override
  State<_TextureCanvas> createState() => _TextureCanvasState();
}

class _TextureCanvasState extends State<_TextureCanvas> {
  ImageStream? stream;
  ImageInfo? image;
  late final listener = ImageStreamListener((info, sync) {
    if (!mounted) {
      info.dispose();
      return;
    }
    setState(() {
      image?.dispose();
      image = info;
    });
  }, onError: (Object _, StackTrace? _) {});
  void load() {
    stream?.removeListener(listener);
    image?.dispose();
    image = null;
    final url = widget.url;
    stream = url == null
        ? null
        : NetworkImage(url).resolve(ImageConfiguration.empty);
    stream?.addListener(listener);
  }

  @override
  void initState() {
    super.initState();
    load();
  }

  @override
  void didUpdateWidget(covariant _TextureCanvas old) {
    super.didUpdateWidget(old);
    if (old.url != widget.url) load();
  }

  @override
  void dispose() {
    stream?.removeListener(listener);
    image?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) =>
      CustomPaint(painter: widget.painter(image?.image));
}

class AreaPlot extends CustomPainter {
  AreaPlot(
    this.values,
    this.colors, {
    this.image,
    this.mode = 'tile',
    this.type = 'area',
    this.texture = 'plain',
    this.width = 2.2,
  });
  final ui.Image? image;
  final String mode, type;
  final String texture;
  final double width;
  final List<num> values;
  final List<Color> colors;

  @override
  void paint(Canvas canvas, Size size) {
    final low = values.reduce(math.min);
    final range = values.reduce(math.max) - low;
    final plot = Path();
    for (var i = 0; i < values.length; i++) {
      final x = size.width * i / (values.length - 1);
      final y =
          size.height *
          (range == 0 ? .5 : .82 - .62 * (values[i] - low) / range);
      if (i == 0) {
        plot.moveTo(x, y);
      } else {
        plot.lineTo(x, y);
      }
    }
    final fill = Path.from(plot)
      ..lineTo(size.width, size.height)
      ..lineTo(0, size.height)
      ..close();
    final bitmap = image;
    final material = Paint()..color = colors.first;
    if (bitmap != null) {
      material.colorFilter = ColorFilter.mode(colors.first, BlendMode.modulate);
      material.shader = ui.ImageShader(
        bitmap,
        TileMode.repeated,
        TileMode.repeated,
        Matrix4.diagonal3Values(.35, .35, 1).storage,
      );
    }
    if (type == 'bars') {
      final high = values.reduce(math.max);
      final step = size.width / values.length;
      for (final (i, v) in values.indexed) {
        final h = high <= 0 ? 0.0 : (v / high).clamp(0, 1) * size.height;
        final rect = Rect.fromLTWH(i * step, size.height - h, step * .8, h);
        canvas.drawRect(rect, Paint()..color = colors.first);
        if (bitmap != null) canvas.drawRect(rect, material);
      }
      return;
    }
    if (type == 'area') {
      canvas.drawPath(
        fill,
        Paint()
          ..shader = LinearGradient(
            begin: Alignment.topCenter,
            end: Alignment.bottomCenter,
            colors: [
              for (final color in colors) color.withValues(alpha: .38),
              colors.last.withValues(alpha: .06),
            ],
          ).createShader(Offset.zero & size),
      );
    }
    if (bitmap != null && mode == 'tile') {
      if (type == 'area') canvas.drawPath(fill, material);
      canvas.drawPath(
        plot,
        material
          ..style = PaintingStyle.stroke
          ..strokeWidth = math.max(4, width)
          ..strokeJoin = StrokeJoin.round,
      );
      return;
    }
    paintLineMaterial(canvas, plot, colors, texture, width);
    if (bitmap != null && mode == 'stamp') {
      final extent = width * 2 + 8;
      for (final metric in plot.computeMetrics()) {
        for (var d = extent / 2; d < metric.length; d += extent) {
          final t = metric.getTangentForOffset(d)!;
          canvas.save();
          canvas.translate(t.position.dx, t.position.dy);
          canvas.rotate(t.angle);
          canvas.drawImageRect(
            bitmap,
            Rect.fromLTWH(
              0,
              0,
              bitmap.width.toDouble(),
              bitmap.height.toDouble(),
            ),
            Rect.fromCenter(center: Offset.zero, width: extent, height: extent),
            Paint()
              ..colorFilter = ColorFilter.mode(
                colors.first,
                BlendMode.modulate,
              ),
          );
          canvas.restore();
        }
      }
    }
  }

  @override
  bool shouldRepaint(covariant AreaPlot oldDelegate) =>
      oldDelegate.values != values ||
      oldDelegate.colors != colors ||
      oldDelegate.texture != texture ||
      oldDelegate.width != width ||
      oldDelegate.image != image ||
      oldDelegate.type != type ||
      oldDelegate.mode != mode;
}
