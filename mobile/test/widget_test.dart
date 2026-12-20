import 'package:flutter_test/flutter_test.dart';
import 'package:campus_shuttle/main.dart';

void main() {
  testWidgets('shows sign-in fields on launch', (tester) async {
    await tester.pumpWidget(const ShuttleApp());
    expect(find.text('Campus Shuttle'), findsOneWidget);
    expect(find.text('Sign in'), findsOneWidget);
    expect(find.text('Username'), findsOneWidget);
    expect(find.text('Password'), findsOneWidget);
  });
}
