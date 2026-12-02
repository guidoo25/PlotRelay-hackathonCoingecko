import 'line_material.dart';
import 'dart:math' as math;
import 'package:flutter/material.dart';
import '../../../api.dart';

List<Json> panelCharts(Json panel) =>
    ((panel['spec'] as Json?)?['charts'] as List? ?? []).cast<Json>();

const metricNames = {
  'base_token_price_usd': 'Precio (USD)',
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
    if (widget.chart['metric'] == 'base_token_price_usd') {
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
    final colors = (widget.chart['colors'] as List?)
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
    final label = metricNames[metric] ?? 'Métrica del pool';
    final pool = widget.chart['pool'] as String? ?? '';
    final shortPool =
        pool.length > 10 ? '${pool.substring(0, 4)}…${pool.substring(pool.length - 4)}' : pool;

    return Container(
      decoration: BoxDecoration(
        color: const Color(0xFF161616),
        borderRadius: BorderRadius.circular(widget.borderRadius),
      ),
      padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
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
                final candles = (data['ohlcv_list'] as List? ?? [])
                    .reversed
                    .map((row) => (row as List)[4] as num)
                    .toList();
                if (candles.length >= 2) {
                  return Stack(
                    fit: StackFit.expand,
                    children: [
                      CustomPaint(painter: AreaPlot(candles, colors, texture: widget.chart['texture'] as String? ?? 'plain', width: (widget.chart['lineWidth'] as num?)?.toDouble() ?? 2.2)),
                      for (final item
                          in (widget.chart['stickers'] as List? ?? [])
                              .cast<Json>())
                        Align(
                          alignment: Alignment(
                            (item['x'] as num).toDouble() * 2 - 1,
                            (item['y'] as num).toDouble() * 2 - 1,
                          ),
                          child: IgnorePointer(
                            child: Text(
                              item['assetId'] == 'flame-v1' ? '🔥' : '🪐',
                              style: const TextStyle(fontSize: 18),
                            ),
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
                return Center(
                  child: Text(
                    value == null ? 'Sin datos para este pool' : '\$$value',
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

class AreaPlot extends CustomPainter {
  AreaPlot(this.values, this.colors, {this.texture = 'plain', this.width = 2.2});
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
      final y = size.height *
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
    paintLineMaterial(canvas, plot, colors, texture, width);
  }

  @override
  bool shouldRepaint(covariant AreaPlot oldDelegate) =>
      oldDelegate.values != values || oldDelegate.colors != colors || oldDelegate.texture != texture || oldDelegate.width != width;
}
