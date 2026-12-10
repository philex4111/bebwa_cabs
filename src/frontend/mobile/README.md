# Bebwa Cabs Mobile

This is the shared Flutter client for Android and iOS. The Android rider flow is the first target. A driver area is scaffolded; the web client comes later.

## Requirements

- Flutter with Dart 3.12.2 or newer within the `pubspec.yaml` SDK constraint.
- Android Studio or IntelliJ IDEA with the Flutter and Dart plugins for Android development.
- macOS with Xcode to build and sign the iOS app. iOS builds cannot be produced on Windows.

## Run on an Android emulator

From this directory, fetch packages and start the backend, then run:

```powershell
flutter pub get
flutter run --dart-define=BEBWA_API_BASE_URL=http://10.0.2.2:8080
```

`10.0.2.2` is the Android emulator address for the host computer. For a physical device, use your development machine's reachable LAN address, for example `http://192.168.1.20:8080`. Keep HTTP limited to local development. Release builds require HTTPS.

## Maps and push notifications

Maps are disabled until a Google Maps API key is configured and restricted to the app. For Android:

1. In Google Cloud Console, select a project, attach billing, enable **Maps SDK for Android**, and create an API key.
2. Restrict the key to **Android apps** with package name `co.ke.bebwacabs.bebwa_cabs_mobile` and the debug SHA-1 from `cd android; .\gradlew.bat signingReport` (use the SHA-1 for the `debug` variant). Restrict allowed APIs to **Maps SDK for Android**. The key is bundled in the app, so these restrictions are essential.
3. Create `src/frontend/mobile/android/key.properties` with `MAPS_API_KEY=your-key`. This file is Git-ignored; do not paste the key into source code or commit it.
4. From `src/frontend/mobile`, run `flutter run --dart-define=BEBWA_GOOGLE_MAPS_ENABLED=true`.

For iOS, create a separate key restricted to the iOS bundle identifier and **Maps SDK for iOS**. iOS builds require macOS/Xcode; finish that platform setup on a Mac. Keep address search/geocoding disabled until separately configured. Google Maps display does not change the backend's current approximate straight-line fare estimate; real road-based fare estimates need a routing provider configured on the backend.

Push notifications are not included yet because the backend has no device-token registration endpoint. Add Firebase dependencies and platform configuration when that backend feature is ready. Never commit API keys, Firebase service files, signing keys, or `.env` files.

## Current backend integration limits

- Phone OTP screens call the Ktor API. For local testing, the backend can print OTPs to its terminal using `OTP_DELIVERY_MODE=console` with development mode and in-memory H2; real SMS still needs a provider.
- Rider fare and trip requests use the existing Ktor endpoints. Local trips require the backend's development routing and fare settings.
- The driver screen is a placeholder until driver sign-in/onboarding and dispatch UI are implemented.
- Access tokens are stored in the platform secure storage. The backend currently has no refresh endpoint; a `401` clears the local session.
- WebSocket connection is scaffolded against the backend ticket endpoint; live trip UI is not implemented yet.

