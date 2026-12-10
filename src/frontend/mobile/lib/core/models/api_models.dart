/// JSON models for the Ktor API. The models use explicit converters so a
/// server contract mismatch fails close to the network boundary.
class OtpRequestResponse {
  const OtpRequestResponse({
    required this.message,
    required this.expiresInSeconds,
  });

  final String message;
  final int expiresInSeconds;

  factory OtpRequestResponse.fromJson(Map<String, dynamic> json) =>
      OtpRequestResponse(
        message: _string(json, 'message'),
        expiresInSeconds: _integer(json, 'expiresInSeconds'),
      );
}

class AuthUser {
  const AuthUser({
    required this.id,
    required this.phone,
    required this.fullName,
    required this.role,
    this.email,
  });

  final int id;
  final String phone;
  final String? email;
  final String fullName;
  final String role;

  factory AuthUser.fromJson(Map<String, dynamic> json) => AuthUser(
    id: _integer(json, 'id'),
    phone: _string(json, 'phone'),
    email: _optionalString(json, 'email'),
    fullName: _string(json, 'fullName'),
    role: _string(json, 'role'),
  );

  Map<String, dynamic> toJson() => {
    'id': id,
    'phone': phone,
    'email': email,
    'fullName': fullName,
    'role': role,
  };
}

class AuthSession {
  const AuthSession({
    required this.accessToken,
    required this.tokenType,
    required this.expiresInSeconds,
    required this.user,
  });

  final String accessToken;
  final String tokenType;
  final int expiresInSeconds;
  final AuthUser user;

  factory AuthSession.fromJson(Map<String, dynamic> json) => AuthSession(
    accessToken: _string(json, 'accessToken'),
    tokenType: _string(json, 'tokenType'),
    expiresInSeconds: _integer(json, 'expiresInSeconds'),
    user: AuthUser.fromJson(_object(json, 'user')),
  );

  Map<String, dynamic> toJson() => {
    'accessToken': accessToken,
    'tokenType': tokenType,
    'expiresInSeconds': expiresInSeconds,
    'user': user.toJson(),
  };
}

class FareEstimate {
  const FareEstimate({
    required this.distanceMeters,
    required this.durationSeconds,
    required this.isApproximate,
    required this.baseFareMinor,
    required this.distanceFareMinor,
    required this.timeFareMinor,
    required this.minimumFareAdjustmentMinor,
    required this.totalFareMinor,
    required this.currency,
  });

  final int distanceMeters;
  final int durationSeconds;
  final bool isApproximate;
  final int baseFareMinor;
  final int distanceFareMinor;
  final int timeFareMinor;
  final int minimumFareAdjustmentMinor;
  final int totalFareMinor;
  final String currency;

  factory FareEstimate.fromJson(Map<String, dynamic> json) => FareEstimate(
    distanceMeters: _integer(json, 'distanceMeters'),
    durationSeconds: _integer(json, 'durationSeconds'),
    isApproximate: _boolean(json, 'isApproximate'),
    baseFareMinor: _integer(json, 'baseFareMinor'),
    distanceFareMinor: _integer(json, 'distanceFareMinor'),
    timeFareMinor: _integer(json, 'timeFareMinor'),
    minimumFareAdjustmentMinor: _integer(json, 'minimumFareAdjustmentMinor'),
    totalFareMinor: _integer(json, 'totalFareMinor'),
    currency: _string(json, 'currency'),
  );
}

class FareEstimateRequest {
  const FareEstimateRequest({
    required this.pickupLatitude,
    required this.pickupLongitude,
    required this.dropoffLatitude,
    required this.dropoffLongitude,
  });

  final double pickupLatitude;
  final double pickupLongitude;
  final double dropoffLatitude;
  final double dropoffLongitude;

  Map<String, dynamic> toJson() => {
    'pickupLatitude': pickupLatitude,
    'pickupLongitude': pickupLongitude,
    'dropoffLatitude': dropoffLatitude,
    'dropoffLongitude': dropoffLongitude,
  };
}

class CreateTripRequest {
  const CreateTripRequest({
    required this.pickupLatitude,
    required this.pickupLongitude,
    required this.pickupAddress,
    required this.dropoffLatitude,
    required this.dropoffLongitude,
    required this.dropoffAddress,
    required this.paymentMethod,
    this.tripType = 'TOWN_DROP',
    this.pickupLandmark,
    this.dropoffLandmark,
  });

  final String tripType;
  final double pickupLatitude;
  final double pickupLongitude;
  final String pickupAddress;
  final String? pickupLandmark;
  final double dropoffLatitude;
  final double dropoffLongitude;
  final String dropoffAddress;
  final String? dropoffLandmark;
  final String paymentMethod;

  Map<String, dynamic> toJson() => {
    'tripType': tripType,
    'pickupLatitude': pickupLatitude,
    'pickupLongitude': pickupLongitude,
    'pickupAddress': pickupAddress,
    'pickupLandmark': pickupLandmark,
    'dropoffLatitude': dropoffLatitude,
    'dropoffLongitude': dropoffLongitude,
    'dropoffAddress': dropoffAddress,
    'dropoffLandmark': dropoffLandmark,
    'paymentMethod': paymentMethod,
  };
}

class TripSummary {
  const TripSummary({
    required this.id,
    required this.status,
    required this.paymentStatus,
    this.ridePin,
  });

  final int id;
  final String status;
  final String paymentStatus;
  final String? ridePin;

  factory TripSummary.fromJson(Map<String, dynamic> json) => TripSummary(
    id: _integer(json, 'id'),
    status: _string(json, 'status'),
    paymentStatus: _string(json, 'paymentStatus'),
    ridePin: _optionalString(json, 'ridePin'),
  );
}

String _string(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is String) return value;
  throw FormatException('Expected "$key" to be a string.');
}

String? _optionalString(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null || value is String) return value as String?;
  throw FormatException('Expected "$key" to be a string or null.');
}

int _integer(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is int) return value;
  throw FormatException('Expected "$key" to be an integer.');
}

bool _boolean(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is bool) return value;
  throw FormatException('Expected "$key" to be a boolean.');
}

Map<String, dynamic> _object(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value is Map<String, dynamic>) return value;
  throw FormatException('Expected "$key" to be an object.');
}
