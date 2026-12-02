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
      Uri.parse('$base/$path').replace(queryParameters: query),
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

  Future<void> authenticate(
    String wallet,
    Future<String> Function(String) sign,
  ) async {
    final challenge =
        await request(
              'auth/challenge',
              method: 'POST',
              body: {'wallet': wallet},
            )
            as Json;
    final signature = await sign(challenge['message'] as String);
    final session =
        await request(
              'auth/verify',
              method: 'POST',
              body: {
                'challengeId': challenge['challengeId'],
                'signature': signature,
              },
            )
            as Json;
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
