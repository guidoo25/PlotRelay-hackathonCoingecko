import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';
import '../../../l10n/l10n.dart';
import '../../auth/screens/login_screen.dart';
import '../../navigation/cubit/navbar_cubit.dart';
import '../../panels/screens/panel_editor_screen.dart';
import '../../panels/widgets/ai_agent_draft_sheet.dart';
import '../widgets/home_top_header.dart';
import '../widgets/post_card.dart';

/// Main Social Feed Home Screen combining Refcat-upgraded [HomeTopHeader],
/// AI Agent draft creation, and interactive Solana CoinGecko [PostCard]s.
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
      FeedHighlightItem(
        id: 'create_panel',
        name: context.l10n.createPanel,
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

  Future<void> _ensureWalletOrNavigate() async {
    if (widget.api.isAuthenticated) return;
    await showWalletLoginDialog(context, widget.api);
  }

  Future<void> _onAddTap() async {
    await _ensureWalletOrNavigate();
    if (!mounted || !widget.api.isAuthenticated) return;
    final created = await context.push<bool>('/create');
    if (created == true) _reload(0);
  }

  Future<void> _onAgentTap() async {
    final draft = await showAgentDraftSheet(context);
    if (draft == null || !mounted) return;
    if (!widget.api.isAuthenticated) {
      widget.api.activateDemoSession();
    }
    final published = await Navigator.of(context).push<bool>(
      MaterialPageRoute(
        builder: (_) => PanelEditorScreen(
          api: widget.api,
          initialDraft: draft,
        ),
      ),
    );
    if (published == true) _reload(0);
  }

  void _onScopeChanged(bool following) {
    if (following && !widget.api.isAuthenticated) {
      showInfoSnack(
        context,
        context.l10n.connectWalletForFollowing,
      );
      return;
    }
    if (_followingOnly != following) {
      setState(() {
        _followingOnly = following;
        _offset = 0;
        _feedFuture = _fetchFeed();
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final walletName = widget.api.profile?['name'] as String?;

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
                    walletHandle: walletName,
                    onHighlightTap: (item) {
                      if (item.panelId != null) {
                        context.push('/panel/${item.panelId}');
                      } else if (item.authorId != null) {
                        context.push('/profile/${item.authorId}');
                      }
                    },
                    onAddTap: _onAddTap,
                    onAgentTap: _onAgentTap,
                    onSearchTap: () {
                      context.read<NavbarCubit>().setTabIndex(2);
                      context.go('/explore');
                    },
                    onWalletTap: () {
                      if (widget.api.isAuthenticated) {
                        context.read<NavbarCubit>().setTabIndex(3);
                        context.go('/profile');
                      } else {
                        showWalletLoginDialog(context, widget.api);
                      }
                    },
                    onScopeChanged: _onScopeChanged,
                  ),
                ),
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
                          Text(
                            context.l10n.feedLoadError,
                            style: const TextStyle(color: AppColors.ink),
                          ),
                          const SizedBox(height: 12),
                          OutlinedButton.icon(
                            onPressed: () => _reload(),
                            icon: const Icon(Icons.refresh_rounded),
                            label: Text(context.l10n.retry),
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
                            Image.asset(
                              'assets/relay-paper.webp',
                              height: 92,
                              fit: BoxFit.contain,
                              errorBuilder: (_, _, _) => const Icon(
                                Icons.stacked_line_chart_rounded,
                                size: 42,
                                color: AppColors.violet,
                              ),
                            ),
                            const SizedBox(height: 12),
                            const Text(
                              'Todavía no hay paneles aquí.',
                              style: TextStyle(
                                fontSize: 16,
                                fontWeight: FontWeight.w700,
                                color: AppColors.ink,
                              ),
                            ),
                            const SizedBox(height: 12),
                            Wrap(
                              spacing: 10,
                              children: [
                                FilledButton.icon(
                                  onPressed: _onAgentTap,
                                  icon: const Icon(
                                    Icons.auto_awesome_rounded,
                                    size: 18,
                                  ),
                                  label: const Text('Generar con Agente'),
                                ),
                                OutlinedButton(
                                  onPressed: _onAddTap,
                                  child: const Text('Crear manual'),
                                ),
                              ],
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
                              connect: () =>
                                  showWalletLoginDialog(context, widget.api),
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
