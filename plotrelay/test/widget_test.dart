import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:plotrelay/api.dart';
import 'package:plotrelay/main.dart';

void main() {
  testWidgets(
    'shows OrbitQuest-style login screen, enters feed, navigates via floating navbar, searches and opens detail',
    (tester) async {
      final requests = <Uri>[];
      final api = PlotRelayApi(
        MockClient((request) async {
          requests.add(request.url);
          if (request.url.path.endsWith('/dashboards/panel-1')) {
            return http.Response(
              '{"id":"panel-1","title":"BONK en Solana","spec":{"charts":[]}}',
              200,
            );
          }
          if (request.url.path.endsWith('/dashboards/panel-1/comments')) {
            return http.Response('[]', 200);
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

      // OrbitQuest-style login landing screen
      expect(find.text('Conectar wallet'), findsOneWidget);
      expect(find.text('Explorar sin cuenta'), findsOneWidget);

      // Open wallet modal
      await tester.tap(find.text('Conectar wallet'));
      await tester.pumpAndSettle();
      expect(find.text('Phantom'), findsOneWidget);
      expect(find.text('Solflare'), findsOneWidget);
      expect(find.text('Backpack'), findsOneWidget);
      expect(find.text('MetaMask'), findsOneWidget);
      expect(find.text('Coinbase Wallet'), findsOneWidget);

      // Close modal and enter public feed
      await tester.tap(find.byIcon(Icons.close_rounded));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Explorar sin cuenta'));
      await tester.pumpAndSettle();

      expect(find.text('PlotRelay'), findsOneWidget);
      expect(find.text('BONK en Solana'), findsOneWidget);

      // Tap Explore icon in CustomBottomNav
      await tester.tap(find.bySemanticsLabel('Explorar'));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextField), 'BONK');
      await tester.testTextInput.receiveAction(TextInputAction.done);
      await tester.pumpAndSettle();
      expect(requests.last.queryParameters['q'], 'BONK');

      // Tap Saved icon in CustomBottomNav
      await tester.tap(find.bySemanticsLabel('Guardados'));
      await tester.pumpAndSettle();
      expect(
        find.text('Conecta tu wallet para ver tus guardados.'),
        findsOneWidget,
      );

      // Tap Profile icon in CustomBottomNav
      await tester.tap(find.bySemanticsLabel('Perfil'));
      await tester.pumpAndSettle();
      expect(find.text('Conecta tu wallet'), findsOneWidget);

      // Return to Feed and open PanelDetail (mutates navbar to Share mode)
      await tester.tap(find.bySemanticsLabel('Feed'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('BONK en Solana'));
      await tester.pumpAndSettle();
      expect(find.text('Detalle del Panel'), findsOneWidget);
    },
  );
}
