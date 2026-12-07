# Bebwa Cabs backend

Ktor 3 backend for the Bebwa Cabs ride service. The project currently contains the domain table definitions, database startup, shared Ktor plugins, a city list, and placeholder route modules. Registration, login, trip operations, driver operations, vehicle operations, wallet operations, and M-Pesa callbacks are not implemented yet.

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

## Current endpoints

- `GET /health` — process health response
- `GET /` — API greeting
- `GET /api/cities` — static city list
- `GET /openapi` — Swagger UI
- `WS /ws` — temporary echo endpoint protected by JWT bearer authentication

The `/api/auth`, `/api/drivers`, `/api/trips`, and `/api/vehicles` route groups are placeholders and currently return no feature endpoints.

## Build

```shell
./gradlew build
```

The backend uses Gradle, Ktor 3, Exposed JDBC, HikariCP, H2 for local development, and PostgreSQL for deployment. Database tables are bootstrapped with Exposed `SchemaUtils.create`; use proper versioned migrations before deploying schema changes to production.
