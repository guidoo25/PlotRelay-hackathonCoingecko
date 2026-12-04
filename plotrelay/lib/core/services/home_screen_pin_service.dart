import 'dart:async';
import 'dart:convert';
import 'dart:ui' as ui;

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:home_widget/home_widget.dart';

import '../../api.dart';
import '../../presentation/panels/widgets/mosaic_editor.dart';
import '../widgets/author_avatar.dart';

const _androidProvider = 'PlotRelayWidgetProvider';
const _iosWidgetName = 'PlotRelayWidget';
const _iosAppGroupId = 'group.com.example.plotrelay';
bool _appGroupConfigured = false;

Future<void> _ensureAppGroupConfigured() async {
  if (defaultTargetPlatform == TargetPlatform.iOS && !_appGroupConfigured) {
    await HomeWidget.setAppGroupId(_iosAppGroupId);
    _appGroupConfigured = true;
  }
}

bool get _supportsHomeWidget =>
    !kIsWeb &&
    (defaultTargetPlatform == TargetPlatform.android ||
        defaultTargetPlatform == TargetPlatform.iOS);

String _nowHHmm() {
  final now = DateTime.now();
  final h = now.hour.toString().padLeft(2, '0');
  final m = now.minute.toString().padLeft(2, '0');
  return 'Act. $h:$m';
}

Future<void> _writeBoardSnapshot({
  required GlobalKey boundaryKey,
  required String panelId,
  required String title,
  Json? panel,
  String? pool,
  String? apiBase,
}) async {
  final boundary =
      boundaryKey.currentContext?.findRenderObject() as RenderRepaintBoundary?;
  if (boundary == null) {
    throw StateError('Espera a que el tablón termine de dibujarse.');
  }

  final image = await boundary.toImage(pixelRatio: 2.0);
  final data = await image.toByteData(format: ui.ImageByteFormat.png);
  image.dispose();
  if (data == null) {
    throw StateError('No se pudo capturar el tablón.');
  }

  await _ensureAppGroupConfigured();
  await HomeWidget.saveFile(
    'panel_image',
    data.buffer.asUint8List(),
    extension: 'png',
  );
  await HomeWidget.saveWidgetData<String>('panel_title', title);
  await HomeWidget.saveWidgetData<String>('panel_id', panelId);
  await HomeWidget.saveWidgetData<String>('panel_updated', _nowHHmm());

  if (panel != null) {
    final blocks = layoutFor(panel);
    final charts = flattenLayout(blocks);
    await HomeWidget.saveWidgetData<String>(
      'panel_spec',
      jsonEncode({'blocks': blocks, 'charts': charts}),
    );
    if (charts.isNotEmpty && charts.first['pool'] is String) {
      await HomeWidget.saveWidgetData<String>(
        'panel_pool',
        charts.first['pool'] as String,
      );
    }
  } else if (pool != null && pool.isNotEmpty) {
    await HomeWidget.saveWidgetData<String>('panel_pool', pool);
  }

  await HomeWidget.saveWidgetData<String>(
    'panel_locale',
    ui.PlatformDispatcher.instance.locale.languageCode,
  );
  if (apiBase != null && apiBase.isNotEmpty) {
    await HomeWidget.saveWidgetData<String>('panel_api_base', apiBase);
  }
  await HomeWidget.updateWidget(
    androidName: _androidProvider,
    iOSName: _iosWidgetName,
  );
}

/// Captures the rendered PlotRelay board via [boundaryKey] and saves the
/// panel's full mosaic `spec` so Kotlin WorkManager can redraw live charts.
Future<void> pinPanelToHomeScreen(
  BuildContext context, {
  required GlobalKey boundaryKey,
  required String panelId,
  required String title,
  Json? panel,
  String? pool,
  String? apiBase,
}) async {
  if (!_supportsHomeWidget) {
    showInfoSnack(
      context,
      'Mandar a Home está disponible en Android e iOS.',
    );
    return;
  }

  try {
    await _writeBoardSnapshot(
      boundaryKey: boundaryKey,
      panelId: panelId,
      title: title,
      panel: panel,
      pool: pool,
      apiBase: apiBase,
    );

    if (defaultTargetPlatform == TargetPlatform.android) {
      final canPin = await HomeWidget.isRequestPinWidgetSupported() ?? false;
      if (canPin) {
        await HomeWidget.requestPinWidget(androidName: _androidProvider);
      }
    }

    if (context.mounted) {
      showInfoSnack(
        context,
        defaultTargetPlatform == TargetPlatform.iOS
            ? 'Tablón guardado. Añade o revisa el widget PlotRelay en tu pantalla de inicio.'
            : 'Tablón enviado a la pantalla principal.',
      );
    }
  } catch (error) {
    if (context.mounted) {
      showErrorSnack(context, error);
    }
  }
}

/// Silently refreshes the Home Screen widget if the user currently opened
/// or edited the same panel that is pinned.
Future<void> refreshPinnedPanelIfMatches({
  required GlobalKey boundaryKey,
  required String panelId,
  required String title,
  Json? panel,
  String? pool,
  String? apiBase,
}) async {
  if (!_supportsHomeWidget) return;
  try {
    await _ensureAppGroupConfigured();
    final pinnedId = await HomeWidget.getWidgetData<String>('panel_id');
    if (pinnedId != panelId) return;
    await _writeBoardSnapshot(
      boundaryKey: boundaryKey,
      panelId: panelId,
      title: title,
      panel: panel,
      pool: pool,
      apiBase: apiBase,
    );
  } catch (_) {}
}

/// Listens for taps on the pinned Home Screen Widget (`plotrelay://panel/<id>`)
/// and invokes [onOpenPanel] with the target dashboard ID.
StreamSubscription<Uri?>? listenHomeWidgetLaunches(
  ValueChanged<String> onOpenPanel,
) {
  if (!_supportsHomeWidget) return null;

  String? extractPanelId(Uri? uri) {
    if (uri == null) return null;
    if (uri.scheme == 'plotrelay' &&
        uri.host == 'panel' &&
        uri.pathSegments.isNotEmpty) {
      return uri.pathSegments.first;
    }
    return uri.queryParameters['panel'];
  }

  HomeWidget.initiallyLaunchedFromHomeWidget().then((uri) {
    final id = extractPanelId(uri);
    if (id != null && id.isNotEmpty) onOpenPanel(id);
  }).catchError((_) {});

  return HomeWidget.widgetClicked.listen(
    (uri) {
      final id = extractPanelId(uri);
      if (id != null && id.isNotEmpty) onOpenPanel(id);
    },
    onError: (_) {},
  );
}
