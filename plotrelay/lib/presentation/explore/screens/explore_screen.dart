import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../../l10n/l10n.dart';
import '../../home/widgets/post_card.dart';
import '../../navigation/cubit/navbar_cubit.dart';
import '../../navigation/widgets/section_header.dart';
import '../../panels/screens/panel_editor_screen.dart';
import '../../panels/widgets/market_chart.dart';

/// Explore screen matching socialapp's ExploreScreen and wired to
/// /api/feed?q=... and /api/market/pools.
class ExploreScreen extends StatefulWidget {
  const ExploreScreen({super.key, required this.api});

  final PlotRelayApi api;

  @override
  State<ExploreScreen> createState() => _ExploreScreenState();
}

class _ExploreScreenState extends State<ExploreScreen> {
  final TextEditingController _searchCtrl = TextEditingController();
  String _query = '';
  int _selectedChip = 0;
  late Future<List<Json>> _feedFuture;
  Future<dynamic>? _poolsFuture;

  static const _chips = [
    'Todos',
    'Precio USD',
    'Volumen 24h',
    'Liquidez',
    'Pools Solana',
  ];

  @override
  void initState() {
    super.initState();
    _feedFuture = _fetchFeed();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        context.read<NavbarCubit>().setTabIndex(2);
      }
    });
  }

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<List<Json>> _fetchFeed() {
    return widget.api.list('feed', {
      'scope': 'all',
      if (_query.isNotEmpty) 'q': _query,
    });
  }

  void _search(String value) {
    setState(() {
      _query = value.trim();
      _feedFuture = _fetchFeed();
    });
  }

  void _selectChip(int idx) {
    setState(() {
      _selectedChip = idx;
      if (idx == 4 && _poolsFuture == null) {
        _poolsFuture = widget.api.request('market/pools');
      }
    });
  }

  List<Json> _filterByChip(List<Json> posts) {
    if (_selectedChip == 0 || _selectedChip == 4) return posts;
    final metric = switch (_selectedChip) {
      1 => 'base_token_price_usd',
      2 => 'volume_usd.h24',
      3 => 'reserve_in_usd',
      _ => null,
    };
    if (metric == null) return posts;
    return posts.where((post) {
      return panelCharts(post).any((chart) => chart['metric'] == metric);
    }).toList();
  }

  Future<void> _showActivity() {
    final activity = widget.api.isAuthenticated
        ? widget.api.request('me')
        : null;
    return showModalBottomSheet<void>(
      context: context,
      builder: (context) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Mi actividad',
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const SizedBox(height: 16),
              if (activity == null)
                const Text('Conecta tu wallet para ver tu actividad.')
              else
                FutureBuilder(
                  future: activity,
                  builder: (context, snapshot) {
                    if (snapshot.connectionState != ConnectionState.done) {
                      return const LinearProgressIndicator();
                    }
                    final data = snapshot.data;
                    if (data is! Json) {
                      return const Text('No se pudo cargar tu actividad.');
                    }
                    return Wrap(
                      spacing: 16,
                      runSpacing: 8,
                      children: [
                        Text('${data['postCount'] ?? 0} publicaciones'),
                        Text('${data['followers'] ?? 0} seguidores'),
                        Text('${data['following'] ?? 0} siguiendo'),
                      ],
                    );
                  },
                ),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: SectionHeader(
        title: 'Comunidad',
        section: HeaderSection.community,
        actions: [
          IconButton(
            tooltip: 'Mi actividad',
            color: Colors.white,
            icon: const Icon(Icons.insights_outlined),
            onPressed: _showActivity,
          ),
        ],
      ),
      backgroundColor: AppColors.lightBackground,
      body: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 680),
          child: RefreshIndicator(
            onRefresh: () async {
              setState(() {
                _feedFuture = _fetchFeed();
                if (_selectedChip == 4) {
                  _poolsFuture = widget.api.request('market/pools');
                }
              });
            },
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 16, 16, 108),
              children: [
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 16),
                  height: 48,
                  decoration: BoxDecoration(
                    color: Colors.white,
                    borderRadius: BorderRadius.circular(24),
                    border: Border.all(color: Colors.grey.shade200),
                  ),
                  child: Row(
                    children: [
                      const Icon(Icons.search_rounded, color: Colors.grey),
                      const SizedBox(width: 10),
                      Expanded(
                        child: TextField(
                          controller: _searchCtrl,
                          maxLength: 100,
                          textInputAction: TextInputAction.search,
                          onSubmitted: _search,
                          decoration: const InputDecoration(
                            hintText: 'Buscar por título o autor...',
                            border: InputBorder.none,
                            enabledBorder: InputBorder.none,
                            focusedBorder: InputBorder.none,
                            filled: false,
                            counterText: '',
                            contentPadding: EdgeInsets.zero,
                          ),
                        ),
                      ),
                      if (_query.isNotEmpty)
                        IconButton(
                          icon: const Icon(Icons.close_rounded, size: 18),
                          onPressed: () {
                            _searchCtrl.clear();
                            _search('');
                          },
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: 16),
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: [
                      for (var i = 0; i < _chips.length; i++)
                        GestureDetector(
                          onTap: () => _selectChip(i),
                          child: _CategoryChip(
                            label: _chips[i],
                            isSelected: _selectedChip == i,
                          ),
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: 16),
                if (_selectedChip == 4)
                  FutureBuilder<dynamic>(
                    future: _poolsFuture,
                    builder: (context, snap) {
                      if (snap.connectionState != ConnectionState.done) {
                        return const Padding(
                          padding: EdgeInsets.symmetric(vertical: 48),
                          child: Center(child: CircularProgressIndicator()),
                        );
                      }
                      if (snap.hasError) {
                        return Center(
                          child: OutlinedButton(
                            onPressed: () => setState(() {
                              _poolsFuture = widget.api.request('market/pools');
                            }),
                            child: const Text('Reintentar pools'),
                          ),
                        );
                      }
                      final rows =
                          ((snap.data as Json?)?['data'] as List? ?? [])
                              .cast<Json>();
                      return Column(
                        children: [
                          for (final pool in rows.take(12))
                            Container(
                              margin: const EdgeInsets.only(bottom: 10),
                              padding: const EdgeInsets.all(14),
                              decoration: BoxDecoration(
                                color: Colors.white,
                                borderRadius: BorderRadius.circular(20),
                                border: Border.all(color: Colors.grey.shade200),
                              ),
                              child: Row(
                                children: [
                                  const CircleAvatar(
                                    backgroundColor: Color(0xFF161616),
                                    child: Icon(
                                      Icons.bolt_rounded,
                                      color: AppColors.electricLime,
                                    ),
                                  ),
                                  const SizedBox(width: 12),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          (pool['attributes']?['name']
                                                  as String?) ??
                                              'Pool',
                                          style: const TextStyle(
                                            fontWeight: FontWeight.w700,
                                            color: AppColors.charcoal,
                                          ),
                                        ),
                                        Text(
                                          (pool['attributes']?['address']
                                                  as String?) ??
                                              '',
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: TextStyle(
                                            fontSize: 11.5,
                                            color: Colors.grey.shade500,
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                  const SizedBox(width: 8),
                                  if (pool['attributes']?['address'] is String)
                                    FilledButton.tonal(
                                      style: FilledButton.styleFrom(
                                        backgroundColor: AppColors.violetSoft,
                                        foregroundColor: AppColors.violet700,
                                        padding: const EdgeInsets.symmetric(
                                          horizontal: 10,
                                          vertical: 6,
                                        ),
                                        minimumSize: Size.zero,
                                        tapTargetSize:
                                            MaterialTapTargetSize.shrinkWrap,
                                        shape: const StadiumBorder(),
                                      ),
                                      onPressed: () {
                                        if (!widget.api.isAuthenticated) {
                                          widget.api.activateDemoSession();
                                        }
                                        Navigator.of(context).push(
                                          MaterialPageRoute(
                                            builder: (_) => PanelEditorScreen(
                                              api: widget.api,
                                              initialPool: {
                                                'address': pool['attributes']
                                                    ['address'],
                                                'name': pool['attributes']
                                                    ['name'],
                                              },
                                            ),
                                          ),
                                        );
                                      },
                                      child: Text(
                                        context.l10n.addToMyMosaic,
                                        style: const TextStyle(
                                          fontSize: 11.5,
                                          fontWeight: FontWeight.w700,
                                        ),
                                      ),
                                    ),
                                ],
                              ),
                            ),
                        ],
                      );
                    },
                  )
                else
                  FutureBuilder<List<Json>>(
                    future: _feedFuture,
                    builder: (context, snap) {
                      if (snap.connectionState != ConnectionState.done) {
                        return const Padding(
                          padding: EdgeInsets.symmetric(vertical: 48),
                          child: Center(child: CircularProgressIndicator()),
                        );
                      }
                      if (snap.hasError) {
                        return Center(
                          child: OutlinedButton.icon(
                            onPressed: () =>
                                setState(() => _feedFuture = _fetchFeed()),
                            icon: const Icon(Icons.refresh_rounded),
                            label: const Text('Reintentar'),
                          ),
                        );
                      }
                      final posts = _filterByChip(snap.data ?? const <Json>[]);
                      if (posts.isEmpty) {
                        return const Padding(
                          padding: EdgeInsets.symmetric(vertical: 48),
                          child: Center(
                            child: Text(
                              'No hay paneles que coincidan.',
                              style: TextStyle(color: Colors.grey),
                            ),
                          ),
                        );
                      }
                      return Column(
                        children: [
                          for (final post in posts)
                            PostCard(
                              api: widget.api,
                              post: post,
                              onChange: () =>
                                  setState(() => _feedFuture = _fetchFeed()),
                            ),
                        ],
                      );
                    },
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _CategoryChip extends StatelessWidget {
  final String label;
  final bool isSelected;

  const _CategoryChip({required this.label, required this.isSelected});

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.only(right: 8),
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
      decoration: BoxDecoration(
        color: isSelected ? AppColors.charcoal : Colors.white,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(
          color: isSelected ? AppColors.charcoal : Colors.grey.shade300,
        ),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: isSelected ? Colors.white : AppColors.charcoal,
          fontSize: 13,
          fontWeight: isSelected ? FontWeight.w600 : FontWeight.normal,
        ),
      ),
    );
  }
}
