# Bebwa Cabs backend

Ktor 3 backend for the Bebwa Cabs ride service. It includes passwordless phone OTP interfaces, driver and vehicle onboarding/review, fare and trip requests, driver dispatch and trip lifecycle, a driver wallet ledger, and the Daraja M-Pesa Express STK Push path.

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

For Daraja sandbox, set `MPESA_ENVIRONMENT=sandbox`, `MPESA_SHORTCODE=174379`, and the app's `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, and `MPESA_PASSKEY` in the ignored local `.env` file. Configure `MPESA_CALLBACK_URL` as the public HTTPS URL ending in `/api/payments/mpesa/callback`; Safaricom must be able to reach that URL. Do not commit credentials. Production uses a separate environment and production credentials.

## Current endpoints

- `GET /health` — process health response
- `GET /health/ready` — database readiness response
- `GET /` — API greeting
- `GET /api/cities` — static city list
- `POST /api/auth/register` — create a pending rider account and request phone verification
- `POST /api/auth/otp/request` — request a phone OTP for an existing account
- `POST /api/auth/otp/verify` — verify a phone OTP and receive a short-lived access token
- `POST /api/trips/fare-estimate` — estimate a fare from pickup/dropoff coordinates
- `POST /api/trips` — request a rider trip; fare and route metrics are calculated by the backend
- `GET /api/trips/{tripId}` — retrieve one of the authenticated rider's trips
- `POST /api/trips/{tripId}/cancel` — cancel the rider's trip before it starts (optional JSON `{"reason":"..."}`)
- `POST /api/trips/{tripId}/payment/mpesa` — authenticated rider starts an STK Push for a completed, unpaid M-Pesa trip; requires an `Idempotency-Key` UUID header and no request body
- `GET /api/trips/{tripId}/payment/mpesa` — authenticated rider reads the latest payment status, amount, and timestamps for their trip
- `POST /api/trips/{tripId}/payment/mpesa/reconcile` — authenticated rider asks Daraja to recheck an unresolved attempt; only a provider-confirmed terminal failure is marked failed, and success still requires a verified callback receipt
- `POST /api/payments/mpesa/callback` — Daraja callback; the backend checks the checkout status with Safaricom before applying the wallet settlement
- `GET /api/drivers/me/trip-offers` — list nearby requested trips for an eligible online driver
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
- `WS /ws` — temporary echo endpoint protected by JWT bearer authentication

Driver identity fields are encrypted at rest using `DRIVER_PII_ENCRYPTION_KEY`; configure and securely back up a base64-encoded 32-byte key before accepting real applications. Generate one with `[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))`. Losing or rotating this key without re-encrypting the stored identity data makes those records unreadable. Admin accounts must be provisioned through a trusted database operation; never expose a public admin-registration endpoint. Vehicle applications collect declared details and expiry dates, but there is no document upload/review workflow yet. Phone authentication is passwordless and uses a provider-neutral OTP delivery interface; register and OTP request endpoints return `503` until an SMS delivery provider is configured. Fare estimate and trip request endpoints use provider-neutral routing and tariff interfaces and return `503` until both routing and fare rates are configured. Dispatch offers are limited to online drivers with current approval, documents, vehicle, and location (location must be no older than 120 seconds); a driver can hold one active trip. Trip acceptance, lifecycle transitions, cancellation, and audit events are saved transactionally. Riders can cancel requested or assigned trips and drivers can cancel their assigned trips before start; cancellations after start are currently rejected, and no fee is assessed until a cancellation policy is configured. Newly requested trips store the rider PIN as an HMAC derived from `JWT_SECRET`; the PIN is returned only when a rider creates a trip, and it is removed after successful verification. Five incorrect PIN attempts lock verification for that trip. Rotating `JWT_SECRET` invalidates PIN hashes for trips still waiting to start, so complete or cancel active trips before rotating it. Driver wallet balances are changed only with an append-only ledger credit in the same transaction. M-Pesa attempts are idempotent and callback results are checked with Daraja before settlement; unknown or mismatched callback data is not credited. Attempts needing reconciliation are recorded with their checkout IDs, but an operator reconciliation workflow and automatic reconciliation worker are not yet implemented. Fares are stored in KES minor units while STK Push accepts whole shillings, so this endpoint currently rejects fares that are not an exact whole-KES amount. Apply every SQL file in `supabase/migrations` in order before using PostgreSQL with the current application.

## Build

```shell
./gradlew build
```

The backend uses Gradle, Ktor 3, Exposed JDBC, HikariCP, H2 for local development, and PostgreSQL for deployment. H2 tables are bootstrapped with Exposed `SchemaUtils.create` during local development. PostgreSQL schema changes are managed through versioned SQL migrations in `supabase/migrations`; the application does not create or alter PostgreSQL tables at startup.
