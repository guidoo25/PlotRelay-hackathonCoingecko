import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:plotrelay/api.dart';
import 'package:plotrelay/core/router/app_router.dart';
import 'package:plotrelay/main.dart';
import 'package:plotrelay/presentation/navigation/cubit/navbar_cubit.dart';

void main() {
  testWidgets(
    'connects via wallet CTA into GoRouter /home, navigates tabs, searches and opens detail',
    (tester) async {
      final requests = <Uri>[];
      final api = PlotRelayApi(
        MockClient((request) async {
          requests.add(request.url);
          if (request.url.path.endsWith('/me')) {
            return http.Response(
              '{"postCount":1,"followers":12,"following":5}',
              200,
            );
          }
          if (request.url.path.endsWith('/dashboards/panel-1')) {
            return http.Response(
              '{"id":"panel-1","title":"BONK en Solana","spec":{"charts":[]}}',
              200,
            );
          }
          if (request.url.path.endsWith('/dashboards/panel-1/comments')) {
            return http.Response('[]', 200);
          }
          if (request.url.path.contains('/profiles/')) {
            if (request.url.path.endsWith('/posts')) {
              return http.Response(
                '[{"id":"panel-1","title":"BONK en Solana","author":{"id":"demo-me","name":"Phantom.sol"},"likeCount":4,"commentCount":2,"spec":{"charts":[]}}]',
                200,
              );
            }
            return http.Response(
              '{"id":"demo-me","name":"Phantom.sol","wallet":"7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU","bio":"Solana","followers":12,"following":5,"postCount":1}',
              200,
            );
          }
          return http.Response(
            '[{"id":"panel-1","title":"BONK en Solana","author":{"id":"u1","name":"Guido"},"likeCount":4,"commentCount":2,"spec":{"charts":[]}}]',
            200,
          );
        }),
      );
      addTearDown(api.dispose);

      await tester.pumpWidget(PlotRelayApp(api: api));
      await tester.pumpAndSettle();

      // Verify OrbitQuest-style login screen & wallet chips
      expect(find.text('Conectar con wallet'), findsOneWidget);
      expect(find.text('Phantom'), findsOneWidget);
      expect(find.text('Solflare'), findsOneWidget);
      expect(find.text('MetaMask'), findsOneWidget);

      // Open full wallet selector modal via "Ver todas"
      await tester.tap(find.text('Ver todas'));
      await tester.pumpAndSettle();
      expect(find.text('Backpack'), findsOneWidget);
      expect(find.text('Coinbase Wallet'), findsOneWidget);

      // Close modal and press main "Conectar con wallet" pill to enter /home
      await tester.tap(find.byIcon(Icons.close_rounded));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text('Conectar con wallet'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Conectar con wallet'));
      await tester.pumpAndSettle();

      // Landed on HomeFeedScreen with upgraded Refcat top bar
      expect(find.text('PlotRelay'), findsOneWidget);
      expect(find.text('Agent'), findsOneWidget);
      expect(find.text('BONK en Solana'), findsOneWidget);

      // Navigate to Explore via CustomBottomNav and search
      await tester.tap(find.bySemanticsLabel('Explorar'));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextField), 'BONK');
      await tester.testTextInput.receiveAction(TextInputAction.done);
      await tester.pumpAndSettle();
      expect(requests.last.queryParameters['q'], 'BONK');
      await tester.tap(find.byTooltip('Mi actividad'));
      await tester.pumpAndSettle();
      expect(find.text('12 seguidores'), findsOneWidget);
      Navigator.of(tester.element(find.text('12 seguidores'))).pop();
      await tester.pumpAndSettle();

      // Navigate to Saved via CustomBottomNav
      await tester.tap(find.bySemanticsLabel('Guardados'));
      await tester.pumpAndSettle();
      expect(find.text('Guardados'), findsOneWidget);
      await tester.tap(find.byTooltip('Solo mis paneles'));
      await tester.pumpAndSettle();
      expect(find.text('No tienes paneles propios guardados.'), findsOneWidget);
      await tester.tap(find.byTooltip('Mostrar todos'));
      await tester.pumpAndSettle();
      expect(find.text('BONK en Solana'), findsOneWidget);

      // Navigate to Profile via CustomBottomNav (shows active wallet session + Mandar a Home)
      await tester.tap(find.bySemanticsLabel('Perfil'));
      await tester.pumpAndSettle();
      expect(find.text('Phantom.sol'), findsWidgets);
      expect(find.byTooltip('Mandar a Home'), findsOneWidget);
      expect(find.byTooltip('Editar perfil'), findsOneWidget);
      expect(
        requests.any((uri) => uri.path.endsWith('/profiles/demo-me')),
        isTrue,
      );

      // Return to Feed and open PanelDetailScreen (mutates navbar to Share mode)
      await tester.tap(find.bySemanticsLabel('Feed'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('BONK en Solana'));
      await tester.pumpAndSettle();
      expect(find.text('Detalle del Panel'), findsOneWidget);
      expect(find.text('Fijar en inicio'), findsOneWidget);
    },
  );

  testWidgets('deep link plotrelay://panel/<id> redirige a /panel/<id>', (
    tester,
  ) async {
    final api = PlotRelayApi(
      MockClient((request) async {
        if (request.url.path.endsWith('/comments')) {
          return http.Response('[]', 200);
        }
        if (request.url.path.endsWith('/api/dashboards/demo-sol-usdc')) {
          return http.Response(
            '{"id":"demo-sol-usdc","title":"SOL / USDC","spec":{"charts":[]}}',
            200,
          );
        }
        return http.Response('{"data":{"attributes":{"ohlcv_list":[]}}}', 200);
      }),
    );
    addTearDown(api.dispose);
    final router = createAppRouter(api);
    addTearDown(router.dispose);

    await tester.pumpWidget(
      BlocProvider<NavbarCubit>(
        create: (_) => NavbarCubit(),
        child: MaterialApp.router(routerConfig: router),
      ),
    );
    await tester.pumpAndSettle();

    router.go('plotrelay://panel/demo-sol-usdc');
    await tester.pumpAndSettle();

    expect(find.text('Page Not Found'), findsNothing);
    expect(find.text('SOL / USDC'), findsOneWidget);
    expect(find.text('Fijar en inicio'), findsOneWidget);
  });
}
