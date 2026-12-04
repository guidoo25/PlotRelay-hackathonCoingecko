import 'package:flutter/widgets.dart';
import 'package:plotrelay/l10n/app_localizations.dart';
import 'package:plotrelay/l10n/app_localizations_es.dart';

export 'package:plotrelay/l10n/app_localizations.dart';
export 'package:plotrelay/l10n/app_localizations_en.dart';
export 'package:plotrelay/l10n/app_localizations_es.dart';

final AppLocalizations _defaultEs = AppLocalizationsEs();

extension L10nX on BuildContext {
  AppLocalizations get l10n => AppLocalizations.of(this) ?? _defaultEs;
}
