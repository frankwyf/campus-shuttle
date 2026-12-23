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
  // The workspace header and error message can be outside the lazy ListView.
  final dynamic state = tester.state(find.byType(ShuttleHome));
  fail(
    'Timed out waiting for $finder. Page: ${state.page}, busy: ${state.busy}, '
    'drafts: ${state.drafts.length}, error: ${state.error}',
  );
}

Future<void> tapVisible(
  WidgetTester tester,
  Finder finder, {
  int index = 0,
  bool last = false,
}) async {
  await waitFor(tester, finder);
  final target = last ? finder.last : finder.at(index);
  for (var i = 0; i < 50; i++) {
    await waitFor(tester, finder);
    await tester.ensureVisible(target);
    await tester.pumpAndSettle();
    final widgets = target.evaluate();
    final controls = [
      ...widgets.map((element) => element.widget),
      ...find
          .ancestor(
            of: target,
            matching: find.byWidgetPredicate(
              (widget) =>
                  widget is ButtonStyleButton ||
                  widget is IconButton ||
                  widget is ChoiceChip,
            ),
          )
          .evaluate()
          .map((element) => element.widget),
    ];
    final enabled =
        widgets.isNotEmpty &&
        controls.every((widget) {
          if (widget is ButtonStyleButton) return widget.onPressed != null;
          if (widget is IconButton) return widget.onPressed != null;
          if (widget is ChoiceChip) return widget.onSelected != null;
          return true;
        });
    if (enabled && target.hitTestable().evaluate().isNotEmpty) {
      await tester.tap(target);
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

Future<String> publishSyntheticJourney() async {
  final api = ShuttleApi();
  try {
    final login =
        await api.request(
              '/login',
              method: 'POST',
              body: {'username': 'dispatcher', 'password': demoPassword},
            )
            as Map;
    api.token = login['token'] as String;
    await api.request(
      '/stops',
      method: 'POST',
      body: {'name': 'Journey origin'},
    );
    await api.request(
      '/stops',
      method: 'POST',
      body: {'name': 'Journey destination'},
    );
    final stops = await api.request('/stops') as List;
    final origin =
        (stops.firstWhere((s) => s['name'] == 'Journey origin') as Map)['id'];
    final destination =
        (stops.firstWhere((s) => s['name'] == 'Journey destination')
            as Map)['id'];
    final route =
        await api.request(
              '/routes',
              method: 'POST',
              body: {
                'name': 'Journey route',
                'originId': origin,
                'destinationId': destination,
              },
            )
            as Map;
    final vehicle =
        await api.request(
              '/vehicles',
              method: 'POST',
              body: {'name': 'Journey vehicle', 'capacity': 12},
            )
            as Map;
    final date = DateTime.now()
        .toUtc()
        .add(const Duration(days: 1))
        .toIso8601String()
        .substring(0, 10);
    final calendar =
        await api.request(
              '/calendars',
              method: 'POST',
              body: {
                'name': 'Journey calendar',
                'zone': 'UTC',
                'startDate': date,
                'endDate': date,
                'weekdayMask': 127,
              },
            )
            as Map;
    final csv =
        'route_id,vehicle_id,calendar_id,local_departure,duration_seconds,service_date\n'
        '${route['id']},${vehicle['id']},${calendar['id']},12:00,600,$date';
    final preview =
        await api.request(
              '/schedule-import/preview',
              method: 'POST',
              body: {'csv': csv},
            )
            as Map;
    expect(preview['issues'], isEmpty);
    final result =
        await api.request(
              '/schedule-import/confirm',
              method: 'POST',
              body: {'csv': csv, 'digest': preview['digest']},
            )
            as Map;
    expect(result['created'], 1);
    final retry =
        await api.request(
              '/schedule-import/confirm',
              method: 'POST',
              body: {'csv': csv, 'digest': preview['digest']},
            )
            as Map;
    expect(retry['created'], 0);
    final now = DateTime.now().millisecondsSinceEpoch ~/ 1000;
    final trips = await api.request('/trips?from=$now') as List;
    final tripId =
        (trips.firstWhere(
                  (t) =>
                      t['originId'] == origin &&
                      t['destinationId'] == destination,
                )
                as Map)['id']
            as String;
    final inspectors = await api.request('/inspectors') as List;
    final inspectorId =
        (inspectors.firstWhere((a) => a['username'] == 'inspector')
            as Map)['id'];
    await api.request(
      '/assignments',
      method: 'POST',
      body: {'inspectorId': inspectorId, 'tripId': tripId},
    );
    await api.request('/logout', method: 'POST');
    return tripId;
  } finally {
    api.close();
  }
}

Future<void> chooseStop(WidgetTester tester, int index, String name) async {
  final dropdown = find.byType(DropdownButton<String>);
  await tapVisible(tester, dropdown, index: index);
  await tester.pumpAndSettle();
  await tapVisible(tester, find.text(name), last: true);
  await tester.pumpAndSettle();
}

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('passenger plans, reserves and inspector boards the ticket', (
    tester,
  ) async {
    expect(demoPassword.length, greaterThanOrEqualTo(12));
    final tripIdExpected = await publishSyntheticJourney();
    await tester.pumpWidget(const ShuttleApp());
    await signIn(tester, 'passenger');

    await tapVisible(tester, find.widgetWithText(ChoiceChip, 'Planner'));
    await chooseStop(tester, 0, 'Journey origin');
    await chooseStop(tester, 1, 'Journey destination');
    await tapVisible(tester, find.text('Plan from now'));
    await waitFor(tester, find.textContaining('Earliest arrival ·'));
    await tapVisible(tester, find.text('Book'));
    final dropdowns = find.byType(DropdownButton<String>);
    await waitFor(tester, dropdowns);
    final tripDropdown = dropdowns.first;
    expect(
      tester.widget<DropdownButton<String>>(tripDropdown).value,
      tripIdExpected,
    );
    await tapVisible(tester, find.text('Reserve'));
    await waitFor(tester, find.text('CONFIRMED'));
    await tapVisible(tester, find.byType(PopupMenuButton<String>));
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

      final passengerLogin =
          await api.request(
                '/login',
                method: 'POST',
                body: {'username': 'passenger', 'password': demoPassword},
              )
              as Map;
      api.token = passengerLogin['token'] as String;
      await api.request(
        '/bookings',
        method: 'POST',
        body: {
          'tripId': tripIdExpected,
          'seat': 2,
          'requestKey': 'mobile-rebook-original',
        },
      );
      final dispatcherLogin =
          await api.request(
                '/login',
                method: 'POST',
                body: {'username': 'dispatcher', 'password': demoPassword},
              )
              as Map;
      api.token = dispatcherLogin['token'] as String;
      final now = DateTime.now().millisecondsSinceEpoch ~/ 1000;
      final trips = await api.request('/trips?from=$now') as List;
      final original =
          trips.firstWhere((t) => t['id'] == tripIdExpected) as Map;
      await api.request(
        '/trips',
        method: 'POST',
        body: {
          'originId': original['originId'],
          'destinationId': original['destinationId'],
          'departure': now + 86400,
          'arrival': now + 87000,
          'capacity': 2,
          'vehicle': 'Mobile replacement',
        },
      );
      await api.request(
        '/trips/$tripIdExpected/cancel',
        method: 'POST',
        body: {'reason': 'Synthetic note', 'category': 'WEATHER'},
      );
      await api.request('/logout', method: 'POST');
      await tapVisible(tester, find.byTooltip('Sign out'));
      await signIn(tester, 'passenger');
      await tapVisible(tester, find.widgetWithText(ChoiceChip, 'Bookings'));
      await tapVisible(tester, find.textContaining('Ask assistant'));
      await waitFor(
        tester,
        find.textContaining(
          'Review the replacement and confirm each seat in My bookings.',
        ),
      );
      await tapVisible(tester, find.text('Start replacement'));
      await waitFor(tester, find.text('Replacement progress'));
      await tapVisible(tester, find.text('Confirm segment'));
      await waitFor(tester, find.text('CONFIRMED'));

      // Persist a two-leg draft, then recover it after the second leg fills.
      final dispatch =
          await api.request(
                '/login',
                method: 'POST',
                body: {'username': 'dispatcher', 'password': demoPassword},
              )
              as Map;
      api.token = dispatch['token'] as String;
      for (final name in [
        'Recovery origin',
        'Recovery transfer',
        'Recovery destination',
      ]) {
        await api.request('/stops', method: 'POST', body: {'name': name});
      }
      final recoveryStops = await api.request('/stops') as List;
      String stopId(String name) =>
          (recoveryStops.firstWhere((s) => s['name'] == name) as Map)['id']
              as String;
      final a = stopId('Recovery origin'),
          b = stopId('Recovery transfer'),
          c = stopId('Recovery destination');
      final start = DateTime.now().millisecondsSinceEpoch ~/ 1000 + 3600;
      for (final entry in [
        [a, c, 0, 'Recovery original'],
        [a, b, 900, 'Recovery first'],
        [b, c, 1800, 'Recovery second'],
        [b, c, 2700, 'Recovery later'],
      ]) {
        final departure = start + (entry[2] as int);
        await api.request(
          '/trips',
          method: 'POST',
          body: {
            'originId': entry[0],
            'destinationId': entry[1],
            'departure': departure,
            'arrival': departure + 600,
            'capacity': 1,
            'vehicle': entry[3],
          },
        );
      }
      final recoveryTrips = await api.request('/trips?from=$start') as List;
      String recoveryTripId(String name) =>
          (recoveryTrips.firstWhere((t) => t['vehicle'] == name) as Map)['id']
              as String;
      final recoveryOriginal = recoveryTripId('Recovery original'),
          first = recoveryTripId('Recovery first'),
          second = recoveryTripId('Recovery second'),
          later = recoveryTripId('Recovery later');
      final passenger =
          await api.request(
                '/login',
                method: 'POST',
                body: {'username': 'passenger', 'password': demoPassword},
              )
              as Map;
      api.token = passenger['token'] as String;
      final recoveryBooking =
          await api.request(
                '/bookings',
                method: 'POST',
                body: {
                  'tripId': recoveryOriginal,
                  'seat': 1,
                  'requestKey': 'mobile-recovery-original',
                },
              )
              as Map;
      api.token = dispatch['token'] as String;
      await api.request(
        '/trips/$recoveryOriginal/cancel',
        method: 'POST',
        body: {'reason': 'Synthetic'},
      );
      api.token = passenger['token'] as String;
      final draft =
          await api.request(
                '/bookings/${recoveryBooking['id']}/replacement-drafts',
                method: 'POST',
                body: {
                  'tripIds': [first, second],
                },
              )
              as Map;
      await api.request(
        '/replacement-drafts/${draft['id']}/legs/0/confirm',
        method: 'POST',
        body: {'tripId': first, 'seat': 1},
      );
      await api.request(
        '/bookings',
        method: 'POST',
        body: {
          'tripId': second,
          'seat': 1,
          'requestKey': 'mobile-recovery-race',
        },
      );
      await api.request('/logout', method: 'POST');
      await tapVisible(tester, find.byTooltip('Sign out'));
      await waitFor(tester, find.text('Continue'));
      final dynamic signedOut = tester.state(find.byType(ShuttleHome));
      expect(signedOut.assistantBooking, isNull);
      await signIn(tester, 'passenger');
      await tapVisible(tester, find.widgetWithText(ChoiceChip, 'Bookings'));
      await waitFor(tester, find.text('No seats available'));
      await tapVisible(tester, find.text('Replan remaining'));
      await tapVisible(tester, find.text('Update remaining'));
      await tapVisible(tester, find.text('Confirm segment'));
      await waitFor(tester, find.textContaining('2 · $later'));
      for (
        var i = 0;
        i < 200 && find.text('CONFIRMED · Seat 1').evaluate().length < 2;
        i++
      ) {
        await tester.pump(const Duration(milliseconds: 200));
      }
      expect(find.text('CONFIRMED · Seat 1'), findsNWidgets(2));
    } finally {
      api.close();
    }
  }, timeout: const Timeout(Duration(minutes: 5)));
}
