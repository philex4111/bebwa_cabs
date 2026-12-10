import 'package:flutter/foundation.dart';

abstract final class AppConfig {
  static const apiBaseUrl = String.fromEnvironment(
    'BEBWA_API_BASE_URL',
    defaultValue: 'http://10.0.2.2:8080',
  );

  static Uri get apiUri {
    final uri = Uri.tryParse(apiBaseUrl);
    if (uri == null || !uri.hasScheme || uri.host.isEmpty) {
      throw StateError('BEBWA_API_BASE_URL must be an absolute HTTP(S) URL.');
    }
    if (!kDebugMode && uri.scheme != 'https') {
      throw StateError('Release builds require an HTTPS backend URL.');
    }
    if (uri.scheme != 'https' && uri.scheme != 'http') {
      throw StateError('BEBWA_API_BASE_URL must use HTTP or HTTPS.');
    }
    return uri;
  }
}
