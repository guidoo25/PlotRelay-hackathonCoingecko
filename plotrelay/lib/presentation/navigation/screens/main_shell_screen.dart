import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../api.dart';
import '../cubit/header_cubit.dart';
import '../widgets/custom_bottom_nav.dart';
import '../widgets/section_header.dart';
import '../cubit/navbar_cubit.dart';

/// Persistent shell layout that displays the active route content underneath
/// the floating mutating [CustomBottomNav].
class MainShellScreen extends StatelessWidget {
  const MainShellScreen({
    super.key,
    required this.api,
    required this.child,
    required this.section,
  });

  final PlotRelayApi api;
  final Widget child;
  final HeaderSection? section;

  @override
  Widget build(BuildContext context) {
    final activeSection =
        section ??
        context.select<NavbarCubit, HeaderSection>(
          (cubit) => HeaderSection.values[cubit.state.currentIndex],
        );
    return BlocProvider(
      create: (_) => HeaderCubit(),
      child: Scaffold(
        extendBody: true,
        body: Stack(
          children: [
            Positioned.fill(
              child: HeaderColorTransition(
                section: activeSection,
                child: child,
              ),
            ),
            Positioned(
              left: 0,
              right: 0,
              bottom: 0,
              child: CustomBottomNav(api: api),
            ),
          ],
        ),
      ),
    );
  }
}
