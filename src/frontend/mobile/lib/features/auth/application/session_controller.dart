import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/models/api_models.dart';
import '../../../core/network/api_client.dart';
import '../data/auth_repository.dart';

final sessionControllerProvider =
    AsyncNotifierProvider<SessionController, AuthSession?>(
      SessionController.new,
    );

class SessionController extends AsyncNotifier<AuthSession?> {
  @override
  Future<AuthSession?> build() => ref.watch(sessionStoreProvider).read();

  Future<OtpRequestResponse> register({
    required String phone,
    required String fullName,
  }) => ref
      .read(authRepositoryProvider)
      .register(phone: phone, fullName: fullName);

  Future<OtpRequestResponse> requestOtp(String phone) =>
      ref.read(authRepositoryProvider).requestOtp(phone);

  Future<AuthSession> verifyOtp({
    required String phone,
    required String code,
  }) async {
    final session = await ref
        .read(authRepositoryProvider)
        .verifyOtp(phone: phone, code: code);
    state = AsyncData(session);
    return session;
  }

  Future<void> signOut() async {
    await ref.read(sessionStoreProvider).clear();
    state = const AsyncData(null);
  }
}
