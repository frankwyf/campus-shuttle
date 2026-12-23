import 'dart:math';
import 'package:material_ui/material_ui.dart';
import 'package:mobile_scanner/mobile_scanner.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'api.dart';
import 'i18n.dart';

void main() => runApp(const ShuttleApp());

class ShuttleApp extends StatelessWidget {
  const ShuttleApp({super.key});
  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Campus Shuttle',
    theme: ThemeData(
      colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xff096b68)),
      useMaterial3: true,
    ),
    home: const ShuttleHome(),
  );
}

class ShuttleHome extends StatefulWidget {
  const ShuttleHome({super.key});
  @override
  State<ShuttleHome> createState() => _ShuttleHomeState();
}

class _ShuttleHomeState extends State<ShuttleHome> {
  final api = ShuttleApi();
  final username = TextEditingController();
  final password = TextEditingController();
  final question = TextEditingController();
  final observerName = TextEditingController();
  final tripId = TextEditingController();
  final ticketCode = TextEditingController();
  final notice = TextEditingController();
  final stopName = TextEditingController();
  final vehicle = TextEditingController();
  final capacity = TextEditingController(text: '20');
  final departure = TextEditingController();
  final arrival = TextEditingController();
  final delay = TextEditingController(text: '0');
  Map<String, dynamic>? account;
  List<dynamic> stops = [],
      trips = [],
      bookings = [],
      notices = [],
      observations = [],
      grants = [],
      inspectors = [],
      incidents = [];
  int tripFrom = 0;
  Map<String, dynamic>? tripCursor;
  List<dynamic> drafts = [];
  Map<String, List<int>> draftSeats = {};
  Map<String, int> draftSelection = {};
  final incidentKeys = <String, String>{};
  String? inspector, tripStatusText, pendingKey, pendingTrip;
  int? pendingSeat;
  Map<String, dynamic>? journey, answer;
  Map<String, String> checkedSeats = {};
  List<dynamic> journeyOptions = [];
  Map<String, String> cancellations = {};
  Map<String, dynamic> disruptions = {};
  String? rebooking, draftReplanning;
  String rebookMessage = '';
  List<int> availableSeats = [];
  String availability = '';
  String selectedObjective = 'EARLIEST_ARRIVAL';
  String? origin, destination, selectedTrip, ticket, error;
  int page = 0, seat = 1;
  String language = 'en';
  DateTime? planDeparture, assistantDeparture, assistantArriveBy;
  bool confirmJourney = false;
  String? assistantOrigin, assistantDestination, assistantBooking;
  String assistantZone = 'UTC';
  String t(String key) => translate(language, key);
  bool busy = false, external = false, ticketAccepted = false;

  List<dynamic> get bookingTrips {
    final byId = <String, dynamic>{
      for (final trip in trips) trip['id'] as String: trip,
    };
    for (final leg in (journey?['legs'] as List? ?? [])) {
      final id = leg['tripId'] as String?;
      if (id != null) {
        byId.putIfAbsent(
          id,
          () => {
            'id': id,
            'originId': leg['origin'],
            'destinationId': leg['destination'],
            'departure': leg['departure'],
          },
        );
      }
    }
    return byId.values.toList();
  }

  int get now => DateTime.now().millisecondsSinceEpoch ~/ 1000;
  String get role => account?['role'] as String? ?? '';
  String stop(String id) =>
      stops
          .cast<Map<String, dynamic>>()
          .where((s) => s['id'] == id)
          .map((s) => s['name'] as String)
          .firstOrNull ??
      id;
  String time(dynamic value) => DateTime.fromMillisecondsSinceEpoch(
    (value as int) * 1000,
  ).toLocal().toString().substring(0, 16);
  String key() => List.generate(
    24,
    (_) => Random.secure().nextInt(256).toRadixString(16).padLeft(2, '0'),
  ).join();

  Future<void> run(Future<void> Function() action) async {
    if (busy) return;
    setState(() {
      busy = true;
      error = null;
    });
    try {
      await action();
    } catch (e) {
      if (mounted) {
        if (e is StaleSessionException) return;
        if (e is ApiException && e.status == 401 && api.token.isNotEmpty) {
          clearSession();
          setState(() => error = 'Session expired. Please sign in again.');
        } else {
          setState(() => error = e.toString());
        }
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> selectBookingTrip(String? id) async {
    setState(() {
      selectedTrip = id;
      availability = '';
      availableSeats = [];
    });
    if (id == null) return;
    try {
      final result = await api.request('/trips/$id/availability');
      if (mounted && selectedTrip == id) {
        setState(() {
          availability = "${result['state']} · ${result['availableSeats']}";
          availableSeats = List<int>.from(result['seats'] as List);
          if (availableSeats.isNotEmpty) seat = availableSeats.first;
        });
      }
    } catch (_) {
      // The reservation endpoint remains authoritative.
    }
  }

  Future<void> refresh() async {
    final from = now;
    final data = await Future.wait([
      api.request('/stops'),
      api.request('/trips/page?from=$from'),
      api.request('/notices'),
      api.request('/trip-cancellations'),
    ]);
    stops = data[0] as List;
    trips = data[1]['items'] as List;
    tripFrom = from;
    tripCursor = data[1]['next'] == null
        ? null
        : Map<String, dynamic>.from(data[1]['next'] as Map);
    notices = data[2] as List;
    cancellations = {
      for (final c in data[3] as List)
        c['tripId'] as String: c['reason'] as String,
    };
    origin ??= trips.isNotEmpty
        ? trips.first['originId'] as String
        : (stops.isEmpty ? null : stops.first['id'] as String);
    destination ??= trips.isNotEmpty
        ? trips.first['destinationId'] as String
        : (stops.length < 2 ? null : stops[1]['id'] as String);
    if (selectedTrip != null &&
        !bookingTrips.any((t) => t['id'] == selectedTrip)) {
      selectedTrip = null;
    }
    if (role == 'PASSENGER') {
      bookings = await api.request('/bookings') as List;
      drafts = await api.request('/replacement-drafts') as List;
      draftSeats = {};
      for (final draft in drafts) {
        final remaining = (draft['legs'] as List).where(
          (l) => l['bookingId'] == null,
        );
        if (remaining.isEmpty) continue;
        final leg = remaining.first;
        final key = "${draft['id']}:${leg['position']}";
        final availability = await api.request(
          "/trips/${leg['tripId']}/availability",
        );
        final seats = (availability['seats'] as List).cast<int>();
        draftSeats[key] = seats;
        if (seats.isNotEmpty && !seats.contains(draftSelection[key])) {
          draftSelection[key] = seats.first;
        }
      }
      final interrupted = await api.request('/bookings/disruptions') as List;
      disruptions = {for (final d in interrupted) d['bookingId'] as String: d};
      grants = await api.request('/grants') as List;
    }
    if (role == 'DISPATCHER') {
      inspectors = await api.request('/inspectors') as List;
    }
    if (role == 'PASSENGER' || role == 'DISPATCHER') {
      incidents = await api.request('/incidents') as List;
    }
    if (role == 'OBSERVER') {
      observations = await api.request('/observations') as List;
    }
  }

  Future<void> loadMoreTrips() => run(() async {
    final cursor = tripCursor;
    if (cursor == null) return;
    final query = Uri(
      queryParameters: {
        'from': '$tripFrom',
        'afterDeparture': "${cursor['departure']}",
        'afterId': cursor['id'] as String,
      },
    ).query;
    final result = await api.request('/trips/page?$query');
    final seen = {for (final trip in trips) trip['id'] as String};
    trips.addAll(
      (result['items'] as List).where((trip) => !seen.contains(trip['id'])),
    );
    tripCursor = result['next'] == null
        ? null
        : Map<String, dynamic>.from(result['next'] as Map);
  });

  Future<void> showTripStatus(String id) => run(() async {
    tripStatusText = null;
    final status = await api.request('/trips/$id/status');
    tripStatusText =
        'Arrival ${time(status['predictedArrival'])} · ${status['stale'] == true ? 'Scheduled fallback' : 'Recent observation'}';
  });

  Future<void> login() => run(() async {
    final result = await api.request(
      '/login',
      method: 'POST',
      body: {'username': username.text, 'password': password.text},
    );
    api.token = result['token'] as String;
    account = Map<String, dynamic>.from(result['account'] as Map);
    password.clear();
    await refresh();
  });

  void clearSession() {
    api.token = '';
    account = null;
    page = 0;
    ticket = null;
    ticketAccepted = false;
    journey = null;
    journeyOptions = [];
    answer = null;
    checkedSeats = {};
    bookings = [];
    drafts = [];
    tripCursor = null;
    draftSeats = {};
    draftSelection = {};
    cancellations = {};
    availability = '';
    disruptions = {};
    rebooking = null;
    draftReplanning = null;
    rebookMessage = '';
    availableSeats = [];
    observations = [];
    grants = [];
    inspectors = [];
    incidents = [];
    incidentKeys.clear();
    for (final controller in [
      username,
      password,
      question,
      observerName,
      tripId,
      ticketCode,
      notice,
      stopName,
      vehicle,
      departure,
      arrival,
    ]) {
      controller.clear();
    }
    capacity.text = '20';
    delay.text = '0';
    external = false;
    origin = null;
    destination = null;
    selectedTrip = null;
    inspector = null;
    pendingKey = null;
    pendingTrip = null;
    pendingSeat = null;
    seat = 1;
    selectedObjective = 'EARLIEST_ARRIVAL';
    tripStatusText = null;
    planDeparture = null;
    assistantDeparture = null;
    assistantArriveBy = null;
    confirmJourney = false;
    assistantOrigin = null;
    assistantDestination = null;
    assistantBooking = null;
    assistantZone = 'UTC';
  }

  Future<void> logout() => run(() async {
    try {
      await api.request('/logout', method: 'POST');
    } finally {
      clearSession();
    }
  });

  String _offsetZone(DateTime value) {
    final minutes = value.timeZoneOffset.inMinutes;
    final absolute = minutes.abs();
    return '${minutes < 0 ? '-' : '+'}${(absolute ~/ 60).toString().padLeft(2, '0')}:${(absolute % 60).toString().padLeft(2, '0')}';
  }

  Future<void> chooseAssistantDeparture({bool deadline = false}) async {
    final current =
        (deadline ? assistantArriveBy : assistantDeparture) ?? DateTime.now();
    final date = await showDatePicker(
      context: context,
      initialDate: current,
      firstDate: DateTime.now(),
      lastDate: DateTime.now().add(const Duration(days: 30)),
    );
    if (date == null || !mounted) return;
    final clock = await showTimePicker(
      context: context,
      initialTime: TimeOfDay.fromDateTime(current),
    );
    if (clock == null || !mounted) return;
    final selected = DateTime(
      date.year,
      date.month,
      date.day,
      clock.hour,
      clock.minute,
    );
    setState(() {
      if (deadline) {
        assistantArriveBy = selected;
      } else {
        assistantDeparture = selected;
      }
    });
  }

  Future<void> chooseDeparture() async {
    final current = planDeparture ?? DateTime.now();
    final date = await showDatePicker(
      context: context,
      initialDate: current,
      firstDate: DateTime.now(),
      lastDate: DateTime.now().add(const Duration(days: 30)),
    );
    if (date == null || !mounted) return;
    final clock = await showTimePicker(
      context: context,
      initialTime: TimeOfDay.fromDateTime(current),
    );
    if (clock == null || !mounted) return;
    setState(
      () => planDeparture = DateTime(
        date.year,
        date.month,
        date.day,
        clock.hour,
        clock.minute,
      ),
    );
  }

  String publicCategory(String category) => t(
    {
          'VEHICLE': 'Vehicle unavailable',
          'WEATHER': 'Weather disruption',
          'OPERATIONS': 'Operational disruption',
        }[category] ??
        'Service disruption',
  );

  Future<void> replan(String booking) => run(() async {
    final d = disruptions[booking];
    if (d == null) return;
    rebooking = booking;
    draftReplanning = null;
    rebookMessage = '';
    origin = d['originId'] as String;
    destination = d['destinationId'] as String;
    planDeparture = null;
    journey = null;
    journeyOptions = [];
    page = pages.indexOf('Planner');
    final options =
        await api.request(
              '/bookings/${Uri.encodeComponent(booking)}/alternatives',
            )
            as List;
    journeyOptions = options;
    selectedObjective = 'EARLIEST_ARRIVAL';
    if (options.isNotEmpty) {
      journey = Map<String, dynamic>.from(options.first['journey'] as Map);
    } else {
      rebookMessage = 'No available alternative';
    }
  });

  Future<void> startDraft() => run(() async {
    final trips = (journey!['legs'] as List)
        .map((l) => l['tripId'])
        .whereType<String>()
        .toList();
    final path = draftReplanning == null
        ? '/bookings/${Uri.encodeComponent(rebooking!)}/replacement-drafts'
        : '/replacement-drafts/$draftReplanning/replan';
    await api.request(path, method: 'POST', body: {'tripIds': trips});
    rebooking = null;
    draftReplanning = null;
    rebookMessage = '';
    await refresh();
    page = pages.indexOf('Bookings');
  });

  Future<void> replanRemaining(Map draft) => run(() async {
    final result = await api.request(
      "/replacement-drafts/${draft['id']}/remaining",
    );
    rebooking = draft['originalBookingId'] as String;
    draftReplanning = draft['id'] as String;
    origin = result['origin'] as String;
    destination = result['destination'] as String;
    planDeparture = null;
    journeyOptions = result['options'] as List;
    selectedObjective = 'EARLIEST_ARRIVAL';
    journey = journeyOptions.isEmpty
        ? null
        : Map<String, dynamic>.from(journeyOptions.first['journey'] as Map);
    rebookMessage = journey == null ? 'No available alternative' : '';
    page = pages.indexOf('Planner');
  });

  Future<void> confirmDraft(String id, int position, String tripId) =>
      run(() async {
        try {
          await api.request(
            '/replacement-drafts/$id/legs/$position/confirm',
            method: 'POST',
            body: {'tripId': tripId, 'seat': draftSelection['$id:$position']},
          );
        } finally {
          await refresh();
        }
      });

  Future<void> closeDraft(String id) => run(() async {
    await api.request('/replacement-drafts/$id/close', method: 'POST');
    await refresh();
  });

  Future<void> checkSeats(String id) => run(() async {
    final result = await api.request('/trips/$id/availability');
    checkedSeats[id] = "${result['state']} · ${result['availableSeats']}";
  });

  Future<void> askRebook(String booking) => run(() async {
    assistantBooking = booking;
    final result = await api.request(
      '/assistant',
      method: 'POST',
      body: {
        'question': 'Find replacement',
        'bookingId': booking,
        'language': language,
        'allowExternal': false,
      },
    );
    answer = Map<String, dynamic>.from(result as Map);
    page = pages.indexOf('Assistant');
  });

  Future<void> continueRecommendation(Map option) => run(() async {
    final legs = option['legs'] as List;
    final tripIds = legs
        .map((leg) => leg['tripId'])
        .whereType<String>()
        .toList();
    if (tripIds.isEmpty) return;
    if (assistantBooking != null) {
      await api.request(
        '/bookings/${Uri.encodeComponent(assistantBooking!)}/replacement-drafts',
        method: 'POST',
        body: {'tripIds': tripIds},
      );
      await refresh();
      page = pages.indexOf('Bookings');
    } else {
      journey = {'arrival': option['arrival'], 'legs': legs};
      rebooking = null;
      await selectBookingTrip(tripIds.first);
      page = pages.indexOf('Bookings');
    }
  });

  Future<void> reserve() => run(() async {
    if (pendingKey == null ||
        pendingTrip != selectedTrip ||
        pendingSeat != seat) {
      pendingKey = key();
      pendingTrip = selectedTrip;
      pendingSeat = seat;
    }
    await api.request(
      '/bookings',
      method: 'POST',
      body: {'tripId': selectedTrip, 'seat': seat, 'requestKey': pendingKey},
    );
    pendingKey = null;
    rebooking = null;
    draftReplanning = null;
    rebookMessage = '';
    await refresh();
    page = pages.indexOf('Bookings');
  });

  Future<void> issue(String id) => run(() async {
    final result = await api.request('/bookings/$id/ticket', method: 'POST');
    ticket = result['code'] as String;
  });

  Future<void> cancel(String id) => run(() async {
    await api.request('/bookings/$id', method: 'DELETE');
    ticket = null;
    await refresh();
  });

  Future<void> post(String path, Object body) => run(() async {
    await api.request(path, method: 'POST', body: body);
    await refresh();
  });

  Future<void> checkIn() => run(() async {
    ticketAccepted = false;
    await api.request(
      '/board',
      method: 'POST',
      body: {'tripId': tripId.text, 'code': ticketCode.text},
    );
    ticketAccepted = true;
    ticketCode.clear();
    await refresh();
  });

  Future<void> createTrip() => run(() async {
    final from = DateTime.tryParse(departure.text),
        to = DateTime.tryParse(arrival.text);
    final seats = int.tryParse(capacity.text);
    if (from == null ||
        to == null ||
        seats == null ||
        origin == null ||
        destination == null) {
      throw Exception('Choose stops and enter valid dates and capacity.');
    }
    await api.request(
      '/trips',
      method: 'POST',
      body: {
        'originId': origin,
        'destinationId': destination,
        'vehicle': vehicle.text,
        'capacity': seats,
        'departure': from.millisecondsSinceEpoch ~/ 1000,
        'arrival': to.millisecondsSinceEpoch ~/ 1000,
      },
    );
    await refresh();
  });

  Future<void> report(String trip, String category) => run(() async {
    final signature = '$trip:$category';
    final requestKey = incidentKeys.putIfAbsent(signature, key);
    await api.request(
      '/incidents',
      method: 'POST',
      body: {'tripId': trip, 'category': category, 'requestKey': requestKey},
    );
    incidentKeys.remove(signature);
    await refresh();
  });

  Future<void> revoke(String id) => run(() async {
    await api.request('/grants/$id', method: 'DELETE');
    await refresh();
  });

  Future<void> scan() async {
    final result = await Navigator.of(
      context,
    ).push<String>(MaterialPageRoute(builder: (_) => const ScanPage()));
    if (result != null && mounted) setState(() => ticketCode.text = result);
  }

  @override
  void dispose() {
    api.close();
    for (final controller in [
      username,
      password,
      question,
      observerName,
      tripId,
      ticketCode,
      notice,
      stopName,
      vehicle,
      capacity,
      departure,
      arrival,
      delay,
    ]) {
      controller.dispose();
    }
    super.dispose();
  }

  Widget field(
    TextEditingController controller,
    String label, {
    bool secret = false,
  }) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 6),
    child: TextField(
      controller: controller,
      obscureText: secret,
      decoration: InputDecoration(
        labelText: label,
        border: const OutlineInputBorder(),
      ),
    ),
  );

  Widget card(String title, List<Widget> children) => Card(
    child: Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(title, style: Theme.of(context).textTheme.titleLarge),
          const SizedBox(height: 12),
          ...children,
        ],
      ),
    ),
  );

  List<String> get pages => [
    'Overview',
    'Planner',
    'Assistant',
    if (role == 'PASSENGER') 'Bookings',
    if (role == 'OBSERVER') 'Shared',
    if (role == 'INSPECTOR') 'Check in',
    if (role == 'DISPATCHER') 'Operations',
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Campus Shuttle'),
        actions: [
          DropdownButton<String>(
            value: language,
            items: const [
              DropdownMenuItem(value: 'en', child: Text('EN')),
              DropdownMenuItem(value: 'zh-CN', child: Text('中文')),
              DropdownMenuItem(value: 'ja', child: Text('日本語')),
            ],
            onChanged: (value) {
              if (value != null) setState(() => language = value);
            },
          ),
          if (account != null)
            IconButton(
              onPressed: busy ? null : logout,
              icon: const Icon(Icons.logout),
              tooltip: 'Sign out',
            ),
        ],
      ),
      body: SafeArea(
        child: ListView(
          key: ValueKey('$role:$page'),
          padding: const EdgeInsets.all(16),
          children: [
            if (busy) const LinearProgressIndicator(),
            if (error != null)
              Semantics(
                liveRegion: true,
                child: Text(error!, style: const TextStyle(color: Colors.red)),
              ),
            if (account == null)
              card(t('Sign in'), [
                field(username, t('Username')),
                field(password, t('Password'), secret: true),
                FilledButton(
                  onPressed: busy ? null : login,
                  child: Text(t('Continue')),
                ),
              ])
            else ...[
              Text('${account!['username']} · ${role.toLowerCase()}'),
              const SizedBox(height: 12),
              Wrap(
                spacing: 8,
                children: [
                  for (int i = 0; i < pages.length; i++)
                    ChoiceChip(
                      label: Text(t(pages[i])),
                      selected: page == i,
                      onSelected: (_) => setState(() => page = i),
                    ),
                ],
              ),
              const SizedBox(height: 12),
              if (tripCursor != null &&
                  ['Overview', 'Bookings', 'Operations'].contains(pages[page]))
                OutlinedButton(
                  onPressed: busy ? null : loadMoreTrips,
                  child: Text(t(busy ? 'Loading' : 'Load more trips')),
                ),
              if (pages[page] == 'Overview') ...[
                card('Service timetable', [
                  for (final trip in trips)
                    ListTile(
                      title: Text(
                        '${stop(trip['originId'])} → ${stop(trip['destinationId'])}',
                      ),
                      subtitle: Text(
                        '${trip['vehicle']} · ${time(trip['departure'])}',
                      ),
                      onTap: role == 'PASSENGER' || role == 'DISPATCHER'
                          ? () => showTripStatus(trip['id'] as String)
                          : null,
                      trailing: role == 'PASSENGER'
                          ? IconButton(
                              icon: const Icon(Icons.event_seat),
                              onPressed: () {
                                setState(
                                  () => page = pages.indexOf('Bookings'),
                                );
                                selectBookingTrip(trip['id'] as String);
                              },
                            )
                          : null,
                    ),
                ]),
                if (tripStatusText != null) Text(tripStatusText!),
                card('Notices', [
                  for (final item in notices) Text(item['body'] as String),
                ]),
              ],
              if (pages[page] == 'Planner')
                card(t('Earliest arrival'), [
                  if (rebooking != null)
                    Text(
                      t(
                        'Your original ticket is invalid. Confirm each new seat separately.',
                      ),
                    ),
                  if (rebookMessage.isNotEmpty) Text(t(rebookMessage)),
                  DropdownButton<String>(
                    isExpanded: true,
                    value: origin,
                    hint: Text(t('From')),
                    items: [
                      for (final s in stops)
                        DropdownMenuItem(
                          value: s['id'] as String,
                          child: Text(s['name'] as String),
                        ),
                    ],
                    onChanged: (v) => setState(() => origin = v),
                  ),
                  DropdownButton<String>(
                    isExpanded: true,
                    value: destination,
                    hint: Text(t('To')),
                    items: [
                      for (final s in stops)
                        DropdownMenuItem(
                          value: s['id'] as String,
                          child: Text(s['name'] as String),
                        ),
                    ],
                    onChanged: (v) => setState(() => destination = v),
                  ),
                  OutlinedButton(
                    onPressed: chooseDeparture,
                    child: Text(
                      planDeparture == null
                          ? t('Select time')
                          : '${t('Depart after')} · ${planDeparture!.toLocal()} (${planDeparture!.timeZoneName})',
                    ),
                  ),
                  if (planDeparture != null)
                    TextButton(
                      onPressed: () => setState(() => planDeparture = null),
                      child: Text(t('Plan from now')),
                    ),
                  FilledButton(
                    onPressed: busy || origin == null || destination == null
                        ? null
                        : () => run(() async {
                            rebooking = null;
                            draftReplanning = null;
                            rebookMessage = '';
                            journey = null;
                            journeyOptions = [];
                            journeyOptions =
                                await api.request(
                                      '/journeys/options?origin=$origin&destination=$destination&departure=${planDeparture == null ? now : planDeparture!.millisecondsSinceEpoch ~/ 1000}',
                                    )
                                    as List;
                            selectedObjective = 'EARLIEST_ARRIVAL';
                            journey = Map<String, dynamic>.from(
                              journeyOptions.first['journey'] as Map,
                            );
                          }),
                    child: Text(t('Plan from now')),
                  ),
                  if (journeyOptions.isNotEmpty)
                    Wrap(
                      spacing: 8,
                      children: [
                        for (final option in journeyOptions)
                          ChoiceChip(
                            label: Text(
                              '${option['objective'] == 'EARLIEST_ARRIVAL' ? t('Earliest arrival') : t('Fewest transfers')} · ${option['transfers']} transfers',
                            ),
                            selected: selectedObjective == option['objective'],
                            onSelected: (_) => setState(() {
                              selectedObjective = option['objective'] as String;
                              journey = Map<String, dynamic>.from(
                                option['journey'] as Map,
                              );
                            }),
                          ),
                      ],
                    ),
                  if (journey != null)
                    Text('${t('Arrival')} ${time(journey!['arrival'])}'),
                  if (journey != null)
                    for (final leg in journey!['legs'] as List)
                      ListTile(
                        title: Text(
                          '${stop(leg['origin'])} → ${stop(leg['destination'])}',
                        ),
                        subtitle: Text(
                          '${time(leg['departure'])} · ${leg['tripId'] == null ? t('Walk') : t('Shuttle')}',
                        ),
                        trailing:
                            role == 'PASSENGER' &&
                                rebooking == null &&
                                leg['tripId'] != null &&
                                bookingTrips.any(
                                  (trip) => trip['id'] == leg['tripId'],
                                )
                            ? TextButton(
                                onPressed: () {
                                  setState(
                                    () => page = pages.indexOf('Bookings'),
                                  );
                                  selectBookingTrip(leg['tripId'] as String);
                                },
                                child: Text(t('Book')),
                              )
                            : null,
                      ),
                  if (rebooking != null &&
                      journey != null &&
                      (journey!['legs'] as List).any(
                        (l) => l['tripId'] != null,
                      ))
                    FilledButton(
                      onPressed: busy ? null : startDraft,
                      child: Text(
                        t(
                          draftReplanning == null
                              ? 'Start replacement'
                              : 'Update remaining',
                        ),
                      ),
                    ),
                ]),
              if (pages[page] == 'Assistant')
                card('Timetable assistant', [
                  field(question, 'Ask about a stop'),
                  SwitchListTile(
                    title: Text(t('Specify journey details')),
                    value: confirmJourney,
                    onChanged: (v) => setState(() => confirmJourney = v),
                  ),
                  if (confirmJourney) ...[
                    DropdownButton<String>(
                      isExpanded: true,
                      value: assistantOrigin,
                      hint: Text(t('Origin')),
                      items: [
                        for (final s in stops)
                          DropdownMenuItem(
                            value: s['id'] as String,
                            child: Text(s['name'] as String),
                          ),
                      ],
                      onChanged: (v) => setState(() => assistantOrigin = v),
                    ),
                    DropdownButton<String>(
                      isExpanded: true,
                      value: assistantDestination,
                      hint: Text(t('Destination')),
                      items: [
                        for (final s in stops)
                          DropdownMenuItem(
                            value: s['id'] as String,
                            child: Text(s['name'] as String),
                          ),
                      ],
                      onChanged: (v) =>
                          setState(() => assistantDestination = v),
                    ),
                    OutlinedButton(
                      onPressed: chooseAssistantDeparture,
                      child: Text(
                        assistantDeparture == null
                            ? t('Choose departure time')
                            : '${assistantDeparture!.toLocal()} (${assistantDeparture!.timeZoneName})',
                      ),
                    ),
                    OutlinedButton(
                      onPressed: () => chooseAssistantDeparture(deadline: true),
                      child: Text(
                        assistantArriveBy == null
                            ? t('Choose arrival deadline')
                            : '${assistantArriveBy!.toLocal()}',
                      ),
                    ),
                    if (assistantArriveBy != null)
                      TextButton(
                        onPressed: () =>
                            setState(() => assistantArriveBy = null),
                        child: Text(t('Clear arrival deadline')),
                      ),
                    if (assistantDeparture != null)
                      TextButton(
                        onPressed: () =>
                            setState(() => assistantDeparture = null),
                        child: Text(t('Use current time')),
                      ),
                  ],
                  if (!confirmJourney ||
                      (assistantDeparture == null && assistantArriveBy == null))
                    DropdownButton<String>(
                      isExpanded: true,
                      value: assistantZone,
                      items: [
                        for (final zone in [
                          'UTC',
                          'Asia/Shanghai',
                          'Asia/Tokyo',
                          'America/New_York',
                          'Europe/London',
                        ])
                          DropdownMenuItem(
                            value: zone,
                            child: Text('${t('Time zone')} · $zone'),
                          ),
                      ],
                      onChanged: (value) =>
                          setState(() => assistantZone = value!),
                    )
                  else
                    Text(
                      "${t('Time zone')} · ${_offsetZone(assistantDeparture ?? assistantArriveBy!)}",
                    ),
                  SwitchListTile(
                    title: Text(
                      t('Allow external model for public timetable facts'),
                    ),
                    value: external,
                    onChanged: (v) => setState(() => external = v),
                  ),
                  FilledButton(
                    onPressed:
                        busy ||
                            (confirmJourney &&
                                (assistantOrigin == null ||
                                    assistantDestination == null))
                        ? null
                        : () {
                            final allowExternal = external;
                            setState(() {
                              external = false;
                              assistantBooking = null;
                            });
                            run(() async {
                              answer = Map<String, dynamic>.from(
                                await api.request(
                                      '/assistant',
                                      method: 'POST',
                                      body: {
                                        'question': question.text,
                                        'allowExternal': allowExternal,
                                        'language': language,
                                        'zone': assistantZone,
                                        if (confirmJourney)
                                          'originId': assistantOrigin,
                                        if (confirmJourney)
                                          'destinationId': assistantDestination,
                                        if (confirmJourney &&
                                            assistantDeparture != null)
                                          'departure':
                                              assistantDeparture!
                                                  .millisecondsSinceEpoch ~/
                                              1000,
                                        if (confirmJourney &&
                                            assistantArriveBy != null)
                                          'arriveBy':
                                              assistantArriveBy!
                                                  .millisecondsSinceEpoch ~/
                                              1000,
                                        if (confirmJourney &&
                                            (assistantDeparture != null ||
                                                assistantArriveBy != null))
                                          'zone': _offsetZone(
                                            assistantDeparture ??
                                                assistantArriveBy!,
                                          ),
                                      },
                                    )
                                    as Map,
                              );
                            });
                          },
                    child: Text(t('Ask')),
                  ),
                  if (answer != null) Text(answer!['text'] as String),
                  if (answer?['resolution']?['intent'] == 'clarify')
                    TextButton(
                      onPressed: () => setState(() => confirmJourney = true),
                      child: Text(t('Specify journey details')),
                    ),
                  if (answer?['resolution']?['departure'] != null &&
                      answer?['resolution']?['intent'] != 'general')
                    Text(
                      "${answer!['resolution']['intent']} · ${answer!['resolution']['departureLocal'] ?? time(answer!['resolution']['departure'])} · ${answer!['resolution']['zone']}",
                    ),
                  if (answer?['resolution']?['arriveByLocal'] != null)
                    Text(
                      "${t('Arrival')} ≤ ${answer!['resolution']['arriveByLocal']}",
                    ),
                  for (final option
                      in (answer?['recommendations'] as List? ?? [])) ...[
                    Text(
                      t(
                        option['objective'] == 'EARLIEST_ARRIVAL'
                            ? 'Earliest arrival'
                            : 'Fewest transfers',
                      ),
                    ),
                    Text(
                      "${t('Arrival')} ${(option['legs'] as List).lastOrNull?['arrivalLocal'] ?? time(option['arrival'])} · ${option['transfers']} ${t('Transfers')}",
                    ),
                    for (final leg in option['legs'] as List) ...[
                      Text(
                        "${stop(leg['origin'])} → ${stop(leg['destination'])} · ${leg['departureLocal'] ?? time(leg['departure'])} – ${leg['arrivalLocal'] ?? time(leg['arrival'])}",
                      ),
                      Text(
                        "${leg['tripId'] ?? t('Walk')} · ${t(leg['state'] as String? ?? 'UNKNOWN')} ${leg['availableSeats'] ?? ''} · ${t(leg['freshness'] as String? ?? 'UNKNOWN')}",
                      ),
                      if (leg['checkedAt'] != null)
                        Text(
                          "${t('Checked')} ${leg['checkedAtLocal'] ?? time(leg['checkedAt'])}",
                        ),
                      if (leg['transferRisk'] == true)
                        Text(t('Transfer at risk')),
                      if (leg['tripId'] != null)
                        TextButton(
                          onPressed: busy
                              ? null
                              : () => checkSeats(leg['tripId'] as String),
                          child: Text(t('Check seats')),
                        ),
                      if (leg['tripId'] != null &&
                          checkedSeats[leg['tripId']] != null)
                        Text(checkedSeats[leg['tripId']]!),
                    ],
                    if (account?['role'] == 'PASSENGER')
                      FilledButton(
                        onPressed: busy
                            ? null
                            : () => continueRecommendation(option as Map),
                        child: Text(
                          t(
                            assistantBooking == null
                                ? 'Continue to booking'
                                : 'Start replacement',
                          ),
                        ),
                      ),
                  ],
                  if (answer?['journey'] != null &&
                      (answer?['recommendations'] as List? ?? []).isEmpty)
                    Text('Arrival ${time(answer!['journey']['arrival'])}'),
                  if (answer != null)
                    for (final n in answer!['notices'] as List)
                      Text(n['body'] as String),
                  if (answer != null)
                    for (final s in answer!['sources'] as List)
                      Text(
                        '${stop(s['originId'])} → ${stop(s['destinationId'])} · ${time(s['departure'])}',
                      ),
                ]),
              if (pages[page] == 'Bookings') ...[
                for (final draft in drafts)
                  card(t('Replacement progress'), [
                    Text(t('Closing keeps confirmed reservations.')),
                    for (final leg in draft['legs'] as List) ...[
                      ListTile(
                        title: Text(
                          "${(leg['position'] as int) + 1} · ${leg['tripId']}",
                        ),
                        subtitle: Text(
                          leg['bookingId'] == null
                              ? t('Awaiting confirmation')
                              : "${leg['bookingState']} · ${t('Seat')} ${leg['seat']}",
                        ),
                      ),
                      if (leg['bookingId'] == null &&
                          (draft['legs'] as List).firstWhere(
                                (l) => l['bookingId'] == null,
                              )['position'] ==
                              leg['position']) ...[
                        DropdownButton<int>(
                          value:
                              (draftSeats["${draft['id']}:${leg['position']}"] ??
                                      [])
                                  .contains(
                                    draftSelection["${draft['id']}:${leg['position']}"],
                                  )
                              ? draftSelection["${draft['id']}:${leg['position']}"]
                              : null,
                          items: [
                            for (final seat
                                in draftSeats["${draft['id']}:${leg['position']}"] ??
                                    <int>[])
                              DropdownMenuItem(
                                value: seat,
                                child: Text("${t('Seat')} $seat"),
                              ),
                          ],
                          onChanged: busy
                              ? null
                              : (value) => setState(() {
                                  if (value != null) {
                                    draftSelection["${draft['id']}:${leg['position']}"] =
                                        value;
                                  }
                                }),
                        ),
                        if ((draftSeats["${draft['id']}:${leg['position']}"] ??
                                [])
                            .isEmpty)
                          Text(t('No seats available')),
                        FilledButton(
                          onPressed:
                              busy ||
                                  (draftSeats["${draft['id']}:${leg['position']}"] ??
                                          [])
                                      .isEmpty
                              ? null
                              : () => confirmDraft(
                                  draft['id'] as String,
                                  leg['position'] as int,
                                  leg['tripId'] as String,
                                ),
                          child: Text(t('Confirm segment')),
                        ),
                      ],
                    ],
                    if ((draft['legs'] as List).any(
                      (l) => l['bookingId'] == null,
                    ))
                      OutlinedButton(
                        onPressed: busy ? null : () => replanRemaining(draft),
                        child: Text(t('Replan remaining')),
                      ),
                    OutlinedButton(
                      onPressed: busy
                          ? null
                          : () => closeDraft(draft['id'] as String),
                      child: Text(t('Close replacement')),
                    ),
                  ]),
                card(t('Reserve a seat'), [
                  DropdownButton<String>(
                    isExpanded: true,
                    value: selectedTrip,
                    hint: Text(t('Select trip')),
                    items: [
                      for (final t in bookingTrips)
                        DropdownMenuItem(
                          value: t['id'] as String,
                          child: Text(
                            '${stop(t['originId'])} → ${stop(t['destinationId'])} · ${time(t['departure'])}',
                          ),
                        ),
                    ],
                    onChanged: selectBookingTrip,
                  ),
                  if (availability.isNotEmpty) Text(availability),
                  Row(
                    children: [
                      IconButton(
                        onPressed: availableSeats.indexOf(seat) > 0
                            ? () => setState(
                                () => seat =
                                    availableSeats[availableSeats.indexOf(
                                          seat,
                                        ) -
                                        1],
                              )
                            : null,
                        icon: const Icon(Icons.remove),
                      ),
                      Text('Seat $seat'),
                      IconButton(
                        onPressed:
                            availableSeats.contains(seat) &&
                                availableSeats.indexOf(seat) <
                                    availableSeats.length - 1
                            ? () => setState(
                                () => seat =
                                    availableSeats[availableSeats.indexOf(
                                          seat,
                                        ) +
                                        1],
                              )
                            : null,
                        icon: const Icon(Icons.add),
                      ),
                    ],
                  ),
                  FilledButton(
                    onPressed:
                        busy || selectedTrip == null || availableSeats.isEmpty
                        ? null
                        : reserve,
                    child: Text(t('Reserve')),
                  ),
                ]),
                card('My bookings', [
                  for (final b in bookings)
                    ListTile(
                      title: Text('${b['tripId']} · Seat ${b['seat']}'),
                      subtitle: Text(
                        disruptions[b['id']] == null
                            ? b['state'] as String
                            : "${b['state']} · ${publicCategory(disruptions[b['id']]['category'] as String)}",
                      ),
                      trailing: disruptions[b['id']] != null
                          ? TextButton(
                              onPressed: busy
                                  ? null
                                  : () => replan(b['id'] as String),
                              child: Text(t('Find replacement')),
                            )
                          : b['state'] == 'CONFIRMED'
                          ? PopupMenuButton<String>(
                              onSelected: (v) => v == 'ticket'
                                  ? issue(b['id'])
                                  : cancel(b['id']),
                              itemBuilder: (_) => const [
                                PopupMenuItem(
                                  value: 'ticket',
                                  child: Text('Get ticket'),
                                ),
                                PopupMenuItem(
                                  value: 'cancel',
                                  child: Text('Cancel'),
                                ),
                              ],
                            )
                          : null,
                    ),
                  for (final d in disruptions.values)
                    TextButton(
                      onPressed: busy
                          ? null
                          : () => askRebook(d['bookingId'] as String),
                      child: Text('${t('Ask assistant')} · ${d['tripId']}'),
                    ),
                  if (ticket != null)
                    Center(child: QrImageView(data: ticket!, size: 200)),
                ]),
                card('Trip issues', [
                  for (final b in bookings)
                    if (b['state'] == 'CONFIRMED' || b['state'] == 'BOARDED')
                      ListTile(
                        title: Text(b['tripId'] as String),
                        trailing: PopupMenuButton<String>(
                          onSelected: (category) =>
                              report(b['tripId'] as String, category),
                          itemBuilder: (_) => const [
                            PopupMenuItem(
                              value: 'SERVICE_ISSUE',
                              child: Text('Service issue'),
                            ),
                            PopupMenuItem(
                              value: 'SAFETY_CONCERN',
                              child: Text('Safety concern'),
                            ),
                            PopupMenuItem(value: 'OTHER', child: Text('Other')),
                          ],
                        ),
                      ),
                  for (final i in incidents)
                    Text('${i['category']} · ${i['state']}'),
                ]),
                card('Share status', [
                  field(observerName, 'Observer username'),
                  FilledButton(
                    onPressed: () => post('/grants', {
                      'observerName': observerName.text,
                      'expiresAt': now + 3600,
                    }),
                    child: const Text('Grant one hour'),
                  ),
                  for (final g in grants)
                    ListTile(
                      title: Text(g['observerName'] as String),
                      subtitle: Text(time(g['expiresAt'])),
                      trailing: TextButton(
                        onPressed: () => revoke(g['observerId'] as String),
                        child: const Text('Revoke'),
                      ),
                    ),
                ]),
              ],
              if (pages[page] == 'Shared')
                card('Authorized journeys', [
                  if (observations.isEmpty)
                    const Text('No active sharing grants.'),
                  for (final o in observations)
                    ListTile(
                      title: Text('${o['tripId']} · ${o['state']}'),
                      trailing: TextButton(
                        onPressed: () => showTripStatus(o['tripId'] as String),
                        child: const Text('Status'),
                      ),
                    ),
                  if (tripStatusText != null) Text(tripStatusText!),
                ]),
              if (pages[page] == 'Check in')
                card('Validate ticket', [
                  field(tripId, 'Trip ID'),
                  field(ticketCode, 'Ticket code'),
                  OutlinedButton(onPressed: scan, child: const Text('Scan QR')),
                  FilledButton(
                    onPressed: busy ? null : checkIn,
                    child: const Text('Check in'),
                  ),
                  if (ticketAccepted) const Text('Ticket accepted'),
                ]),
              if (pages[page] == 'Operations')
                card('Operations', [
                  field(stopName, 'Stop name'),
                  FilledButton(
                    onPressed: () => post('/stops', {'name': stopName.text}),
                    child: const Text('Add stop'),
                  ),
                  field(notice, 'Service notice'),
                  FilledButton(
                    onPressed: () => post('/notices', {'body': notice.text}),
                    child: const Text('Publish notice'),
                  ),
                  const Divider(),
                  const Text('Incident queue'),
                  for (final i in incidents)
                    ListTile(
                      title: Text('${i['category']} · ${i['tripId']}'),
                      subtitle: Text(i['state'] as String),
                      trailing: i['state'] == 'OPEN'
                          ? TextButton(
                              onPressed: () =>
                                  post('/incidents/${i['id']}/acknowledge', {}),
                              child: const Text('Acknowledge'),
                            )
                          : null,
                    ),
                  const Divider(),
                  DropdownButton<String>(
                    isExpanded: true,
                    value: origin,
                    hint: Text(t('From')),
                    items: [
                      for (final s in stops)
                        DropdownMenuItem(
                          value: s['id'] as String,
                          child: Text(s['name'] as String),
                        ),
                    ],
                    onChanged: (v) => setState(() => origin = v),
                  ),
                  DropdownButton<String>(
                    isExpanded: true,
                    value: destination,
                    hint: Text(t('To')),
                    items: [
                      for (final s in stops)
                        DropdownMenuItem(
                          value: s['id'] as String,
                          child: Text(s['name'] as String),
                        ),
                    ],
                    onChanged: (v) => setState(() => destination = v),
                  ),
                  field(vehicle, 'Vehicle name'),
                  field(capacity, 'Capacity'),
                  field(departure, 'Departure YYYY-MM-DD HH:mm'),
                  field(arrival, 'Arrival YYYY-MM-DD HH:mm'),
                  FilledButton(
                    onPressed: busy ? null : createTrip,
                    child: const Text('Create trip'),
                  ),
                  const Divider(),
                  DropdownButton<String>(
                    isExpanded: true,
                    value: selectedTrip,
                    hint: Text(t('Select trip')),
                    items: [
                      for (final t in trips)
                        DropdownMenuItem(
                          value: t['id'] as String,
                          child: Text(
                            '${stop(t['originId'])} → ${stop(t['destinationId'])} · ${time(t['departure'])}',
                          ),
                        ),
                    ],
                    onChanged: (v) => setState(() => selectedTrip = v),
                  ),
                  field(delay, 'Simulated delay in seconds'),
                  FilledButton(
                    onPressed: selectedTrip == null
                        ? null
                        : () => post('/trips/$selectedTrip/simulate', {
                            'seconds': int.tryParse(delay.text) ?? 0,
                          }),
                    child: const Text('Update telemetry'),
                  ),
                  DropdownButton<String>(
                    isExpanded: true,
                    value: inspector,
                    hint: const Text('Select inspector'),
                    items: [
                      for (final i in inspectors)
                        DropdownMenuItem(
                          value: i['id'] as String,
                          child: Text(i['username'] as String),
                        ),
                    ],
                    onChanged: (v) => setState(() => inspector = v),
                  ),
                  FilledButton(
                    onPressed: selectedTrip == null || inspector == null
                        ? null
                        : () => post('/assignments', {
                            'tripId': selectedTrip,
                            'inspectorId': inspector,
                          }),
                    child: const Text('Assign inspector'),
                  ),
                ]),
            ],
          ],
        ),
      ),
      floatingActionButton: account != null
          ? FloatingActionButton.small(
              onPressed: busy ? null : () => run(refresh),
              tooltip: 'Refresh',
              child: const Icon(Icons.refresh),
            )
          : null,
    );
  }
}

class ScanPage extends StatefulWidget {
  const ScanPage({super.key});
  @override
  State<ScanPage> createState() => _ScanPageState();
}

class _ScanPageState extends State<ScanPage> {
  bool completed = false;
  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Scan ticket')),
    body: MobileScanner(
      onDetect: (capture) {
        if (completed) return;
        final value = capture.barcodes.firstOrNull?.rawValue;
        if (value != null && value.length <= 100) {
          completed = true;
          Navigator.of(context).pop(value);
        }
      },
    ),
  );
}
