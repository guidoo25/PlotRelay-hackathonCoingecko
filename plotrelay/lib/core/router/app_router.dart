import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../api.dart';
import '../../presentation/auth/screens/login_screen.dart';
import '../../presentation/bookmarks/screens/saved_screen.dart';
import '../../presentation/explore/screens/explore_screen.dart';
import '../../presentation/home/screens/home_feed_screen.dart';
import '../../presentation/navigation/screens/main_shell_screen.dart';
import '../../presentation/navigation/widgets/section_header.dart';
import '../../presentation/panels/screens/panel_detail_screen.dart';
import '../../presentation/panels/screens/panel_editor_screen.dart';
import '../../presentation/profile/screens/profile_screen.dart';

final GlobalKey<NavigatorState> rootNavigatorKey = GlobalKey<NavigatorState>(
  debugLabel: 'root',
);
final GlobalKey<NavigatorState> shellNavigatorKey = GlobalKey<NavigatorState>(
  debugLabel: 'shell',
);

GoRouter createAppRouter(PlotRelayApi api, {String? initialPanelId}) {
  final initialLocation = initialPanelId != null && initialPanelId.isNotEmpty
      ? '/panel/$initialPanelId'
      : api.isAuthenticated
      ? '/home'
      : '/login';

  return GoRouter(
    navigatorKey: rootNavigatorKey,
    initialLocation: initialLocation,
    redirect: (context, state) {
      final uri = state.uri;
      if (uri.scheme == 'plotrelay') {
        if (uri.host == 'panel' && uri.pathSegments.isNotEmpty) {
          return '/panel/${uri.pathSegments.first}';
        }
        final path = uri.path.isNotEmpty ? uri.path : '/home';
        return path.startsWith('/') ? path : '/$path';
      }
      return null;
    },
    routes: [
      GoRoute(
        path: '/',
        redirect: (context, state) => api.isAuthenticated ? '/home' : '/login',
      ),
      GoRoute(
        path: '/login',
        name: 'login',
        builder: (context, state) => OrbitLoginScreen(api: api),
      ),
      ShellRoute(
        navigatorKey: shellNavigatorKey,
        builder: (BuildContext context, GoRouterState state, Widget child) {
          return MainShellScreen(
            api: api,
            section: switch (state.uri.path) {
              '/home' => HeaderSection.home,
              '/saved' => HeaderSection.saved,
              '/explore' => HeaderSection.community,
              '/profile' => HeaderSection.profile,
              _ => null,
            },
            child: child,
          );
        },
        routes: [
          GoRoute(
            path: '/home',
            name: 'home',
            pageBuilder: (context, state) =>
                NoTransitionPage(child: HomeFeedScreen(api: api)),
          ),
          GoRoute(
            path: '/saved',
            name: 'saved',
            pageBuilder: (context, state) =>
                NoTransitionPage(child: SavedScreen(api: api)),
          ),
          GoRoute(
            path: '/explore',
            name: 'explore',
            pageBuilder: (context, state) =>
                NoTransitionPage(child: ExploreScreen(api: api)),
          ),
          GoRoute(
            path: '/profile',
            name: 'profile',
            pageBuilder: (context, state) =>
                NoTransitionPage(child: ProfileScreen(api: api)),
          ),
          GoRoute(
            path: '/profile/:id',
            name: 'profile_detail',
            builder: (context, state) =>
                ProfileScreen(api: api, profileId: state.pathParameters['id']),
          ),
          GoRoute(
            path: '/panel/:id',
            name: 'panel_detail',
            builder: (context, state) =>
                PanelDetailScreen(api: api, id: state.pathParameters['id']!),
          ),
          GoRoute(
            path: '/create',
            name: 'create_panel',
            builder: (context, state) => PanelEditorScreen(api: api),
          ),
        ],
      ),
    ],
  );
}
