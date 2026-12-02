import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';
import '../../navigation/cubit/navbar_cubit.dart';
import '../widgets/market_chart.dart';
import '../widgets/mosaic_editor.dart';

class PanelEditorScreen extends StatefulWidget {
  const PanelEditorScreen({
    super.key,
    required this.api,
    this.original,
    this.initialDraft,
  });

  final PlotRelayApi api;
  final Json? original;
  final Json? initialDraft;

  @override
  State<PanelEditorScreen> createState() => _PanelEditorScreenState();
}

class _ChatMessage {
  const _ChatMessage({
    required this.fromUser,
    required this.text,
    this.chartCount,
    this.layoutLabel,
  });

  final bool fromUser;
  final String text;
  final int? chartCount;
  final String? layoutLabel;
}

class _PanelEditorScreenState extends State<PanelEditorScreen> {
  late final TextEditingController _title = TextEditingController(
    text:
        (widget.initialDraft?['title'] ?? widget.original?['title']) as String?,
  );
  final TextEditingController _chatCtrl = TextEditingController();
  late final List<Json> _blocks = layoutFor(
    widget.initialDraft ?? widget.original ?? {},
  );
  List<Json> get _config => flattenLayout(_blocks);

  bool _chatMode = false;
  String? _draftId;
  bool _busy = false;
  bool _searching = false;
  List<Json> _results = [];

  final List<_ChatMessage> _messages = [
    const _ChatMessage(
      fromUser: false,
      text:
          'Dime qué tokens o métricas quieres analizar en Solana y armo el mosaico editable al instante.',
    ),
  ];

  static const _chatSuggestions = [
    'Mosaico 4 de SOL, BONK, JUP y WIF',
    'Bento 3 de SOL y BONK con estilo Lava',
    'Hero + 3 columnas con volumen y liquidez',
  ];

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _syncNavbar();
    });
  }

  void _syncNavbar() {
    try {
      context.read<NavbarCubit>().setActionMode(
        title: widget.original == null ? 'Crear panel' : 'Reutilizar panel',
        icon: Icons.check_rounded,
        onAction: _publish,
        onBackTap: _exitEditor,
        customWidget: _EditorModePill(
          chatMode: _chatMode,
          onChanged: (isChat) {
            if (!mounted) return;
            setState(() => _chatMode = isChat);
            _syncNavbar();
          },
        ),
      );
    } catch (_) {}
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
    _chatCtrl.dispose();
    super.dispose();
  }

  void _applyAgentPrompt(String raw) {
    final text = raw.trim();
    if (text.isEmpty) return;
    final lower = text.toLowerCase();

    final wantsVolume =
        lower.contains('volumen') ||
        lower.contains('24h') ||
        lower.contains('volume');
    final wantsLiquidity =
        lower.contains('liquidez') ||
        lower.contains('pool') ||
        lower.contains('tvl');
    final isIndigo =
        lower.contains('índigo') ||
        lower.contains('indigo') ||
        lower.contains('morado') ||
        lower.contains('violet');
    final preset = isIndigo ? 'static-v1' : 'lava-v1';
    final charts = <Json>[];

    if (lower.contains('sol') ||
        (!lower.contains('bonk') &&
            !lower.contains('jup') &&
            !lower.contains('wif'))) {
      charts.add({
        'pool': '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2',
        'metric': 'base_token_price_usd',
        'preset': preset,
      });
    }
    if (lower.contains('bonk')) {
      charts.add({
        'pool': 'HVNwzt7Pxfu76KHCMQPTLuTCLTm6WnQ1esLv4eizseSv',
        'metric': 'base_token_price_usd',
        'preset': preset,
        'stickers': [
          {'assetId': 'flame-v1', 'x': 0.8, 'y': 0.25},
        ],
      });
    }
    if (lower.contains('jup')) {
      charts.add({
        'pool': 'EYj9xKw6ZszwpyNibHY7JD5o3QgTVrSdcBp1fMJhrR9o',
        'metric': wantsVolume ? 'volume_interval_usd' : 'base_token_price_usd',
        if (wantsVolume) 'chartType': 'bars',
        'preset': preset,
      });
    }
    if (lower.contains('wif')) {
      charts.add({
        'pool': 'EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKkirfPm5eyMx',
        'metric': 'base_token_price_usd',
        'preset': 'static-v1',
      });
    }
    if (wantsLiquidity && charts.length < 4) {
      charts.add({
        'pool': charts.first['pool'],
        'metric': 'reserve_in_usd',
        'preset': 'static-v1',
      });
    } else if (wantsVolume &&
        charts.length < 4 &&
        !charts.any((c) => c['metric'] == 'volume_interval_usd')) {
      charts.add({
        'pool': charts.first['pool'],
        'metric': 'volume_interval_usd',
        'chartType': 'bars',
        'preset': preset,
      });
    }

    final generatedBlocks = packCells(
      charts.map((c) => mosaicCell(c)).toList(),
    );
    if (generatedBlocks.isNotEmpty &&
        cells(generatedBlocks.first).length == 4 &&
        lower.contains('hero')) {
      generatedBlocks.first['mode'] = 'bento4';
    } else if (generatedBlocks.isNotEmpty &&
        cells(generatedBlocks.first).length == 3 &&
        lower.contains('3 col')) {
      generatedBlocks.first['mode'] = 'row3';
    }

    final layoutName = generatedBlocks.isNotEmpty
        ? (generatedBlocks.first['mode'] as String? ?? 'mosaic4')
        : 'full1';

    setState(() {
      if (_title.text.trim().isEmpty) {
        _title.text = text.length > 60 ? text.substring(0, 60) : text;
      }
      _blocks
        ..clear()
        ..addAll(generatedBlocks);
      _messages.add(_ChatMessage(fromUser: true, text: text));
      _messages.add(
        _ChatMessage(
          fromUser: false,
          text:
              'Listo, generé ${charts.length} gráfica${charts.length == 1 ? '' : 's'} en formato $layoutName.',
          chartCount: charts.length,
          layoutLabel: layoutName,
        ),
      );
      _chatCtrl.clear();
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
            child: Center(
              child: Text(
                '${_config.length} gráf.',
                style: GoogleFonts.manrope(
                  fontSize: 12.5,
                  fontWeight: FontWeight.w700,
                  color: AppColors.violet,
                ),
              ),
            ),
          ),
        ],
      ),
      body: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 680),
          child: _chatMode ? _buildChatView() : _buildManualView(),
        ),
      ),
    );
  }

  Widget _buildManualView() {
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 112),
      children: [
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
                  labelText: 'Buscar un pool de Solana (SOL, BONK, JUP...)',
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
                  title: Text(pool['attributes']?['name'] as String? ?? 'Pool'),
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
        MosaicGrid(
          blocks: _blocks,
          api: widget.api,
          changed: _busy ? null : () => setState(() {}),
        ),
      ],
    );
  }

  Widget _buildChatView() {
    return Column(
      children: [
        Expanded(
          child: ListView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 12),
            children: [
              for (final msg in _messages)
                Align(
                  alignment: msg.fromUser
                      ? Alignment.centerRight
                      : Alignment.centerLeft,
                  child: Container(
                    margin: const EdgeInsets.only(bottom: 10),
                    padding: const EdgeInsets.all(14),
                    constraints: const BoxConstraints(maxWidth: 420),
                    decoration: BoxDecoration(
                      color: msg.fromUser ? AppColors.violet : Colors.white,
                      borderRadius: BorderRadius.circular(20),
                      border: msg.fromUser
                          ? null
                          : Border.all(color: AppColors.lightBorder),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          msg.text,
                          style: GoogleFonts.manrope(
                            fontSize: 13.5,
                            color: msg.fromUser ? Colors.white : AppColors.ink,
                            fontWeight: FontWeight.w500,
                          ),
                        ),
                        if (msg.chartCount != null) ...[
                          const SizedBox(height: 10),
                          OutlinedButton.icon(
                            onPressed: () {
                              setState(() => _chatMode = false);
                              _syncNavbar();
                            },
                            icon: const Icon(
                              Icons.grid_view_rounded,
                              size: 16,
                            ),
                            label: const Text('Ver en modo Manual'),
                          ),
                        ],
                      ],
                    ),
                  ),
                ),
              const SizedBox(height: 6),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final s in _chatSuggestions)
                    ActionChip(
                      backgroundColor: AppColors.violetSoft,
                      side: BorderSide.none,
                      label: Text(
                        s,
                        style: GoogleFonts.manrope(
                          fontSize: 11.5,
                          fontWeight: FontWeight.w600,
                          color: AppColors.violet700,
                        ),
                      ),
                      onPressed: () => _applyAgentPrompt(s),
                    ),
                ],
              ),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 98),
          child: Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _chatCtrl,
                  onSubmitted: _applyAgentPrompt,
                  decoration: InputDecoration(
                    hintText: 'Pide un panel al Agente IA...',
                    filled: true,
                    fillColor: Colors.white,
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(24),
                      borderSide: BorderSide(color: AppColors.lightBorder),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 8),
              IconButton.filled(
                style: IconButton.styleFrom(
                  backgroundColor: AppColors.violet,
                  foregroundColor: Colors.white,
                ),
                onPressed: () => _applyAgentPrompt(_chatCtrl.text),
                icon: const Icon(Icons.auto_awesome_rounded),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

/// Segmented pill rendered inside the mutated bottom navbar to switch between
/// Manual Mosaic Editor and AI Chat Draft mode.
class _EditorModePill extends StatelessWidget {
  const _EditorModePill({
    required this.chatMode,
    required this.onChanged,
  });

  final bool chatMode;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    return Container(
      height: 40,
      padding: const EdgeInsets.all(3),
      decoration: BoxDecoration(
        color: const Color(0xFFF0F2F6),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Row(
        children: [
          _segment(
            label: 'Manual',
            icon: Icons.grid_view_rounded,
            selected: !chatMode,
            onTap: () => onChanged(false),
          ),
          _segment(
            label: 'Chat IA',
            icon: Icons.auto_awesome_rounded,
            selected: chatMode,
            onTap: () => onChanged(true),
          ),
        ],
      ),
    );
  }

  Widget _segment({
    required String label,
    required IconData icon,
    required bool selected,
    required VoidCallback onTap,
  }) {
    return Expanded(
      child: GestureDetector(
        onTap: onTap,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 180),
          decoration: BoxDecoration(
            color: selected ? Colors.white : Colors.transparent,
            borderRadius: BorderRadius.circular(999),
            boxShadow: selected
                ? [
                    BoxShadow(
                      color: Colors.black.withValues(alpha: 0.06),
                      blurRadius: 6,
                      offset: const Offset(0, 2),
                    ),
                  ]
                : null,
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(
                icon,
                size: 14,
                color: selected ? AppColors.violet : AppColors.lightTextSecondary,
              ),
              const SizedBox(width: 5),
              Flexible(
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: GoogleFonts.manrope(
                    fontSize: 12,
                    fontWeight: selected ? FontWeight.w800 : FontWeight.w600,
                    color: selected ? AppColors.ink : AppColors.lightTextSecondary,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
