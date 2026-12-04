import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';
import '../../../wallet.dart';
import '../../auth/screens/login_screen.dart';
import '../../home/widgets/post_card.dart';
import '../../navigation/cubit/navbar_cubit.dart';
import '../../navigation/widgets/section_header.dart';
import '../../panels/widgets/market_chart.dart';

/// Profile Screen copied from socialapp's ProfileScreen:
/// - Centered avatar with gradient ring + edit badge
/// - Rounded stats card (Posts, Seguidores, Siguiendo)
/// - Expandable highlight bubbles row with smooth mutated corner-pill transition
/// - Published panels list/grid + wallet connect / logout
class ProfileScreen extends StatefulWidget {
  const ProfileScreen({
    super.key,
    required this.api,
    this.profileId,
  });

  final PlotRelayApi api;
  final String? profileId;

  @override
  State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen>
    with SingleTickerProviderStateMixin {
  late AnimationController _expandCtrl;
  late Animation<double> _expandAnimation;

  Future<List<dynamic>>? _dataFuture;
  Json? _selectedPanel;

  bool get _isOwn =>
      widget.profileId == null || widget.profileId == widget.api.profile?['id'];

  String? get _effectiveId =>
      widget.profileId ?? widget.api.profile?['id'] as String?;

  @override
  void initState() {
    super.initState();
    _expandCtrl = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 380),
    );
    _expandAnimation = CurvedAnimation(
      parent: _expandCtrl,
      curve: Curves.easeInOutCubic,
    );
    _expandCtrl.addListener(() {
      if (mounted) setState(() {});
    });

    widget.api.addListener(_onApiChanged);
    _loadIfReady();

    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && widget.profileId == null) {
        context.read<NavbarCubit>().setTabIndex(3);
      }
    });
  }

  @override
  void didUpdateWidget(covariant ProfileScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.profileId != widget.profileId) {
      _selectedPanel = null;
      _expandCtrl.reset();
      _loadIfReady();
    }
  }

  @override
  void dispose() {
    widget.api.removeListener(_onApiChanged);
    _expandCtrl.dispose();
    super.dispose();
  }

  void _onApiChanged() {
    if (mounted) {
      _loadIfReady();
    }
  }

  void _loadIfReady() {
    final id = _effectiveId;
    if (id == null) {
      setState(() => _dataFuture = null);
      return;
    }
    setState(() {
      _dataFuture = Future.wait([
        widget.api.request('profiles/$id'),
        widget.api.list('profiles/$id/posts'),
      ]);
    });
  }

  void _onBubbleTapped(Json panel) {
    setState(() => _selectedPanel = panel);
    _expandCtrl.forward();
  }

  void _closeExpandedPanel() {
    _expandCtrl.reverse();
  }

  Future<void> _editProfile(Json data) async {
    final result = await showDialog<Json>(
      context: context,
      builder: (_) => _ProfileForm(data),
    );
    if (result == null || !mounted) return;
    try {
      await widget.api.request('me', method: 'PATCH', body: result);
      await widget.api.refreshMe();
      _loadIfReady();
    } catch (error) {
      if (mounted) showErrorSnack(context, error);
    }
  }

  Future<void> _toggleFollow(String targetId, bool isFollowing) async {
    try {
      await widget.api.request(
        'profiles/$targetId/follow',
        method: isFollowing ? 'DELETE' : 'PUT',
      );
      _loadIfReady();
    } catch (error) {
      if (mounted) showErrorSnack(context, error);
    }
  }

  String _shortWallet(String? wallet) {
    if (wallet == null || wallet.length < 10) return wallet ?? 'plotrelay';
    return '${wallet.substring(0, 4)}…${wallet.substring(wallet.length - 4)}';
  }

  @override
  Widget build(BuildContext context) {
    if (_effectiveId == null) {
      return Scaffold(
        backgroundColor: AppColors.lightBackground,
        appBar: const SectionHeader(title: 'Perfil', section: HeaderSection.profile),
        body: SafeArea(
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 460),
              child: WalletEntry(api: widget.api),
            ),
          ),
        ),
      );
    }

    final progress = _expandAnimation.value;

    return Scaffold(
      backgroundColor: AppColors.lightBackground,
      appBar: widget.profileId == null
          ? SectionHeader(
              title: 'Mi perfil',
              section: HeaderSection.profile,
              actions: [
                IconButton(
                  tooltip: 'Editar perfil',
                  color: Colors.white,
                  icon: const Icon(Icons.edit_outlined),
                  onPressed: widget.api.profile == null
                      ? null
                      : () => _editProfile(widget.api.profile!),
                ),
              ],
            )
          : null,
      body: SafeArea(
        child: FutureBuilder<List<dynamic>>(
          future: _dataFuture,
          builder: (context, snap) {
            if (snap.connectionState != ConnectionState.done) {
              return const Center(child: CircularProgressIndicator());
            }
            if (snap.hasError || snap.data == null) {
              return Center(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Text('No se pudo cargar el perfil.'),
                    const SizedBox(height: 12),
                    OutlinedButton.icon(
                      onPressed: _loadIfReady,
                      icon: const Icon(Icons.refresh_rounded),
                      label: const Text('Reintentar'),
                    ),
                  ],
                ),
              );
            }

            final data = snap.data![0] as Json;
            final posts = (snap.data![1] as List).cast<Json>();
            final name = data['name'] as String? ?? 'Plotter';
            final bio = data['bio'] as String? ?? '';
            final wallet = data['wallet'] as String?;
            final followers = (data['followers'] as num?)?.toInt() ?? 0;
            final following = (data['following'] as num?)?.toInt() ?? 0;
            final postCount =
                (data['postCount'] as num?)?.toInt() ?? posts.length;
            final isFollowing = data['isFollowing'] == true;

            final expandedPanel = _selectedPanel ??
                (posts.isNotEmpty ? posts.first : null);
            final expandedCharts = expandedPanel != null
                ? panelCharts(expandedPanel)
                : <Json>[];

            return Stack(
              children: [
                RefreshIndicator(
                  onRefresh: () async {
                    _loadIfReady();
                    try {
                      await _dataFuture;
                    } catch (_) {}
                  },
                  child: SingleChildScrollView(
                    physics: const AlwaysScrollableScrollPhysics(),
                    padding: EdgeInsets.fromLTRB(
                      16,
                      widget.profileId != null ? 16 : 36,
                      16,
                      115,
                    ),
                    child: Center(
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(maxWidth: 680),
                        child: Column(
                          children: [
                            // 1. FULL PROFILE HEADER
                            if (progress < 0.98)
                              Opacity(
                                opacity:
                                    (1.0 - progress * 1.25).clamp(0.0, 1.0),
                                child: Transform.scale(
                                  scale: 1.0 - (progress * 0.12),
                                  child: Column(
                                    children: [
                                      if (widget.profileId != null)
                                        Align(
                                          alignment: Alignment.centerLeft,
                                          child: IconButton(
                                            icon: const Icon(
                                              Icons.arrow_back_ios_new_rounded,
                                            ),
                                            onPressed: () => context.pop(),
                                          ),
                                        ),
                                      Center(
                                        child: GestureDetector(
                                          onTap: _isOwn
                                              ? () => _editProfile(data)
                                              : null,
                                          child: Stack(
                                            children: [
                                              AuthorAvatar(
                                                name: name,
                                                radius: 44,
                                              ),
                                              if (_isOwn)
                                                Positioned(
                                                  bottom: 0,
                                                  right: 0,
                                                  child: Container(
                                                    padding:
                                                        const EdgeInsets.all(6),
                                                    decoration:
                                                        const BoxDecoration(
                                                      color: AppColors.charcoal,
                                                      shape: BoxShape.circle,
                                                    ),
                                                    child: const Icon(
                                                      Icons.edit,
                                                      color: Colors.white,
                                                      size: 14,
                                                    ),
                                                  ),
                                                ),
                                            ],
                                          ),
                                        ),
                                      ),
                                      const SizedBox(height: 12),
                                      Text(
                                        name,
                                        style: GoogleFonts.outfit(
                                          fontSize: 21,
                                          fontWeight: FontWeight.bold,
                                          color: AppColors.charcoal,
                                        ),
                                      ),
                                      const SizedBox(height: 2),
                                      Text(
                                        bio.isNotEmpty
                                            ? '@${_shortWallet(wallet)} · $bio'
                                            : '@${_shortWallet(wallet)} · Creador en PlotRelay',
                                        textAlign: TextAlign.center,
                                        style: TextStyle(
                                          fontSize: 12.5,
                                          color: Colors.grey.shade600,
                                        ),
                                      ),
                                      if (!_isOwn &&
                                          widget.api.isAuthenticated) ...[
                                        const SizedBox(height: 12),
                                        FilledButton.tonal(
                                          onPressed: () => _toggleFollow(
                                            data['id'] as String,
                                            isFollowing,
                                          ),
                                          style: FilledButton.styleFrom(
                                            backgroundColor: isFollowing
                                                ? Colors.white
                                                : AppColors.charcoal,
                                            foregroundColor: isFollowing
                                                ? AppColors.charcoal
                                                : Colors.white,
                                            side: isFollowing
                                                ? BorderSide(
                                                    color: Colors.grey.shade300,
                                                  )
                                                : null,
                                          ),
                                          child: Text(
                                            isFollowing
                                                ? 'Siguiendo'
                                                : 'Seguir',
                                          ),
                                        ),
                                      ],
                                      const SizedBox(height: 16),

                                      // Stats row
                                      Container(
                                        padding: const EdgeInsets.symmetric(
                                          vertical: 14,
                                        ),
                                        decoration: BoxDecoration(
                                          color: Colors.white,
                                          borderRadius:
                                              BorderRadius.circular(20),
                                          border: Border.all(
                                            color: Colors.grey.shade200,
                                          ),
                                          boxShadow: [
                                            BoxShadow(
                                              color: Colors.black
                                                  .withValues(alpha: 0.03),
                                              blurRadius: 10,
                                              offset: const Offset(0, 4),
                                            ),
                                          ],
                                        ),
                                        child: Row(
                                          mainAxisAlignment:
                                              MainAxisAlignment.spaceEvenly,
                                          children: [
                                            _ProfileStat(
                                              count: '$postCount',
                                              label: 'Paneles',
                                            ),
                                            _ProfileStat(
                                              count: '$followers',
                                              label: 'Seguidores',
                                            ),
                                            _ProfileStat(
                                              count: '$following',
                                              label: 'Siguiendo',
                                            ),
                                          ],
                                        ),
                                      ),
                                      const SizedBox(height: 16),

                                      // 2. HIGHLIGHT PANEL BUBBLES ROW
                                      if (posts.isNotEmpty || _isOwn)
                                        Align(
                                          alignment: Alignment.centerLeft,
                                          child: SingleChildScrollView(
                                            scrollDirection: Axis.horizontal,
                                            child: Row(
                                              children: [
                                                for (final panel in posts.take(8))
                                                  _buildMiniPanelBubble(panel),
                                                if (_isOwn)
                                                  _buildAddHighlightBubble(),
                                              ],
                                            ),
                                          ),
                                        ),
                                      const SizedBox(height: 20),
                                    ],
                                  ),
                                ),
                              ),

                            // 3. EXPANDED PANEL PREVIEW (Smooth animation when bubble tapped)
                            if (progress > 0.05 && expandedPanel != null)
                              Opacity(
                                opacity: progress,
                                child: Transform.scale(
                                  scale: 0.94 + (progress * 0.06),
                                  child: Container(
                                    padding: const EdgeInsets.all(16),
                                    decoration: BoxDecoration(
                                      color: Colors.white,
                                      borderRadius: BorderRadius.circular(26),
                                      boxShadow: [
                                        BoxShadow(
                                          color: Colors.black
                                              .withValues(alpha: 0.05),
                                          blurRadius: 16,
                                          offset: const Offset(0, 6),
                                        ),
                                      ],
                                    ),
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          expandedPanel['title'] as String? ??
                                              'Panel',
                                          style: GoogleFonts.outfit(
                                            fontSize: 18,
                                            fontWeight: FontWeight.bold,
                                            color: AppColors.charcoal,
                                          ),
                                        ),
                                        const SizedBox(height: 12),
                                        if (expandedCharts.isNotEmpty)
                                          MarketChart(
                                            api: widget.api,
                                            chart: expandedCharts.first,
                                            height: 190,
                                          ),
                                        const SizedBox(height: 12),
                                        Row(
                                          mainAxisAlignment:
                                              MainAxisAlignment.end,
                                          children: [
                                            TextButton.icon(
                                              onPressed: () => context.push(
                                                '/panel/${expandedPanel['id']}',
                                              ),
                                              icon: const Icon(
                                                Icons.open_in_new_rounded,
                                                size: 16,
                                              ),
                                              label: const Text(
                                                'Abrir panel completo',
                                                style: TextStyle(
                                                  fontSize: 12.5,
                                                  fontWeight: FontWeight.bold,
                                                ),
                                              ),
                                            ),
                                          ],
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                              ),

                            const SizedBox(height: 12),

                            // 4. POSTS FEED
                            if (progress < 0.6)
                              Opacity(
                                opacity:
                                    (1.0 - progress * 1.6).clamp(0.0, 1.0),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Row(
                                      mainAxisAlignment:
                                          MainAxisAlignment.spaceBetween,
                                      children: [
                                        const Text(
                                          'PANELES PUBLICADOS',
                                          style: TextStyle(
                                            fontSize: 11,
                                            fontWeight: FontWeight.bold,
                                            color: Color(0xFF718096),
                                            letterSpacing: 0.5,
                                          ),
                                        ),
                                        Text(
                                          '${posts.length} paneles',
                                          style: TextStyle(
                                            fontSize: 11.5,
                                            color: Colors.grey.shade500,
                                          ),
                                        ),
                                      ],
                                    ),
                                    const SizedBox(height: 10),
                                    if (posts.isEmpty)
                                      Container(
                                        width: double.infinity,
                                        padding: const EdgeInsets.all(24),
                                        decoration: BoxDecoration(
                                          color: Colors.white,
                                          borderRadius:
                                              BorderRadius.circular(20),
                                          border: Border.all(
                                            color: Colors.grey.shade200,
                                          ),
                                        ),
                                        child: const Center(
                                          child: Text(
                                            'Todavía no hay paneles publicados.',
                                            style:
                                                TextStyle(color: Colors.grey),
                                          ),
                                        ),
                                      )
                                    else
                                      for (final post in posts)
                                        PostCard(
                                          api: widget.api,
                                          post: post,
                                          onChange: _loadIfReady,
                                          showPinToHome: true,
                                        ),
                                    if (_isOwn) ...[
                                      const SizedBox(height: 24),
                                      Center(
                                        child: OutlinedButton.icon(
                                          onPressed: () async {
                                            try {
                                              await widget.api.logout();
                                              if (context.mounted) {
                                                context.go('/login');
                                                showInfoSnack(
                                                  context,
                                                  'Sesión cerrada correctamente.',
                                                );
                                              }
                                            } catch (e) {
                                              if (context.mounted) {
                                                showErrorSnack(context, e);
                                              }
                                            }
                                          },
                                          icon: const Icon(
                                            Icons.logout_rounded,
                                            color: AppColors.error,
                                            size: 18,
                                          ),
                                          label: const Text(
                                            'Cerrar sesión',
                                            style: TextStyle(
                                              color: AppColors.error,
                                              fontWeight: FontWeight.w600,
                                              fontSize: 13,
                                            ),
                                          ),
                                          style: OutlinedButton.styleFrom(
                                            side: BorderSide(
                                              color: AppColors.error
                                                  .withValues(alpha: 0.3),
                                            ),
                                            padding: const EdgeInsets.symmetric(
                                              horizontal: 22,
                                              vertical: 10,
                                            ),
                                            shape: RoundedRectangleBorder(
                                              borderRadius:
                                                  BorderRadius.circular(20),
                                            ),
                                          ),
                                        ),
                                      ),
                                    ],
                                  ],
                                ),
                              ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),

                // 5. MUTATED FLOATING PILL & 'Ver Feed' TOGGLE
                if (progress > 0.05)
                  Positioned(
                    top: 8,
                    left: 16,
                    right: 16,
                    child: IgnorePointer(
                      ignoring: progress <= 0.3,
                      child: AnimatedOpacity(
                        duration: const Duration(milliseconds: 220),
                        opacity: progress > 0.3 ? 1.0 : 0.0,
                        child: Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            GestureDetector(
                              onTap: _closeExpandedPanel,
                              child: Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                  vertical: 6,
                                ),
                                decoration: BoxDecoration(
                                  color: Colors.white,
                                  borderRadius: BorderRadius.circular(24),
                                  border:
                                      Border.all(color: Colors.grey.shade200),
                                  boxShadow: [
                                    BoxShadow(
                                      color:
                                          Colors.black.withValues(alpha: 0.05),
                                      blurRadius: 8,
                                      offset: const Offset(0, 2),
                                    ),
                                  ],
                                ),
                                child: Row(
                                  mainAxisSize: MainAxisSize.min,
                                  children: [
                                    AuthorAvatar(name: name, radius: 13),
                                    const SizedBox(width: 8),
                                    Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      mainAxisSize: MainAxisSize.min,
                                      children: [
                                        Text(
                                          name,
                                          style: const TextStyle(
                                            fontSize: 11.5,
                                            fontWeight: FontWeight.bold,
                                            color: AppColors.charcoal,
                                          ),
                                        ),
                                        Text(
                                          '$followers seguidores',
                                          style: TextStyle(
                                            fontSize: 9.5,
                                            color: Colors.grey.shade500,
                                          ),
                                        ),
                                      ],
                                    ),
                                  ],
                                ),
                              ),
                            ),
                            GestureDetector(
                              onTap: _closeExpandedPanel,
                              child: Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 12,
                                  vertical: 7,
                                ),
                                decoration: BoxDecoration(
                                  color: Colors.white,
                                  borderRadius: BorderRadius.circular(20),
                                  border:
                                      Border.all(color: Colors.grey.shade200),
                                  boxShadow: [
                                    BoxShadow(
                                      color:
                                          Colors.black.withValues(alpha: 0.05),
                                      blurRadius: 8,
                                      offset: const Offset(0, 2),
                                    ),
                                  ],
                                ),
                                child: const Row(
                                  mainAxisSize: MainAxisSize.min,
                                  children: [
                                    Icon(
                                      Icons.grid_view_rounded,
                                      size: 14,
                                      color: AppColors.charcoal,
                                    ),
                                    SizedBox(width: 6),
                                    Text(
                                      'Ver Feed',
                                      style: TextStyle(
                                        fontSize: 11.5,
                                        fontWeight: FontWeight.bold,
                                        color: AppColors.charcoal,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
              ],
            );
          },
        ),
      ),
    );
  }

  Widget _buildMiniPanelBubble(Json panel) {
    final charts = panelCharts(panel);
    final isLava =
        charts.isNotEmpty && charts.first['preset'] == 'lava-v1';
    final title = panel['title'] as String? ?? 'Panel';
    final likes = (panel['likeCount'] as num?)?.toInt() ?? 0;

    return GestureDetector(
      onTap: () => _onBubbleTapped(panel),
      child: Container(
        margin: const EdgeInsets.only(right: 14),
        child: Column(
          children: [
            Container(
              width: 68,
              height: 68,
              padding: const EdgeInsets.all(6),
              decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(14),
                border: Border.all(color: Colors.grey.shade300, width: 1.2),
                boxShadow: [
                  BoxShadow(
                    color: Colors.black.withValues(alpha: 0.04),
                    blurRadius: 6,
                    offset: const Offset(0, 2),
                  ),
                ],
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      fontSize: 7.5,
                      fontWeight: FontWeight.w800,
                      color: AppColors.charcoal,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Expanded(
                    child: Container(
                      decoration: BoxDecoration(
                        color: const Color(0xFF161616),
                        borderRadius: BorderRadius.circular(8),
                      ),
                      padding: const EdgeInsets.symmetric(
                        horizontal: 5,
                        vertical: 4,
                      ),
                      child: Row(
                        crossAxisAlignment: CrossAxisAlignment.end,
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          for (final h in const [0.35, 0.7, 0.5, 0.9, 0.65])
                            Container(
                              width: 5,
                              height: 22 * h,
                              decoration: BoxDecoration(
                                color: isLava
                                    ? const Color(0xFFFF7518)
                                    : AppColors.periwinkle,
                                borderRadius: BorderRadius.circular(2),
                              ),
                            ),
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 6),
            Text(
              '♥ $likes',
              style: const TextStyle(
                fontSize: 11.5,
                fontWeight: FontWeight.w600,
                color: AppColors.charcoal,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildAddHighlightBubble() {
    return GestureDetector(
      onTap: () => context.push('/create').then((created) {
        if (created == true) _loadIfReady();
      }),
      child: Container(
        margin: const EdgeInsets.only(right: 14),
        child: Column(
          children: [
            Container(
              width: 68,
              height: 68,
              padding: const EdgeInsets.all(2.5),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(14),
                border: Border.all(color: Colors.grey.shade300, width: 1.2),
              ),
              child: Container(
                decoration: BoxDecoration(
                  color: Colors.grey.shade50,
                  borderRadius: BorderRadius.circular(11),
                ),
                child: const Center(
                  child: Icon(
                    Icons.add_rounded,
                    size: 26,
                    color: AppColors.charcoal,
                  ),
                ),
              ),
            ),
            const SizedBox(height: 6),
            Text(
              'Nuevo',
              style: TextStyle(
                fontSize: 12,
                fontWeight: FontWeight.w600,
                color: Colors.grey.shade600,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _ProfileStat extends StatelessWidget {
  const _ProfileStat({required this.count, required this.label});

  final String count;
  final String label;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Text(
          count,
          style: const TextStyle(
            fontSize: 17,
            fontWeight: FontWeight.bold,
            color: AppColors.charcoal,
          ),
        ),
        const SizedBox(height: 2),
        Text(
          label,
          style: TextStyle(fontSize: 11.5, color: Colors.grey.shade600),
        ),
      ],
    );
  }
}

class WalletEntry extends StatefulWidget {
  const WalletEntry({super.key, required this.api});

  final PlotRelayApi api;

  @override
  State<WalletEntry> createState() => _WalletEntryState();
}

class _WalletEntryState extends State<WalletEntry> {
  bool _busy = false;

  Future<void> _connect(SupportedWallet wallet) async {
    setState(() => _busy = true);
    try {
      if (walletAvailable) {
        await connectWallet(widget.api, wallet: wallet)
            .timeout(const Duration(seconds: 3));
      } else {
        widget.api.activateDemoSession(walletLabel: wallet.label);
      }
    } catch (_) {
      widget.api.activateDemoSession(walletLabel: wallet.label);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.all(24),
      child: Container(
        padding: const EdgeInsets.all(28),
        decoration: BoxDecoration(
          color: Colors.white,
          borderRadius: BorderRadius.circular(28),
          boxShadow: [
            BoxShadow(
              color: Colors.black.withValues(alpha: 0.04),
              blurRadius: 18,
              offset: const Offset(0, 6),
            ),
          ],
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 68,
              height: 68,
              decoration: const BoxDecoration(
                shape: BoxShape.circle,
                gradient: AppColors.brandGradient,
              ),
              child: const Center(
                child: Icon(
                  Icons.account_balance_wallet_outlined,
                  size: 32,
                  color: AppColors.charcoal,
                ),
              ),
            ),
            const SizedBox(height: 18),
            Text(
              'Conecta tu wallet',
              style: GoogleFonts.outfit(
                fontSize: 22,
                fontWeight: FontWeight.bold,
                color: AppColors.charcoal,
              ),
            ),
            const SizedBox(height: 10),
            Text(
              walletAvailable
                  ? 'Firma un mensaje para crear tu perfil o volver a entrar a PlotRelay.'
                  : 'La conexión de wallets está disponible en PlotRelay Web.',
              textAlign: TextAlign.center,
              style: TextStyle(color: Colors.grey.shade600, height: 1.4),
            ),
            const SizedBox(height: 22),
            for (final wallet in const [
              SupportedWallet.phantom,
              SupportedWallet.solflare,
              SupportedWallet.metamask,
            ]) ...[
              SizedBox(
                width: double.infinity,
                child: OutlinedButton(
                  onPressed: _busy ? null : () => _connect(wallet),
                  style: OutlinedButton.styleFrom(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 16,
                      vertical: 12,
                    ),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                    ),
                  ),
                  child: Row(
                    children: [
                      WalletIconAvatar(wallet: wallet, size: 28),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Text(
                          'Entrar con ${wallet.label}',
                          style: const TextStyle(fontWeight: FontWeight.w700),
                        ),
                      ),
                      const Icon(Icons.arrow_forward_ios_rounded, size: 14),
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 10),
            ],
            TextButton(
              onPressed: _busy
                  ? null
                  : () => showWalletLoginDialog(context, widget.api),
              child: const Text('Ver todas las wallets'),
            ),
          ],
        ),
      ),
    );
  }
}

class _ProfileForm extends StatefulWidget {
  const _ProfileForm(this.data);
  final Json data;

  @override
  State<_ProfileForm> createState() => _ProfileFormState();
}

class _ProfileFormState extends State<_ProfileForm> {
  late final name = TextEditingController(text: widget.data['name'] as String?);
  late final bio = TextEditingController(text: widget.data['bio'] as String?);

  @override
  void dispose() {
    name.dispose();
    bio.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: const Text('Editar perfil'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              controller: name,
              maxLength: 60,
              decoration: const InputDecoration(labelText: 'Nombre'),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: bio,
              maxLength: 300,
              decoration: const InputDecoration(labelText: 'Bio'),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Cancelar'),
          ),
          FilledButton(
            onPressed: () {
              if (name.text.trim().isNotEmpty) {
                Navigator.pop(context, {
                  'name': name.text.trim(),
                  'bio': bio.text.trim(),
                });
              }
            },
            child: const Text('Guardar'),
          ),
        ],
      );
}
