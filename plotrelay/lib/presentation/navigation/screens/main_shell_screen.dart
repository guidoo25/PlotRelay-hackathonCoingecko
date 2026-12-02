import 'package:flutter/material.dart';
import '../../../api.dart';
import '../widgets/custom_bottom_nav.dart';

/// Persistent shell layout that displays the active route content underneath
/// the floating mutating [CustomBottomNav].
class MainShellScreen extends StatelessWidget {
  const MainShellScreen({
    super.key,
    required this.api,
    required this.child,
  });

  final PlotRelayApi api;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      extendBody: true,
      body: Stack(
        children: [
          Positioned.fill(child: child),
          Positioned(
            left: 0,
            right: 0,
            bottom: 0,
            child: CustomBottomNav(api: api),
          ),
        ],
      ),
    );
  }
}
