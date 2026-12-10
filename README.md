# Bebwa Cabs backend

Ktor 3 backend for the Bebwa Cabs ride service. It includes passwordless phone OTP interfaces, driver and vehicle onboarding/review, fare and trip requests, driver dispatch and trip lifecycle, a driver wallet ledger, and the Daraja M-Pesa Express STK Push path.

## Project layout

- `src/backend/main/kotlin` — Ktor application, routes, controllers, services, repositories, and models.
- `src/backend/main/resources` — Ktor configuration and OpenAPI documentation.
- `src/backend/test/kotlin` — backend tests.
- `src/frontend/mobile` — the shared Flutter app for Android and iOS; open this directory in Android Studio or IntelliJ with Flutter support.
- `src/frontend/archive/android-compose-prototype` — inactive Compose prototype from the earlier Android experiment.
- `src/frontend/web` — reserved for the React/TypeScript web client after mobile.

The root Gradle project builds the backend. The Flutter project is independent and does not change the backend build.

## Requirements

- JDK 21
- Gradle (or the checked-in Gradle wrapper)

## Local setup

1. Copy `.env.example` to `.env`.
2. Set `JWT_SECRET` to a unique random value with at least 32 characters. For PowerShell, generate one with:

   ```powershell
   [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
   ```

3. Keep the example H2 settings for local development, or set `DB_URL`, `DB_USER`, and `DB_PASSWORD` for PostgreSQL.
4. Start the server with `.\gradlew.bat run` on Windows or `./gradlew run` on macOS/Linux.

The app loads `.env` for local Gradle/IDE runs. In deployed environments, supply the same settings as environment variables. `JWT_SECRET` is required; the app fails at startup if it is missing or too short. `CORS_ALLOWED_HOSTS` accepts a comma-separated list of browser origin hosts such as `localhost:5173`. The default port is 8080 and can be overridden with `PORT`.

For local OTP sign-in without an SMS provider, start the backend with a temporary in-memory H2 database and console delivery in PowerShell. The generated six-digit code appears in the backend terminal and expires after five minutes. This mode is rejected with PostgreSQL or outside development; it does not send SMS or return codes from the API.

```powershell
$env:APP_ENV = 'development'
$env:DB_URL = 'jdbc:h2:mem:bebwa_local;DB_CLOSE_DELAY=-1;MODE=MYSQL'
$env:DB_USER = 'sa'
$env:DB_PASSWORD = ''
$env:OTP_DELIVERY_MODE = 'console'
.\gradlew.bat run
```

For local trip-flow development, `FARE_ROUTING_MODE=straight_line_dev` enables an explicitly approximate great-circle route estimate with configurable detour and average-speed assumptions. This mode only starts when `APP_ENV=development`; it must not be used to dispatch or bill real rides. `.env.example` contains a provisional Nairobi Economy tariff proposal (KES 80 base, 40/km, 3/minute, KES 180 minimum) for testing; review it against actual driver costs before launch. For road-based estimates, configure `FARE_ROUTING_MODE=osrm` and `ROUTING_BASE_URL` to an OSRM-compatible server. Production routing requires HTTPS; the public demo server is not configured as a default. The straight-line development estimate must be replaced before production.

For Daraja sandbox, set `MPESA_ENVIRONMENT=sandbox`, `MPESA_SHORTCODE=174379`, and the app's `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, and `MPESA_PASSKEY` in the ignored local `.env` file. Configure `MPESA_CALLBACK_URL` as the public HTTPS URL ending in `/api/payments/mpesa/callback`; Safaricom must be able to reach that URL. Do not commit credentials. Production uses a separate environment and production credentials.

## Current endpoints

- `GET /health` — process health response
- `GET /health/ready` — database readiness response
- `GET /` — API greeting
- `GET /api/cities` — static city list
- `POST /api/realtime/ticket` — issue a 30-second, single-use WebSocket ticket for the authenticated account
- `POST /api/auth/register` — create a pending rider account and request phone verification
- `POST /api/auth/otp/request` — request a phone OTP for an existing account
- `POST /api/auth/otp/verify` — verify a phone OTP and receive a short-lived access token
- `POST /api/trips/fare-estimate` — estimate a fare from pickup/dropoff coordinates; responses flag approximate development routes with `isApproximate`
- `POST /api/trips` — request a rider trip; fare and route metrics are calculated by the backend
- `POST /api/scheduled-trips` — create a rider-owned one-time booking 30 minutes to 90 days ahead; `scheduledAt` must include an ISO-8601 UTC offset; response includes its linked trip ID and ride PIN (shown only once)
- `GET /api/scheduled-trips?limit=50` — list up to 100 of the authenticated rider's bookings
- `GET /api/scheduled-trips/{tripId}` — retrieve one of the authenticated rider's bookings
- `POST /api/scheduled-trips/{tripId}/cancel` — cancel a future booking that is still `SCHEDULED` (optional JSON `{"reason":"..."}`)
- `GET /api/trips/{tripId}` — retrieve one of the authenticated rider's trips
- `POST /api/trips/{tripId}/cancel` — cancel the rider's trip before it starts (optional JSON `{"reason":"..."}`)
- `POST /api/trips/{tripId}/payment/mpesa` — authenticated rider starts an STK Push for a completed, unpaid M-Pesa trip; requires an `Idempotency-Key` UUID header and no request body
- `GET /api/trips/{tripId}/payment/mpesa` — authenticated rider reads the latest payment status, amount, and timestamps for their trip
- `POST /api/trips/{tripId}/payment/mpesa/reconcile` — authenticated rider asks Daraja to recheck an unresolved attempt; only a provider-confirmed terminal failure is marked failed, and success still requires a verified callback receipt
- `POST /api/payments/mpesa/callback` — Daraja callback; the backend checks the checkout status with Safaricom before applying the wallet settlement
- `GET /api/drivers/me/trip-offers` — list nearby trips whose dispatch time has arrived; scheduled offers include `scheduledPickupAt`
- `GET /api/drivers/me/trips/active` — retrieve the driver's current active trip after reconnecting
- `POST /api/drivers/me/trip-offers/{tripId}/accept` — atomically accept a trip and append the status audit event
- `POST /api/drivers/me/trips/{tripId}/en-route` — mark an accepted trip as en route to pickup
- `POST /api/drivers/me/trips/{tripId}/arrived` — mark arrival at pickup
- `POST /api/drivers/me/trips/{tripId}/start` — verify the rider's four-digit PIN and start the ride
- `POST /api/drivers/me/trips/{tripId}/complete` — complete a started trip
- `POST /api/drivers/me/trips/{tripId}/cancel` — cancel an assigned trip before it starts (optional JSON `{"reason":"..."}`)
- `GET /api/drivers/me/wallet` — view the current balance and latest 50 driver ledger entries
- `POST /api/drivers/applications` — submit a verified rider's driver application
- `GET /api/drivers/me/application` — retrieve the authenticated user's application status
- `PUT /api/drivers/me/availability` — go online/offline (online requires approved, current driver and vehicle records)
- `PUT /api/drivers/me/location` — update location while online
- `POST /api/vehicles/applications` — submit a vehicle for review
- `GET /api/vehicles/me/application` — retrieve the authenticated driver's vehicle status
- `GET /api/admin/driver-applications` — list pending applications (admin only)
- `GET /api/admin/driver-applications/{driverId}` — view driver identity details (admin only)
- `POST /api/admin/driver-applications/{driverId}/review` — approve/reject an application (admin only)
- `GET /api/admin/vehicle-applications` — list pending vehicles (admin only)
- `POST /api/admin/vehicle-applications/{vehicleId}/review` — approve/reject a vehicle (admin only)
- `GET /openapi` — Swagger UI
- `WS /ws/trips/{tripId}` — send `{"type":"auth","ticket":"..."}` as the first frame using a ticket from the authenticated endpoint; only active trip participants can subscribe, and only the assigned driver can publish `{"type":"location","latitude":-1.28,"longitude":36.82}` updates. Updates are validated, persisted as the driver's latest location, and broadcast to that trip's participants.

Driver identity fields are encrypted at rest using `DRIVER_PII_ENCRYPTION_KEY`; configure and securely back up a base64-encoded 32-byte key before accepting real applications. Losing or rotating this key without re-encrypting stored identity data makes those records unreadable. Admin accounts must be provisioned through a trusted database operation; there is no public admin-registration endpoint. Vehicle applications collect declared details and expiry dates, but document upload and review storage are not implemented.

Phone authentication is passwordless and has a provider-neutral OTP interface. SMS delivery is disabled by default. For local testing only, set `OTP_DELIVERY_MODE=console` with `APP_ENV=development` and an in-memory H2 database; codes are printed to the backend terminal and never returned by the API. The app rejects console delivery with PostgreSQL or outside development. No Safaricom SMS account or API credentials are assumed. Fare estimate, on-demand trip, and scheduled-trip endpoints require configured fare rates and routing. The current KES 80 base, 40/km, 3/minute, KES 180 minimum values are provisional and must be reviewed against driver economics. Local `straight_line_dev` routing is approximate and restricted to development; configure an HTTPS OSRM-compatible endpoint before production.

Scheduled bookings support one-time rides. They create a linked trip immediately with a fare quote and hashed ride PIN; dispatch exposes it only during the configured lead window (`SCHEDULED_TRIP_DISPATCH_LEAD_MINUTES`, default 15), and scheduled offers include the pickup time. The PIN is returned only in the booking response. Booking cancellation, driver assignment, trip progress, and completion update the scheduled booking and linked trip transactionally. M-Pesa is not charged at booking time. Dispatch offers require a currently approved driver, current vehicle documents, and location no older than 120 seconds; a driver can hold one active trip. Trip acceptance, lifecycle transitions, cancellations, and audit events are saved transactionally. Cancellation after a ride starts is rejected until a cancellation policy is configured. Five incorrect ride PIN attempts lock verification. PIN hashes depend on `JWT_SECRET`, so rotate the secret only after active trips have started or ended.

M-Pesa attempts are idempotent and callback data is checked against Daraja before settlement. The reconciliation worker is opt-in with `MPESA_RECONCILIATION_ENABLED=true`; configure valid Daraja credentials and a public HTTPS callback first. It marks provider-confirmed terminal failures but never settles a payment from an STK query alone: a verified callback receipt is still required. STK Push accepts whole shillings, so fares that are not whole-KES amounts are rejected. Apply every SQL file in `supabase/migrations` in order before using PostgreSQL. The app does not create or alter PostgreSQL tables at startup.

Trip WebSocket tickets and events are held in process memory, so run one backend instance or add a shared ticket store and event broker before scaling horizontally. Driver document uploads and review storage remain unimplemented; choose a private object-storage provider and configure its server-side credentials before enabling this workflow. SMS OTP delivery remains behind a provider-neutral interface; choose a provider and configure credentials before enabling sign-in. The included Docker image runs as a non-root user; provide secrets and database settings through the deployment platform. No production deployment target has been configured.

## Build

```shell
./gradlew build
```

Build the container image with `docker build -t bebwa-cabs-backend .`. A GitHub Actions workflow runs the backend tests on JDK 21 for pushes and pull requests.

The backend uses Gradle, Ktor 3, Exposed JDBC, HikariCP, H2 for local development, and PostgreSQL for deployment. H2 tables are bootstrapped with Exposed `SchemaUtils.create` during local development. PostgreSQL schema changes are managed through versioned SQL migrations in `supabase/migrations`; the application does not create or alter PostgreSQL tables at startup.
