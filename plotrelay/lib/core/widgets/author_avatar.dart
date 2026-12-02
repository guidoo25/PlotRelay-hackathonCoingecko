import 'package:flutter/material.dart';
import '../../../core/theme/app_colors.dart';

void showErrorSnack(BuildContext context, Object error) {
  final message = error is StateError
      ? error.message
      : 'No se pudo completar la acción. Inténtalo de nuevo.';
  ScaffoldMessenger.of(context).showSnackBar(
    SnackBar(
      content: Text(message),
      behavior: SnackBarBehavior.floating,
      backgroundColor: AppColors.charcoal,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
    ),
  );
}

void showInfoSnack(BuildContext context, String message) {
  ScaffoldMessenger.of(context).showSnackBar(
    SnackBar(
      content: Text(message),
      behavior: SnackBarBehavior.floating,
      backgroundColor: AppColors.charcoal,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
    ),
  );
}

/// Deterministic avatar circle with brand gradient ring for PlotRelay authors.
class AuthorAvatar extends StatelessWidget {
  const AuthorAvatar({
    super.key,
    required this.name,
    this.radius = 20,
    this.showRing = true,
    this.ringColors = const [AppColors.periwinkle, AppColors.dustyRose],
  });

  final String name;
  final double radius;
  final bool showRing;
  final List<Color> ringColors;

  String get _initials {
    final clean = name.trim();
    if (clean.isEmpty) return 'PR';
    final parts = clean.split(RegExp(r'\s+'));
    if (parts.length >= 2) {
      return '${parts.first[0]}${parts[1][0]}'.toUpperCase();
    }
    return clean.substring(0, clean.length >= 2 ? 2 : 1).toUpperCase();
  }

  Color get _bgColor {
    const palette = [
      AppColors.periwinkle,
      AppColors.dustyRose,
      AppColors.sageGreen,
      Color(0xFFD6C8FF),
      Color(0xFFFFD8A8),
    ];
    final hash = name.codeUnits.fold<int>(0, (acc, c) => acc + c);
    return palette[hash % palette.length];
  }

  @override
  Widget build(BuildContext context) {
    final avatar = CircleAvatar(
      radius: radius,
      backgroundColor: _bgColor,
      child: Text(
        _initials,
        style: TextStyle(
          color: AppColors.charcoal,
          fontWeight: FontWeight.w800,
          fontSize: radius * 0.68,
          letterSpacing: -0.2,
        ),
      ),
    );

    if (!showRing) return avatar;

    return Container(
      padding: EdgeInsets.all(radius > 28 ? 3.5 : 2),
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        gradient: LinearGradient(
          colors: ringColors,
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
      child: Container(
        padding: EdgeInsets.all(radius > 28 ? 2 : 1.5),
        decoration: const BoxDecoration(
          shape: BoxShape.circle,
          color: Colors.white,
        ),
        child: avatar,
      ),
    );
  }
}
