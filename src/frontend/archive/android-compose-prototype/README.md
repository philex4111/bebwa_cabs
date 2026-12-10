# Bebwa Cabs Android app

This is a native Android rider-app starter, kept as a separate Gradle project so the Ktor backend build remains independent. It uses Kotlin, Jetpack Compose, and the backend's phone OTP, fare-estimate, and trip-request APIs.

## Open and run

Open the `src/frontend` directory as its own project in Android Studio or IntelliJ with Android support. Install Android SDK 36 and use JDK 21. The checked-in Gradle wrapper uses Gradle 8.13; the app uses Android Gradle Plugin 8.13.2.

Start the backend on port 8080 and run the Android app on an emulator. The debug build defaults to `http://10.0.2.2:8080`, which routes from the Android emulator to the development computer. To use a physical phone, set `BEBWA_API_BASE_URL` to the development computer's reachable LAN address. Cleartext HTTP is allowed only in the debug manifest; release builds require an HTTPS API URL.

Set `BEBWA_RELEASE_API_BASE_URL` (or the Gradle property `bebwaReleaseApiBaseUrl`) when building a release. Do not put API credentials or production secrets in the app; mobile apps cannot keep embedded secrets private.

## Current scope

- Phone registration/sign-in and OTP verification call the Ktor API. The backend currently returns `503` until an SMS delivery provider is configured, so a real sign-in cannot finish yet.
- Fare estimates call the backend. The initial screen uses a small, clearly labeled set of Nairobi demo points because map, geocoding, and address-search providers have not been selected.
- Ride requests require a verified session and use the backend's `CASH` or `MPESA` payment method values.
- Access tokens are encrypted with an AES-GCM key held by Android Keystore.

The demo locations are only for exercising the fare API. Add a real map and place search before using the booking screen with passengers. iOS and web clients are planned after this Android rider flow.
