// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for English (`en`).
class AppLocalizationsEn extends AppLocalizations {
  AppLocalizationsEn([String locale = 'en']) : super(locale);

  @override
  String get appName => 'PlotRelay';

  @override
  String get retry => 'Retry';

  @override
  String get cancel => 'Cancel';

  @override
  String get save => 'Save';

  @override
  String get delete => 'Delete';

  @override
  String get edit => 'Edit';

  @override
  String get share => 'Share';

  @override
  String get loading => 'Loading…';

  @override
  String get coinGeckoData => 'CoinGecko Data';

  @override
  String get noDataForPool => 'No data for this pool';

  @override
  String get navHome => 'Home';

  @override
  String get navSaved => 'Saved';

  @override
  String get navExplore => 'Explore';

  @override
  String get navProfile => 'Profile';

  @override
  String get createPanel => 'Create panel';

  @override
  String get agent => 'Agent';

  @override
  String get explorePoolsAndPanels => 'Explore pools & panels';

  @override
  String get myProfile => 'My Profile';

  @override
  String get connectWallet => 'Connect wallet';

  @override
  String get communityTab => 'Community';

  @override
  String get followingTab => 'Following';

  @override
  String get feedLoadError => 'Could not load feed.';

  @override
  String get feedEmpty => 'No published panels yet.';

  @override
  String get connectWalletForFollowing =>
      'Connect a wallet to filter by accounts you follow.';

  @override
  String get pinToHome => 'Send to Home';

  @override
  String get pinToStart => 'Pin to Home';

  @override
  String get reusePanel => 'Reuse panel';

  @override
  String get addComment => 'Add a comment...';

  @override
  String get mosaicLabel => 'Mosaic:';

  @override
  String get publishPanel => 'Publish panel';

  @override
  String get publishing => 'Publishing…';

  @override
  String get editChart => 'Edit chart';

  @override
  String get divideChart => 'Split chart';

  @override
  String get changeSplit => 'Change split';

  @override
  String get splitVertical => 'Vertical';

  @override
  String get splitHorizontal => 'Horizontal';

  @override
  String get removeSplit => 'Remove';

  @override
  String get lineChart => 'Line';

  @override
  String get areaChart => 'Area';

  @override
  String get barsChart => 'Bars';

  @override
  String get moveChart => 'Move chart';

  @override
  String get blockLayout => 'Block layout';

  @override
  String get metricPoolDelta => 'What changed in my pool';

  @override
  String poolLastClosedHour(String pair) {
    return '$pair · Last closed hour';
  }

  @override
  String currentLiquidity(String value) {
    return 'Current liquidity: $value';
  }

  @override
  String get noRecentClosedHour => 'No recent closed-hour data';

  @override
  String priceUpPct(String pct) {
    return 'Price rose $pct%';
  }

  @override
  String priceDownPct(String pct) {
    return 'Price dropped $pct%';
  }

  @override
  String get priceFlat => 'Price stayed flat';

  @override
  String deltaWithTripleVol(String price, String vol) {
    return '$price on over 3× normal volume ($vol×)';
  }

  @override
  String deltaWithDoubleVol(String price) {
    return '$price on more than 2× normal volume';
  }

  @override
  String deltaWithHighVol(String price, String vol) {
    return '$price on higher volume than usual ($vol×)';
  }

  @override
  String deltaWithLowVol(String price, String vol) {
    return '$price on low volume ($vol× normal)';
  }

  @override
  String deltaWithNormalVol(String price) {
    return '$price on normal volume';
  }

  @override
  String get moodStickersTitle => 'Mood stickers (or random from backend)';

  @override
  String get moodBullish => 'Rally';

  @override
  String get moodBearish => 'Drop';

  @override
  String get moodNeutral => 'Sideways';

  @override
  String get moodAutomatic => 'Automatic';

  @override
  String get resetToRandom => 'Reset to random';

  @override
  String get addToMyMosaic => 'Add to my mosaic';
}
