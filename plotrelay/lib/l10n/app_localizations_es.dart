// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Spanish Castilian (`es`).
class AppLocalizationsEs extends AppLocalizations {
  AppLocalizationsEs([String locale = 'es']) : super(locale);

  @override
  String get appName => 'PlotRelay';

  @override
  String get retry => 'Reintentar';

  @override
  String get cancel => 'Cancelar';

  @override
  String get save => 'Guardar';

  @override
  String get delete => 'Eliminar';

  @override
  String get edit => 'Editar';

  @override
  String get share => 'Compartir';

  @override
  String get loading => 'Cargando…';

  @override
  String get coinGeckoData => 'Datos CoinGecko';

  @override
  String get noDataForPool => 'Sin datos para este pool';

  @override
  String get navHome => 'Inicio';

  @override
  String get navSaved => 'Guardados';

  @override
  String get navExplore => 'Explorar';

  @override
  String get navProfile => 'Perfil';

  @override
  String get createPanel => 'Crear panel';

  @override
  String get agent => 'Agente';

  @override
  String get explorePoolsAndPanels => 'Explorar pools y paneles';

  @override
  String get myProfile => 'Mi Perfil';

  @override
  String get connectWallet => 'Conectar wallet';

  @override
  String get communityTab => 'Comunidad';

  @override
  String get followingTab => 'Siguiendo';

  @override
  String get feedLoadError => 'No se pudo cargar el feed.';

  @override
  String get feedEmpty => 'Aún no hay paneles publicados.';

  @override
  String get connectWalletForFollowing =>
      'Conecta una wallet para filtrar por cuentas que sigues.';

  @override
  String get pinToHome => 'Mandar a Home';

  @override
  String get pinToStart => 'Fijar en inicio';

  @override
  String get reusePanel => 'Reutilizar panel';

  @override
  String get addComment => 'Añadir un comentario...';

  @override
  String get mosaicLabel => 'Mosaico:';

  @override
  String get publishPanel => 'Publicar panel';

  @override
  String get publishing => 'Publicando…';

  @override
  String get editChart => 'Editar gráfica';

  @override
  String get divideChart => 'Dividir gráfica';

  @override
  String get changeSplit => 'Cambiar división';

  @override
  String get splitVertical => 'Vertical';

  @override
  String get splitHorizontal => 'Horizontal';

  @override
  String get removeSplit => 'Quitar';

  @override
  String get lineChart => 'Línea';

  @override
  String get areaChart => 'Área';

  @override
  String get barsChart => 'Barras';

  @override
  String get moveChart => 'Mover gráfica';

  @override
  String get blockLayout => 'Diseño del bloque';

  @override
  String get metricPoolDelta => 'Qué cambió en mi pool';

  @override
  String poolLastClosedHour(String pair) {
    return '$pair · Última hora cerrada';
  }

  @override
  String currentLiquidity(String value) {
    return 'Liquidez actual: $value';
  }

  @override
  String get noRecentClosedHour =>
      'Sin datos recientes de la última hora cerrada';

  @override
  String priceUpPct(String pct) {
    return 'El precio subió $pct %';
  }

  @override
  String priceDownPct(String pct) {
    return 'El precio bajó $pct %';
  }

  @override
  String get priceFlat => 'El precio se mantuvo estable';

  @override
  String deltaWithTripleVol(String price, String vol) {
    return '$price con más del triple del volumen habitual ($vol×)';
  }

  @override
  String deltaWithDoubleVol(String price) {
    return '$price con más del doble del volumen habitual';
  }

  @override
  String deltaWithHighVol(String price, String vol) {
    return '$price con más volumen de lo habitual ($vol×)';
  }

  @override
  String deltaWithLowVol(String price, String vol) {
    return '$price con poco volumen ($vol× de lo habitual)';
  }

  @override
  String deltaWithNormalVol(String price) {
    return '$price con volumen habitual';
  }

  @override
  String get moodStickersTitle =>
      'Stickers según movimiento (o aleatorio del backend)';

  @override
  String get moodBullish => 'Subida';

  @override
  String get moodBearish => 'Bajada';

  @override
  String get moodNeutral => 'Sin cambios fuertes';

  @override
  String get moodAutomatic => 'Automático';

  @override
  String get resetToRandom => 'Volver a aleatorio';

  @override
  String get addToMyMosaic => 'Añadir a mi mosaico';
}
