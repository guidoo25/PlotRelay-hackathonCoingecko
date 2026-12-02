import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';
import '../../navigation/cubit/navbar_cubit.dart';
import '../widgets/home_top_header.dart';
import '../widgets/post_card.dart';

/// Main Social Feed Home Screen copied from socialapp's HomeFeedScreen
/// and connected to PlotRelay's /api/feed endpoint.
class HomeFeedScreen extends StatefulWidget {
  const HomeFeedScreen({super.key, required this.api});

  final PlotRelayApi api;

  @override
  State<HomeFeedScreen> createState() => _HomeFeedScreenState();
}

class _HomeFeedScreenState extends State<HomeFeedScreen> {
  bool _followingOnly = false;
  int _offset = 0;
  late Future<List<Json>> _feedFuture;

  @override
  void initState() {
    super.initState();
    _feedFuture = _fetchFeed();
    widget.api.addListener(_onApiChanged);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        context.read<NavbarCubit>().setTabIndex(0);
      }
    });
  }

  @override
  void dispose() {
    widget.api.removeListener(_onApiChanged);
    super.dispose();
  }

  void _onApiChanged() {
    if (!widget.api.isAuthenticated && _followingOnly) {
      _followingOnly = false;
    }
    _reload(0);
  }

  Future<List<Json>> _fetchFeed() {
    return widget.api.list('feed', {
      'scope': widget.api.isAuthenticated && _followingOnly ? 'following' : 'all',
      'offset': '$_offset',
    });
  }

  void _reload([int? newOffset]) {
    if (!mounted) return;
    setState(() {
      _offset = newOffset ?? _offset;
      _feedFuture = _fetchFeed();
    });
  }

  List<FeedHighlightItem> _buildHighlights(List<Json> posts) {
    final items = <FeedHighlightItem>[
      const FeedHighlightItem(
        id: 'create_panel',
        name: 'Nuevo Panel',
        isCreate: true,
        hasUnseen: false,
      ),
    ];
    final seenAuthors = <String>{};
    for (final post in posts) {
      final author = post['author'] as Json?;
      final authorId = author?['id'] as String?;
      final name = author?['name'] as String?;
      if (authorId != null &&
          name != null &&
          seenAuthors.add(authorId) &&
          items.length < 10) {
        items.add(
          FeedHighlightItem(
            id: authorId,
            name: name,
            authorId: authorId,
            panelId: post['id'] as String?,
            subtitle: post['title'] as String?,
          ),
        );
      }
    }
    return items;
  }

  void _onAddTap() {
    if (!widget.api.isAuthenticated) {
      context.read<NavbarCubit>().setTabIndex(3);
      context.go('/profile');
      showInfoSnack(context, 'Conecta tu wallet para crear un panel.');
      return;
    }
    context.push('/create').then((created) {
      if (created == true) _reload(0);
    });
  }

  void _onFilterTap() {
    if (!widget.api.isAuthenticated) {
      showInfoSnack(
        context,
        'Conecta tu wallet para filtrar por cuentas que sigues.',
      );
      return;
    }
    setState(() {
      _followingOnly = !_followingOnly;
      _offset = 0;
      _feedFuture = _fetchFeed();
    });
  }

  @override
  Widget build(BuildContext context) {
    return Container(
      color: AppColors.lightBackground,
      child: FutureBuilder<List<Json>>(
        future: _feedFuture,
        builder: (context, snap) {
          final posts = snap.data ?? const <Json>[];
          final highlights = _buildHighlights(posts);

          return RefreshIndicator(
            onRefresh: () async {
              _reload(0);
              try {
                await _feedFuture;
              } catch (_) {}
            },
            child: CustomScrollView(
              physics: const BouncingScrollPhysics(
                parent: AlwaysScrollableScrollPhysics(),
              ),
              slivers: [
                SliverToBoxAdapter(
                  child: HomeTopHeader(
                    highlights: highlights,
                    isFollowingOnly: _followingOnly,
                    isSignedIn: widget.api.isAuthenticated,
                    onHighlightTap: (item) {
                      if (item.panelId != null) {
                        context.push('/panel/${item.panelId}');
                      } else if (item.authorId != null) {
                        context.push('/profile/${item.authorId}');
                      }
                    },
                    onAddTap: _onAddTap,
                    onFilterTap: _onFilterTap,
                    onNotificationsTap: () {
                      showInfoSnack(
                        context,
                        posts.isEmpty
                            ? 'Feed conectado a PlotRelay API'
                            : '${posts.length} paneles activos en comunidad',
                      );
                    },
                    onWalletTap: () {
                      context.read<NavbarCubit>().setTabIndex(3);
                      context.go('/profile');
                    },
                  ),
                ),
                if (widget.api.isAuthenticated)
                  SliverToBoxAdapter(
                    child: Padding(
                      padding: const EdgeInsets.fromLTRB(16, 14, 16, 2),
                      child: Row(
                        children: [
                          _ScopeChip(
                            label: 'Comunidad',
                            selected: !_followingOnly,
                            onTap: () {
                              if (_followingOnly) {
                                setState(() {
                                  _followingOnly = false;
                                  _offset = 0;
                                  _feedFuture = _fetchFeed();
                                });
                              }
                            },
                          ),
                          const SizedBox(width: 8),
                          _ScopeChip(
                            label: 'Siguiendo',
                            selected: _followingOnly,
                            onTap: () {
                              if (!_followingOnly) {
                                setState(() {
                                  _followingOnly = true;
                                  _offset = 0;
                                  _feedFuture = _fetchFeed();
                                });
                              }
                            },
                          ),
                        ],
                      ),
                    ),
                  )
                else
                  const SliverToBoxAdapter(child: SizedBox(height: 12)),
                if (snap.connectionState != ConnectionState.done)
                  const SliverFillRemaining(
                    hasScrollBody: false,
                    child: Center(child: CircularProgressIndicator()),
                  )
                else if (snap.hasError)
                  SliverFillRemaining(
                    hasScrollBody: false,
                    child: Center(
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          const Text(
                            'No se pudo cargar el feed.',
                            style: TextStyle(color: AppColors.charcoal),
                          ),
                          const SizedBox(height: 12),
                          OutlinedButton.icon(
                            onPressed: () => _reload(),
                            icon: const Icon(Icons.refresh_rounded),
                            label: const Text('Reintentar'),
                          ),
                        ],
                      ),
                    ),
                  )
                else if (posts.isEmpty)
                  SliverFillRemaining(
                    hasScrollBody: false,
                    child: Center(
                      child: Padding(
                        padding: const EdgeInsets.all(24),
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            const Icon(
                              Icons.stacked_line_chart_rounded,
                              size: 42,
                              color: AppColors.periwinkle,
                            ),
                            const SizedBox(height: 12),
                            const Text(
                              'Todavía no hay paneles aquí.',
                              style: TextStyle(
                                fontSize: 16,
                                fontWeight: FontWeight.w600,
                                color: AppColors.charcoal,
                              ),
                            ),
                            const SizedBox(height: 12),
                            FilledButton(
                              onPressed: _onAddTap,
                              child: const Text('Crear primer panel'),
                            ),
                          ],
                        ),
                      ),
                    ),
                  )
                else ...[
                  SliverList(
                    delegate: SliverChildBuilderDelegate(
                      (context, index) {
                        final post = posts[index];
                        return Center(
                          child: ConstrainedBox(
                            constraints: const BoxConstraints(maxWidth: 680),
                            child: PostCard(
                              api: widget.api,
                              post: post,
                              onChange: () => _reload(),
                              connect: () {
                                context.read<NavbarCubit>().setTabIndex(3);
                                context.go('/profile');
                              },
                            ),
                          ),
                        );
                      },
                      childCount: posts.length,
                    ),
                  ),
                  if (_offset > 0 || posts.length == 30)
                    SliverToBoxAdapter(
                      child: Padding(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 20,
                          vertical: 12,
                        ),
                        child: Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            TextButton(
                              onPressed:
                                  _offset > 0 ? () => _reload(_offset - 30) : null,
                              child: const Text('Anterior'),
                            ),
                            TextButton(
                              onPressed: posts.length == 30
                                  ? () => _reload(_offset + 30)
                                  : null,
                              child: const Text('Siguiente'),
                            ),
                          ],
                        ),
                      ),
                    ),
                ],
                const SliverToBoxAdapter(child: SizedBox(height: 108)),
              ],
            ),
          );
        },
      ),
    );
  }
}

class _ScopeChip extends StatelessWidget {
  const _ScopeChip({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 180),
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 7),
        decoration: BoxDecoration(
          color: selected ? AppColors.charcoal : Colors.white,
          borderRadius: BorderRadius.circular(20),
          border: Border.all(
            color: selected ? AppColors.charcoal : Colors.grey.shade300,
          ),
        ),
        child: Text(
          label,
          style: TextStyle(
            color: selected ? Colors.white : AppColors.charcoal,
            fontSize: 12.5,
            fontWeight: FontWeight.w600,
          ),
        ),
      ),
    );
  }
}
