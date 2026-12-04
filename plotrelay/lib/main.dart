import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';

import 'api.dart';
import 'core/router/app_router.dart';
import 'core/services/home_screen_pin_service.dart';
import 'core/theme/app_theme.dart';
import 'l10n/l10n.dart';
import 'presentation/navigation/cubit/navbar_cubit.dart';

void main() => runApp(const PlotRelayApp());

class PlotRelayApp extends StatefulWidget {
  const PlotRelayApp({super.key, this.api});
  final PlotRelayApi? api;

  @override
  State<PlotRelayApp> createState() => _PlotRelayAppState();
}

class _PlotRelayAppState extends State<PlotRelayApp> {
  late final PlotRelayApi _api = widget.api ?? PlotRelayApi();
  late final GoRouter _router = createAppRouter(
    _api,
    initialPanelId: Uri.base.queryParameters['panel'],
  );
  StreamSubscription<Uri?>? _widgetSub;

  @override
  void initState() {
    super.initState();
    _widgetSub = listenHomeWidgetLaunches((panelId) {
      if (mounted) {
        _router.go('/panel/$panelId');
      }
    });
  }

  @override
  void dispose() {
    _widgetSub?.cancel();
    _router.dispose();
    if (widget.api == null) _api.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return BlocProvider<NavbarCubit>(
      create: (_) => NavbarCubit(),
      child: MaterialApp.router(
        onGenerateTitle: (context) => context.l10n.appName,
        debugShowCheckedModeBanner: false,
        theme: AppTheme.light,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        routerConfig: _router,
      ),
    );
  }
}
