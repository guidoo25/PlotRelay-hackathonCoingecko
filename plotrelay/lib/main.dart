import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';

import 'api.dart';
import 'core/router/app_router.dart';
import 'core/theme/app_theme.dart';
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

  @override
  void dispose() {
    _router.dispose();
    if (widget.api == null) _api.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return BlocProvider<NavbarCubit>(
      create: (_) => NavbarCubit(),
      child: MaterialApp.router(
        title: 'PlotRelay',
        debugShowCheckedModeBanner: false,
        theme: AppTheme.light,
        routerConfig: _router,
      ),
    );
  }
}
