import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/intl.dart' as intl;

import 'app_localizations_en.dart';
import 'app_localizations_es.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of AppLocalizations
/// returned by `AppLocalizations.of(context)`.
///
/// Applications need to include `AppLocalizations.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'l10n/app_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: AppLocalizations.localizationsDelegates,
///   supportedLocales: AppLocalizations.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the AppLocalizations.supportedLocales
/// property.
abstract class AppLocalizations {
  AppLocalizations(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static AppLocalizations? of(BuildContext context) {
    return Localizations.of<AppLocalizations>(context, AppLocalizations);
  }

  static const LocalizationsDelegate<AppLocalizations> delegate =
      _AppLocalizationsDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegate, GlobalCupertinoLocalizations.delegate,
  /// and GlobalWidgetsLocalizations.delegate.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        GlobalMaterialLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[
    Locale('en'),
    Locale('es'),
  ];

  /// No description provided for @appName.
  ///
  /// In es, this message translates to:
  /// **'PlotRelay'**
  String get appName;

  /// No description provided for @retry.
  ///
  /// In es, this message translates to:
  /// **'Reintentar'**
  String get retry;

  /// No description provided for @cancel.
  ///
  /// In es, this message translates to:
  /// **'Cancelar'**
  String get cancel;

  /// No description provided for @save.
  ///
  /// In es, this message translates to:
  /// **'Guardar'**
  String get save;

  /// No description provided for @delete.
  ///
  /// In es, this message translates to:
  /// **'Eliminar'**
  String get delete;

  /// No description provided for @edit.
  ///
  /// In es, this message translates to:
  /// **'Editar'**
  String get edit;

  /// No description provided for @share.
  ///
  /// In es, this message translates to:
  /// **'Compartir'**
  String get share;

  /// No description provided for @loading.
  ///
  /// In es, this message translates to:
  /// **'Cargando…'**
  String get loading;

  /// No description provided for @coinGeckoData.
  ///
  /// In es, this message translates to:
  /// **'Datos CoinGecko'**
  String get coinGeckoData;

  /// No description provided for @noDataForPool.
  ///
  /// In es, this message translates to:
  /// **'Sin datos para este pool'**
  String get noDataForPool;

  /// No description provided for @navHome.
  ///
  /// In es, this message translates to:
  /// **'Inicio'**
  String get navHome;

  /// No description provided for @navSaved.
  ///
  /// In es, this message translates to:
  /// **'Guardados'**
  String get navSaved;

  /// No description provided for @navExplore.
  ///
  /// In es, this message translates to:
  /// **'Explorar'**
  String get navExplore;

  /// No description provided for @navProfile.
  ///
  /// In es, this message translates to:
  /// **'Perfil'**
  String get navProfile;

  /// No description provided for @createPanel.
  ///
  /// In es, this message translates to:
  /// **'Crear panel'**
  String get createPanel;

  /// No description provided for @agent.
  ///
  /// In es, this message translates to:
  /// **'Agente'**
  String get agent;

  /// No description provided for @explorePoolsAndPanels.
  ///
  /// In es, this message translates to:
  /// **'Explorar pools y paneles'**
  String get explorePoolsAndPanels;

  /// No description provided for @myProfile.
  ///
  /// In es, this message translates to:
  /// **'Mi Perfil'**
  String get myProfile;

  /// No description provided for @connectWallet.
  ///
  /// In es, this message translates to:
  /// **'Conectar wallet'**
  String get connectWallet;

  /// No description provided for @communityTab.
  ///
  /// In es, this message translates to:
  /// **'Comunidad'**
  String get communityTab;

  /// No description provided for @followingTab.
  ///
  /// In es, this message translates to:
  /// **'Siguiendo'**
  String get followingTab;

  /// No description provided for @feedLoadError.
  ///
  /// In es, this message translates to:
  /// **'No se pudo cargar el feed.'**
  String get feedLoadError;

  /// No description provided for @feedEmpty.
  ///
  /// In es, this message translates to:
  /// **'Aún no hay paneles publicados.'**
  String get feedEmpty;

  /// No description provided for @connectWalletForFollowing.
  ///
  /// In es, this message translates to:
  /// **'Conecta una wallet para filtrar por cuentas que sigues.'**
  String get connectWalletForFollowing;

  /// No description provided for @pinToHome.
  ///
  /// In es, this message translates to:
  /// **'Mandar a Home'**
  String get pinToHome;

  /// No description provided for @pinToStart.
  ///
  /// In es, this message translates to:
  /// **'Fijar en inicio'**
  String get pinToStart;

  /// No description provided for @reusePanel.
  ///
  /// In es, this message translates to:
  /// **'Reutilizar panel'**
  String get reusePanel;

  /// No description provided for @addComment.
  ///
  /// In es, this message translates to:
  /// **'Añadir un comentario...'**
  String get addComment;

  /// No description provided for @mosaicLabel.
  ///
  /// In es, this message translates to:
  /// **'Mosaico:'**
  String get mosaicLabel;

  /// No description provided for @publishPanel.
  ///
  /// In es, this message translates to:
  /// **'Publicar panel'**
  String get publishPanel;

  /// No description provided for @publishing.
  ///
  /// In es, this message translates to:
  /// **'Publicando…'**
  String get publishing;

  /// No description provided for @editChart.
  ///
  /// In es, this message translates to:
  /// **'Editar gráfica'**
  String get editChart;

  /// No description provided for @divideChart.
  ///
  /// In es, this message translates to:
  /// **'Dividir gráfica'**
  String get divideChart;

  /// No description provided for @changeSplit.
  ///
  /// In es, this message translates to:
  /// **'Cambiar división'**
  String get changeSplit;

  /// No description provided for @splitVertical.
  ///
  /// In es, this message translates to:
  /// **'Vertical'**
  String get splitVertical;

  /// No description provided for @splitHorizontal.
  ///
  /// In es, this message translates to:
  /// **'Horizontal'**
  String get splitHorizontal;

  /// No description provided for @removeSplit.
  ///
  /// In es, this message translates to:
  /// **'Quitar'**
  String get removeSplit;

  /// No description provided for @lineChart.
  ///
  /// In es, this message translates to:
  /// **'Línea'**
  String get lineChart;

  /// No description provided for @areaChart.
  ///
  /// In es, this message translates to:
  /// **'Área'**
  String get areaChart;

  /// No description provided for @barsChart.
  ///
  /// In es, this message translates to:
  /// **'Barras'**
  String get barsChart;

  /// No description provided for @moveChart.
  ///
  /// In es, this message translates to:
  /// **'Mover gráfica'**
  String get moveChart;

  /// No description provided for @blockLayout.
  ///
  /// In es, this message translates to:
  /// **'Diseño del bloque'**
  String get blockLayout;

  /// No description provided for @metricPoolDelta.
  ///
  /// In es, this message translates to:
  /// **'Qué cambió en mi pool'**
  String get metricPoolDelta;

  /// No description provided for @poolLastClosedHour.
  ///
  /// In es, this message translates to:
  /// **'{pair} · Última hora cerrada'**
  String poolLastClosedHour(String pair);

  /// No description provided for @currentLiquidity.
  ///
  /// In es, this message translates to:
  /// **'Liquidez actual: {value}'**
  String currentLiquidity(String value);

  /// No description provided for @noRecentClosedHour.
  ///
  /// In es, this message translates to:
  /// **'Sin datos recientes de la última hora cerrada'**
  String get noRecentClosedHour;

  /// No description provided for @priceUpPct.
  ///
  /// In es, this message translates to:
  /// **'El precio subió {pct} %'**
  String priceUpPct(String pct);

  /// No description provided for @priceDownPct.
  ///
  /// In es, this message translates to:
  /// **'El precio bajó {pct} %'**
  String priceDownPct(String pct);

  /// No description provided for @priceFlat.
  ///
  /// In es, this message translates to:
  /// **'El precio se mantuvo estable'**
  String get priceFlat;

  /// No description provided for @deltaWithTripleVol.
  ///
  /// In es, this message translates to:
  /// **'{price} con más del triple del volumen habitual ({vol}×)'**
  String deltaWithTripleVol(String price, String vol);

  /// No description provided for @deltaWithDoubleVol.
  ///
  /// In es, this message translates to:
  /// **'{price} con más del doble del volumen habitual'**
  String deltaWithDoubleVol(String price);

  /// No description provided for @deltaWithHighVol.
  ///
  /// In es, this message translates to:
  /// **'{price} con más volumen de lo habitual ({vol}×)'**
  String deltaWithHighVol(String price, String vol);

  /// No description provided for @deltaWithLowVol.
  ///
  /// In es, this message translates to:
  /// **'{price} con poco volumen ({vol}× de lo habitual)'**
  String deltaWithLowVol(String price, String vol);

  /// No description provided for @deltaWithNormalVol.
  ///
  /// In es, this message translates to:
  /// **'{price} con volumen habitual'**
  String deltaWithNormalVol(String price);

  /// No description provided for @moodStickersTitle.
  ///
  /// In es, this message translates to:
  /// **'Stickers según movimiento (o aleatorio del backend)'**
  String get moodStickersTitle;

  /// No description provided for @moodBullish.
  ///
  /// In es, this message translates to:
  /// **'Subida'**
  String get moodBullish;

  /// No description provided for @moodBearish.
  ///
  /// In es, this message translates to:
  /// **'Bajada'**
  String get moodBearish;

  /// No description provided for @moodNeutral.
  ///
  /// In es, this message translates to:
  /// **'Sin cambios fuertes'**
  String get moodNeutral;

  /// No description provided for @moodAutomatic.
  ///
  /// In es, this message translates to:
  /// **'Automático'**
  String get moodAutomatic;

  /// No description provided for @resetToRandom.
  ///
  /// In es, this message translates to:
  /// **'Volver a aleatorio'**
  String get resetToRandom;

  /// No description provided for @addToMyMosaic.
  ///
  /// In es, this message translates to:
  /// **'Añadir a mi mosaico'**
  String get addToMyMosaic;
}

class _AppLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const _AppLocalizationsDelegate();

  @override
  Future<AppLocalizations> load(Locale locale) {
    return SynchronousFuture<AppLocalizations>(lookupAppLocalizations(locale));
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['en', 'es'].contains(locale.languageCode);

  @override
  bool shouldReload(_AppLocalizationsDelegate old) => false;
}

AppLocalizations lookupAppLocalizations(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'en':
      return AppLocalizationsEn();
    case 'es':
      return AppLocalizationsEs();
  }

  throw FlutterError(
    'AppLocalizations.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
