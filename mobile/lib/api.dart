import 'dart:convert';
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

class ApiException implements Exception {
  final int status;
  ApiException(this.status);
  @override
  String toString() => 'Request failed ($status)';
}

class StaleSessionException implements Exception {}

class ShuttleApi {
  ShuttleApi({http.Client? client, String? baseUrl})
    : _client = client ?? http.Client(),
      baseUrl =
          baseUrl ??
          const String.fromEnvironment('API_BASE_URL', defaultValue: '') {
    if (this.baseUrl.isEmpty) {
      this.baseUrl = Platform.isAndroid
          ? 'http://10.0.2.2:8080/api'
          : 'http://127.0.0.1:8080/api';
    }
    if (kReleaseMode && !this.baseUrl.startsWith('https://')) {
      throw StateError('Release builds require an HTTPS API_BASE_URL');
    }
  }

  final http.Client _client;
  String baseUrl;
  String _token = '';
  int _generation = 0;
  String get token => _token;
  set token(String value) {
    _token = value;
    _generation++;
  }

  Future<dynamic> request(
    String path, {
    String method = 'GET',
    Object? body,
  }) async {
    final generation = _generation;
    final request = http.Request(method, Uri.parse('$baseUrl$path'));
    if (token.isNotEmpty) request.headers['Authorization'] = 'Bearer $token';
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.body = jsonEncode(body);
    }
    final response = await http.Response.fromStream(
      await _client.send(request).timeout(const Duration(seconds: 20)),
    ).timeout(const Duration(seconds: 20));
    if (generation != _generation) throw StaleSessionException();
    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw ApiException(response.statusCode);
    }
    return response.body.isEmpty ? null : jsonDecode(response.body);
  }

  void close() => _client.close();
}
