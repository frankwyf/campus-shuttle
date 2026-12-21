import 'package:campus_shuttle/api.dart';
import 'package:campus_shuttle/main.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:qr_flutter/qr_flutter.dart';

const demoPassword = String.fromEnvironment('SHUTTLE_TEST_PASSWORD');

Future<void> waitFor(WidgetTester tester, Finder finder) async {
  for (var i = 0; i < 200; i++) {
    if (finder.evaluate().isNotEmpty) return;
    await tester.pump(const Duration(milliseconds: 200));
  }
  fail('Timed out waiting for $finder');
}

Future<void> tapVisible(WidgetTester tester, Finder finder) async {
  await waitFor(tester, finder);
  for (var i = 0; i < 50; i++) {
    await waitFor(tester, finder);
    await tester.ensureVisible(finder);
    await tester.pumpAndSettle();
    final widgets = finder.evaluate();
    final enabled = widgets.isNotEmpty &&
        (widgets.first.widget is! FilledButton ||
         (widgets.first.widget as FilledButton).onPressed != null);
    if (enabled && finder.hitTestable().evaluate().isNotEmpty) {
      await tester.tap(finder);
      await tester.pump();
      return;
    }
    await tester.pump(const Duration(milliseconds: 200));
  }
  fail('Widget did not become tappable: $finder');
}

Future<void> fillField(WidgetTester tester, String label, String value) async {
  final field = find.byWidgetPredicate(
    (widget) => widget is TextField && widget.decoration?.labelText == label,
  );
  await waitFor(tester, field);
  await tester.ensureVisible(field);
  await tester.enterText(field, value);
  FocusManager.instance.primaryFocus?.unfocus();
  await tester.pumpAndSettle();
  expect(tester.widget<TextField>(field).controller?.text, value);
}

Future<void> signIn(WidgetTester tester, String username) async {
  await waitFor(tester, find.text('Continue'));
  await fillField(tester, 'Username', username);
  await fillField(tester, 'Password', demoPassword);
  await tapVisible(tester, find.text('Continue'));
  await waitFor(tester, find.text('$username · $username'));
}

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('passenger plans, reserves and inspector boards the ticket', (
    tester,
  ) async {
    expect(demoPassword.length, greaterThanOrEqualTo(12));
    await tester.pumpWidget(const ShuttleApp());
    await signIn(tester, 'passenger');

    await tapVisible(tester, find.widgetWithText(ChoiceChip, 'Planner'));
    await tapVisible(tester, find.text('Plan from now'));
    await waitFor(tester, find.textContaining('Fewest transfers'));
    await tapVisible(tester, find.textContaining('Fewest transfers'));

    await tapVisible(tester, find.widgetWithText(ChoiceChip, 'Overview'));
    await tapVisible(tester, find.byIcon(Icons.event_seat).first);
    await tapVisible(tester, find.text('Reserve'));
    await waitFor(tester, find.text('CONFIRMED'));
    await tapVisible(tester, find.byType(PopupMenuButton<String>).first);
    await tester.pumpAndSettle();
    await tapVisible(tester, find.text('Get ticket'));
    await waitFor(tester, find.byType(QrImageView));

    // Read a fresh ticket through the API to exercise manual check-in without a camera.
    final api = ShuttleApi();
    try {
      final login =
          await api.request(
                '/login',
                method: 'POST',
                body: {'username': 'passenger', 'password': demoPassword},
              )
              as Map;
      api.token = login['token'] as String;
      final bookings = await api.request('/bookings') as List;
      final booking =
          bookings.firstWhere((b) => b['state'] == 'CONFIRMED') as Map;
      final ticket =
          await api.request('/bookings/${booking['id']}/ticket', method: 'POST')
              as Map;
      final tripId = booking['tripId'] as String;
      final code = ticket['code'] as String;
      await api.request('/logout', method: 'POST');
      api.token = '';

      await tapVisible(tester, find.byTooltip('Sign out'));
      await signIn(tester, 'inspector');
      await tapVisible(tester, find.widgetWithText(ChoiceChip, 'Check in'));
      await fillField(tester, 'Trip ID', tripId);
      await fillField(tester, 'Ticket code', code);
      await tapVisible(tester, find.widgetWithText(FilledButton, 'Check in'));
      await waitFor(tester, find.text('Ticket accepted'));
      await tapVisible(tester, find.byTooltip('Sign out'));
      await signIn(tester, 'passenger');
      await tapVisible(tester, find.widgetWithText(ChoiceChip, 'Bookings'));
      await waitFor(tester, find.text('BOARDED'));
    } finally {
      api.close();
    }
  }, timeout: const Timeout(Duration(minutes: 5)));
}
