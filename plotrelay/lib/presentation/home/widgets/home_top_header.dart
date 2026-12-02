import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';

class FeedHighlightItem {
  const FeedHighlightItem({
    required this.id,
    required this.name,
    this.isCreate = false,
    this.hasUnseen = true,
    this.panelId,
    this.authorId,
    this.subtitle,
  });

  final String id;
  final String name;
  final bool isCreate;
  final bool hasUnseen;
  final String? panelId;
  final String? authorId;
  final String? subtitle;
}

/// Upgraded HomeTopHeader designed using Refcat references:
/// - Phantom iOS (Adding funds, 2026-07-20): Left identity cluster with mark +
///   @wallet/live status subtitle, right circular quick actions.
/// - Binance iOS (Discover / Following feed, 2025-12-29): Integrated feed scope
///   tab switcher ('Comunidad' / 'Siguiendo') with active underline indicator.
/// - Instagram iOS (Switching to following feed, 2026-01-26): Stories tray with
///   corner '+' create badge on the first item and gradient rings.
class HomeTopHeader extends StatelessWidget {
  final List<FeedHighlightItem> highlights;
  final ValueChanged<FeedHighlightItem> onHighlightTap;
  final VoidCallback onAddTap;
  final VoidCallback onAgentTap;
  final VoidCallback onSearchTap;
  final VoidCallback onWalletTap;
  final ValueChanged<bool> onScopeChanged;
  final bool isFollowingOnly;
  final bool isSignedIn;
  final String? walletHandle;

  const HomeTopHeader({
    super.key,
    required this.highlights,
    required this.onHighlightTap,
    required this.onAddTap,
    required this.onAgentTap,
    required this.onSearchTap,
    required this.onWalletTap,
    required this.onScopeChanged,
    this.isFollowingOnly = false,
    this.isSignedIn = false,
    this.walletHandle,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: const BoxDecoration(
        color: Color(0xFF161616),
        borderRadius: BorderRadius.vertical(bottom: Radius.circular(32)),
        boxShadow: [
          BoxShadow(
            color: Color(0x260D0F1C),
            blurRadius: 20,
            offset: Offset(0, 8),
          ),
        ],
      ),
      child: SafeArea(
        bottom: false,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            // 1. Phantom-style Identity & Action Row
            Padding(
              padding: const EdgeInsets.fromLTRB(18, 10, 18, 12),
              child: Row(
                children: [
                  // PlotRelay rounded lime mark
                  GestureDetector(
                    onTap: onWalletTap,
                    child: Container(
                      width: 40,
                      height: 40,
                      padding: const EdgeInsets.all(5),
                      decoration: BoxDecoration(
                        color: const Color(0xFF23242D),
                        shape: BoxShape.circle,
                        border: Border.all(
                          color: Colors.white.withValues(alpha: 0.1),
                        ),
                      ),
                      child: ClipOval(
                        child: Image.asset(
                          'assets/exec-8394d426-b635-4834-85ca-ef006bbc8099.png',
                          fit: BoxFit.contain,
                          errorBuilder: (_, _, _) => const Icon(
                            Icons.stacked_line_chart_rounded,
                            color: AppColors.electricLime,
                            size: 20,
                          ),
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 10),

                  // Two-line identity stack (@handle / Solana Live + PlotRelay)
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Row(
                          children: [
                            Container(
                              width: 6,
                              height: 6,
                              decoration: const BoxDecoration(
                                color: AppColors.electricLime,
                                shape: BoxShape.circle,
                              ),
                            ),
                            const SizedBox(width: 5),
                          ],
                        ),
                        Text(
                          'PlotRelay',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: GoogleFonts.manrope(
                            color: Colors.white,
                            fontSize: 19,
                            fontWeight: FontWeight.w800,
                            letterSpacing: -0.5,
                          ),
                        ),
                      ],
                    ),
                  ),

                  // AI Agent Quick Draft Pill
                  GestureDetector(
                    onTap: onAgentTap,
                    child: Container(
                      height: 36,
                      padding: const EdgeInsets.symmetric(horizontal: 12),
                      decoration: BoxDecoration(
                        gradient: const LinearGradient(
                          colors: [AppColors.violet, Color(0xFF5E3DB3)],
                        ),
                        borderRadius: BorderRadius.circular(999),
                        border: Border.all(
                          color: Colors.white.withValues(alpha: 0.16),
                        ),
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          const Icon(
                            Icons.auto_awesome_rounded,
                            color: AppColors.electricLime,
                            size: 15,
                          ),
                          const SizedBox(width: 5),
                          Text(
                            'Agente',
                            style: GoogleFonts.manrope(
                              color: Colors.white,
                              fontSize: 12,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),

                  // Search circle button (Phantom top-right pattern)
                  _HeaderCircleButton(
                    icon: Icons.search_rounded,
                    tooltip: 'Explorar pools y paneles',
                    onTap: onSearchTap,
                  ),
                  const SizedBox(width: 8),

                  // Wallet / Session button with live badge
                  _HeaderCircleButton(
                    icon: Icons.account_balance_wallet_outlined,
                    tooltip: isSignedIn ? 'Mi Perfil' : 'Conectar wallet',
                    badgeColor: isSignedIn
                        ? AppColors.electricLime
                        : AppColors.dustyRose,
                    onTap: onWalletTap,
                  ),
                ],
              ),
            ),

            // 2. Instagram-style Creators & Solana Pools Tray
            SizedBox(
              height: 98,
              child: ListView.builder(
                scrollDirection: Axis.horizontal,
                padding: const EdgeInsets.symmetric(horizontal: 14),
                itemCount: highlights.length,
                itemBuilder: (context, index) {
                  final item = highlights[index];
                  return _HighlightTrayItem(
                    item: item,
                    onTap: () {
                      if (item.isCreate) {
                        onAddTap();
                      } else {
                        onHighlightTap(item);
                      }
                    },
                  );
                },
              ),
            ),

            // 3. Binance-style Integrated Feed Tabs (Comunidad / Siguiendo)
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 4, 20, 12),
              child: Row(
                children: [
                  _FeedScopeTab(
                    label: 'Comunidad',
                    selected: !isFollowingOnly,
                    onTap: () => onScopeChanged(false),
                  ),
                  const SizedBox(width: 20),
                  _FeedScopeTab(
                    label: 'Siguiendo',
                    selected: isFollowingOnly,
                    hasDot: true,
                    onTap: () => onScopeChanged(true),
                  ),
                  const Spacer(),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 9,
                      vertical: 4,
                    ),
                    decoration: BoxDecoration(
                      color: Colors.white.withValues(alpha: 0.07),
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      'Datos CoinGecko',
                      style: GoogleFonts.manrope(
                        color: Colors.white.withValues(alpha: 0.65),
                        fontSize: 10.5,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _FeedScopeTab extends StatelessWidget {
  const _FeedScopeTab({
    required this.label,
    required this.selected,
    required this.onTap,
    this.hasDot = false,
  });

  final String label;
  final bool selected;
  final bool hasDot;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: onTap,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(
                label,
                style: GoogleFonts.manrope(
                  color: selected
                      ? Colors.white
                      : Colors.white.withValues(alpha: 0.52),
                  fontSize: 14,
                  fontWeight: selected ? FontWeight.w800 : FontWeight.w600,
                ),
              ),
              if (hasDot && !selected) ...[
                const SizedBox(width: 4),
                Container(
                  width: 5,
                  height: 5,
                  decoration: const BoxDecoration(
                    color: AppColors.violet,
                    shape: BoxShape.circle,
                  ),
                ),
              ],
            ],
          ),
          const SizedBox(height: 5),
          AnimatedContainer(
            duration: const Duration(milliseconds: 180),
            width: selected ? 22 : 0,
            height: 3,
            decoration: BoxDecoration(
              color: AppColors.electricLime,
              borderRadius: BorderRadius.circular(2),
            ),
          ),
        ],
      ),
    );
  }
}

class _HighlightTrayItem extends StatelessWidget {
  const _HighlightTrayItem({required this.item, required this.onTap});

  final FeedHighlightItem item;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    if (item.isCreate) {
      return GestureDetector(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8.0),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Stack(
                clipBehavior: Clip.none,
                children: [
                  Container(
                    width: 60,
                    height: 60,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      color: const Color(0xFF252630),
                      border: Border.all(
                        color: Colors.white.withValues(alpha: 0.18),
                        width: 1.5,
                      ),
                    ),
                    child: const Center(
                      child: Icon(
                        Icons.stacked_line_chart_rounded,
                        color: Colors.white,
                        size: 24,
                      ),
                    ),
                  ),
                  Positioned(
                    right: -2,
                    bottom: -2,
                    child: Container(
                      width: 22,
                      height: 22,
                      decoration: BoxDecoration(
                        color: AppColors.violet,
                        shape: BoxShape.circle,
                        border: Border.all(
                          color: const Color(0xFF161616),
                          width: 2,
                        ),
                      ),
                      child: const Icon(
                        Icons.add_rounded,
                        color: Colors.white,
                        size: 14,
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 7),
              Text(
                item.name,
                style: GoogleFonts.manrope(
                  color: Colors.white.withValues(alpha: 0.82),
                  fontSize: 11.5,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      );
    }

    return GestureDetector(
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 8.0),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              padding: const EdgeInsets.all(2.3),
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                gradient: item.hasUnseen
                    ? const LinearGradient(
                        colors: [
                          AppColors.violet,
                          Color(0xFF037EF3),
                          AppColors.electricLime,
                        ],
                        begin: Alignment.topLeft,
                        end: Alignment.bottomRight,
                      )
                    : null,
                color: item.hasUnseen ? null : Colors.grey.shade700,
              ),
              child: Container(
                padding: const EdgeInsets.all(2),
                decoration: const BoxDecoration(
                  shape: BoxShape.circle,
                  color: Color(0xFF161616),
                ),
                child: AuthorAvatar(
                  name: item.name,
                  radius: 26,
                  showRing: false,
                ),
              ),
            ),
            const SizedBox(height: 7),
            SizedBox(
              width: 68,
              child: Text(
                item.name,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: GoogleFonts.manrope(
                  color: Colors.white,
                  fontSize: 11.5,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _HeaderCircleButton extends StatelessWidget {
  final IconData icon;
  final String tooltip;
  final Color? badgeColor;
  final VoidCallback onTap;

  const _HeaderCircleButton({
    required this.icon,
    required this.tooltip,
    required this.onTap,
    this.badgeColor,
  });

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: tooltip,
      child: GestureDetector(
        onTap: onTap,
        child: Container(
          width: 38,
          height: 38,
          decoration: BoxDecoration(
            color: const Color(0xFF23242D),
            shape: BoxShape.circle,
            border: Border.all(
              color: Colors.white.withValues(alpha: 0.08),
              width: 1,
            ),
          ),
          child: Stack(
            alignment: Alignment.center,
            children: [
              Icon(icon, color: Colors.white, size: 19),
              if (badgeColor != null)
                Positioned(
                  top: 8,
                  right: 8,
                  child: Container(
                    width: 7,
                    height: 7,
                    decoration: BoxDecoration(
                      color: badgeColor,
                      shape: BoxShape.circle,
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
