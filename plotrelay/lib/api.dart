import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

typedef Json = Map<String, dynamic>;
const configuredApi = String.fromEnvironment('PLOTRELAY_API_URL');

class PlotRelayApi extends ChangeNotifier {
  PlotRelayApi([http.Client? client]) : _client = client ?? http.Client();
  final http.Client _client;
  String? _token;
  Json? profile;
  List<Json>? _cachedPresets;
  List<Json>? _cachedStickers;

  bool get isAuthenticated => profile != null && _token != null;

  String get base => configuredApi.isNotEmpty
      ? configuredApi
      : !kIsWeb && defaultTargetPlatform == TargetPlatform.android
          ? 'http://10.0.2.2:3000/api'
          : 'http://localhost:3000/api';

  Future<dynamic> request(
    String path, {
    String method = 'GET',
    Json? body,
    Map<String, String>? query,
  }) async {
    final req = http.Request(
      method,
      Uri.parse('$base/$path').replace(
        queryParameters: query == null || query.isEmpty ? null : query,
      ),
    );
    if (_token case final token?) {
      req.headers['Authorization'] = 'Bearer $token';
    }
    if (body != null) {
      req.headers['Content-Type'] = 'application/json';
      req.body = jsonEncode(body);
    }
    final res = await _client
        .send(req)
        .then(http.Response.fromStream)
        .timeout(const Duration(seconds: 12));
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
    _token = session['token'] as String;
    profile = session['profile'] as Json;
    notifyListeners();
  }

  Future<void> logout() async {
    await request('auth/session', method: 'DELETE');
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
