import '../../panels/widgets/mosaic_editor.dart';
import 'dart:ui';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';

import '../../../api.dart';
import '../../../core/services/home_screen_pin_service.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';
import '../../panels/screens/panel_editor_screen.dart';
import '../../panels/widgets/market_chart.dart';
import 'comments_bottom_sheet.dart';

/// Unified Social Feed Post Card combining socialapp's rounded white card,
/// floating glassmorphic action pill, Binance-style token metric chips,
/// and 1-tap Remix action.
class PostCard extends StatefulWidget {
  const PostCard({
    super.key,
    required this.api,
    required this.post,
    required this.onChange,
    this.connect,
    this.showPinToHome = false,
  });

  final PlotRelayApi api;
  final Json post;
  final VoidCallback onChange;
  final VoidCallback? connect;
  final bool showPinToHome;

  @override
  State<PostCard> createState() => _PostCardState();
}

class _PostCardState extends State<PostCard>
    with SingleTickerProviderStateMixin {
  final GlobalKey _boardBoundaryKey = GlobalKey();
  bool _pinning = false;
  late PageController _pageController;
  int _activePageIndex = 0;
  bool _isExpanded = false;
  late bool _isLiked;
  late int _likes;
  late bool _isSaved;
  late int _commentCount;

  bool _showBurstHeart = false;
  late AnimationController _heartAnimController;
  late Animation<double> _heartScaleAnimation;

  @override
  void initState() {
    super.initState();
    _pageController = PageController();
    _syncFromPost();

    _heartAnimController = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 600),
    );
    _heartScaleAnimation =
        TweenSequence<double>([
          TweenSequenceItem(tween: Tween(begin: 0.0, end: 1.3), weight: 40),
          TweenSequenceItem(tween: Tween(begin: 1.3, end: 1.0), weight: 30),
          TweenSequenceItem(tween: Tween(begin: 1.0, end: 0.0), weight: 30),
        ]).animate(
          CurvedAnimation(
            parent: _heartAnimController,
            curve: Curves.easeInOutBack,
          ),
        );

    _heartAnimController.addStatusListener((status) {
      if (status == AnimationStatus.completed && mounted) {
        setState(() => _showBurstHeart = false);
      }
    });
  }

  @override
  void didUpdateWidget(covariant PostCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.post != widget.post) {
      _syncFromPost();
    }
  }

  void _syncFromPost() {
    _isLiked = widget.post['liked'] == true;
    _likes = (widget.post['likeCount'] as num?)?.toInt() ?? 0;
    _isSaved = widget.post['saved'] == true;
    _commentCount = (widget.post['commentCount'] as num?)?.toInt() ?? 0;
  }

  @override
  void dispose() {
    _pageController.dispose();
    _heartAnimController.dispose();
    super.dispose();
  }

  Future<void> _react(String kind, bool active) async {
    if (widget.api.profile == null) {
      if (widget.connect case final callback?) {
        callback();
      } else {
        showInfoSnack(context, 'Conecta tu wallet para interactuar.');
      }
      return;
    }

    final id = widget.post['id'] as String;
    setState(() {
      if (kind == 'like') {
        _isLiked = !active;
        _likes = (_likes + (active ? -1 : 1)).clamp(0, 1 << 30);
      } else {
        _isSaved = !active;
      }
    });

    try {
      await widget.api.request(
        'dashboards/$id/actions/$kind',
        method: active ? 'DELETE' : 'PUT',
      );
      widget.onChange();
    } catch (error) {
      if (mounted) {
        _syncFromPost();
        setState(() {});
        showErrorSnack(context, error);
      }
    }
  }

  void _onDoubleTap() {
    if (!_isLiked) {
      _react('like', false);
    }
    setState(() => _showBurstHeart = true);
    _heartAnimController.forward(from: 0.0);
  }

  Future<void> _shareLink() async {
    final id = widget.post['id'] as String;
    final origin = kIsWeb
        ? Uri.base.origin
        : const String.fromEnvironment('PLOTRELAY_WEB_URL');
    if (origin.isEmpty) {
      showInfoSnack(context, 'Enlace del panel: /panel/$id');
      return;
    }
    await Clipboard.setData(ClipboardData(text: '$origin/?panel=$id'));
    if (mounted) {
      showInfoSnack(context, 'Enlace copiado al portapapeles');
    }
  }

  void _openComments() {
    final id = widget.post['id'] as String;
    final title = widget.post['title'] as String? ?? 'Panel';
    CommentsBottomSheet.show(
      context,
      api: widget.api,
      panelId: id,
      panelTitle: title,
      onCommentAdded: () {
        if (mounted) {
          setState(() => _commentCount += 1);
        }
        widget.onChange();
      },
    );
  }

  Future<void> _remixPanel() async {
    if (!widget.api.isAuthenticated) {
      widget.api.activateDemoSession();
    }
    final remixed = await Navigator.of(context).push<bool>(
      MaterialPageRoute(
        builder: (_) =>
            PanelEditorScreen(api: widget.api, original: widget.post),
      ),
    );
    if (remixed == true) {
      widget.onChange();
    }
  }

  void _openDetail() {
    final id = widget.post['id'] as String;
    context.push('/panel/$id');
  }

  String _formatNumber(int count) {
    if (count >= 1000) {
      final formatted = (count / 1000).toStringAsFixed(1);
      return formatted.endsWith('.0') ? '${(count ~/ 1000)}k' : '${formatted}k';
    }
    return count.toString();
  }

  String _formatTimeAgo(dynamic raw) {
    if (raw is! String) return 'En vivo';
    final dt = DateTime.tryParse(raw)?.toLocal();
    if (dt == null) return 'En vivo';
    final diff = DateTime.now().difference(dt);
    if (diff.inMinutes < 1) return 'Ahora';
    if (diff.inHours < 1) return 'Hace ${diff.inMinutes}m';
    if (diff.inDays < 1) return 'Hace ${diff.inHours}h';
    return 'Hace ${diff.inDays}d';
  }

  String _buildSubtitle(List<Json> charts) {
    final time = _formatTimeAgo(widget.post['publishedAt']);
    final isRemix = widget.post['originalId'] != null;
    if (charts.isNotEmpty) {
      final metric = charts.first['metric'] as String?;
      final label = metricNames[metric] ?? 'Solana Pool';
      return isRemix ? '$time • Remix • $label' : '$time • $label';
    }
    return isRemix ? '$time • Remix' : time;
  }

  @override
  Widget build(BuildContext context) {
    final author = widget.post['author'] as Json?;
    final authorId = author?['id'] as String?;
    final name = author?['name'] as String? ?? 'PlotRelay';
    final title = widget.post['title'] as String? ?? 'Panel';
    final charts = panelCharts(widget.post);

    return Container(
      margin: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(28),
        border: Border.all(color: AppColors.lightBorder.withValues(alpha: 0.7)),
        boxShadow: const [
          BoxShadow(
            color: Color(0x0D0D0F1C),
            blurRadius: 20,
            offset: Offset(0, 6),
          ),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // 1. Author Header
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 14, 14, 12),
            child: Row(
              children: [
                GestureDetector(
                  onTap: authorId == null
                      ? null
                      : () => context.push('/profile/$authorId'),
                  child: AuthorAvatar(
                    name: name,
                    radius: 19,
                    ringColors: const [
                      AppColors.violet,
                      AppColors.electricLime,
                    ],
                  ),
                ),
                const SizedBox(width: 11),
                Expanded(
                  child: GestureDetector(
                    onTap: authorId == null
                        ? null
                        : () => context.push('/profile/$authorId'),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          name,
                          style: GoogleFonts.manrope(
                            fontSize: 15,
                            fontWeight: FontWeight.w800,
                            color: AppColors.ink,
                          ),
                        ),
                        const SizedBox(height: 1),
                        Text(
                          _buildSubtitle(charts),
                          style: GoogleFonts.manrope(
                            fontSize: 12,
                            color: AppColors.lightTextSecondary,
                          ),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                        ),
                      ],
                    ),
                  ),
                ),
                IconButton(
                  tooltip: _isSaved ? 'Quitar de guardados' : 'Guardar',
                  icon: Icon(
                    _isSaved
                        ? Icons.bookmark_rounded
                        : Icons.bookmark_border_rounded,
                    color: _isSaved
                        ? AppColors.black
                        : AppColors.lightTextSecondary,
                    size: 23,
                  ),
                  onPressed: () => _react('save', _isSaved),
                ),
              ],
            ),
          ),

          // 2. Dark Chart Media Carousel + Floating Action Pill
          if (widget.post['spec']?['blocks'] is List)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 12),
              child: RepaintBoundary(
                key: _boardBoundaryKey,
                child: MosaicGrid(
                  blocks: layoutFor(widget.post),
                  api: widget.api,
                ),
              ),
            )
          else if (charts.isNotEmpty)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 12),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(24),
                child: Stack(
                  alignment: Alignment.center,
                  children: [
                    RepaintBoundary(
                      key: _boardBoundaryKey,
                      child: GestureDetector(
                        onDoubleTap: _onDoubleTap,
                        onTap: _openDetail,
                        child: SizedBox(
                          height: 256,
                          width: double.infinity,
                          child: PageView.builder(
                            controller: _pageController,
                            itemCount: charts.length,
                            onPageChanged: (idx) {
                              setState(() => _activePageIndex = idx);
                            },
                            itemBuilder: (context, index) => MarketChart(
                              api: widget.api,
                              chart: charts[index],
                              height: 170,
                              borderRadius: 24,
                            ),
                          ),
                        ),
                      ),
                    ),
                    if (_showBurstHeart)
                      ScaleTransition(
                        scale: _heartScaleAnimation,
                        child: const Icon(
                          Icons.favorite_rounded,
                          color: Colors.white,
                          size: 88,
                        ),
                      ),
                    if (charts.length > 1)
                      Positioned(
                        left: 18,
                        bottom: 18,
                        child: Row(
                          children: List.generate(
                            charts.length,
                            (index) => AnimatedContainer(
                              duration: const Duration(milliseconds: 200),
                              margin: const EdgeInsets.only(right: 5),
                              width: _activePageIndex == index ? 22 : 6,
                              height: 6,
                              decoration: BoxDecoration(
                                color: _activePageIndex == index
                                    ? AppColors.electricLime
                                    : Colors.white.withValues(alpha: 0.45),
                                borderRadius: BorderRadius.circular(4),
                              ),
                            ),
                          ),
                        ),
                      ),
                    Positioned(
                      right: 12,
                      bottom: 14,
                      child: _FloatingActionPill(
                        isLiked: _isLiked,
                        likesLabel: _formatNumber(_likes),
                        commentsLabel: _commentCount.toString(),
                        onShareTap: _shareLink,
                        onCommentsTap: _openComments,
                        onLikeTap: () => _react('like', _isLiked),
                      ),
                    ),
                  ],
                ),
              ),
            ),

          // 3. Binance-style Metric Pills + 1-Tap Remix Button
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
            child: Wrap(
              spacing: 8,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                if (charts.isNotEmpty)
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    decoration: BoxDecoration(
                      color: AppColors.lightSurfaceVariant,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      metricNames[charts.first['metric']] ?? 'Solana Pool',
                      style: GoogleFonts.manrope(
                        fontSize: 11.5,
                        fontWeight: FontWeight.w700,
                        color: AppColors.ink,
                      ),
                    ),
                  ),
                GestureDetector(
                  onTap: _remixPanel,
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    decoration: BoxDecoration(
                      color: AppColors.violetSoft,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(
                          Icons.fork_right_rounded,
                          size: 14,
                          color: AppColors.violet700,
                        ),
                        const SizedBox(width: 4),
                        Text(
                          'Reutilizar panel',
                          style: GoogleFonts.manrope(
                            fontSize: 11.5,
                            fontWeight: FontWeight.w700,
                            color: AppColors.violet700,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
                if (widget.showPinToHome)
                  GestureDetector(
                    onTap: _pinning
                        ? null
                        : () async {
                            setState(() => _pinning = true);
                            final allCharts = layoutFor(widget.post)
                                .expand((b) => cells(b))
                                .map((c) => c['chart'] as Json)
                                .toList();
                            final pool = allCharts.isNotEmpty
                                ? allCharts.first['pool'] as String?
                                : null;
                            await pinPanelToHomeScreen(
                              context,
                              boundaryKey: _boardBoundaryKey,
                              panelId: widget.post['id'] as String,
                              title: title,
                              panel: widget.post,
                              pool: pool,
                              apiBase: widget.api.base,
                            );
                            if (mounted) {
                              setState(() => _pinning = false);
                            }
                          },
                    child: Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 5,
                      ),
                      decoration: BoxDecoration(
                        color: const Color(0xFF161616),
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          const Icon(
                            Icons.add_to_home_screen_rounded,
                            size: 14,
                            color: AppColors.electricLime,
                          ),
                          const SizedBox(width: 4),
                          Text(
                            _pinning ? 'Enviando…' : 'Mandar a Home',
                            style: GoogleFonts.manrope(
                              fontSize: 11.5,
                              fontWeight: FontWeight.w700,
                              color: Colors.white,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
              ],
            ),
          ),

          // 4. Title & Expandable Description
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
            child: InkWell(
              onTap: _openDetail,
              borderRadius: BorderRadius.circular(12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text.rich(
                    TextSpan(
                      style: GoogleFonts.manrope(
                        fontSize: 15.5,
                        color: AppColors.ink,
                        fontWeight: FontWeight.w800,
                        height: 1.35,
                      ),
                      children: [
                        TextSpan(
                          text: _isExpanded || title.length <= 75
                              ? title
                              : '${title.substring(0, 75)}... ',
                        ),
                        if (title.length > 75 && !_isExpanded)
                          WidgetSpan(
                            child: GestureDetector(
                              onTap: () => setState(() => _isExpanded = true),
                              child: Text(
                                'ver más',
                                style: GoogleFonts.manrope(
                                  fontSize: 13.5,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.violet,
                                ),
                              ),
                            ),
                          ),
                      ],
                    ),
                  ),
                  if (charts.isEmpty) ...[
                    const SizedBox(height: 10),
                    Row(
                      children: [
                        _MiniFeedbackButton(
                          icon: _isLiked
                              ? Icons.favorite_rounded
                              : Icons.favorite_border_rounded,
                          color: _isLiked
                              ? const Color(0xFFFF4869)
                              : AppColors.ink,
                          label: _formatNumber(_likes),
                          onTap: () => _react('like', _isLiked),
                        ),
                        const SizedBox(width: 14),
                        _MiniFeedbackButton(
                          icon: Icons.chat_bubble_outline_rounded,
                          color: AppColors.ink,
                          label: '$_commentCount',
                          onTap: _openComments,
                        ),
                        const SizedBox(width: 14),
                        _MiniFeedbackButton(
                          icon: Icons.near_me_rounded,
                          color: AppColors.ink,
                          label: 'Compartir',
                          onTap: _shareLink,
                        ),
                      ],
                    ),
                  ],
                ],
              ),
            ),
          ),

          // 5. Comments Snippet Bar
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 14),
            child: GestureDetector(
              onTap: _openComments,
              child: Row(
                children: [
                  Icon(
                    Icons.chat_bubble_outline_rounded,
                    size: 14,
                    color: Colors.grey.shade500,
                  ),
                  const SizedBox(width: 6),
                  Text(
                    _commentCount == 0
                        ? 'Añadir un comentario...'
                        : 'Ver los $_commentCount comentarios',
                    style: GoogleFonts.manrope(
                      fontSize: 12.5,
                      color: AppColors.lightTextSecondary,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const Spacer(),
                  Text(
                    '${charts.length} ${charts.length == 1 ? 'gráfico' : 'gráficos'}',
                    style: GoogleFonts.manrope(
                      fontSize: 11.5,
                      color: AppColors.lightTextMuted,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _FloatingActionPill extends StatelessWidget {
  const _FloatingActionPill({
    required this.isLiked,
    required this.likesLabel,
    required this.commentsLabel,
    required this.onShareTap,
    required this.onCommentsTap,
    required this.onLikeTap,
  });

  final bool isLiked;
  final String likesLabel;
  final String commentsLabel;
  final VoidCallback onShareTap;
  final VoidCallback onCommentsTap;
  final VoidCallback onLikeTap;

  @override
  Widget build(BuildContext context) {
    return ClipRRect(
      borderRadius: BorderRadius.circular(28),
      child: BackdropFilter(
        filter: ImageFilter.blur(sigmaX: 10, sigmaY: 10),
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 10),
          decoration: BoxDecoration(
            color: Colors.black.withValues(alpha: 0.48),
            borderRadius: BorderRadius.circular(28),
            border: Border.all(
              color: Colors.white.withValues(alpha: 0.18),
              width: 1,
            ),
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              GestureDetector(
                onTap: onShareTap,
                child: const Padding(
                  padding: EdgeInsets.symmetric(vertical: 5),
                  child: Icon(
                    Icons.near_me_rounded,
                    color: Colors.white,
                    size: 20,
                  ),
                ),
              ),
              const SizedBox(height: 8),
              GestureDetector(
                onTap: onCommentsTap,
                child: Padding(
                  padding: const EdgeInsets.symmetric(vertical: 4),
                  child: Column(
                    children: [
                      const Icon(
                        Icons.chat_bubble_outline_rounded,
                        color: Colors.white,
                        size: 19,
                      ),
                      const SizedBox(height: 2),
                      Text(
                        commentsLabel,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 11,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 8),
              GestureDetector(
                onTap: onLikeTap,
                child: Padding(
                  padding: const EdgeInsets.symmetric(vertical: 4),
                  child: Column(
                    children: [
                      AnimatedScale(
                        duration: const Duration(milliseconds: 150),
                        scale: isLiked ? 1.15 : 1.0,
                        child: Icon(
                          isLiked
                              ? Icons.favorite_rounded
                              : Icons.favorite_border_rounded,
                          color: isLiked
                              ? const Color(0xFFFF4869)
                              : Colors.white,
                          size: 21,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        likesLabel,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 11,
                          fontWeight: FontWeight.w600,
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
    );
  }
}

class _MiniFeedbackButton extends StatelessWidget {
  const _MiniFeedbackButton({
    required this.icon,
    required this.color,
    required this.label,
    required this.onTap,
  });

  final IconData icon;
  final Color color;
  final String label;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 18, color: color),
          const SizedBox(width: 4),
          Text(
            label,
            style: TextStyle(
              fontSize: 12.5,
              fontWeight: FontWeight.w600,
              color: color,
            ),
          ),
        ],
      ),
    );
  }
}
