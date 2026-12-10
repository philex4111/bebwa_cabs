import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/models/api_models.dart';
import '../../../core/network/api_client.dart';
import '../../../core/storage/session_store.dart';

final authRepositoryProvider = Provider<AuthRepository>(
  (ref) => AuthRepository(
    ref.watch(apiClientProvider),
    ref.watch(sessionStoreProvider),
  ),
);

class AuthRepository {
  AuthRepository(this._dio, this._sessionStore);

  final Dio _dio;
  final SessionStore _sessionStore;

  Future<OtpRequestResponse> register({
    required String phone,
    required String fullName,
  }) async {
    final response = await _dio.post<Map<String, dynamic>>(
      '/api/auth/register',
      data: {'phone': phone, 'fullName': fullName},
    );
    return OtpRequestResponse.fromJson(response.data!);
  }

  Future<OtpRequestResponse> requestOtp(String phone) async {
    final response = await _dio.post<Map<String, dynamic>>(
      '/api/auth/otp/request',
      data: {'phone': phone},
    );
    return OtpRequestResponse.fromJson(response.data!);
  }

  Future<AuthSession> verifyOtp({
    required String phone,
    required String code,
  }) async {
    final response = await _dio.post<Map<String, dynamic>>(
      '/api/auth/otp/verify',
      data: {'phone': phone, 'code': code},
    );
    final session = AuthSession.fromJson(response.data!);
    await _sessionStore.write(session);
    return session;
  }
}
