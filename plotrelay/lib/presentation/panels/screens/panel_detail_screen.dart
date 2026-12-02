import '../widgets/mosaic_editor.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';

import '../../../api.dart';
import '../../../core/services/home_screen_pin_service.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';
import '../../home/widgets/comments_bottom_sheet.dart';
import '../../navigation/cubit/navbar_cubit.dart';
import '../widgets/market_chart.dart';
import 'panel_editor_screen.dart';

class PanelDetailScreen extends StatefulWidget {
  const PanelDetailScreen({super.key, required this.api, required this.id});

  final PlotRelayApi api;
  final String id;

  @override
  State<PanelDetailScreen> createState() => _PanelDetailScreenState();
}

class _PanelDetailScreenState extends State<PanelDetailScreen> {
  final GlobalKey _boardBoundaryKey = GlobalKey();
  late Future<List<dynamic>> _contentFuture = _load();
  final TextEditingController _commentCtrl = TextEditingController();
  bool _posting = false;
  bool _pinning = false;
  int _offset = 0;

  String get _path => 'dashboards/${widget.id}';

  Future<List<dynamic>> _load() => Future.wait([
    widget.api.request(_path),
    widget.api.list('$_path/comments', {'offset': '$_offset'}),
  ]);

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        context.read<NavbarCubit>().setShareMode(
          title: 'Detalle del Panel',
          onShare: _sharePanel,
          onBackTap: () {
            context.read<NavbarCubit>().resetToNormal();
            if (context.canPop()) {
              context.pop();
            } else {
              context.go('/home');
            }
          },
        );
      }
    });
  }

  @override
  void dispose() {
    _commentCtrl.dispose();
    super.dispose();
  }

  Future<void> _sharePanel() async {
    final origin = kIsWeb
        ? Uri.base.origin
        : const String.fromEnvironment('PLOTRELAY_WEB_URL');
    if (origin.isEmpty) {
      showInfoSnack(context, 'Panel ID: ${widget.id}');
      return;
    }
    await Clipboard.setData(ClipboardData(text: '$origin/?panel=${widget.id}'));
    if (mounted) {
      showInfoSnack(context, 'Enlace copiado al portapapeles');
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.lightBackground,
      appBar: AppBar(
        backgroundColor: Colors.white,
        title: const Text('Panel'),
        leading: IconButton(
          icon: const Icon(Icons.arrow_back_ios_new_rounded, size: 18),
          onPressed: () {
            context.read<NavbarCubit>().resetToNormal();
            if (context.canPop()) {
              context.pop();
            } else {
              context.go('/home');
            }
          },
        ),
        actions: [
          IconButton(
            tooltip: 'Compartir enlace',
            icon: const Icon(Icons.share_rounded),
            onPressed: _sharePanel,
          ),
        ],
      ),
      body: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 680),
          child: FutureBuilder<List<dynamic>>(
            future: _contentFuture,
            builder: (context, snap) {
              if (snap.connectionState != ConnectionState.done) {
                return const Center(child: CircularProgressIndicator());
              }
              if (snap.hasError) {
                return Center(
                  child: OutlinedButton.icon(
                    onPressed: () => setState(() => _contentFuture = _load()),
                    icon: const Icon(Icons.refresh_rounded),
                    label: const Text('Reintentar'),
                  ),
                );
              }
              final data = snap.data![0] as Json;
              final comments = (snap.data![1] as List).cast<Json>();
              final title = data['title'] as String? ?? 'Panel';
              final charts = panelCharts(data);
              final firstPool = charts.isNotEmpty
                  ? charts.first['pool'] as String?
                  : null;
              WidgetsBinding.instance.addPostFrameCallback((_) {
                if (mounted) {
                  refreshPinnedPanelIfMatches(
                    boundaryKey: _boardBoundaryKey,
                    panelId: widget.id,
                    title: title,
                    panel: data,
                    pool: firstPool,
                    apiBase: widget.api.base,
                  );
                }
              });

              return ListView(
                padding: const EdgeInsets.fromLTRB(16, 16, 16, 110),
                children: [
                  Container(
                    padding: const EdgeInsets.all(20),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: BorderRadius.circular(28),
                      boxShadow: [
                        BoxShadow(
                          color: Colors.black.withValues(alpha: 0.04),
                          blurRadius: 16,
                          offset: const Offset(0, 6),
                        ),
                      ],
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          title,
                          style: GoogleFonts.outfit(
                            fontSize: 22,
                            fontWeight: FontWeight.bold,
                            color: AppColors.charcoal,
                          ),
                        ),
                        const SizedBox(height: 16),
                        RepaintBoundary(
                          key: _boardBoundaryKey,
                          child: Column(
                            children: [
                              if (data['spec']?['blocks'] is List)
                                MosaicGrid(
                                  blocks: layoutFor(data),
                                  api: widget.api,
                                )
                              else
                                for (final (i, chart) in charts.indexed)
                                  Padding(
                                    padding: const EdgeInsets.only(bottom: 12),
                                    child: MarketChart(
                                      key: ValueKey((
                                        i,
                                        chart['pool'],
                                        chart['metric'],
                                      )),
                                      api: widget.api,
                                      chart: chart,
                                      height: 180,
                                    ),
                                  ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 12),
                        Wrap(
                          spacing: 10,
                          runSpacing: 8,
                          children: [
                            OutlinedButton.icon(
                              onPressed: _pinning
                                  ? null
                                  : () async {
                                      setState(() => _pinning = true);
                                      await pinPanelToHomeScreen(
                                        context,
                                        boundaryKey: _boardBoundaryKey,
                                        panelId: widget.id,
                                        title: title,
                                        panel: data,
                                        pool: firstPool,
                                        apiBase: widget.api.base,
                                      );
                                      if (mounted) {
                                        setState(() => _pinning = false);
                                      }
                                    },
                              icon: const Icon(
                                Icons.add_to_home_screen_rounded,
                              ),
                              label: Text(
                                _pinning ? 'Fijando…' : 'Fijar en inicio',
                              ),
                            ),
                            if (widget.api.isAuthenticated) ...[
                              OutlinedButton.icon(
                                onPressed: () => Navigator.of(context).push(
                                  MaterialPageRoute(
                                    builder: (_) => PanelEditorScreen(
                                      api: widget.api,
                                      original: data,
                                    ),
                                  ),
                                ),
                                icon: const Icon(Icons.fork_right_rounded),
                                label: const Text('Reutilizar'),
                              ),
                              OutlinedButton.icon(
                                onPressed: () => CommentsBottomSheet.show(
                                  context,
                                  api: widget.api,
                                  panelId: widget.id,
                                  panelTitle: title,
                                  onCommentAdded: () =>
                                      setState(() => _contentFuture = _load()),
                                ),
                                icon: const Icon(
                                  Icons.chat_bubble_outline_rounded,
                                ),
                                label: const Text('Hoja de comentarios'),
                              ),
                            ],
                          ],
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 16),
                  Container(
                    padding: const EdgeInsets.all(20),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: BorderRadius.circular(28),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Comentarios',
                          style: GoogleFonts.outfit(
                            fontSize: 18,
                            fontWeight: FontWeight.bold,
                            color: AppColors.charcoal,
                          ),
                        ),
                        if (widget.api.isAuthenticated)
                          Padding(
                            padding: const EdgeInsets.symmetric(vertical: 12),
                            child: Row(
                              children: [
                                Expanded(
                                  child: TextField(
                                    controller: _commentCtrl,
                                    maxLength: 1500,
                                    decoration: const InputDecoration(
                                      labelText: 'Escribe un comentario',
                                      counterText: '',
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 8),
                                IconButton(
                                  tooltip: 'Publicar comentario',
                                  onPressed: _posting
                                      ? null
                                      : () async {
                                          final value = _commentCtrl.text
                                              .trim();
                                          if (value.isEmpty) return;
                                          setState(() => _posting = true);
                                          try {
                                            await widget.api.request(
                                              '$_path/comments',
                                              method: 'POST',
                                              body: {'body': value},
                                            );
                                            if (mounted) {
                                              setState(() {
                                                _commentCtrl.clear();
                                                _offset = 0;
                                                _contentFuture = _load();
                                              });
                                            }
                                          } catch (e) {
                                            if (context.mounted) {
                                              showErrorSnack(context, e);
                                            }
                                          } finally {
                                            if (mounted) {
                                              setState(() => _posting = false);
                                            }
                                          }
                                        },
                                  icon: const Icon(Icons.send_rounded),
                                ),
                              ],
                            ),
                          ),
                        if (comments.isEmpty)
                          const Padding(
                            padding: EdgeInsets.symmetric(vertical: 12),
                            child: Text(
                              'Todavía no hay comentarios.',
                              style: TextStyle(color: Colors.grey),
                            ),
                          ),
                        for (final row in comments)
                          Padding(
                            padding: const EdgeInsets.symmetric(vertical: 8),
                            child: Row(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                AuthorAvatar(
                                  name: row['name'] as String? ?? 'Plotter',
                                  radius: 15,
                                  showRing: false,
                                ),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Text(
                                        row['name'] as String? ?? 'Plotter',
                                        style: const TextStyle(
                                          fontWeight: FontWeight.w700,
                                          fontSize: 13,
                                        ),
                                      ),
                                      const SizedBox(height: 2),
                                      Text(row['body'] as String? ?? ''),
                                    ],
                                  ),
                                ),
                              ],
                            ),
                          ),
                        if (_offset > 0 || comments.length == 30)
                          Row(
                            children: [
                              TextButton(
                                onPressed: _offset == 0
                                    ? null
                                    : () => setState(() {
                                        _offset -= 30;
                                        _contentFuture = _load();
                                      }),
                                child: const Text('Anterior'),
                              ),
                              TextButton(
                                onPressed: comments.length < 30
                                    ? null
                                    : () => setState(() {
                                        _offset += 30;
                                        _contentFuture = _load();
                                      }),
                                child: const Text('Siguiente'),
                              ),
                            ],
                          ),
                      ],
                    ),
                  ),
                ],
              );
            },
          ),
        ),
      ),
    );
  }
}
