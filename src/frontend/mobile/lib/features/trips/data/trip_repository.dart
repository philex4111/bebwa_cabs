import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:web_socket_channel/web_socket_channel.dart';

import '../../../core/config/app_config.dart';
import '../../../core/models/api_models.dart';
import '../../../core/network/api_client.dart';

final tripRepositoryProvider = Provider<TripRepository>(
  (ref) => TripRepository(ref.watch(apiClientProvider)),
);

class TripRepository {
  TripRepository(this._dio);

  final Dio _dio;

  Future<FareEstimate> estimateFare(FareEstimateRequest request) async {
    final response = await _dio.post<Map<String, dynamic>>(
      '/api/trips/fare-estimate',
      data: request.toJson(),
    );
    return FareEstimate.fromJson(response.data!);
  }

  Future<TripSummary> requestTrip(CreateTripRequest request) async {
    final response = await _dio.post<Map<String, dynamic>>(
      '/api/trips',
      data: request.toJson(),
    );
    return TripSummary.fromJson(response.data!);
  }

  Future<WebSocketChannel> connectToTrip(int tripId) async {
    final ticketResponse = await _dio.post<Map<String, dynamic>>(
      '/api/realtime/ticket',
    );
    final ticket = ticketResponse.data?['ticket'] as String?;
    if (ticket == null || ticket.isEmpty) {
      throw const FormatException(
        'The backend did not return a WebSocket ticket.',
      );
    }

    final base = AppConfig.apiUri;
    final socketUri = base.replace(
      scheme: base.scheme == 'https' ? 'wss' : 'ws',
      path: '${base.path.replaceFirst(RegExp(r'/$'), '')}/ws/trips/$tripId',
      query: null,
      fragment: null,
    );
    final channel = WebSocketChannel.connect(socketUri);
    await channel.ready;
    channel.sink.add('''{"type":"auth","ticket":"$ticket"}''');
    return channel;
  }
}
