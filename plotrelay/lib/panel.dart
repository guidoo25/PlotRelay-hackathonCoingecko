import 'dart:math' as math;
import 'package:flutter/material.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'api.dart';
import 'social.dart';

List<Json> charts(Json panel) =>
    ((panel['spec'] as Json?)?['charts'] as List? ?? []).cast<Json>();

class PostCard extends StatelessWidget {
  const PostCard({
    super.key,
    required this.api,
    required this.post,
    required this.onChange,
    this.connect,
  });
  final PlotRelayApi api;
  final Json post;
  final VoidCallback onChange;
  final VoidCallback? connect;

  @override
  Widget build(BuildContext context) {
    final id = post['id'] as String;
    final author = post['author'] as Json?;
    final name = author?['name'] as String? ?? 'PlotRelay';
    final chart = charts(post).firstOrNull;
    Future<void> react(String kind, bool active) async {
      if (api.profile == null) {
        if (connect case final callback?) {
          callback();
        } else {
          showError(context, StateError('Entra desde Perfil para continuar.'));
        }
        return;
      }
      try {
        await api.request(
          'dashboards/$id/actions/$kind',
          method: active ? 'DELETE' : 'PUT',
        );
        onChange();
      } catch (error) {
        if (context.mounted) showError(context, error);
      }
    }

    void open() async {
      await Navigator.of(context).push(
        MaterialPageRoute(
          builder: (_) => PanelDetail(api: api, id: id),
        ),
      );
      if (context.mounted) onChange();
    }

    return Card(
      margin: EdgeInsets.zero,
      clipBehavior: Clip.antiAlias,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton.icon(
                onPressed: author?['id'] == null
                    ? null
                    : () => Navigator.of(context).push(
                        MaterialPageRoute(
                          builder: (_) => Scaffold(
                            appBar: AppBar(title: Text(name)),
                            body: ProfileView(
                              api: api,
                              id: author!['id'] as String,
                            ),
                          ),
                        ),
                      ),
                icon: const Icon(Icons.account_circle_outlined),
                label: Text(name),
              ),
            ),
            InkWell(
              onTap: open,
              borderRadius: BorderRadius.circular(12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text(
                    post['title'] as String,
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  if (chart != null) ...[
                    const SizedBox(height: 14),
                    MarketChart(api: api, chart: chart, height: 130),
                  ],
                ],
              ),
            ),
            const SizedBox(height: 8),
            Wrap(
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                TextButton.icon(
                  onPressed: () => react('like', post['liked'] == true),
                  icon: Icon(
                    post['liked'] == true
                        ? Icons.favorite
                        : Icons.favorite_border,
                  ),
                  label: Text(
                    '${post['likeCount'] ?? 0}',
                    semanticsLabel: '${post['likeCount'] ?? 0} Me gusta',
                  ),
                ),
                TextButton.icon(
                  onPressed: open,
                  icon: const Icon(Icons.chat_bubble_outline),
                  label: Text(
                    '${post['commentCount'] ?? 0}',
                    semanticsLabel: '${post['commentCount'] ?? 0} comentarios',
                  ),
                ),
                IconButton(
                  onPressed: () => react('save', post['saved'] == true),
                  tooltip: post['saved'] == true
                      ? 'Quitar de guardados'
                      : 'Guardar',
                  icon: Icon(
                    post['saved'] == true
                        ? Icons.bookmark
                        : Icons.bookmark_border,
                  ),
                ),
                IconButton(
                  onPressed: () async {
                    final origin = kIsWeb
                        ? Uri.base.origin
                        : const String.fromEnvironment('PLOTRELAY_WEB_URL');
                    if (origin.isEmpty) {
                      showError(
                        context,
                        StateError('Configura la URL pública de PlotRelay.'),
                      );
                      return;
                    }
                    await Clipboard.setData(
                      ClipboardData(text: '$origin/?panel=$id'),
                    );
                    if (context.mounted) {
                      ScaffoldMessenger.of(context).showSnackBar(
                        const SnackBar(content: Text('Enlace copiado')),
                      );
                    }
                  },
                  tooltip: 'Copiar enlace',
                  icon: const Icon(Icons.link),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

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
  });
  final PlotRelayApi api;
  final Json chart;
  final double height;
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
      return result['data']['attributes'] as Json;
    }
    final result =
        await widget.api.request('market/compare', query: {'addresses': pool})
            as Json;
    final rows = (result['data'] as List).cast<Json>();
    return rows.isEmpty ? {} : rows.first['attributes'] as Json;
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
    final metric = widget.chart['metric'] as String;
    final label = metricNames[metric] ?? 'Métrica del pool';
    return DecoratedBox(
      decoration: BoxDecoration(
        color: const Color(0xff111218),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(label, style: Theme.of(context).textTheme.labelLarge),
            SizedBox(
              height: widget.height,
              width: double.infinity,
              child: FutureBuilder(
                future: market,
                builder: (context, snap) {
                  if (snap.connectionState != ConnectionState.done) {
                    return const Center(child: CircularProgressIndicator());
                  }
                  if (snap.hasError) {
                    return Center(
                      child: TextButton(
                        onPressed: () => setState(() => market = load()),
                        child: const Text('Reintentar datos'),
                      ),
                    );
                  }
                  final data = snap.data ?? {};
                  final candles = (data['ohlcv_list'] as List? ?? []).reversed
                      .map((row) => (row as List)[4] as num)
                      .toList();
                  if (candles.length >= 2) {
                    return LayoutBuilder(
                      builder: (context, box) => Stack(
                        fit: StackFit.expand,
                        children: [
                          CustomPaint(painter: AreaPlot(candles, colors)),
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
                                ),
                              ),
                            ),
                          Align(
                            alignment: Alignment.topRight,
                            child: Text(
                              '${candles.last}',
                              style: TextStyle(color: colors.first),
                            ),
                          ),
                        ],
                      ),
                    );
                  }
                  final value = metric == 'volume_usd.h24'
                      ? ((data['volume_usd'] as Json?)?['h24'])
                      : data[metric];
                  return Center(
                    child: Text(
                      value == null ? 'Sin datos para este pool' : '\$$value',
                      style: Theme.of(
                        context,
                      ).textTheme.titleLarge?.copyWith(color: colors.first),
                    ),
                  );
                },
              ),
            ),
            const Text(
              'Datos de CoinGecko',
              style: TextStyle(fontSize: 11, color: Color(0xffb5b4c3)),
            ),
          ],
        ),
      ),
    );
  }
}

class AreaPlot extends CustomPainter {
  AreaPlot(this.values, this.colors);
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
    canvas.drawPath(
      plot,
      Paint()
        ..color = colors.first
        ..strokeWidth = 2
        ..style = PaintingStyle.stroke,
    );
  }

  @override
  bool shouldRepaint(covariant AreaPlot oldDelegate) =>
      oldDelegate.values != values || oldDelegate.colors != colors;
}

class PanelDetail extends StatefulWidget {
  const PanelDetail({super.key, required this.api, required this.id});
  final PlotRelayApi api;
  final String id;
  @override
  State<PanelDetail> createState() => _PanelDetailState();
}

class _PanelDetailState extends State<PanelDetail> {
  late Future<List<dynamic>> content = load();
  final comment = TextEditingController();
  bool posting = false;
  int offset = 0;
  String get path => 'dashboards/${widget.id}';
  Future<List<dynamic>> load() => Future.wait([
    widget.api.request(path),
    widget.api.list('$path/comments', {'offset': '$offset'}),
  ]);
  @override
  void dispose() {
    comment.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Panel')),
    body: Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 680),
        child: FutureBuilder(
          future: content,
          builder: (context, snap) {
            if (snap.connectionState != ConnectionState.done) {
              return const Center(child: CircularProgressIndicator());
            }
            if (snap.hasError) {
              return Center(
                child: TextButton(
                  onPressed: () => setState(() => content = load()),
                  child: const Text('Reintentar'),
                ),
              );
            }
            final data = snap.data![0] as Json;
            final comments = snap.data![1] as List<Json>;
            return ListView(
              padding: const EdgeInsets.all(20),
              children: [
                Text(
                  data['title'] as String,
                  style: Theme.of(context).textTheme.headlineMedium,
                ),
                const SizedBox(height: 16),
                for (final (i, chart) in charts(data).indexed)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 12),
                    child: MarketChart(
                      key: ValueKey((i, chart['pool'], chart['metric'])),
                      api: widget.api,
                      chart: chart,
                      height: 180,
                    ),
                  ),
                if (widget.api.profile != null)
                  Align(
                    alignment: Alignment.centerLeft,
                    child: OutlinedButton.icon(
                      onPressed: () => Navigator.of(context).push(
                        MaterialPageRoute(
                          builder: (_) =>
                              PanelEditor(api: widget.api, original: data),
                        ),
                      ),
                      icon: const Icon(Icons.fork_right),
                      label: const Text('Reutilizar'),
                    ),
                  ),
                const SizedBox(height: 20),
                Text(
                  'Comentarios',
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                if (widget.api.profile != null)
                  Padding(
                    padding: const EdgeInsets.symmetric(vertical: 12),
                    child: Row(
                      children: [
                        Expanded(
                          child: TextField(
                            controller: comment,
                            maxLength: 1500,
                            decoration: const InputDecoration(
                              labelText: 'Escribe un comentario',
                              counterText: '',
                            ),
                          ),
                        ),
                        IconButton(
                          tooltip: 'Publicar comentario',
                          onPressed: posting
                              ? null
                              : () async {
                                  final value = comment.text.trim();
                                  if (value.isEmpty) return;
                                  setState(() => posting = true);
                                  try {
                                    await widget.api.request(
                                      '$path/comments',
                                      method: 'POST',
                                      body: {'body': value},
                                    );
                                    if (mounted) {
                                      setState(() {
                                        comment.clear();
                                        offset = 0;
                                        content = load();
                                      });
                                    }
                                  } catch (e) {
                                    if (context.mounted) showError(context, e);
                                  } finally {
                                    if (mounted) {
                                      setState(() => posting = false);
                                    }
                                  }
                                },
                          icon: const Icon(Icons.send_outlined),
                        ),
                      ],
                    ),
                  ),
                if (comments.isEmpty)
                  const Padding(
                    padding: EdgeInsets.symmetric(vertical: 12),
                    child: Text('Todavía no hay comentarios.'),
                  ),
                for (final row in comments)
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    title: Text(row['name'] as String),
                    subtitle: Text(row['body'] as String),
                  ),
                if (offset > 0 || comments.length == 30)
                  Row(
                    children: [
                      TextButton(
                        onPressed: offset == 0
                            ? null
                            : () => setState(() {
                                offset -= 30;
                                content = load();
                              }),
                        child: const Text('Anterior'),
                      ),
                      TextButton(
                        onPressed: comments.length < 30
                            ? null
                            : () => setState(() {
                                offset += 30;
                                content = load();
                              }),
                        child: const Text('Siguiente'),
                      ),
                    ],
                  ),
              ],
            );
          },
        ),
      ),
    ),
  );
}

class PanelEditor extends StatefulWidget {
  const PanelEditor({super.key, required this.api, this.original});
  final PlotRelayApi api;
  final Json? original;
  @override
  State<PanelEditor> createState() => _PanelEditorState();
}

class _PanelEditorState extends State<PanelEditor> {
  late final title = TextEditingController(
    text: widget.original?['title'] as String?,
  );
  late final config = charts(
    widget.original ?? {},
  ).map((chart) => {...chart}).toList();
  String? draft;
  bool busy = false;
  bool searching = false;
  List<Json> results = [];
  @override
  void dispose() {
    title.dispose();
    super.dispose();
  }

  Future<void> search(String query) async {
    if (query.trim().isEmpty || searching) return;
    setState(() => searching = true);
    try {
      final data =
          await widget.api.request('market/search', query: {'q': query.trim()})
              as Json;
      if (mounted) {
        setState(() => results = (data['data'] as List).cast<Json>());
      }
    } catch (error) {
      if (mounted) showError(context, error);
    } finally {
      if (mounted) setState(() => searching = false);
    }
  }

  Future<void> publish() async {
    if (title.text.trim().isEmpty || config.isEmpty) {
      showError(
        context,
        StateError('Escribe un título y añade al menos un pool.'),
      );
      return;
    }
    setState(() => busy = true);
    final input = {
      'title': title.text.trim(),
      'spec': {'charts': config},
    };
    try {
      if (draft == null) {
        final row =
            (widget.original == null
                    ? await widget.api.request(
                        'dashboards',
                        method: 'POST',
                        body: input,
                      )
                    : await widget.api.request(
                        'dashboards/${widget.original!['id']}/remix',
                        method: 'POST',
                      ))
                as Json;
        draft = row['id'] as String;
      }
      await widget.api.request('dashboards/$draft', method: 'PUT', body: input);
      await widget.api.request('dashboards/$draft/publish', method: 'POST');
      if (mounted) Navigator.pop(context, true);
    } catch (error) {
      if (mounted) showError(context, error);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(widget.original == null ? 'Crear panel' : 'Reutilizar panel'),
    ),
    body: Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 680),
        child: ListView(
          padding: const EdgeInsets.all(20),
          children: [
            TextField(
              controller: title,
              readOnly: busy,
              maxLength: 120,
              decoration: const InputDecoration(labelText: 'Título'),
            ),
            TextField(
              maxLength: 100,
              readOnly: busy,
              textInputAction: TextInputAction.search,
              onSubmitted: search,
              decoration: const InputDecoration(
                labelText: 'Buscar un pool de Solana',
                prefixIcon: Icon(Icons.search),
                counterText: '',
              ),
            ),
            if (searching) const LinearProgressIndicator(),
            for (final pool in results.take(6))
              ListTile(
                title: Text(pool['attributes']['name'] as String),
                trailing: IconButton(
                  tooltip: 'Añadir pool',
                  icon: const Icon(Icons.add),
                  onPressed: busy || config.length >= 12
                      ? null
                      : () => setState(() {
                          config.add({
                            'pool': pool['attributes']['address'],
                            'metric': 'base_token_price_usd',
                            'preset': 'lava-v1',
                          });
                          results = [];
                        }),
                ),
              ),
            const SizedBox(height: 14),
            for (final (i, chart) in config.indexed)
              Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: Column(
                  children: [
                    MarketChart(
                      key: ValueKey((i, chart['pool'], chart['metric'])),
                      api: widget.api,
                      chart: chart,
                      height: 108,
                    ),
                    Wrap(
                      spacing: 8,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        DropdownButton<String>(
                          value: chart['metric'] as String,
                          items: [
                            for (final entry in metricNames.entries)
                              DropdownMenuItem(
                                value: entry.key,
                                child: Text(entry.value),
                              ),
                          ],
                          onChanged: busy
                              ? null
                              : (value) =>
                                    setState(() => chart['metric'] = value),
                        ),
                        DropdownButton<String>(
                          value: chart['preset'] as String,
                          items: const [
                            DropdownMenuItem(
                              value: 'lava-v1',
                              child: Text('Lava'),
                            ),
                            DropdownMenuItem(
                              value: 'static-v1',
                              child: Text('Índigo'),
                            ),
                          ],
                          onChanged: busy
                              ? null
                              : (value) => setState(() {
                                  chart['preset'] = value;
                                  chart.remove('colors');
                                }),
                        ),
                        IconButton(
                          onPressed: busy
                              ? null
                              : () => setState(() => config.removeAt(i)),
                          tooltip: 'Quitar gráfico',
                          icon: const Icon(Icons.close),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            FilledButton(
              onPressed: busy ? null : publish,
              child: Text(busy ? 'Publicando…' : 'Publicar panel'),
            ),
          ],
        ),
      ),
    ),
  );
}
