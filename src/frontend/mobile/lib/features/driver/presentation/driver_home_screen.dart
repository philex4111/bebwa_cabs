import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/models/api_models.dart';
import '../../auth/application/session_controller.dart';

class DriverHomeScreen extends ConsumerWidget {
  const DriverHomeScreen({required this.session, super.key});

  final AuthSession session;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final colors = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Bebwa Driver'),
        actions: [
          IconButton(
            tooltip: 'Sign out',
            onPressed: () =>
                ref.read(sessionControllerProvider.notifier).signOut(),
            icon: const Icon(Icons.logout),
          ),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Text(
            'Welcome, ${session.user.fullName}',
            style: Theme.of(
              context,
            ).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w800),
          ),
          const SizedBox(height: 4),
          const Text('Your driver tools will appear here.'),
          const SizedBox(height: 18),
          Card(
            child: Padding(
              padding: const EdgeInsets.all(18),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(
                    Icons.verified_user_outlined,
                    color: colors.primary,
                    size: 30,
                  ),
                  const SizedBox(height: 10),
                  Text(
                    'Driver approval required',
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  const SizedBox(height: 6),
                  const Text(
                    'Drivers must have an approved driver and vehicle application before going online or receiving trip offers.',
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 12),
          const _DriverFeatureCard(
            icon: Icons.directions_car_outlined,
            title: 'Vehicle and documents',
            detail: 'Complete the vehicle review before accepting trips.',
          ),
          const SizedBox(height: 10),
          const _DriverFeatureCard(
            icon: Icons.location_on_outlined,
            title: 'Availability and location',
            detail:
                'Location updates are sent only while you choose to go online.',
          ),
        ],
      ),
    );
  }
}

class _DriverFeatureCard extends StatelessWidget {
  const _DriverFeatureCard({
    required this.icon,
    required this.title,
    required this.detail,
  });

  final IconData icon;
  final String title;
  final String detail;

  @override
  Widget build(BuildContext context) => Card(
    elevation: 0,
    child: ListTile(
      leading: Icon(icon),
      title: Text(title),
      subtitle: Text(detail),
    ),
  );
}
