import 'dart:convert';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:campus_shuttle/api.dart';

void main() {
  test('sends bearer authentication and JSON', () async {
    final client = MockClient((request) async {
      expect(request.headers['Authorization'], 'Bearer test-token');
      expect(jsonDecode(request.body), {'seat': 1});
      return http.Response('{"state":"CONFIRMED"}', 200);
    });
    final api = ShuttleApi(client: client, baseUrl: 'https://example.test/api')
      ..token = 'test-token';
    expect(await api.request('/bookings', method: 'POST', body: {'seat': 1}), {
      'state': 'CONFIRMED',
    });
    api.close();
  });

  test('reports rejected requests without exposing response content', () async {
    final api = ShuttleApi(
      client: MockClient((_) async => http.Response('private detail', 403)),
      baseUrl: 'https://example.test/api',
    );
    await expectLater(
      api.request('/bookings'),
      throwsA(
        predicate(
          (e) =>
              e.toString().contains('403') &&
              !e.toString().contains('private detail'),
        ),
      ),
    );
    api.close();
  });
}
