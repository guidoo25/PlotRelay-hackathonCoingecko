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

/// Top section of the Home Feed matching socialapp's HomeTopHeader:
/// Dark charcoal curved container (#161616), top bar actions, and horizontal tray.
class HomeTopHeader extends StatelessWidget {
  final List<FeedHighlightItem> highlights;
  final ValueChanged<FeedHighlightItem> onHighlightTap;
  final VoidCallback onAddTap;
  final VoidCallback onNotificationsTap;
  final VoidCallback onWalletTap;
  final VoidCallback onFilterTap;
  final bool isFollowingOnly;
  final bool isSignedIn;

  const HomeTopHeader({
    super.key,
    required this.highlights,
    required this.onHighlightTap,
    required this.onAddTap,
    required this.onNotificationsTap,
    required this.onWalletTap,
    required this.onFilterTap,
    this.isFollowingOnly = false,
    this.isSignedIn = false,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: const BoxDecoration(
        color: Color(0xFF161616),
        borderRadius: BorderRadius.vertical(bottom: Radius.circular(32)),
        boxShadow: [
          BoxShadow(
            color: Colors.black26,
            blurRadius: 16,
            offset: Offset(0, 6),
          ),
        ],
      ),
      child: SafeArea(
        bottom: false,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 8, 20, 14),
              child: Row(
                children: [
                  _HeaderIconButton(
                    icon: isFollowingOnly
                        ? Icons.people_alt_rounded
                        : Icons.grid_view_rounded,
                    tooltip: isFollowingOnly
                        ? 'Mostrando: Siguiendo'
                        : 'Cambiar filtro del feed',
                    onTap: onFilterTap,
                  ),
                  const Spacer(),
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      const Icon(
                        Icons.stacked_line_chart_rounded,
                        color: AppColors.electricLime,
                        size: 20,
                      ),
                      const SizedBox(width: 8),
                      Text(
                        'PlotRelay',
                        style: GoogleFonts.outfit(
                          color: Colors.white,
                          fontSize: 20,
                          fontWeight: FontWeight.w700,
                          letterSpacing: -0.5,
                        ),
                      ),
                    ],
                  ),
                  const Spacer(),
                  _HeaderBadgeButton(
                    icon: Icons.notifications_none_rounded,
                    hasBadge: highlights.length > 1,
                    badgeColor: const Color(0xFFFF4869),
                    onTap: onNotificationsTap,
                  ),
                  const SizedBox(width: 10),
                  _HeaderBadgeButton(
                    icon: Icons.account_balance_wallet_outlined,
                    hasBadge: true,
                    badgeColor: isSignedIn
                        ? AppColors.electricLime
                        : AppColors.dustyRose,
                    isPill: true,
                    onTap: onWalletTap,
                  ),
                ],
              ),
            ),
            SizedBox(
              height: 104,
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
            const SizedBox(height: 12),
          ],
        ),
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
              Container(
                width: 62,
                height: 62,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: const Color(0xFF282828),
                  border: Border.all(
                    color: Colors.white.withValues(alpha: 0.2),
                    width: 1.5,
                  ),
                ),
                child: const Center(
                  child: Icon(
                    Icons.add_rounded,
                    color: Colors.white,
                    size: 28,
                  ),
                ),
              ),
              const SizedBox(height: 8),
              Text(
                item.name,
                style: const TextStyle(
                  color: Colors.white70,
                  fontSize: 12,
                  fontWeight: FontWeight.w500,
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
              padding: const EdgeInsets.all(2.5),
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                gradient: item.hasUnseen
                    ? const LinearGradient(
                        colors: [
                          Color(0xFFFF9A3D),
                          Color(0xFFFF3366),
                          Color(0xFFFFCC00),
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
                  radius: 27,
                  showRing: false,
                ),
              ),
            ),
            const SizedBox(height: 8),
            SizedBox(
              width: 68,
              child: Text(
                item.name,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 12,
                  fontWeight: FontWeight.w500,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _HeaderIconButton extends StatelessWidget {
  final IconData icon;
  final String tooltip;
  final VoidCallback onTap;

  const _HeaderIconButton({
    required this.icon,
    required this.tooltip,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: tooltip,
      child: GestureDetector(
        onTap: onTap,
        child: Container(
          width: 40,
          height: 40,
          decoration: BoxDecoration(
            color: const Color(0xFF262626),
            shape: BoxShape.circle,
            border: Border.all(
              color: Colors.white.withValues(alpha: 0.08),
              width: 1,
            ),
          ),
          child: Center(
            child: Icon(icon, color: Colors.white, size: 20),
          ),
        ),
      ),
    );
  }
}

class _HeaderBadgeButton extends StatelessWidget {
  final IconData icon;
  final bool hasBadge;
  final Color badgeColor;
  final bool isPill;
  final VoidCallback onTap;

  const _HeaderBadgeButton({
    required this.icon,
    this.hasBadge = false,
    this.badgeColor = const Color(0xFFFF4869),
    this.isPill = false,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        width: isPill ? 46 : 40,
        height: 40,
        decoration: BoxDecoration(
          color: const Color(0xFF262626),
          borderRadius: BorderRadius.circular(isPill ? 14 : 20),
          border: Border.all(
            color: Colors.white.withValues(alpha: 0.08),
            width: 1,
          ),
        ),
        child: Stack(
          alignment: Alignment.center,
          children: [
            Icon(icon, color: Colors.white, size: 20),
            if (hasBadge)
              Positioned(
                top: 8,
                right: 9,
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
    );
  }
}
