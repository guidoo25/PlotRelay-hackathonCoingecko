import 'package:flutter/material.dart';

import '../../../core/theme/app_colors.dart';

enum HeaderSection { home, saved, community, profile }

class HeaderColorTransition extends StatelessWidget {
  const HeaderColorTransition({
    super.key,
    required this.section,
    required this.child,
  });

  static final _otherColors = [
    AppColors.violet700,
    Color.lerp(AppColors.orbitBlue, AppColors.ink, 0.58)!,
    Color.lerp(AppColors.electricLime, AppColors.ink, 0.82)!,
  ]..shuffle();

  static Color colorFor(HeaderSection section) => switch (section) {
    HeaderSection.home => AppColors.black,
    _ => _otherColors[section.index - 1],
  };

  final HeaderSection section;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return TweenAnimationBuilder<Color?>(
      tween: ColorTween(end: colorFor(section)),
      duration: MediaQuery.disableAnimationsOf(context)
          ? Duration.zero
          : const Duration(milliseconds: 280),
      curve: Curves.easeOutCubic,
      child: child,
      builder: (context, color, child) =>
          _HeaderColor(color: color!, child: child!),
    );
  }
}

class _HeaderColor extends InheritedWidget {
  const _HeaderColor({required this.color, required super.child});

  final Color color;

  static Color? of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<_HeaderColor>()?.color;

  @override
  bool updateShouldNotify(_HeaderColor oldWidget) => color != oldWidget.color;
}

class HeaderSurface extends StatelessWidget {
  const HeaderSurface({super.key, required this.section, required this.child});

  final HeaderSection section;

  final Widget child;

  @override
  Widget build(BuildContext context) {
    final sectionColor = HeaderColorTransition.colorFor(section);
    return Container(
      decoration: BoxDecoration(
        color: section == HeaderSection.home
            ? sectionColor
            : _HeaderColor.of(context) ?? sectionColor,
        borderRadius: const BorderRadius.vertical(bottom: Radius.circular(32)),
        boxShadow: const [
          BoxShadow(
            color: Color(0x260D0F1C),
            blurRadius: 20,
            offset: Offset(0, 8),
          ),
        ],
      ),
      child: SafeArea(bottom: false, child: child),
    );
  }
}

class SectionHeader extends StatelessWidget implements PreferredSizeWidget {
  const SectionHeader({
    super.key,
    required this.title,
    required this.section,
    this.actions = const [],
  });

  final String title;
  final HeaderSection section;
  final List<Widget> actions;

  @override
  Size get preferredSize => const Size.fromHeight(64);

  @override
  Widget build(BuildContext context) {
    return HeaderSurface(
      section: section,
      child: Theme(
        data: Theme.of(
          context,
        ).copyWith(iconTheme: const IconThemeData(color: Colors.white)),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 18),
          child: Row(
            children: [
              const Icon(
                Icons.stacked_line_chart_rounded,
                color: AppColors.electricLime,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  title,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 19,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
              ...actions,
            ],
          ),
        ),
      ),
    );
  }
}
