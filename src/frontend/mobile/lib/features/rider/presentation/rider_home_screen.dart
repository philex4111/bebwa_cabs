import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';
import 'package:google_maps_flutter/google_maps_flutter.dart';

import '../../../core/models/api_models.dart';
import '../../../core/network/api_client.dart';
import '../../auth/application/session_controller.dart';
import '../../trips/data/trip_repository.dart';

const _googleMapsEnabled = bool.fromEnvironment('BEBWA_GOOGLE_MAPS_ENABLED');
const _nairobi = LatLng(-1.2864, 36.8172);

class RiderHomeScreen extends ConsumerStatefulWidget {
  const RiderHomeScreen({required this.session, super.key});

  final AuthSession session;

  @override
  ConsumerState<RiderHomeScreen> createState() => _RiderHomeScreenState();
}

class _RiderHomeScreenState extends ConsumerState<RiderHomeScreen> {
  GoogleMapController? _mapController;
  LatLng? _pickup;
  LatLng? _dropoff;
  String _activePoint = 'pickup';
  String _paymentMethod = 'CASH';
  FareEstimate? _fare;
  bool _busy = false;
  String? _error;

  Future<void> _useCurrentLocation() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      if (!await Geolocator.isLocationServiceEnabled()) {
        throw StateError(
          'Turn on location services to use your current location.',
        );
      }
      var permission = await Geolocator.checkPermission();
      if (permission == LocationPermission.denied) {
        permission = await Geolocator.requestPermission();
      }
      if (permission == LocationPermission.denied ||
          permission == LocationPermission.deniedForever) {
        throw StateError(
          'Location permission is needed only to set your pickup point.',
        );
      }
      final position = await Geolocator.getCurrentPosition(
        locationSettings: const LocationSettings(
          accuracy: LocationAccuracy.high,
          timeLimit: Duration(seconds: 12),
        ),
      );
      final point = LatLng(position.latitude, position.longitude);
      setState(() {
        _pickup = point;
        _activePoint = 'dropoff';
        _fare = null;
      });
      await _mapController?.animateCamera(
        CameraUpdate.newLatLngZoom(point, 15),
      );
    } catch (error) {
      if (mounted) setState(() => _error = apiErrorMessage(error));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _selectPoint(LatLng point) {
    setState(() {
      if (_activePoint == 'pickup') {
        _pickup = point;
        _activePoint = 'dropoff';
      } else {
        _dropoff = point;
      }
      _fare = null;
      _error = null;
    });
  }

  Future<void> _estimateFare() async {
    final pickup = _pickup;
    final dropoff = _dropoff;
    if (pickup == null || dropoff == null) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final quote = await ref
          .read(tripRepositoryProvider)
          .estimateFare(
            FareEstimateRequest(
              pickupLatitude: pickup.latitude,
              pickupLongitude: pickup.longitude,
              dropoffLatitude: dropoff.latitude,
              dropoffLongitude: dropoff.longitude,
            ),
          );
      if (mounted) setState(() => _fare = quote);
    } catch (error) {
      if (mounted) setState(() => _error = apiErrorMessage(error));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _requestRide() async {
    final pickup = _pickup;
    final dropoff = _dropoff;
    if (pickup == null || dropoff == null || _fare == null) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final trip = await ref
          .read(tripRepositoryProvider)
          .requestTrip(
            CreateTripRequest(
              pickupLatitude: pickup.latitude,
              pickupLongitude: pickup.longitude,
              pickupAddress: 'Map point ${_coordinateLabel(pickup)}',
              dropoffLatitude: dropoff.latitude,
              dropoffLongitude: dropoff.longitude,
              dropoffAddress: 'Map point ${_coordinateLabel(dropoff)}',
              paymentMethod: _paymentMethod,
            ),
          );
      if (!mounted) return;
      await showDialog<void>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Ride requested'),
          content: Text(
            trip.ridePin == null
                ? 'Your request is being sent to nearby drivers. Trip #${trip.id}.'
                : 'Your request is being sent to nearby drivers. Trip #${trip.id}.\n\n'
                      'Ride PIN: ${trip.ridePin}\nShare this PIN with your assigned driver when the trip begins.',
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(),
              child: const Text('Done'),
            ),
          ],
        ),
      );
    } catch (error) {
      if (mounted) setState(() => _error = apiErrorMessage(error));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final markers = <Marker>{
      if (_pickup != null)
        Marker(
          markerId: const MarkerId('pickup'),
          position: _pickup!,
          infoWindow: const InfoWindow(title: 'Pickup'),
        ),
      if (_dropoff != null)
        Marker(
          markerId: const MarkerId('dropoff'),
          position: _dropoff!,
          infoWindow: const InfoWindow(title: 'Destination'),
        ),
    };

    return Scaffold(
      appBar: AppBar(
        title: const Text('Bebwa Cabs'),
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
        padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
        children: [
          Text(
            'Hello, ${widget.session.user.fullName}',
            style: theme.textTheme.headlineSmall?.copyWith(
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 4),
          Text('Where would you like to go?', style: theme.textTheme.bodyLarge),
          const SizedBox(height: 16),
          ClipRRect(
            borderRadius: BorderRadius.circular(20),
            child: SizedBox(
              height: 300,
              child: _googleMapsEnabled
                  ? GoogleMap(
                      initialCameraPosition: const CameraPosition(
                        target: _nairobi,
                        zoom: 12,
                      ),
                      markers: markers,
                      myLocationButtonEnabled: false,
                      myLocationEnabled: false,
                      onMapCreated: (controller) => _mapController = controller,
                      onTap: _selectPoint,
                    )
                  : const _MapSetupPlaceholder(),
            ),
          ),
          const SizedBox(height: 12),
          Wrap(
            spacing: 8,
            children: [
              ChoiceChip(
                selected: _activePoint == 'pickup',
                label: const Text('Set pickup'),
                onSelected: (_) => setState(() => _activePoint = 'pickup'),
              ),
              ChoiceChip(
                selected: _activePoint == 'dropoff',
                label: const Text('Set destination'),
                onSelected: (_) => setState(() => _activePoint = 'dropoff'),
              ),
              ActionChip(
                avatar: const Icon(Icons.my_location, size: 18),
                label: const Text('Use my location'),
                onPressed: _busy ? null : _useCurrentLocation,
              ),
            ],
          ),
          const SizedBox(height: 12),
          _RoutePointCard(label: 'Pickup', point: _pickup),
          const SizedBox(height: 8),
          _RoutePointCard(label: 'Destination', point: _dropoff),
          const SizedBox(height: 12),
          if (_error != null) _ErrorNotice(message: _error!),
          FilledButton.icon(
            onPressed: _busy || _pickup == null || _dropoff == null
                ? null
                : _estimateFare,
            icon: _busy
                ? const SizedBox.square(
                    dimension: 18,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : const Icon(Icons.receipt_long_outlined),
            label: const Text('Get fare estimate'),
            style: FilledButton.styleFrom(
              minimumSize: const Size.fromHeight(50),
            ),
          ),
          if (_fare case final fare?) ...[
            const SizedBox(height: 14),
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('Estimated fare', style: theme.textTheme.titleMedium),
                    const SizedBox(height: 4),
                    Text(
                      'KES ${(fare.totalFareMinor / 100).toStringAsFixed(2)}',
                      style: theme.textTheme.headlineSmall?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    Text(
                      '${(fare.distanceMeters / 1000).toStringAsFixed(1)} km  ·  ${fare.durationSeconds ~/ 60} min',
                    ),
                    if (fare.isApproximate) ...[
                      const SizedBox(height: 8),
                      const Text(
                        'Approximate route estimate. The route provider is not final.',
                        style: TextStyle(color: Color(0xFF875A00)),
                      ),
                    ],
                    const SizedBox(height: 14),
                    SegmentedButton<String>(
                      segments: const [
                        ButtonSegment(
                          value: 'CASH',
                          label: Text('Cash'),
                          icon: Icon(Icons.payments_outlined),
                        ),
                        ButtonSegment(
                          value: 'MPESA',
                          label: Text('M-Pesa'),
                          icon: Icon(Icons.phone_android),
                        ),
                      ],
                      selected: {_paymentMethod},
                      onSelectionChanged: (value) =>
                          setState(() => _paymentMethod = value.first),
                    ),
                    const SizedBox(height: 12),
                    FilledButton(
                      onPressed: _busy ? null : _requestRide,
                      style: FilledButton.styleFrom(
                        minimumSize: const Size.fromHeight(50),
                      ),
                      child: const Text('Request ride'),
                    ),
                  ],
                ),
              ),
            ),
          ],
          const SizedBox(height: 12),
          Text(
            'Only grant location access while using the app. Your pickup point is sent when you request an estimate or ride.',
            style: theme.textTheme.bodySmall?.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
        ],
      ),
    );
  }
}

String _coordinateLabel(LatLng point) =>
    '${point.latitude.toStringAsFixed(5)}, ${point.longitude.toStringAsFixed(5)}';

class _RoutePointCard extends StatelessWidget {
  const _RoutePointCard({required this.label, required this.point});

  final String label;
  final LatLng? point;

  @override
  Widget build(BuildContext context) => Card(
    elevation: 0,
    child: ListTile(
      leading: Icon(
        label == 'Pickup'
            ? Icons.radio_button_checked
            : Icons.location_on_outlined,
      ),
      title: Text(label),
      subtitle: Text(
        point == null ? 'Tap the map to set a point' : _coordinateLabel(point!),
      ),
      trailing: point == null
          ? null
          : const Icon(Icons.check_circle, color: Color(0xFF147D64)),
    ),
  );
}

class _MapSetupPlaceholder extends StatelessWidget {
  const _MapSetupPlaceholder();

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Container(
      color: const Color(0xFFE7EFE9),
      padding: const EdgeInsets.all(24),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Icon(Icons.map_outlined, size: 42, color: colors.primary),
          const SizedBox(height: 12),
          Text(
            'Map setup needed',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          const SizedBox(height: 6),
          const Text(
            'Add restricted Google Maps keys for Android and iOS, then enable the map with '
            'BEBWA_GOOGLE_MAPS_ENABLED=true.',
            textAlign: TextAlign.center,
          ),
        ],
      ),
    );
  }
}

class _ErrorNotice extends StatelessWidget {
  const _ErrorNotice({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) => Card(
    color: Theme.of(context).colorScheme.errorContainer,
    child: Padding(
      padding: const EdgeInsets.all(12),
      child: Text(
        message,
        style: TextStyle(color: Theme.of(context).colorScheme.onErrorContainer),
      ),
    ),
  );
}
