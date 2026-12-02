import 'package:flutter/material.dart';

/// Unified color palette combining OrbitQuest violet (#7552CC),
/// PlotRelay electric lime (#B8FF8D), and socialapp light surfaces (#F6F7F9).
abstract final class AppColors {
  // --- Brand Core Pillars ---
  static const Color violet = Color(0xFF7552CC);
  static const Color violet700 = Color(0xFF523599);
  static const Color violetSoft = Color(0xFFF4F0FC);
  static const Color orbitBlue = Color(0xFF037EF3);

  static const Color periwinkle = Color(0xFF9E9EC2);
  static const Color dustyRose = Color(0xFFE5AFAF);
  static const Color sageGreen = Color(0xFFC2D8BE);
  static const Color charcoal = Color(0xFF161616);
  static const Color ink = Color(0xFF0D0F1C);
  static const Color electricLime = Color(0xFFB8FF8D);
  static const Color black = Color(0xFF252630);
  // --- Semantic Brand Role Aliases ---
  static const Color primary = violet;
  static const Color primaryLight = Color(0xFF957BD7);
  static const Color primaryDark = violet700;
  static const Color primaryContainer = violetSoft;
  static const Color onPrimary = Colors.white;
  static const Color onPrimaryContainer = violet700;

  static const Color secondary = dustyRose;
  static const Color secondaryLight = Color(0xFFECC2C2);
  static const Color secondaryDark = Color(0xFFC78F8F);
  static const Color secondaryContainer = Color(0xFFFAF0F0);
  static const Color onSecondary = ink;
  static const Color onSecondaryContainer = ink;

  static const Color tertiary = sageGreen;
  static const Color tertiaryLight = Color(0xFFD3E4D0);
  static const Color tertiaryDark = Color(0xFFA5C1A0);
  static const Color tertiaryContainer = Color(0xFFF3F7F2);
  static const Color onTertiary = ink;
  static const Color onTertiaryContainer = ink;

  // --- Accent / Highlight ---
  static const Color accent = electricLime;
  static const Color onAccent = charcoal;
  static const Color accentContainer = Color(0xFFE8FFD9);
  static const Color onAccentContainer = charcoal;

  // --- Semantic & Status Colors ---
  static const Color success = Color(0xFF16A34A);
  static const Color onSuccess = Colors.white;
  static const Color successContainer = Color(0xFFEFF7EE);
  static const Color onSuccessContainer = Color(0xFF1E3A1A);

  static const Color warning = Color(0xFFF59E0B);
  static const Color onWarning = Colors.white;
  static const Color warningContainer = Color(0xFFFFFBEB);
  static const Color onWarningContainer = Color(0xFF78350F);

  static const Color error = Color(0xFFE05252);
  static const Color onError = Colors.white;
  static const Color errorContainer = Color(0xFFFDE8E8);
  static const Color onErrorContainer = Color(0xFF7F1D1D);

  static const Color info = violet;
  static const Color onInfo = Colors.white;
  static const Color infoContainer = violetSoft;
  static const Color onInfoContainer = violet700;

  // --- Neutral Shades: Light Mode ---
  static const Color lightBackground = Color(0xFFF6F7F9);
  static const Color lightSurface = Color(0xFFFFFFFF);
  static const Color lightSurfaceVariant = Color(0xFFF0F2F6);
  static const Color lightBorder = Color(0xFFE2E4EC);
  static const Color lightTextPrimary = ink;
  static const Color lightTextSecondary = Color(0xFF5F6377);
  static const Color lightTextMuted = Color(0xFF9498B8);

  // --- Neutral Shades: Dark Mode ---
  static const Color darkBackground = charcoal;
  static const Color darkSurface = Color(0xFF22232A);
  static const Color darkSurfaceVariant = Color(0xFF2E3039);
  static const Color darkBorder = Color(0xFF3E404C);
  static const Color darkTextPrimary = Color(0xFFF5F5F7);
  static const Color darkTextSecondary = Color(0xFFC0C0C8);
  static const Color darkTextMuted = Color(0xFF888890);

  // --- Unified Brand Gradients ---
  static const LinearGradient brandGradient = LinearGradient(
    colors: [violet, Color(0xFF9E9EC2), dustyRose],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );

  static const LinearGradient orbitRingGradient = LinearGradient(
    colors: [violet, electricLime],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );

  static const LinearGradient limeToSageGradient = LinearGradient(
    colors: [electricLime, sageGreen],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );

  static const LinearGradient accentHeroGradient = LinearGradient(
    colors: [violet, electricLime],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );
}
