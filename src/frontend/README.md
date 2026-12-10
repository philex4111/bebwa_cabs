# Bebwa Cabs frontend

The frontend lives beside the backend under `src`:

- `src/backend` — Kotlin/Ktor API.
- `src/frontend/mobile` — shared Flutter app for Android and iOS, with rider and driver experiences.
- `src/frontend/archive/android-compose-prototype` — inactive Compose prototype from the earlier Android experiment.
- `src/frontend/web` — planned React/TypeScript client, to be built after the mobile app.

The Flutter project targets Dart 3.12. Mobile map keys are intentionally not committed; configure restricted platform keys before enabling maps.

Run the app from `src/frontend/mobile`. For an Android emulator, the debug backend URL defaults to `http://10.0.2.2:8080`; override it with `--dart-define=BEBWA_API_BASE_URL=http://<host>:8080` for a reachable development host. Release builds reject non-HTTPS API URLs.

The Ktor API currently has no access-token refresh endpoint or push-token registration endpoint. The client clears expired sessions after an unauthorized response. Push notifications are not integrated yet.
