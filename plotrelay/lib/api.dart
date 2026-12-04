import 'dart:async';
import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

typedef Json = Map<String, dynamic>;
const configuredApi = String.fromEnvironment('PLOTRELAY_API_URL');

class PlotRelayApi extends ChangeNotifier {
  PlotRelayApi([http.Client? client])
      : _client = client ?? http.Client(),
        _hasCustomClient = client != null;

  final http.Client _client;
  final bool _hasCustomClient;
  String? _token;
  Json? profile;
  bool _demoMode = false;

  List<Json>? _cachedPresets;
  List<Json>? _cachedStickers;

  final List<Json> _demoPosts = [
    {
      'id': 'demo-sol-usdc',
      'title': 'SOL / USDC · Pulso horario y liquidez profunda',
      'publishedAt': '2026-12-02T14:20:00Z',
      'author': {'id': 'u-solana-lab', 'name': 'SolanaLab'},
      'likeCount': 42,
      'commentCount': 3,
      'liked': false,
      'saved': true,
      'spec': {
        'charts': [
          {
            'pool': '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2',
            'metric': 'base_token_price_usd',
            'preset': 'lava-v1',
            'stickers': [
              {'assetId': 'flame-v1', 'x': 0.82, 'y': 0.24},
            ],
          },
          {
            'pool': '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2',
            'metric': 'reserve_in_usd',
            'preset': 'static-v1',
          },
        ],
      },
    },
    {
      'id': 'demo-bonk-sol',
      'title': 'BONK Momentum · Volumen 24h vs Precio en Raydium',
      'publishedAt': '2026-12-02T12:05:00Z',
      'originalId': 'demo-sol-usdc',
      'author': {'id': 'u-valeria', 'name': 'Valeria.sol'},
      'likeCount': 29,
      'commentCount': 2,
      'liked': true,
      'saved': false,
      'spec': {
        'charts': [
          {
            'pool': 'HVNwzt7Pxfu76KHCMQPTLuTCLTm6WnQ1esLv4eizseSv',
            'metric': 'base_token_price_usd',
            'preset': 'static-v1',
            'stickers': [
              {'assetId': 'orbit-v1', 'x': 0.75, 'y': 0.3},
            ],
          },
        ],
      },
    },
    {
      'id': 'demo-jup-sol',
      'title': 'JUP / SOL · Radar de acumulación DEX',
      'publishedAt': '2026-12-01T21:40:00Z',
      'author': {'id': 'u-guido', 'name': 'Guido'},
      'likeCount': 18,
      'commentCount': 1,
      'liked': false,
      'saved': false,
      'spec': {
        'charts': [
          {
            'pool': 'EYj9xKw6ZszwpyNibHY7JD5o3QgTVrSdcBp1fMJhrR9o',
            'metric': 'volume_usd.h24',
            'preset': 'lava-v1',
          },
        ],
      },
    },
  ];

  final Map<String, List<Json>> _demoComments = {
    'demo-sol-usdc': [
      {
        'id': 'c1',
        'name': 'Valeria.sol',
        'body': 'Excelente lectura del soporte en Raydium, hice remix con BONK.',
        'created': '2026-12-02T14:40:00Z',
      },
      {
        'id': 'c2',
        'name': 'Guido',
        'body': 'La liquidez del pool subió 14% en las últimas 6 horas.',
        'created': '2026-12-02T14:55:00Z',
      },
    ],
  };

  bool get isAuthenticated => profile != null && (_token != null || _demoMode);
  bool get isDemoMode => _demoMode;

  String get base => configuredApi.isNotEmpty
      ? configuredApi
      : !kIsWeb && defaultTargetPlatform == TargetPlatform.android
          ? 'http://10.0.2.2:3000/api'
          : 'http://localhost:3000/api';

  /// Enables an instant preview wallet session so GoRouter can navigate all
  /// authenticated and public screens even when the backend/wallet extension
  /// is offline.
  void activateDemoSession({
    String walletLabel = 'Phantom',
    String walletAddress = '7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU',
  }) {
    _demoMode = true;
    _token = 'demo-session-token';
    profile = {
      'id': 'demo-me',
      'name': '$walletLabel.sol',
      'wallet': walletAddress,
      'bio': 'Explorando y creando paneles interactivos de Solana con CoinGecko.',
      'followers': 142,
      'following': 28,
      'postCount': _demoPosts.length,
    };
    notifyListeners();
  }

  Future<dynamic> request(
    String path, {
    String method = 'GET',
    Json? body,
    Map<String, String>? query,
  }) async {
    if (_demoMode && !_hasCustomClient && path != 'textures') {
      return _handleDemoRequest(path, method: method, body: body, query: query);
    }
    if (!_hasCustomClient && path.startsWith('dashboards/demo-')) {
      return _handleDemoRequest(path, method: method, body: body, query: query);
    }

    final req = http.Request(
      method,
      Uri.parse('$base/$path').replace(
        queryParameters: query == null || query.isEmpty ? null : query,
      ),
    );
    if (_token case final token? when !_demoMode) {
      req.headers['Authorization'] = 'Bearer $token';
    }
    if (body != null) {
      req.headers['Content-Type'] = 'application/json';
      req.body = jsonEncode(body);
    }

    try {
      final res = await _client
          .send(req)
          .then(http.Response.fromStream)
          .timeout(Duration(seconds: _hasCustomClient ? 12 : 4));
      if (res.statusCode == 401 && _token != null) {
        _token = null;
        profile = null;
        notifyListeners();
      }
      if (res.statusCode >= 400) {
        throw StateError(
          res.statusCode == 401
              ? 'Conecta tu wallet para continuar.'
              : 'La API respondió con un error (${res.statusCode}).',
        );
      }
      return res.body.isEmpty ? null : jsonDecode(utf8.decode(res.bodyBytes));
    } catch (error) {
      if (!_hasCustomClient && error is! StateError) {
        return _handleDemoRequest(
          path,
          method: method,
          body: body,
          query: query,
        );
      }
      rethrow;
    }
  }

  dynamic _handleDemoRequest(
    String path, {
    required String method,
    Json? body,
    Map<String, String>? query,
  }) {
    if (path == 'feed') {
      final scope = query?['scope'] ?? 'all';
      final q = (query?['q'] ?? '').toLowerCase().trim();
      return _demoPosts.where((post) {
        if (scope == 'saved' && post['saved'] != true) return false;
        if (q.isNotEmpty) {
          final title = (post['title'] as String? ?? '').toLowerCase();
          final author =
              ((post['author'] as Json?)?['name'] as String? ?? '').toLowerCase();
          return title.contains(q) || author.contains(q);
        }
        return true;
      }).toList();
    }

    if (path == 'me' && method == 'GET') {
      return profile;
    }
    if (path == 'me' && method == 'PATCH') {
      profile = {
        ...?profile,
        if (body?['name'] != null) 'name': body!['name'],
        if (body?['bio'] != null) 'bio': body!['bio'],
      };
      notifyListeners();
      return profile;
    }

    if (path.startsWith('profiles/')) {
      final segments = path.split('/');
      final id = segments[1];
      if (segments.length == 2) {
        if (id == profile?['id']) return profile;
        final match = _demoPosts.firstWhere(
          (p) => (p['author'] as Json?)?['id'] == id,
          orElse: () => _demoPosts.first,
        );
        final name = (match['author'] as Json?)?['name'] as String? ?? 'Plotter';
        return {
          'id': id,
          'name': name,
          'wallet': '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2',
          'bio': 'Analista on-chain compartiendo paneles de Solana en PlotRelay.',
          'followers': 89,
          'following': 19,
          'postCount': _demoPosts
              .where((p) => (p['author'] as Json?)?['id'] == id)
              .length,
          'isFollowing': false,
        };
      }
      if (segments.length == 3 && segments[2] == 'posts') {
        if (id == profile?['id']) return _demoPosts;
        return _demoPosts
            .where((p) => (p['author'] as Json?)?['id'] == id)
            .toList();
      }
      if (segments.length == 3 && segments[2] == 'follow') {
        return null;
      }
    }

    if (path == 'market/pools' || path == 'market/search') {
      final q = (query?['q'] ?? '').toLowerCase();
      final pools = [
        {
          'attributes': {
            'name': 'SOL / USDC (Raydium)',
            'address': '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2',
          },
        },
        {
          'attributes': {
            'name': 'BONK / SOL (Raydium)',
            'address': 'HVNwzt7Pxfu76KHCMQPTLuTCLTm6WnQ1esLv4eizseSv',
          },
        },
        {
          'attributes': {
            'name': 'JUP / SOL (Orca)',
            'address': 'EYj9xKw6ZszwpyNibHY7JD5o3QgTVrSdcBp1fMJhrR9o',
          },
        },
        {
          'attributes': {
            'name': 'WIF / SOL (Meteora)',
            'address': 'EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKkirfPm5eyMx',
          },
        },
      ];
      return {
        'data': q.isEmpty
            ? pools
            : pools
                .where(
                  (p) => (p['attributes']!['name']!)
                      .toLowerCase()
                      .contains(q),
                )
                .toList(),
      };
    }

    if (path.startsWith('market/pools/') && path.endsWith('/ohlcv')) {
      final seed = path.codeUnits.fold<int>(0, (a, b) => a + b) % 7;
      final baseVal = seed.isEven ? 184.2 : 0.0000314;
      final step = baseVal * 0.018;
      final latestDown = seed.isOdd;
      final nowSec = DateTime.now().millisecondsSinceEpoch ~/ 1000 - 3700;
      final list = List.generate(26, (i) {
        final wave = ((i % 5) - 2) * step + (26 - i) * (step * 0.22);
        final close = double.parse(
          (baseVal + wave).toStringAsFixed(baseVal < 1 ? 7 : 2),
        );
        final open = i == 0
            ? double.parse(
                (close * (latestDown ? 1.033 : 0.962)).toStringAsFixed(
                  baseVal < 1 ? 7 : 2,
                ),
              )
            : close;
        final volume = i == 0 ? 28800 : 10000 + (i % 5) * 1000;
        return [nowSec - i * 3600, open, close, close, close, volume];
      });
      return {
        'data': {
          'attributes': {'ohlcv_list': list},
        },
      };
    }

    if (path == 'market/compare') {
      final addr = (query?['addresses'] ?? '').split(',').first.trim();
      final knownName = switch (addr) {
        '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2' => 'SOL / USDC',
        'HVNwzt7Pxfu76KHCMQPTLuTCLTm6WnQ1esLv4eizseSv' => 'BONK / SOL',
        'EYj9xKw6ZszwpyNibHY7JD5o3QgTVrSdcBp1fMJhrR9o' => 'JUP / SOL',
        'EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKkirfPm5eyMx' => 'WIF / SOL',
        _ => 'SOL / USDC',
      };
      return {
        'data': [
          {
            'attributes': {
              'address': addr,
              'name': knownName,
              'base_token_price_usd': '186.42',
              'reserve_in_usd': addr.contains('HVNw') ? '184000' : '48920410',
              'volume_usd': {'h24': '192450800'},
            },
          },
        ],
      };
    }

    if (path == 'market/mood-sticker') {
      final mood = query?['mood'] ?? 'neutral';
      final seed = query?['seed'] ?? '';
      final candidates = switch (mood) {
        'bullish' => const ['rocket-v1', 'stonks-v1', 'ronnie-coleman-v1'],
        'bearish' => const ['this-is-fine-v1', 'cobweb-v1', 'wojak-v1'],
        _ => const ['do-something-v1', 'pepe-v1', 'luka-doncic-v1'],
      };
      final idx = seed.isEmpty
          ? 0
          : seed.codeUnits.fold<int>(0, (a, b) => (a * 31 + b) & 0x7fffffff) %
              candidates.length;
      final id = candidates[idx];
      return {
        'id': id,
        'label': id,
        'mood': mood,
        'assetUrl': 'sticker-assets/$id.png',
      };
    }

    if (path == 'dashboards' && method == 'POST') {
      final newId = 'panel-${DateTime.now().millisecondsSinceEpoch}';
      final created = {
        'id': newId,
        'title': body?['title'] ?? 'Nuevo Panel',
        'spec': body?['spec'] ?? {'charts': []},
        'publishedAt': DateTime.now().toUtc().toIso8601String(),
        'author': {
          'id': profile?['id'] ?? 'demo-me',
          'name': profile?['name'] ?? 'Plotter',
        },
        'likeCount': 0,
        'commentCount': 0,
        'liked': false,
        'saved': false,
      };
      _demoPosts.insert(0, created);
      return created;
    }

    if (path.startsWith('dashboards/')) {
      final parts = path.split('/');
      final id = parts[1];
      final idx = _demoPosts.indexWhere((p) => p['id'] == id);
      final target = idx >= 0
          ? _demoPosts[idx]
          : {
              'id': id,
              'title': 'Panel de Solana',
              'spec': _demoPosts.first['spec'],
              'likeCount': 0,
              'commentCount': 0,
            };

      if (parts.length == 2 && method == 'GET') return target;
      if (parts.length == 2 && method == 'PUT') {
        if (idx >= 0 && body != null) {
          _demoPosts[idx] = {
            ..._demoPosts[idx],
            'title': body['title'] ?? _demoPosts[idx]['title'],
            'spec': body['spec'] ?? _demoPosts[idx]['spec'],
          };
          return _demoPosts[idx];
        }
        return target;
      }
      if (parts.length == 3 && parts[2] == 'publish') return target;
      if (parts.length == 3 && parts[2] == 'remix') {
        final remixId = 'remix-${DateTime.now().millisecondsSinceEpoch}';
        final remixed = {
          ...target,
          'id': remixId,
          'originalId': id,
          'author': {
            'id': profile?['id'] ?? 'demo-me',
            'name': profile?['name'] ?? 'Plotter',
          },
          'likeCount': 0,
          'commentCount': 0,
        };
        _demoPosts.insert(0, remixed);
        return remixed;
      }
      if (parts.length == 3 && parts[2] == 'comments') {
        if (method == 'GET') {
          return _demoComments[id] ?? <Json>[];
        }
        if (method == 'POST') {
          final comment = {
            'id': 'c-${DateTime.now().millisecondsSinceEpoch}',
            'name': profile?['name'] ?? 'Plotter',
            'body': body?['body'] ?? '',
            'created': DateTime.now().toUtc().toIso8601String(),
          };
          _demoComments.putIfAbsent(id, () => []).insert(0, comment);
          if (idx >= 0) {
            _demoPosts[idx]['commentCount'] =
                ((_demoPosts[idx]['commentCount'] as int?) ?? 0) + 1;
          }
          return comment;
        }
      }
      if (parts.length == 4 && parts[2] == 'actions') {
        final kind = parts[3];
        if (idx >= 0) {
          final active = method == 'PUT';
          if (kind == 'like') {
            _demoPosts[idx]['liked'] = active;
            final current = (_demoPosts[idx]['likeCount'] as int?) ?? 0;
            _demoPosts[idx]['likeCount'] =
                (current + (active ? 1 : -1)).clamp(0, 1 << 20);
          } else if (kind == 'save') {
            _demoPosts[idx]['saved'] = active;
          }
        }
        return null;
      }
    }

    return null;
  }

  Future<List<Json>> list(String path, [Map<String, String>? query]) async =>
      (await request(path, query: query) as List).cast<Json>();

  Future<Json?> refreshMe() async {
    if (_token == null) return null;
    final me = await request('me') as Json;
    profile = me;
    notifyListeners();
    return me;
  }

  Future<List<Json>> stylePresets() async {
    if (_cachedPresets != null) return _cachedPresets!;
    try {
      final rows = await list('style-presets');
      _cachedPresets = rows;
      return rows;
    } catch (_) {
      return const [
        {
          'id': 'lava-v1',
          'colors': ['#FFD166', '#FF7518', '#BA2449'],
        },
        {
          'id': 'static-v1',
          'colors': ['#907AFF', '#292055'],
        },
      ];
    }
  }

  Future<List<Json>> stickers() async {
    if (_cachedStickers != null) return _cachedStickers!;
    try {
      final rows = await list('stickers');
      _cachedStickers = rows;
      return rows;
    } catch (_) {
      return const [
        {'id': 'flame-v1', 'glyph': '🔥'},
        {'id': 'orbit-v1', 'glyph': '🪐'},
      ];
    }
  }

  Future<void> authenticate(
    String wallet,
    Future<String> Function(String) sign,
  ) async {
    final challenge = await request(
      'auth/challenge',
      method: 'POST',
      body: {'wallet': wallet},
    ) as Json;
    final signature = await sign(challenge['message'] as String);
    final session = await request(
      'auth/verify',
      method: 'POST',
      body: {
        'challengeId': challenge['challengeId'],
        'signature': signature,
      },
    ) as Json;
    _demoMode = false;
    _token = session['token'] as String;
    profile = session['profile'] as Json;
    notifyListeners();
  }

  Future<void> logout() async {
    if (!_demoMode) {
      try {
        await request('auth/session', method: 'DELETE');
      } catch (_) {}
    }
    _demoMode = false;
    profile = null;
    _token = null;
    notifyListeners();
  }

  @override
  void dispose() {
    _client.close();
    super.dispose();
  }
}
