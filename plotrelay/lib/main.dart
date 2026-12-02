import 'package:flutter/material.dart';
import 'api.dart';
import 'social.dart';
import 'panel.dart';

void main() => runApp(const PlotRelayApp());

class PlotRelayApp extends StatefulWidget {
  const PlotRelayApp({super.key, this.api});
  final PlotRelayApi? api;

  @override
  State<PlotRelayApp> createState() => _PlotRelayAppState();
}

class _PlotRelayAppState extends State<PlotRelayApp> {
  late final api = widget.api ?? PlotRelayApi();

  @override
  void dispose() {
    if (widget.api == null) api.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'PlotRelay',
    debugShowCheckedModeBanner: false,
    theme: ThemeData(
      brightness: Brightness.dark,
      scaffoldBackgroundColor: const Color(0xff101116),
      colorScheme: const ColorScheme.dark(
        primary: Color(0xffc9fb84),
        onPrimary: Color(0xff19270b),
        surface: Color(0xff191b23),
        onSurface: Color(0xfff3f2f8),
        onSurfaceVariant: Color(0xffb5b4c3),
      ),
      inputDecorationTheme: const InputDecorationTheme(
        border: OutlineInputBorder(),
      ),
    ),
    home: Uri.base.queryParameters['panel'] == null
        ? SocialShell(api: api)
        : PanelDetail(api: api, id: Uri.base.queryParameters['panel']!),
  );
}
