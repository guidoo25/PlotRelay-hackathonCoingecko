import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:plotrelay/api.dart';
import 'package:plotrelay/presentation/panels/widgets/mosaic_editor.dart';

void main() {
  testWidgets('divide, cambia tipo y mueve una gráfica sin perder su material', (
    tester,
  ) async {
    final api = PlotRelayApi(
      MockClient(
        (_) async => http.Response(
          '{"data":{"attributes":{"ohlcv_list":[[2,1,2,1,2,5],[1,1,1,1,1,3]]}}}',
          200,
        ),
      ),
    );
    addTearDown(api.dispose);
    final blocks = packCells(
      List.generate(
        4,
        (i) => mosaicCell({
          'pool': 'pool$i',
          'metric': 'base_token_price_usd',
          'preset': 'lava-v1',
        }),
      ),
    );
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: StatefulBuilder(
            builder: (_, refresh) => MosaicGrid(
              api: api,
              blocks: blocks,
              changed: () => refresh(() {}),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('Editar gráfica').first);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Dividir 50/50 · horizontal'));
    await tester.pumpAndSettle();
    await tester.tap(find.textContaining('· pool3'));
    await tester.pumpAndSettle();
    expect(flattenLayout(blocks).length, 5);
    final first = find.byType(DragTarget<Slot>).first;
    await tester.tapAt(tester.getCenter(first));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Barras'));
    await tester.pumpAndSettle();
    expect(flattenLayout(blocks).first['chartType'], 'bars');
    final gesture = await tester.startGesture(
      tester.getCenter(find.byTooltip('Mover gráfica').first),
    );
    await tester.pump(const Duration(milliseconds: 650));
    final dest = tester.getCenter(find.byType(DragTarget<Slot>).at(2));
    await gesture.moveTo(dest);
    await tester.pump();
    await gesture.up();
    await tester.pumpAndSettle();
    expect(flattenLayout(blocks)[2]['chartType'], 'bars');
    final reopened = layoutFor({
      'spec': {'blocks': jsonDecode(jsonEncode(blocks))},
    });
    expect(flattenLayout(reopened), flattenLayout(blocks));
    expect(tester.takeException(), isNull);
  });

  testWidgets('permite cambiar bloques de 3 celdas entre bento, 3 columnas y hero+2', (
    tester,
  ) async {
    final api = PlotRelayApi(
      MockClient(
        (_) async => http.Response(
          '{"data":{"attributes":{"ohlcv_list":[[2,1,2,1,2,5],[1,1,1,1,1,3]]}}}',
          200,
        ),
      ),
    );
    addTearDown(api.dispose);
    final blocks = packCells(
      List.generate(
        3,
        (i) => mosaicCell({
          'pool': 'pool$i',
          'metric': 'base_token_price_usd',
          'preset': 'lava-v1',
        }),
      ),
    );
    expect(blocks.first['mode'], 'bentoLeft3');

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: SingleChildScrollView(
            child: StatefulBuilder(
              builder: (_, refresh) => MosaicGrid(
                api: api,
                blocks: blocks,
                changed: () => refresh(() {}),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('Diseño del bloque'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('3 columnas'));
    await tester.pumpAndSettle();
    expect(blocks.first['mode'], 'row3');

    await tester.tap(find.byTooltip('Diseño del bloque'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Hero + 2'));
    await tester.pumpAndSettle();
    expect(blocks.first['mode'], 'heroTop3');
    expect(tester.takeException(), isNull);
  });
}
