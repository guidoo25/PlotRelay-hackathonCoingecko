import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:plotrelay/api.dart';
import 'package:plotrelay/main.dart';

void main() {
  testWidgets('shows public posts and searches by title or author', (
    tester,
  ) async {
    final requests = <Uri>[];
    final api = PlotRelayApi(
      MockClient((request) async {
        requests.add(request.url);
        return http.Response(
          '[{"id":"panel-1","title":"BONK en Solana","author":{"name":"Guido"}}]',
          200,
        );
      }),
    );
    addTearDown(api.dispose);
    await tester.pumpWidget(PlotRelayApp(api: api));
    await tester.pumpAndSettle();

    expect(find.text('BONK en Solana'), findsOneWidget);
    await tester.tap(find.text('Explorar'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'BONK');
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.pumpAndSettle();
    expect(requests.last.queryParameters['q'], 'BONK');

    await tester.tap(find.text('Guardados'));
    await tester.pumpAndSettle();
    expect(
      find.text('Conecta tu wallet para ver tus guardados.'),
      findsOneWidget,
    );
  });
}
