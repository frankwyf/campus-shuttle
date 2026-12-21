import 'dart:math';
import 'package:material_ui/material_ui.dart';
import 'package:mobile_scanner/mobile_scanner.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'api.dart';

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
  final incidentKeys = <String, String>{};
  String? inspector, tripStatusText, pendingKey, pendingTrip;
  int? pendingSeat;
  Map<String, dynamic>? journey, answer;
  List<dynamic> journeyOptions = [];
  String selectedObjective = 'EARLIEST_ARRIVAL';
  String? origin, destination, selectedTrip, ticket, error;
  int page = 0, seat = 1;
  bool busy = false, external = false, ticketAccepted = false;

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
      if (mounted) setState(() => error = e.toString());
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> refresh() async {
    final data = await Future.wait([
      api.request('/stops'),
      api.request('/trips?from=$now'),
      api.request('/notices'),
    ]);
    stops = data[0] as List;
    trips = data[1] as List;
    notices = data[2] as List;
    origin ??= trips.isNotEmpty
        ? trips.first['originId'] as String
        : (stops.isEmpty ? null : stops.first['id'] as String);
    destination ??= trips.isNotEmpty
        ? trips.first['destinationId'] as String
        : (stops.length < 2 ? null : stops[1]['id'] as String);
    if (selectedTrip != null && !trips.any((t) => t['id'] == selectedTrip)) {
      selectedTrip = null;
    }
    if (role == 'PASSENGER') {
      bookings = await api.request('/bookings') as List;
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

  Future<void> logout() => run(() async {
    try {
      await api.request('/logout', method: 'POST');
    } finally {
      api.token = '';
      account = null;
      page = 0;
      ticket = null;
      ticketAccepted = false;
      journey = null;
      journeyOptions = [];
      answer = null;
      bookings = [];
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
      tripStatusText = null;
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
    await refresh();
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

  @override
  Widget build(BuildContext context) {
    final pages = [
      'Overview',
      'Planner',
      'Assistant',
      if (role == 'PASSENGER') 'Bookings',
      if (role == 'OBSERVER') 'Shared',
      if (role == 'INSPECTOR') 'Check in',
      if (role == 'DISPATCHER') 'Operations',
    ];
    return Scaffold(
      appBar: AppBar(
        title: const Text('Campus Shuttle'),
        actions: [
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
          padding: const EdgeInsets.all(16),
          children: [
            if (busy) const LinearProgressIndicator(),
            if (error != null)
              Semantics(
                liveRegion: true,
                child: Text(error!, style: const TextStyle(color: Colors.red)),
              ),
            if (account == null)
              card('Sign in', [
                field(username, 'Username'),
                field(password, 'Password', secret: true),
                FilledButton(
                  onPressed: busy ? null : login,
                  child: const Text('Continue'),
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
                      label: Text(pages[i]),
                      selected: page == i,
                      onSelected: (_) => setState(() => page = i),
                    ),
                ],
              ),
              const SizedBox(height: 12),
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
                              onPressed: () => setState(() {
                                selectedTrip = trip['id'] as String;
                                page = pages.indexOf('Bookings');
                              }),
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
                card('Earliest arrival', [
                  DropdownButton<String>(
                    isExpanded: true,
                    value: origin,
                    hint: const Text('From'),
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
                    hint: const Text('To'),
                    items: [
                      for (final s in stops)
                        DropdownMenuItem(
                          value: s['id'] as String,
                          child: Text(s['name'] as String),
                        ),
                    ],
                    onChanged: (v) => setState(() => destination = v),
                  ),
                  FilledButton(
                    onPressed: busy || origin == null || destination == null
                        ? null
                        : () => run(() async {
                            journey = null;
                            journeyOptions = [];
                            journeyOptions =
                                await api.request(
                                      '/journeys/options?origin=$origin&destination=$destination&departure=$now',
                                    )
                                    as List;
                            selectedObjective = 'EARLIEST_ARRIVAL';
                            journey = Map<String, dynamic>.from(
                              journeyOptions.first['journey'] as Map,
                            );
                          }),
                    child: const Text('Plan from now'),
                  ),
                  if (journeyOptions.isNotEmpty)
                    Wrap(
                      spacing: 8,
                      children: [
                        for (final option in journeyOptions)
                          ChoiceChip(
                            label: Text(
                              '${option['objective'] == 'EARLIEST_ARRIVAL' ? 'Earliest arrival' : 'Fewest transfers'} · ${option['transfers']} transfers',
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
                    Text('Arrival ${time(journey!['arrival'])}'),
                  if (journey != null)
                    for (final leg in journey!['legs'] as List)
                      Text(
                        '${stop(leg['origin'])} → ${stop(leg['destination'])} · ${time(leg['departure'])}',
                      ),
                ]),
              if (pages[page] == 'Assistant')
                card('Timetable assistant', [
                  field(question, 'Ask about a stop'),
                  SwitchListTile(
                    title: const Text('Allow external model for public facts'),
                    value: external,
                    onChanged: (v) => setState(() => external = v),
                  ),
                  FilledButton(
                    onPressed: busy
                        ? null
                        : () => run(() async {
                            answer = Map<String, dynamic>.from(
                              await api.request(
                                    '/assistant',
                                    method: 'POST',
                                    body: {
                                      'question': question.text,
                                      'allowExternal': external,
                                    },
                                  )
                                  as Map,
                            );
                          }),
                    child: const Text('Ask'),
                  ),
                  if (answer != null) Text(answer!['text'] as String),
                  if (answer?['journey'] != null)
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
                card('Reserve a seat', [
                  DropdownButton<String>(
                    isExpanded: true,
                    value: selectedTrip,
                    hint: const Text('Select trip'),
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
                  Row(
                    children: [
                      IconButton(
                        onPressed: seat > 1
                            ? () => setState(() => seat--)
                            : null,
                        icon: const Icon(Icons.remove),
                      ),
                      Text('Seat $seat'),
                      IconButton(
                        onPressed: seat < 100
                            ? () => setState(() => seat++)
                            : null,
                        icon: const Icon(Icons.add),
                      ),
                    ],
                  ),
                  FilledButton(
                    onPressed: busy || selectedTrip == null ? null : reserve,
                    child: const Text('Reserve'),
                  ),
                ]),
                card('My bookings', [
                  for (final b in bookings)
                    ListTile(
                      title: Text('${b['tripId']} · Seat ${b['seat']}'),
                      subtitle: Text(b['state'] as String),
                      trailing: b['state'] == 'CONFIRMED'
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
                    hint: const Text('From'),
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
                    hint: const Text('To'),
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
                    hint: const Text('Select trip'),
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
