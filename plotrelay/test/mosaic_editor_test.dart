import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:plotrelay/api.dart';
import 'package:plotrelay/l10n/l10n.dart';
import 'package:plotrelay/presentation/panels/widgets/mosaic_editor.dart';
import 'package:plotrelay/presentation/panels/widgets/pool_delta_summary.dart';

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

  testWidgets(
    'rueda radial de división permite elegir horizontal, cambiar a vertical y quitar división',
    (tester) async {
      final api = PlotRelayApi(
        MockClient(
          (_) async => http.Response(
            '{"data":{"attributes":{"ohlcv_list":[[2,1,2,1,2,5],[1,1,1,1,1,3]]}}}',
            200,
          ),
        ),
      );
      addTearDown(api.dispose);
      final blocks = packCells([
        mosaicCell({
          'pool': 'pool0',
          'metric': 'base_token_price_usd',
          'preset': 'lava-v1',
        }),
      ]);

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

      await tester.tap(find.byTooltip('Dividir gráfica').first);
      await tester.pumpAndSettle();
      await tester.tap(find.text('Horizontal'));
      await tester.pumpAndSettle();
      expect(cells(blocks.first).first['split'], 'horizontal');
      expect(cells(blocks.first).first['miniChart'], isNotNull);

      await tester.tap(find.byTooltip('Cambiar división').first);
      await tester.pumpAndSettle();
      await tester.tap(find.text('Vertical'));
      await tester.pumpAndSettle();
      expect(cells(blocks.first).first['split'], 'vertical');

      await tester.tap(find.byTooltip('Cambiar división').first);
      await tester.pumpAndSettle();
      await tester.tap(find.text('Quitar'));
      await tester.pumpAndSettle();
      expect(cells(blocks.first).first['split'], 'none');
      expect(cells(blocks.first).first['miniChart'], isNull);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'celdas divididas en modo publicación llenan todo el ancho y alto igual que en el editor',
    (tester) async {
      final api = PlotRelayApi(
        MockClient(
          (_) async => http.Response(
            '{"data":{"attributes":{"ohlcv_list":[[2,1,2,1,2,5],[1,1,1,1,1,3]]}}}',
            200,
          ),
        ),
      );
      addTearDown(api.dispose);
      final blocks = [
        {
          'id': 'b1',
          'mode': 'mosaic4',
          'cells': [
            {
              'id': 'c1',
              'span': 1,
              'split': 'vertical',
              'splitRatio': 50,
              'chart': {'pool': 'pool0', 'metric': 'base_token_price_usd'},
              'miniChart': {'pool': 'pool0', 'metric': 'volume_interval_usd'},
            },
            {
              'id': 'c2',
              'span': 1,
              'split': 'horizontal',
              'splitRatio': 65,
              'chart': {'pool': 'pool1', 'metric': 'base_token_price_usd'},
              'miniChart': {'pool': 'pool1', 'metric': 'volume_interval_usd'},
            },
          ],
        },
      ];

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 360,
              child: MosaicGrid(api: api, blocks: blocks),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final boxes = find
          .byType(FittedBox)
          .evaluate()
          .map((e) => (e.renderObject as RenderBox).size)
          .toList();
      expect(boxes.length, 4);
      // Cell width = (360 - 4) / 2 = 178. Vertical split fills full 178 width.
      expect(boxes[0].width, closeTo(178, 0.5));
      expect(boxes[1].width, closeTo(178, 0.5));
      // Horizontal split fills full vertical cell height (height = 240 because c1 is vertical split, wait mosaic4 sets per-cell height 160 for horizontal!).
      expect(boxes[2].height, closeTo(160, 0.5));
      expect(boxes[3].height, closeTo(160, 0.5));
      expect(tester.takeException(), isNull);
    },
  );

  test(
    'PoolDeltaSummary calcula mediana 24h, delta de precio, liquidez y mood sticker',
    () {
      final now = DateTime.fromMillisecondsSinceEpoch(1700010000 * 1000);
      // 1 active candle (<3600s old) + 1 closed candle (24000 vol, -3.2%) + 24 prior candles (10000 median)
      final ohlcv = [
        [1700009000, 1.0, 1.0, 1.0, 1.0, 500],
        [1700005000, 1.0, 1.0, 0.96, 0.968, 24000],
        for (var i = 0; i < 24; i++)
          [1700005000 - (i + 1) * 3600, 1.0, 1.0, 1.0, 1.0, 10000],
      ];
      final summary = PoolDeltaSummary.compute(
        ohlcvList: ohlcv,
        compareAttrs: {'name': 'BONK / SOL (Raydium)', 'reserve_in_usd': '184000'},
        fallbackPoolLabel: 'HVNw…seSv',
        now: now,
      );
      expect(summary.pairName, 'BONK / SOL');
      expect(summary.volumeMultiple, closeTo(2.4, 0.01));
      expect(summary.priceChangePct, closeTo(-3.2, 0.01));
      expect(summary.formattedLiquidity(AppLocalizationsEs()), r'$184 mil');
      expect(summary.formattedLiquidity(AppLocalizationsEn()), r'$184K');
      expect(summary.mood, PoolMood.bearish);
      expect(
        summary.headlineSentence(AppLocalizationsEs()),
        'El precio bajó 3,2 % con más del doble del volumen habitual',
      );
      expect(
        summary.headlineSentence(AppLocalizationsEn()),
        'Price dropped 3.2% on more than 2× normal volume',
      );
      expect(
        summary.liquiditySentence(AppLocalizationsEs()),
        r'Liquidez actual: $184 mil',
      );
      expect(
        summary.liquiditySentence(AppLocalizationsEn()),
        r'Current liquidity: $184K',
      );
      expect(
        summary.stickerSeed('poolA'),
        summary.stickerSeed('poolA'),
      );

      // Omits volumeMultiple if < 6 closed history hours
      final shortSummary = PoolDeltaSummary.compute(
        ohlcvList: ohlcv.sublist(1, 5),
        compareAttrs: {'name': 'SOL / USDC', 'reserve_in_usd': '48920410'},
        fallbackPoolLabel: '58oQ…YQo2',
        now: now,
      );
      expect(shortSummary.volumeMultiple, isNull);
      expect(shortSummary.formattedLiquidity(AppLocalizationsEs()), r'$48.9 M');
    },
  );

  testWidgets(
    'editar material de línea desde mapas tipados String/String no falla al hacer addAll',
    (tester) async {
      final api = PlotRelayApi(
        MockClient(
          (_) async => http.Response(
            '{"data":{"attributes":{"ohlcv_list":[[2,1,2,1,2,5],[1,1,1,1,1,3]]}}}',
            200,
          ),
        ),
      );
      addTearDown(api.dispose);
      const stringMap = <String, String>{
        'pool': 'pool0',
        'metric': 'base_token_price_usd',
        'preset': 'lava-v1',
      };
      final blocks = packCells([mosaicCell(stringMap)]);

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

      await tester.tap(find.byTooltip('Editar gráfica').first);
      await tester.pumpAndSettle();
      await tester.tap(find.text('Lisa'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Hojas').last);
      await tester.pumpAndSettle();
      expect(flattenLayout(blocks).first['texture'], 'leaf');
      expect(tester.takeException(), isNull);
    },
  );
}
