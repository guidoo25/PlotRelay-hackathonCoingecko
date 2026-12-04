import '../widgets/mosaic_editor.dart';
import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';
import '../../navigation/cubit/navbar_cubit.dart';
import '../widgets/ai_agent_draft_sheet.dart';

class PanelEditorScreen extends StatefulWidget {
  const PanelEditorScreen({
    super.key,
    required this.api,
    this.original,
    this.initialDraft,
    this.initialPool,
  });

  final PlotRelayApi api;
  final Json? original;
  final Json? initialDraft;
  final Json? initialPool;

  @override
  State<PanelEditorScreen> createState() => _PanelEditorScreenState();
}

class _PanelEditorScreenState extends State<PanelEditorScreen> {
  static const List<Json> _starterCharts = [
    <String, dynamic>{
      'pool': '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2',
      'metric': 'base_token_price_usd',
      'preset': 'lava-v1',
      'chartType': 'area',
    },
    <String, dynamic>{
      'pool': 'HVNwzt7Pxfu76KHCMQPTLuTCLTm6WnQ1esLv4eizseSv',
      'metric': 'volume_interval_usd',
      'preset': 'static-v1',
      'chartType': 'bars',
    },
    <String, dynamic>{
      'pool': 'EYj9xKw6ZszwpyNibHY7JD5o3QgTVrSdcBp1fMJhrR9o',
      'metric': 'pool_delta_summary',
      'preset': 'static-v1',
      'chartType': 'line',
    },
    <String, dynamic>{
      'pool': 'EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKkirfPm5eyMx',
      'metric': 'transactions.h24',
      'preset': 'lava-v1',
      'chartType': 'bars',
    },
  ];

  late final TextEditingController _title = TextEditingController(
    text:
        (widget.initialDraft?['title'] ??
                widget.original?['title'] ??
                (widget.initialPool?['name'] != null
                    ? '${widget.initialPool!['name']} · Qué cambió'
                    : null))
            as String?,
  );
  late final List<Json> _blocks = _initBlocks();

  List<Json> _initBlocks() {
    if (widget.initialPool?['address'] is String) {
      final addr = widget.initialPool!['address'] as String;
      return packCells([
        mosaicCell({
          'pool': addr,
          'metric': 'pool_delta_summary',
          'preset': 'lava-v1',
          'chartType': 'area',
        }),
        mosaicCell({
          'pool': addr,
          'metric': 'base_token_price_usd',
          'preset': 'static-v1',
          'chartType': 'area',
        }),
      ]);
    }
    final source = widget.initialDraft ?? widget.original;
    if (source != null) {
      final existing = layoutFor(source);
      if (existing.isNotEmpty) return existing;
    }
    return packCells([
      for (final c in _starterCharts) mosaicCell({...c}),
    ]);
  }

  void _setMosaicCount(int count) {
    final currentCharts = flattenLayout(_blocks);
    final nextCells = <Json>[];
    for (var i = 0; i < count; i++) {
      final chart = i < currentCharts.length
          ? {...currentCharts[i]}
          : {..._starterCharts[i % _starterCharts.length]};
      nextCells.add(mosaicCell(chart));
    }
    setState(() {
      _blocks
        ..clear()
        ..addAll(packCells(nextCells));
    });
  }
  List<Json> get _config => flattenLayout(_blocks);

  String? _draftId;
  bool _busy = false;
  bool _searching = false;
  List<Json> _results = [];

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      try {
        context.read<NavbarCubit>().setActionMode(
          title: widget.original == null ? 'Crear panel' : 'Reutilizar panel',
          icon: Icons.check_rounded,
          onAction: _publish,
          onBackTap: _exitEditor,
        );
      } catch (_) {}
    });
  }

  void _exitEditor([bool published = false]) {
    try {
      context.read<NavbarCubit>().resetToNormal();
    } catch (_) {}
    if (Navigator.of(context).canPop()) {
      Navigator.of(context).pop(published);
    } else {
      context.go('/home');
    }
  }

  @override
  void dispose() {
    _title.dispose();
    super.dispose();
  }

  Future<void> _askAgent() async {
    final draft = await showAgentDraftSheet(context);
    if (draft == null || !mounted) return;
    setState(() {
      _title.text = draft['title'] as String? ?? _title.text;
      _blocks
        ..clear()
        ..addAll(layoutFor(draft));
    });
  }

  Future<void> _search(String query) async {
    if (query.trim().isEmpty || _searching) return;
    setState(() => _searching = true);
    try {
      final data =
          await widget.api.request('market/search', query: {'q': query.trim()})
              as Json;
      if (mounted) {
        setState(() => _results = ((data['data'] as List?) ?? []).cast<Json>());
      }
    } catch (error) {
      if (mounted) showErrorSnack(context, error);
    } finally {
      if (mounted) setState(() => _searching = false);
    }
  }

  Future<void> _publish() async {
    if (_busy) return;
    if (_title.text.trim().isEmpty || _config.isEmpty) {
      showErrorSnack(
        context,
        StateError('Escribe un título y añade al menos un pool.'),
      );
      return;
    }
    if (!widget.api.isAuthenticated) {
      widget.api.activateDemoSession();
    }
    setState(() => _busy = true);
    final input = {
      'title': _title.text.trim(),
      'spec': {'charts': _config, 'blocks': _blocks},
    };
    try {
      if (_draftId == null) {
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
        _draftId = row['id'] as String;
      }
      await widget.api.request(
        'dashboards/$_draftId',
        method: 'PUT',
        body: input,
      );
      await widget.api.request('dashboards/$_draftId/publish', method: 'POST');
      if (mounted) _exitEditor(true);
    } catch (error) {
      if (mounted) showErrorSnack(context, error);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.lightBackground,
      appBar: AppBar(
        backgroundColor: Colors.white,
        title: Text(
          widget.original == null ? 'Crear panel' : 'Reutilizar panel',
        ),
        leading: IconButton(
          icon: const Icon(Icons.arrow_back_ios_new_rounded, size: 18),
          onPressed: () => _exitEditor(false),
        ),
        actions: [
          Padding(
            padding: const EdgeInsets.only(right: 12),
            child: TextButton.icon(
              onPressed: _busy ? null : _askAgent,
              icon: const Icon(
                Icons.auto_awesome_rounded,
                size: 16,
                color: AppColors.violet,
              ),
              label: Text(
                'Agente IA',
                style: GoogleFonts.manrope(
                  color: AppColors.violet,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ),
        ],
      ),
      body: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 680),
          child: ListView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 110),
            children: [
              // AI Agent Banner
              GestureDetector(
                onTap: _busy ? null : _askAgent,
                child: Container(
                  margin: const EdgeInsets.only(bottom: 14),
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: AppColors.violetSoft,
                    borderRadius: BorderRadius.circular(20),
                    border: Border.all(
                      color: AppColors.violet.withValues(alpha: 0.2),
                    ),
                  ),
                  child: Row(
                    children: [
                      const Icon(
                        Icons.auto_awesome_rounded,
                        color: AppColors.violet,
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          '¿No sabes por dónde empezar? Pídele al Agente un borrador editable.',
                          style: GoogleFonts.manrope(
                            fontSize: 12.5,
                            fontWeight: FontWeight.w700,
                            color: AppColors.violet700,
                          ),
                        ),
                      ),
                      const Icon(
                        Icons.chevron_right_rounded,
                        color: AppColors.violet700,
                      ),
                    ],
                  ),
                ),
              ),

              Container(
                padding: const EdgeInsets.all(20),
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(24),
                ),
                child: Column(
                  children: [
                    TextField(
                      controller: _title,
                      readOnly: _busy,
                      maxLength: 120,
                      decoration: const InputDecoration(
                        labelText: 'Título del panel',
                      ),
                    ),
                    const SizedBox(height: 10),
                    TextField(
                      maxLength: 100,
                      readOnly: _busy,
                      textInputAction: TextInputAction.search,
                      onSubmitted: _search,
                      decoration: const InputDecoration(
                        labelText:
                            'Buscar un pool de Solana (SOL, BONK, JUP...)',
                        prefixIcon: Icon(Icons.search),
                        counterText: '',
                      ),
                    ),
                    if (_searching) ...[
                      const SizedBox(height: 8),
                      const LinearProgressIndicator(),
                    ],
                    for (final pool in _results.take(6))
                      ListTile(
                        title: Text(
                          pool['attributes']?['name'] as String? ?? 'Pool',
                        ),
                        trailing: IconButton(
                          tooltip: 'Añadir pool',
                          icon: const Icon(
                            Icons.add_circle_outline_rounded,
                            color: AppColors.violet,
                          ),
                          onPressed: _busy || _config.length >= 12
                              ? null
                              : () => setState(() {
                                  final newCell = mosaicCell({
                                    'pool': pool['attributes']['address'],
                                    'metric': 'base_token_price_usd',
                                    'preset': 'lava-v1',
                                  });
                                  if (_blocks.isNotEmpty &&
                                      cells(_blocks.last).length < 4) {
                                    final previous = _blocks.removeLast();
                                    _blocks.addAll(
                                      packCells([...cells(previous), newCell]),
                                    );
                                  } else {
                                    _blocks.addAll(packCells([newCell]));
                                  }
                                  _results = [];
                                }),
                        ),
                      ),
                  ],
                ),
              ),
              const SizedBox(height: 16),
              // Quick Mosaic Size Selector (1, 2, 3, or 4 squares)
              Row(
                children: [
                  Text(
                    'Mosaico:',
                    style: GoogleFonts.manrope(
                      fontSize: 13,
                      fontWeight: FontWeight.w700,
                      color: AppColors.ink,
                    ),
                  ),
                  const SizedBox(width: 8),
                  for (final count in const [1, 2, 3, 4]) ...[
                    ChoiceChip(
                      label: Text('$count'),
                      selected: _blocks.length == 1 &&
                          cells(_blocks.first).length == count,
                      onSelected: _busy ? null : (_) => _setMosaicCount(count),
                    ),
                    const SizedBox(width: 6),
                  ],
                ],
              ),
              const SizedBox(height: 10),
              MosaicGrid(
                blocks: _blocks,
                api: widget.api,
                changed: _busy ? null : () => setState(() {}),
              ),
              FilledButton(
                onPressed: _busy ? null : _publish,
                style: FilledButton.styleFrom(
                  backgroundColor: AppColors.violet,
                  foregroundColor: Colors.white,
                  shape: const StadiumBorder(),
                ),
                child: Text(_busy ? 'Publicando…' : 'Publicar panel'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
