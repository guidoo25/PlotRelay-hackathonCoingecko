import 'package:flutter/material.dart';
import 'app_colors.dart';

/// Custom theme extension for application-specific tokens.
class AppCustomColors extends ThemeExtension<AppCustomColors> {
  const AppCustomColors({
    required this.accent,
    required this.onAccent,
    required this.accentContainer,
    required this.success,
    required this.onSuccess,
    required this.successContainer,
    required this.warning,
    required this.onWarning,
    required this.warningContainer,
    required this.info,
    required this.onInfo,
    required this.infoContainer,
    required this.brandGradient,
    required this.accentGradient,
  });

  final Color accent;
  final Color onAccent;
  final Color accentContainer;
  final Color success;
  final Color onSuccess;
  final Color successContainer;
  final Color warning;
  final Color onWarning;
  final Color warningContainer;
  final Color info;
  final Color onInfo;
  final Color infoContainer;
  final LinearGradient brandGradient;
  final LinearGradient accentGradient;

  static const light = AppCustomColors(
    accent: AppColors.electricLime,
    onAccent: AppColors.charcoal,
    accentContainer: AppColors.accentContainer,
    success: AppColors.sageGreen,
    onSuccess: AppColors.charcoal,
    successContainer: AppColors.successContainer,
    warning: AppColors.warning,
    onWarning: AppColors.onWarning,
    warningContainer: AppColors.warningContainer,
    info: AppColors.periwinkle,
    onInfo: AppColors.charcoal,
    infoContainer: AppColors.infoContainer,
    brandGradient: AppColors.brandGradient,
    accentGradient: AppColors.accentHeroGradient,
  );

  static const dark = AppCustomColors(
    accent: AppColors.electricLime,
    onAccent: AppColors.charcoal,
    accentContainer: Color(0xFF2E4622),
    success: AppColors.sageGreen,
    onSuccess: AppColors.charcoal,
    successContainer: Color(0xFF283A26),
    warning: AppColors.warning,
    onWarning: AppColors.onWarning,
    warningContainer: Color(0xFF5E3A0A),
    info: AppColors.periwinkle,
    onInfo: AppColors.charcoal,
    infoContainer: Color(0xFF33334A),
    brandGradient: AppColors.brandGradient,
    accentGradient: AppColors.accentHeroGradient,
  );

  @override
  ThemeExtension<AppCustomColors> copyWith({
    Color? accent,
    Color? onAccent,
    Color? accentContainer,
    Color? success,
    Color? onSuccess,
    Color? successContainer,
    Color? warning,
    Color? onWarning,
    Color? warningContainer,
    Color? info,
    Color? onInfo,
    Color? infoContainer,
    LinearGradient? brandGradient,
    LinearGradient? accentGradient,
  }) {
    return AppCustomColors(
      accent: accent ?? this.accent,
      onAccent: onAccent ?? this.onAccent,
      accentContainer: accentContainer ?? this.accentContainer,
      success: success ?? this.success,
      onSuccess: onSuccess ?? this.onSuccess,
      successContainer: successContainer ?? this.successContainer,
      warning: warning ?? this.warning,
      onWarning: onWarning ?? this.onWarning,
      warningContainer: warningContainer ?? this.warningContainer,
      info: info ?? this.info,
      onInfo: onInfo ?? this.onInfo,
      infoContainer: infoContainer ?? this.infoContainer,
      brandGradient: brandGradient ?? this.brandGradient,
      accentGradient: accentGradient ?? this.accentGradient,
    );
  }

  @override
  ThemeExtension<AppCustomColors> lerp(
    covariant ThemeExtension<AppCustomColors>? other,
    double t,
  ) {
    if (other is! AppCustomColors) return this;
    return AppCustomColors(
      accent: Color.lerp(accent, other.accent, t) ?? accent,
      onAccent: Color.lerp(onAccent, other.onAccent, t) ?? onAccent,
      accentContainer:
          Color.lerp(accentContainer, other.accentContainer, t) ??
          accentContainer,
      success: Color.lerp(success, other.success, t) ?? success,
      onSuccess: Color.lerp(onSuccess, other.onSuccess, t) ?? onSuccess,
      successContainer:
          Color.lerp(successContainer, other.successContainer, t) ??
          successContainer,
      warning: Color.lerp(warning, other.warning, t) ?? warning,
      onWarning: Color.lerp(onWarning, other.onWarning, t) ?? onWarning,
      warningContainer:
          Color.lerp(warningContainer, other.warningContainer, t) ??
          warningContainer,
      info: Color.lerp(info, other.info, t) ?? info,
      onInfo: Color.lerp(onInfo, other.onInfo, t) ?? onInfo,
      infoContainer:
          Color.lerp(infoContainer, other.infoContainer, t) ?? infoContainer,
      brandGradient:
          LinearGradient.lerp(brandGradient, other.brandGradient, t) ??
          brandGradient,
      accentGradient:
          LinearGradient.lerp(accentGradient, other.accentGradient, t) ??
          accentGradient,
    );
  }
}
