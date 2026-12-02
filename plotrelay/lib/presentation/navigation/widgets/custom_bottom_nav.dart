import 'dart:ui';
import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';

import '../../../api.dart';
import '../../../core/router/app_router.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';
import '../cubit/navbar_cubit.dart';

/// Floating dynamic mutating bottom navigation bar copied from socialapp
/// and connected to PlotRelay routes & PlotRelayApi session.
class CustomBottomNav extends StatelessWidget {
  const CustomBottomNav({super.key, required this.api});

  final PlotRelayApi api;

  void _handleBack(BuildContext context, NavbarState state) {
    if (state.onBackTap != null) {
      state.onBackTap!();
      return;
    }

    if (shellNavigatorKey.currentState != null &&
        shellNavigatorKey.currentState!.canPop()) {
      shellNavigatorKey.currentState!.pop();
      context.read<NavbarCubit>().resetToNormal();
      return;
    }

    if (rootNavigatorKey.currentState != null &&
        rootNavigatorKey.currentState!.canPop()) {
      rootNavigatorKey.currentState!.pop();
      context.read<NavbarCubit>().resetToNormal();
      return;
    }

    if (context.canPop()) {
      context.pop();
      context.read<NavbarCubit>().resetToNormal();
      return;
    }

    if (state.backRoute != null && state.backRoute!.isNotEmpty) {
      context.go(state.backRoute!);
      context.read<NavbarCubit>().resetToNormal();
      return;
    }

    context.go('/home');
    context.read<NavbarCubit>().resetToNormal();
  }

  void _onTabSelected(BuildContext context, int index) {
    context.read<NavbarCubit>().setTabIndex(index);
    switch (index) {
      case 0:
        context.go('/home');
        break;
      case 1:
        context.go('/saved');
        break;
      case 2:
        context.go('/explore');
        break;
      case 3:
        context.go('/profile');
        break;
    }
  }

  void _openCreateSheet(BuildContext context) {
    showModalBottomSheet(
      context: context,
      backgroundColor: Colors.transparent,
      isScrollControlled: true,
      builder: (sheetContext) => _CreateQuickActionModal(
        isSignedIn: api.isAuthenticated,
        onActionSelected: (actionName) {
          Navigator.pop(sheetContext);
          if (actionName == 'panel') {
            if (!api.isAuthenticated) {
              context.read<NavbarCubit>().setTabIndex(3);
              context.go('/profile');
              showInfoSnack(
                context,
                'Conecta tu wallet para crear y publicar un panel.',
              );
              return;
            }
            context.push('/create');
          } else if (actionName == 'explore') {
            context.read<NavbarCubit>().setTabIndex(2);
            context.go('/explore');
          } else if (actionName == 'saved') {
            context.read<NavbarCubit>().setTabIndex(1);
            context.go('/saved');
          } else if (actionName == 'wallet') {
            context.read<NavbarCubit>().setTabIndex(3);
            context.go('/profile');
          }
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return BlocBuilder<NavbarCubit, NavbarState>(
      builder: (context, state) {
        if (state.mode == NavbarMode.hidden) {
          return const SizedBox.shrink();
        }

        final bottomPadding = MediaQuery.of(context).padding.bottom;

        return SafeArea(
          top: false,
          child: Center(
            heightFactor: 1.0,
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 520),
              child: Padding(
                padding: EdgeInsets.fromLTRB(
                  16,
                  0,
                  16,
                  bottomPadding > 0 ? 8 : 14,
                ),
                child: AnimatedContainer(
                  duration: const Duration(milliseconds: 250),
                  curve: Curves.easeOutCubic,
                  height: 64,
                  decoration: BoxDecoration(
                    color: Colors.white.withValues(alpha: 0.96),
                    borderRadius: BorderRadius.circular(36),
                    boxShadow: [
                      BoxShadow(
                        color: Colors.black.withValues(alpha: 0.08),
                        blurRadius: 24,
                        offset: const Offset(0, 4),
                      ),
                      BoxShadow(
                        color: Colors.black.withValues(alpha: 0.03),
                        blurRadius: 8,
                        offset: const Offset(0, 1),
                      ),
                    ],
                    border: Border.all(
                      color: Colors.black.withValues(alpha: 0.05),
                      width: 1,
                    ),
                  ),
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(36),
                    child: BackdropFilter(
                      filter: ImageFilter.blur(sigmaX: 16, sigmaY: 16),
                      child: AnimatedSwitcher(
                        duration: const Duration(milliseconds: 220),
                        transitionBuilder: (child, animation) {
                          return FadeTransition(
                            opacity: animation,
                            child: SlideTransition(
                              position: Tween<Offset>(
                                begin: const Offset(0, 0.1),
                                end: Offset.zero,
                              ).animate(animation),
                              child: child,
                            ),
                          );
                        },
                        child: state.mode == NavbarMode.normal
                            ? _buildNormalBar(context, state)
                            : _buildMutatedBar(context, state),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        );
      },
    );
  }

  Widget _buildNormalBar(BuildContext context, NavbarState state) {
    return ListenableBuilder(
      key: const ValueKey('normal_bar'),
      listenable: api,
      builder: (context, _) {
        final profileName = api.profile?['name'] as String?;
        return Row(
          mainAxisAlignment: MainAxisAlignment.spaceEvenly,
          crossAxisAlignment: CrossAxisAlignment.center,
          children: [
            _NavIconButton(
              icon: state.currentIndex == 0
                  ? Icons.home_rounded
                  : Icons.home_outlined,
              label: 'Feed',
              isActive: state.currentIndex == 0,
              onTap: () => _onTabSelected(context, 0),
            ),
            _NavIconButton(
              icon: state.currentIndex == 1
                  ? Icons.bookmark_rounded
                  : Icons.bookmark_border_rounded,
              label: 'Guardados',
              isActive: state.currentIndex == 1,
              onTap: () => _onTabSelected(context, 1),
            ),
            Tooltip(
              message: 'Crear panel',
              child: GestureDetector(
                onTap: () => _openCreateSheet(context),
                child: Container(
                  width: 46,
                  height: 46,
                  decoration: BoxDecoration(
                    color: AppColors.charcoal,
                    shape: BoxShape.circle,
                    boxShadow: [
                      BoxShadow(
                        color: AppColors.charcoal.withValues(alpha: 0.35),
                        blurRadius: 12,
                        offset: const Offset(0, 4),
                      ),
                    ],
                  ),
                  child: const Center(
                    child: Icon(Icons.add_rounded, color: Colors.white, size: 26),
                  ),
                ),
              ),
            ),
            _NavIconButton(
              icon: state.currentIndex == 2
                  ? Icons.hexagon_rounded
                  : Icons.hexagon_outlined,
              label: 'Explorar',
              isActive: state.currentIndex == 2,
              onTap: () => _onTabSelected(context, 2),
            ),
            _NavAvatarButton(
              name: profileName,
              isActive: state.currentIndex == 3,
              onTap: () => _onTabSelected(context, 3),
            ),
          ],
        );
      },
    );
  }

  Widget _buildMutatedBar(BuildContext context, NavbarState state) {
    return Padding(
      key: const ValueKey('mutated_bar'),
      padding: const EdgeInsets.symmetric(horizontal: 14),
      child: Row(
        children: [
          Material(
            color: Colors.transparent,
            child: InkWell(
              onTap: () => _handleBack(context, state),
              borderRadius: BorderRadius.circular(22),
              child: Container(
                width: 42,
                height: 42,
                decoration: BoxDecoration(
                  color: AppColors.charcoal.withValues(alpha: 0.06),
                  shape: BoxShape.circle,
                ),
                child: const Center(
                  child: Icon(
                    Icons.arrow_back_ios_new_rounded,
                    color: AppColors.charcoal,
                    size: 18,
                  ),
                ),
              ),
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: state.customWidget ??
                Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      state.title ?? 'Detalles',
                      style: const TextStyle(
                        color: AppColors.charcoal,
                        fontSize: 15,
                        fontWeight: FontWeight.w600,
                        letterSpacing: -0.2,
                      ),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                  ],
                ),
          ),
          if (state.trailingAction != null || state.trailingIcon != null)
            Material(
              color: Colors.transparent,
              child: InkWell(
                onTap: state.trailingAction ?? () {},
                borderRadius: BorderRadius.circular(22),
                child: Container(
                  width: 42,
                  height: 42,
                  decoration: BoxDecoration(
                    color: AppColors.charcoal,
                    shape: BoxShape.circle,
                    boxShadow: [
                      BoxShadow(
                        color: AppColors.charcoal.withValues(alpha: 0.25),
                        blurRadius: 8,
                        offset: const Offset(0, 3),
                      ),
                    ],
                  ),
                  child: Center(
                    child: Icon(
                      state.trailingIcon ?? Icons.share_rounded,
                      color: Colors.white,
                      size: 20,
                    ),
                  ),
                ),
              ),
            )
          else
            const SizedBox(width: 42),
        ],
      ),
    );
  }
}

class _NavIconButton extends StatelessWidget {
  final IconData icon;
  final String label;
  final bool isActive;
  final VoidCallback onTap;

  const _NavIconButton({
    required this.icon,
    required this.label,
    required this.isActive,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Semantics(
      label: label,
      button: true,
      selected: isActive,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: onTap,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 180),
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                icon,
                size: 26,
                color: isActive ? AppColors.periwinkle : Colors.grey.shade400,
              ),
              const SizedBox(height: 3),
              AnimatedContainer(
                duration: const Duration(milliseconds: 180),
                width: isActive ? 5 : 0,
                height: isActive ? 5 : 0,
                decoration: const BoxDecoration(
                  color: AppColors.periwinkle,
                  shape: BoxShape.circle,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _NavAvatarButton extends StatelessWidget {
  final String? name;
  final bool isActive;
  final VoidCallback onTap;

  const _NavAvatarButton({
    required this.name,
    required this.isActive,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Semantics(
      label: 'Perfil',
      button: true,
      selected: isActive,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: onTap,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 180),
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                padding: const EdgeInsets.all(2),
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  border: Border.all(
                    color: isActive ? AppColors.periwinkle : Colors.transparent,
                    width: 2,
                  ),
                ),
                child: name != null
                    ? AuthorAvatar(name: name!, radius: 13, showRing: false)
                    : CircleAvatar(
                        radius: 13,
                        backgroundColor: Colors.grey.shade200,
                        child: Icon(
                          Icons.person_outline_rounded,
                          size: 16,
                          color: Colors.grey.shade700,
                        ),
                      ),
              ),
              const SizedBox(height: 2),
              AnimatedContainer(
                duration: const Duration(milliseconds: 180),
                width: isActive ? 5 : 0,
                height: isActive ? 5 : 0,
                decoration: const BoxDecoration(
                  color: AppColors.periwinkle,
                  shape: BoxShape.circle,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _CreateQuickActionModal extends StatelessWidget {
  final ValueChanged<String> onActionSelected;
  final bool isSignedIn;

  const _CreateQuickActionModal({
    required this.onActionSelected,
    required this.isSignedIn,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.fromLTRB(24, 16, 24, 32),
      decoration: const BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            width: 40,
            height: 4,
            decoration: BoxDecoration(
              color: Colors.grey.shade300,
              borderRadius: BorderRadius.circular(2),
            ),
          ),
          const SizedBox(height: 20),
          const Text(
            'Crear en PlotRelay',
            style: TextStyle(
              fontSize: 18,
              fontWeight: FontWeight.bold,
              color: AppColors.charcoal,
            ),
          ),
          const SizedBox(height: 24),
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceAround,
            children: [
              _ActionTile(
                icon: Icons.stacked_line_chart_rounded,
                label: 'Nuevo Panel',
                color: AppColors.electricLime,
                onTap: () => onActionSelected('panel'),
              ),
              _ActionTile(
                icon: Icons.hexagon_outlined,
                label: 'Pools Solana',
                color: AppColors.periwinkle,
                onTap: () => onActionSelected('explore'),
              ),
              _ActionTile(
                icon: Icons.bookmark_rounded,
                label: 'Guardados',
                color: AppColors.sageGreen,
                onTap: () => onActionSelected('saved'),
              ),
              _ActionTile(
                icon: Icons.account_balance_wallet_outlined,
                label: isSignedIn ? 'Mi Perfil' : 'Wallet',
                color: AppColors.dustyRose,
                onTap: () => onActionSelected('wallet'),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _ActionTile extends StatelessWidget {
  final IconData icon;
  final String label;
  final Color color;
  final VoidCallback onTap;

  const _ActionTile({
    required this.icon,
    required this.label,
    required this.color,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(16),
      child: Padding(
        padding: const EdgeInsets.all(8.0),
        child: Column(
          children: [
            Container(
              width: 54,
              height: 54,
              decoration: BoxDecoration(
                color: color.withValues(alpha: 0.28),
                shape: BoxShape.circle,
              ),
              child: Center(
                child: Icon(icon, color: AppColors.charcoal, size: 26),
              ),
            ),
            const SizedBox(height: 8),
            Text(
              label,
              style: const TextStyle(
                fontSize: 12,
                fontWeight: FontWeight.w500,
                color: AppColors.charcoal,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
