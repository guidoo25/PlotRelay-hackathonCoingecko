import 'package:flutter/material.dart';

/// Centralized color palette and design tokens for PlotRelay (matching socialapp).
abstract final class AppColors {
  // --- Core 5 Brand Palette Pillars ---
  static const Color periwinkle = Color(0xFF9E9EC2);
  static const Color dustyRose = Color(0xFFE5AFAF);
  static const Color sageGreen = Color(0xFFC2D8BE);
  static const Color charcoal = Color(0xFF222222);
  static const Color electricLime = Color(0xFFB8FF8D);

  // --- Semantic Brand Role Aliases ---
  static const Color primary = periwinkle;
  static const Color primaryLight = Color(0xFFB5B5D6);
  static const Color primaryDark = Color(0xFF7A7AA3);
  static const Color primaryContainer = Color(0xFFEDEEF7);
  static const Color onPrimary = charcoal;
  static const Color onPrimaryContainer = charcoal;

  static const Color secondary = dustyRose;
  static const Color secondaryLight = Color(0xFFECC2C2);
  static const Color secondaryDark = Color(0xFFC78F8F);
  static const Color secondaryContainer = Color(0xFFFAF0F0);
  static const Color onSecondary = charcoal;
  static const Color onSecondaryContainer = charcoal;

  static const Color tertiary = sageGreen;
  static const Color tertiaryLight = Color(0xFFD3E4D0);
  static const Color tertiaryDark = Color(0xFFA5C1A0);
  static const Color tertiaryContainer = Color(0xFFF3F7F2);
  static const Color onTertiary = charcoal;
  static const Color onTertiaryContainer = charcoal;

  // --- Accent / Highlight ---
  static const Color accent = electricLime;
  static const Color onAccent = charcoal;
  static const Color accentContainer = Color(0xFFE8FFD9);
  static const Color onAccentContainer = charcoal;

  // --- Semantic & Status Colors ---
  static const Color success = sageGreen;
  static const Color onSuccess = charcoal;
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

  static const Color info = periwinkle;
  static const Color onInfo = charcoal;
  static const Color infoContainer = Color(0xFFEDEEF7);
  static const Color onInfoContainer = charcoal;

  // --- Neutral Shades: Light Mode ---
  static const Color lightBackground = Color(0xFFF7F8FA);
  static const Color lightSurface = Color(0xFFFFFFFF);
  static const Color lightSurfaceVariant = Color(0xFFEFF1F5);
  static const Color lightBorder = Color(0xFFDCE0E8);
  static const Color lightTextPrimary = charcoal;
  static const Color lightTextSecondary = Color(0xFF6B6E7D);
  static const Color lightTextMuted = Color(0xFF9E9EC2);

  // --- Neutral Shades: Dark Mode ---
  static const Color darkBackground = charcoal;
  static const Color darkSurface = Color(0xFF2C2C2C);
  static const Color darkSurfaceVariant = Color(0xFF383838);
  static const Color darkBorder = Color(0xFF444444);
  static const Color darkTextPrimary = Color(0xFFF5F5F7);
  static const Color darkTextSecondary = Color(0xFFC0C0C8);
  static const Color darkTextMuted = Color(0xFF888890);

  // --- Brand Gradients ---
  static const LinearGradient brandGradient = LinearGradient(
    colors: [periwinkle, dustyRose],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );

  static const LinearGradient limeToSageGradient = LinearGradient(
    colors: [electricLime, sageGreen],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );

  static const LinearGradient accentHeroGradient = LinearGradient(
    colors: [periwinkle, electricLime],
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
  );
}
