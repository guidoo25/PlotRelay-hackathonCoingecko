import 'dart:convert';
import 'dart:math' as math;
import 'package:flutter/material.dart';
import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import 'market_chart.dart';
import 'line_material.dart';

int _sequence = 0;
String _id() => 'm${DateTime.now().microsecondsSinceEpoch}-${_sequence++}';
List<Json> cells(Json block) => (block['cells'] as List).cast<Json>();

Json mosaicCell(Json chart) => {
  'id': _id(),
  'span': 1,
  'split': 'none',
  'chart': chart,
};

List<Json> packCells(List<Json> items) {
  final blocks = <Json>[];
  for (var i = 0; i < items.length;) {
    final left = items.length - i;
    final n = left >= 4
        ? 4
        : left == 3
        ? 3
        : left == 2
        ? 2
        : 1;
    final group = items.sublist(i, i + n);
    for (final c in group) {
      c['span'] = n == 1 ? 2 : 1;
    }
    blocks.add({
      'id': _id(),
      'mode': n == 4
          ? 'mosaic4'
          : n == 3
          ? 'bentoLeft3'
          : n == 2
          ? 'row2'
          : 'full1',
      'cells': group,
    });
    i += n;
  }
  return blocks;
}

List<Json> layoutFor(Json panel) {
  final blocks = panel['spec']?['blocks'];
  if (blocks is List && blocks.isNotEmpty) {
    return (jsonDecode(jsonEncode(blocks)) as List).cast<Json>();
  }
  return packCells(panelCharts(panel).map((c) => mosaicCell({...c})).toList());
}

List<Json> flattenLayout(List<Json> blocks) => [
  for (final b in blocks)
    for (final c in cells(b)) ...[
      c['chart'] as Json,
      if (c['miniChart'] != null) c['miniChart'] as Json,
    ],
];

typedef Slot = ({Json cell, String field});

class _LayoutVariant {
  const _LayoutVariant(this.mode, this.label, this.subtitle);
  final String mode;
  final String label;
  final String subtitle;
}

List<_LayoutVariant> _variantsForCount(int count) => switch (count) {
  1 => const [_LayoutVariant('full1', 'Ancho 100%', '1 bloque completo')],
  2 => const [
    _LayoutVariant('row2', '50 / 50', 'Dos columnas iguales'),
    _LayoutVariant('asymLeft2', '66 / 34', 'Izquierda destacada'),
    _LayoutVariant('asymRight2', '34 / 66', 'Derecha destacada'),
  ],
  3 => const [
    _LayoutVariant('bentoLeft3', 'Bento izquierda', '1 alta + 2 apiladas'),
    _LayoutVariant('bentoRight3', 'Bento derecha', '2 apiladas + 1 alta'),
    _LayoutVariant('row3', '3 columnas', '33% · 33% · 33%'),
    _LayoutVariant('heroTop3', 'Hero + 2', '1 ancha arriba + 2 abajo'),
  ],
  4 => const [
    _LayoutVariant('mosaic4', 'Mosaico 2×2', 'Cuadrícula clásica'),
    _LayoutVariant('bento4', 'Hero + 3', '1 ancha arriba + 3 abajo'),
  ],
  _ => const [],
};

class MosaicGrid extends StatelessWidget {
  const MosaicGrid({
    super.key,
    required this.blocks,
    required this.api,
    this.changed,
  });

  final List<Json> blocks;
  final PlotRelayApi api;
  final VoidCallback? changed;
  bool get editing => changed != null;

  Future<void> _pickBlockVariant(BuildContext context, Json block) async {
    final group = cells(block);
    final variants = _variantsForCount(group.length);
    if (variants.length <= 1) return;

    final chosen = await showModalBottomSheet<String>(
      context: context,
      backgroundColor: Colors.white,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
      ),
      builder: (ctx) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Distribución del bloque (${group.length} gráficas)',
                style: Theme.of(ctx).textTheme.titleMedium,
              ),
              const SizedBox(height: 14),
              Wrap(
                spacing: 10,
                runSpacing: 10,
                children: [
                  for (final v in variants)
                    _VariantPreviewTile(
                      variant: v,
                      selected: block['mode'] == v.mode,
                      onTap: () => Navigator.pop(ctx, v.mode),
                    ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
    if (chosen != null) {
      block['mode'] = chosen;
      changed?.call();
    }
  }

  Future<void> options(BuildContext context, Slot slot) async {
    final chart = slot.cell[slot.field] as Json;
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (ctx) => SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(20),
          child: StatefulBuilder(
            builder: (ctx, refresh) {
              void patch(Json values) {
                refresh(() => chart.addAll(values));
                changed!();
              }

              final currentSplit = slot.cell['split'] as String? ?? 'none';
              final currentRatio =
                  (slot.cell['splitRatio'] as num?)?.toInt() ?? 50;

              return Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text(
                    'Editar gráfica',
                    style: Theme.of(ctx).textTheme.titleLarge,
                  ),
                  DropdownButton<String>(
                    value: chart['metric'],
                    items: [
                      for (final e in metricNames.entries)
                        DropdownMenuItem(value: e.key, child: Text(e.value)),
                    ],
                    onChanged: (v) => patch({
                      'metric': v,
                      if (v == 'volume_interval_usd') 'chartType': 'bars',
                    }),
                  ),
                  LineMaterialEditor(chart: chart, onChange: patch),
                  TextButton.icon(
                    icon: const Icon(Icons.texture),
                    label: const Text('Texturas del catálogo'),
                    onPressed: () async {
                      final choice = await showDialog<Json>(
                        context: ctx,
                        builder: (_) => TexturePicker(api: api),
                      );
                      if (choice != null && ctx.mounted) {
                        patch({
                          'textureId': choice['id'],
                          'textureMode': choice['mode'],
                        });
                      }
                    },
                  ),
                  if (chart['textureId'] != null)
                    TextButton(
                      onPressed: () =>
                          patch({'textureId': null, 'textureMode': null}),
                      child: Text('Quitar ${chart['textureId']}'),
                    ),
                  TextButton.icon(
                    icon: const Icon(Icons.sticky_note_2_outlined),
                    label: const Text('Stickers / Memes'),
                    onPressed: () async {
                      final choice = await showDialog<Json>(
                        context: ctx,
                        builder: (_) => StickerPicker(api: api),
                      );
                      if (choice != null && ctx.mounted) {
                        final current = List<Json>.from(
                          (chart['stickers'] as List? ?? []).cast<Json>(),
                        );
                        if (current.length < 12) {
                          final slotIndex = current.length;
                          current.add({
                            'assetId': choice['id'],
                            'x': (0.78 - (slotIndex % 3) * 0.22).clamp(0.15, 0.88),
                            'y': (0.24 + (slotIndex ~/ 3) * 0.22).clamp(0.15, 0.85),
                          });
                          patch({'stickers': current});
                        }
                      }
                    },
                  ),
                  if ((chart['stickers'] as List? ?? []).isNotEmpty)
                    TextButton(
                      onPressed: () => patch({'stickers': <Json>[]}),
                      child: const Text('Quitar stickers'),
                    ),
                  if (slot.cell['miniChart'] == null &&
                      flattenLayout(blocks).length < 12)
                    for (final axis in ['vertical', 'horizontal'])
                      TextButton(
                        onPressed: () async {
                          final selection = await showDialog<Json>(
                            context: ctx,
                            builder: (_) => SimpleDialog(
                              title: const Text('Segunda gráfica'),
                              children: [
                                for (final c in flattenLayout(blocks))
                                  SimpleDialogOption(
                                    onPressed: () => Navigator.pop(ctx, {...c}),
                                    child: Text(
                                      '${metricNames[c['metric']]} · ${c['pool']}',
                                    ),
                                  ),
                              ],
                            ),
                          );
                          if (selection != null && ctx.mounted) {
                            slot.cell.addAll({
                              'miniChart': selection,
                              'split': axis,
                              'splitRatio': 50,
                            });
                            changed!();
                            Navigator.pop(ctx);
                          }
                        },
                        child: Text('Dividir 50/50 · $axis'),
                      ),
                  if (currentSplit != 'none') ...[
                    const SizedBox(height: 8),
                    Text(
                      'Proporción de la división',
                      style: Theme.of(ctx).textTheme.labelMedium,
                    ),
                    const SizedBox(height: 6),
                    Wrap(
                      spacing: 8,
                      children: [
                        for (final ratio in const [50, 65, 35])
                          ChoiceChip(
                            label: Text('$ratio / ${100 - ratio}'),
                            selected: currentRatio == ratio,
                            onSelected: (_) {
                              refresh(() => slot.cell['splitRatio'] = ratio);
                              changed!();
                            },
                          ),
                      ],
                    ),
                  ],
                  TextButton(
                    onPressed: () {
                      if (slot.cell['miniChart'] != null) {
                        if (slot.field == 'chart') {
                          slot.cell['chart'] = slot.cell['miniChart'];
                        }
                        slot.cell.remove('miniChart');
                        slot.cell.remove('splitRatio');
                        slot.cell['split'] = 'none';
                      } else {
                        final b = blocks.firstWhere(
                          (b) => cells(b).contains(slot.cell),
                        );
                        final index = blocks.indexOf(b);
                        final remaining = cells(
                          b,
                        ).where((c) => c != slot.cell).toList();
                        blocks.replaceRange(
                          index,
                          index + 1,
                          packCells(remaining),
                        );
                      }
                      changed!();
                      Navigator.pop(ctx);
                    },
                    child: const Text('Quitar gráfica'),
                  ),
                ],
              );
            },
          ),
        ),
      ),
    );
  }

  void _quickSplitCell(Json targetCell) {
    final currentChart = targetCell['chart'] as Json;
    targetCell.addAll({
      'miniChart': {
        ...currentChart,
        'metric': currentChart['metric'] == 'base_token_price_usd'
            ? 'volume_interval_usd'
            : 'base_token_price_usd',
      },
      'split': 'vertical',
      'splitRatio': 50,
    });
    changed!();
  }

  Widget tile(BuildContext context, Slot slot, {double chartHeight = 92}) {
    final chart = slot.cell[slot.field] as Json;
    final preview = LayoutBuilder(
      builder: (_, box) => FittedBox(
        fit: BoxFit.fill,
        child: SizedBox(
          width: math.max(180, box.maxWidth),
          child: MarketChart(
            key: ValueKey((
              chart['pool'],
              chart['metric'],
              chart['chartType'],
              chart['textureId'],
            )),
            api: api,
            chart: chart,
            height: chartHeight,
            borderRadius: 12,
          ),
        ),
      ),
    );
    if (!editing) return preview;
    return DragTarget<Slot>(
      onAcceptWithDetails: (details) {
        final from = details.data;
        final other = from.cell[from.field];
        from.cell[from.field] = slot.cell[slot.field];
        slot.cell[slot.field] = other;
        changed!();
      },
      builder: (ctx, candidate, _) => Stack(
        fit: StackFit.expand,
        children: [
          InkWell(
            onTap: () async {
              if (![
                'base_token_price_usd',
                'volume_interval_usd',
              ].contains(chart['metric'])) {
                await options(ctx, slot);
                return;
              }
              final type = await showDialog<String>(
                context: ctx,
                builder: (_) => const ChartTypeWheel(),
              );
              if (type != null) {
                chart['chartType'] = type;
                changed!();
              }
            },
            child: preview,
          ),
          if (candidate.isNotEmpty)
            IgnorePointer(
              child: DecoratedBox(
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: Colors.limeAccent, width: 3),
                ),
              ),
            ),
          Positioned(
            left: 0,
            bottom: 0,
            child: LongPressDraggable<Slot>(
              data: slot,
              feedback: const Material(
                child: Padding(
                  padding: EdgeInsets.all(12),
                  child: Icon(Icons.drag_indicator),
                ),
              ),
              child: const _Handle(
                icon: Icons.drag_indicator,
                label: 'Mover gráfica',
              ),
            ),
          ),
          Positioned(
            right: 0,
            bottom: 0,
            child: InkWell(
              onTap: () => options(ctx, slot),
              child: const _Handle(icon: Icons.tune, label: 'Editar gráfica'),
            ),
          ),
          if (slot.cell['miniChart'] == null &&
              flattenLayout(blocks).length < 12)
            Positioned(
              right: 0,
              top: 0,
              child: InkWell(
                onTap: () => _quickSplitCell(slot.cell),
                child: const _Handle(
                  icon: Icons.view_agenda_outlined,
                  label: 'Dividir en vertical',
                ),
              ),
            ),
        ],
      ),
    );
  }

  Widget cell(BuildContext ctx, Json c, {double chartHeight = 92}) {
    final first = tile(ctx, (
      cell: c,
      field: 'chart',
    ), chartHeight: chartHeight);
    if (c['miniChart'] == null) return first;
    final ratio = ((c['splitRatio'] as num?)?.toInt() ?? 50).clamp(25, 75);
    return Flex(
      direction: c['split'] == 'vertical' ? Axis.vertical : Axis.horizontal,
      spacing: 4,
      children: [
        Expanded(flex: ratio, child: first),
        Expanded(
          flex: 100 - ratio,
          child: tile(ctx, (
            cell: c,
            field: 'miniChart',
          ), chartHeight: chartHeight),
        ),
      ],
    );
  }

  Widget _buildBlockBody(BuildContext ctx, Json b) {
    final mode = b['mode'] as String? ?? 'mosaic4';
    final group = cells(b);

    double cellH(Json c, double base) =>
        c['split'] == 'vertical' ? base + 70 : base;

    if (mode == 'full1' || group.length == 1) {
      return SizedBox(
        width: double.infinity,
        height: cellH(group.first, 176),
        child: cell(ctx, group.first),
      );
    }

    if (mode == 'row2' || mode == 'asymLeft2' || mode == 'asymRight2') {
      final f0 = mode == 'asymLeft2' ? 2 : 1;
      final f1 = mode == 'asymRight2' ? 2 : 1;
      final h = math.max(cellH(group[0], 160), cellH(group[1], 160));
      return SizedBox(
        height: h,
        child: Row(
          spacing: 4,
          children: [
            Expanded(flex: f0, child: cell(ctx, group[0])),
            Expanded(flex: f1, child: cell(ctx, group[1])),
          ],
        ),
      );
    }

    if (mode == 'row3' && group.length == 3) {
      final h = group.map((c) => cellH(c, 148)).reduce(math.max);
      return SizedBox(
        height: h,
        child: Row(
          spacing: 4,
          children: [for (final c in group) Expanded(child: cell(ctx, c))],
        ),
      );
    }

    if ((mode == 'bentoLeft3' || mode == 'bentoRight3') && group.length == 3) {
      final tall = mode == 'bentoLeft3' ? group[0] : group[2];
      final stackA = mode == 'bentoLeft3' ? group[1] : group[0];
      final stackB = mode == 'bentoLeft3' ? group[2] : group[1];
      final totalH =
          (stackA['split'] == 'vertical' || stackB['split'] == 'vertical')
          ? 336.0
          : 264.0;
      final tallWidget = SizedBox(
        height: totalH,
        child: cell(ctx, tall, chartHeight: 150),
      );
      final stackedColumn = SizedBox(
        height: totalH,
        child: Column(
          spacing: 4,
          children: [
            Expanded(child: cell(ctx, stackA, chartHeight: 72)),
            Expanded(child: cell(ctx, stackB, chartHeight: 72)),
          ],
        ),
      );
      return Row(
        spacing: 4,
        children: mode == 'bentoLeft3'
            ? [Expanded(child: tallWidget), Expanded(child: stackedColumn)]
            : [Expanded(child: stackedColumn), Expanded(child: tallWidget)],
      );
    }

    if (mode == 'heroTop3' && group.length == 3) {
      return Column(
        spacing: 4,
        children: [
          SizedBox(
            width: double.infinity,
            height: cellH(group[0], 150),
            child: cell(ctx, group[0]),
          ),
          SizedBox(
            height: math.max(cellH(group[1], 136), cellH(group[2], 136)),
            child: Row(
              spacing: 4,
              children: [
                Expanded(child: cell(ctx, group[1])),
                Expanded(child: cell(ctx, group[2])),
              ],
            ),
          ),
        ],
      );
    }

    if (mode == 'bento4' && group.length == 4) {
      return Column(
        spacing: 4,
        children: [
          SizedBox(
            width: double.infinity,
            height: cellH(group[0], 150),
            child: cell(ctx, group[0]),
          ),
          SizedBox(
            height: group.skip(1).map((c) => cellH(c, 134)).reduce(math.max),
            child: Row(
              spacing: 4,
              children: [
                for (final c in group.skip(1)) Expanded(child: cell(ctx, c)),
              ],
            ),
          ),
        ],
      );
    }

    // Default mosaic4 (2x2 or mixed span)
    return LayoutBuilder(
      builder: (ctx, box) => Wrap(
        spacing: 4,
        runSpacing: 4,
        children: [
          for (final c in group)
            SizedBox(
              width: c['span'] == 2 ? box.maxWidth : (box.maxWidth - 4) / 2,
              height: c['split'] == 'vertical' ? 240 : 160,
              child: cell(ctx, c),
            ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) => Column(
    children: [
      for (final (idx, b) in blocks.indexed)
        Padding(
          key: ValueKey(b['id']),
          padding: const EdgeInsets.only(bottom: 10),
          child: Column(
            children: [
              if (editing)
                Wrap(
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    DragTarget<String>(
                      onAcceptWithDetails: (details) {
                        final source = blocks.indexWhere(
                          (block) => block['id'] == details.data,
                        );
                        if (source < 0 || source == idx) return;
                        blocks.insert(idx, blocks.removeAt(source));
                        changed!();
                      },
                      builder: (ctx, highlight, _) =>
                          LongPressDraggable<String>(
                            data: b['id'] as String,
                            feedback: const Material(
                              child: Padding(
                                padding: EdgeInsets.all(10),
                                child: Icon(Icons.grid_view),
                              ),
                            ),
                            child: Container(
                              color: highlight.isEmpty
                                  ? null
                                  : Colors.limeAccent,
                              padding: const EdgeInsets.all(12),
                              child: const Tooltip(
                                message: 'Mover bloque',
                                child: Icon(Icons.drag_handle),
                              ),
                            ),
                          ),
                    ),
                    IconButton(
                      tooltip: 'Subir bloque',
                      onPressed: idx == 0
                          ? null
                          : () {
                              blocks.insert(idx - 1, blocks.removeAt(idx));
                              changed!();
                            },
                      icon: const Icon(Icons.arrow_upward),
                    ),
                    IconButton(
                      tooltip: 'Bajar bloque',
                      onPressed: idx + 1 == blocks.length
                          ? null
                          : () {
                              blocks.insert(idx + 1, blocks.removeAt(idx));
                              changed!();
                            },
                      icon: const Icon(Icons.arrow_downward),
                    ),
                    if (_variantsForCount(cells(b).length).length > 1)
                      IconButton(
                        tooltip: 'Diseño del bloque',
                        onPressed: () => _pickBlockVariant(context, b),
                        icon: const Icon(Icons.dashboard_customize_outlined),
                      ),
                    if (cells(b).length > 1)
                      IconButton(
                        tooltip: 'Separar bloque',
                        onPressed: () {
                          final group = cells(b);
                          final half = group.length ~/ 2;
                          blocks.replaceRange(idx, idx + 1, [
                            ...packCells(group.take(half).toList()),
                            ...packCells(group.skip(half).toList()),
                          ]);
                          changed!();
                        },
                        icon: const Icon(Icons.content_cut),
                      ),
                    if (idx + 1 < blocks.length &&
                        cells(b).length + cells(blocks[idx + 1]).length <= 4)
                      IconButton(
                        tooltip: 'Unir con el siguiente',
                        onPressed: () {
                          blocks.replaceRange(
                            idx,
                            idx + 2,
                            packCells([...cells(b), ...cells(blocks[idx + 1])]),
                          );
                          changed!();
                        },
                        icon: const Icon(Icons.grid_view),
                      ),
                  ],
                ),
              _buildBlockBody(context, b),
            ],
          ),
        ),
    ],
  );
}

class _VariantPreviewTile extends StatelessWidget {
  const _VariantPreviewTile({
    required this.variant,
    required this.selected,
    required this.onTap,
  });

  final _LayoutVariant variant;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        width: 148,
        padding: const EdgeInsets.all(10),
        decoration: BoxDecoration(
          color: selected
              ? AppColors.violetSoft
              : AppColors.lightSurfaceVariant,
          borderRadius: BorderRadius.circular(14),
          border: Border.all(
            color: selected ? AppColors.violet : AppColors.lightBorder,
            width: selected ? 2 : 1,
          ),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            SizedBox(
              height: 44,
              child: _MiniSchematic(mode: variant.mode, active: selected),
            ),
            const SizedBox(height: 8),
            Text(
              variant.label,
              style: TextStyle(
                fontSize: 12.5,
                fontWeight: FontWeight.w700,
                color: selected ? AppColors.violet700 : AppColors.ink,
              ),
            ),
            Text(
              variant.subtitle,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: const TextStyle(
                fontSize: 10.5,
                color: AppColors.lightTextSecondary,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _MiniSchematic extends StatelessWidget {
  const _MiniSchematic({required this.mode, required this.active});
  final String mode;
  final bool active;

  Widget _box([int flex = 1]) => Expanded(
    flex: flex,
    child: Container(
      decoration: BoxDecoration(
        color: active ? AppColors.violet : Colors.grey.shade400,
        borderRadius: BorderRadius.circular(3),
      ),
    ),
  );

  @override
  Widget build(BuildContext context) {
    return switch (mode) {
      'asymLeft2' => Row(spacing: 3, children: [_box(2), _box(1)]),
      'asymRight2' => Row(spacing: 3, children: [_box(1), _box(2)]),
      'row2' => Row(spacing: 3, children: [_box(), _box()]),
      'row3' => Row(spacing: 3, children: [_box(), _box(), _box()]),
      'bentoLeft3' => Row(
        spacing: 3,
        children: [
          _box(),
          Expanded(child: Column(spacing: 3, children: [_box(), _box()])),
        ],
      ),
      'bentoRight3' => Row(
        spacing: 3,
        children: [
          Expanded(child: Column(spacing: 3, children: [_box(), _box()])),
          _box(),
        ],
      ),
      'heroTop3' => Column(
        spacing: 3,
        children: [
          _box(),
          Expanded(child: Row(spacing: 3, children: [_box(), _box()])),
        ],
      ),
      'bento4' => Column(
        spacing: 3,
        children: [
          _box(),
          Expanded(child: Row(spacing: 3, children: [_box(), _box(), _box()])),
        ],
      ),
      _ => Column(
        spacing: 3,
        children: [
          Expanded(child: Row(spacing: 3, children: [_box(), _box()])),
          Expanded(child: Row(spacing: 3, children: [_box(), _box()])),
        ],
      ),
    };
  }
}

class _Handle extends StatelessWidget {
  const _Handle({required this.icon, required this.label});
  final IconData icon;
  final String label;
  @override
  Widget build(BuildContext context) => Tooltip(
    message: label,
    triggerMode: TooltipTriggerMode.manual,
    child: ColoredBox(
      color: Colors.black87,
      child: Padding(
        padding: const EdgeInsets.all(5),
        child: Icon(icon, color: Colors.white, size: 18),
      ),
    ),
  );
}

class ChartTypeWheel extends StatelessWidget {
  const ChartTypeWheel({super.key});
  static const choices = [
    ('line', 'Línea', Icons.show_chart),
    ('area', 'Área', Icons.area_chart),
    ('bars', 'Barras', Icons.bar_chart),
  ];
  static Offset point(int i) => Offset(
    122 + 72 * math.cos(-math.pi / 2 + i * 2 * math.pi / 3),
    122 + 72 * math.sin(-math.pi / 2 + i * 2 * math.pi / 3),
  );
  @override
  Widget build(BuildContext context) => Dialog(
    shape: const CircleBorder(),
    child: SizedBox.square(
      dimension: 244,
      child: GestureDetector(
        onPanEnd: (d) {
          final pos = d.localPosition;
          for (var i = 0; i < choices.length; i++) {
            if ((pos - point(i)).distance < 42) {
              Navigator.pop(context, choices[i].$1);
              return;
            }
          }
        },
        child: Stack(
          children: [
            const Center(child: Icon(Icons.tune)),
            for (final (i, item) in choices.indexed)
              Positioned(
                left: point(i).dx - 39,
                top: point(i).dy - 32,
                width: 78,
                height: 64,
                child: TextButton(
                  style: TextButton.styleFrom(padding: EdgeInsets.zero),
                  onPressed: () => Navigator.pop(context, item.$1),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [Icon(item.$3), Text(item.$2)],
                  ),
                ),
              ),
          ],
        ),
      ),
    ),
  );
}

class TexturePicker extends StatefulWidget {
  const TexturePicker({super.key, required this.api});
  final PlotRelayApi api;
  @override
  State<TexturePicker> createState() => _TexturePickerState();
}

class _TexturePickerState extends State<TexturePicker> {
  late Future<List<Json>> items = widget.api.list('textures');
  @override
  Widget build(BuildContext context) => SimpleDialog(
    title: const Text('Textura'),
    children: [
      FutureBuilder(
        future: items,
        builder: (ctx, snap) {
          if (snap.hasError) {
            return TextButton(
              onPressed: () =>
                  setState(() => items = widget.api.list('textures')),
              child: const Text('Reintentar'),
            );
          }
          if (!snap.hasData) {
            return const Center(child: CircularProgressIndicator());
          }
          return Column(
            children: [
              for (final t in snap.data!)
                ListTile(
                  leading: Image.network(
                    '${widget.api.base}/${t['thumbnailUrl']}',
                    width: 40,
                    errorBuilder: (_, _, _) => const Icon(Icons.texture),
                  ),
                  title: Text(t['label']),
                  onTap: () => Navigator.pop(ctx, t),
                ),
            ],
          );
        },
      ),
    ],
  );
}

class StickerPicker extends StatefulWidget {
  const StickerPicker({super.key, required this.api});
  final PlotRelayApi api;
  @override
  State<StickerPicker> createState() => _StickerPickerState();
}

class _StickerPickerState extends State<StickerPicker> {
  late Future<List<Json>> items = widget.api.stickers();

  @override
  Widget build(BuildContext context) => SimpleDialog(
    title: const Text('Stickers y Memes'),
    children: [
      FutureBuilder<List<Json>>(
        future: items,
        builder: (ctx, snap) {
          if (snap.hasError) {
            return TextButton(
              onPressed: () => setState(() => items = widget.api.stickers()),
              child: const Text('Reintentar'),
            );
          }
          if (!snap.hasData) {
            return const Center(child: CircularProgressIndicator());
          }
          return Column(
            children: [
              for (final s in snap.data!)
                ListTile(
                  leading: Image.network(
                    '${widget.api.base}/${s['thumbnailUrl'] ?? 'sticker-assets/${s['id']}.png'}',
                    width: 36,
                    height: 36,
                    fit: BoxFit.contain,
                    errorBuilder: (_, _, _) => Text(
                      (s['glyph'] as String?) ?? '✨',
                      style: const TextStyle(fontSize: 22),
                    ),
                  ),
                  title: Text(s['label'] as String? ?? s['id'] as String),
                  subtitle: s['category'] != null
                      ? Text(s['category'] as String)
                      : null,
                  onTap: () => Navigator.pop(ctx, s),
                ),
            ],
          );
        },
      ),
    ],
  );
}
