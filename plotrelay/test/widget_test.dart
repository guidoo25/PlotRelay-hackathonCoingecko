import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:plotrelay/api.dart';
import 'package:plotrelay/main.dart';

void main() {
  testWidgets(
    'connects via wallet CTA into GoRouter /home, navigates tabs, searches and opens detail',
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
      expect(find.text('Agente'), findsOneWidget);
      expect(find.text('BONK en Solana'), findsOneWidget);

      // Navigate to Explore via CustomBottomNav and search
      await tester.tap(find.bySemanticsLabel('Explorar'));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextField), 'BONK');
      await tester.testTextInput.receiveAction(TextInputAction.done);
      await tester.pumpAndSettle();
      expect(requests.last.queryParameters['q'], 'BONK');

      // Navigate to Saved via CustomBottomNav
      await tester.tap(find.bySemanticsLabel('Guardados'));
      await tester.pumpAndSettle();
      expect(find.text('Guardados'), findsOneWidget);

      // Navigate to Profile via CustomBottomNav (shows active wallet session + Mandar a Home)
      await tester.tap(find.bySemanticsLabel('Perfil'));
      await tester.pumpAndSettle();
      expect(find.text('Phantom.sol'), findsWidgets);
      expect(find.text('Mandar a Home'), findsOneWidget);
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
}
