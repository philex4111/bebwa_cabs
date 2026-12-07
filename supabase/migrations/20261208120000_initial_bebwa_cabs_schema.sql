-- Initial schema for the Bebwa Cabs Ktor backend.
-- Keep column names, integer IDs, integer flags, and timestamp types aligned
-- with the Exposed JDBC models in src/main/kotlin/co/ke/bebwacabs/models.

CREATE TABLE public.users (
    id SERIAL PRIMARY KEY,
    phone VARCHAR(20) NOT NULL UNIQUE,
    email VARCHAR(255) UNIQUE,
    full_name VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    is_verified INTEGER NOT NULL DEFAULT 0 CHECK (is_verified IN (0, 1)),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

CREATE TABLE public.drivers (
    id SERIAL PRIMARY KEY,
    user_id INTEGER NOT NULL UNIQUE REFERENCES public.users(id) ON DELETE CASCADE,
    license_number VARCHAR(50) NOT NULL UNIQUE,
    license_expiry TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    psv_badge_number VARCHAR(50) UNIQUE,
    psv_badge_expiry TIMESTAMP WITHOUT TIME ZONE,
    national_id VARCHAR(20) NOT NULL UNIQUE,
    verification_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    is_online INTEGER NOT NULL DEFAULT 0 CHECK (is_online IN (0, 1)),
    current_lat BIGINT,
    current_lng BIGINT,
    last_location_update TIMESTAMP WITHOUT TIME ZONE,
    wallet_balance BIGINT NOT NULL DEFAULT 0,
    commission_debt BIGINT NOT NULL DEFAULT 0,
    rating INTEGER NOT NULL DEFAULT 500 CHECK (rating BETWEEN 0 AND 500),
    total_trips INTEGER NOT NULL DEFAULT 0 CHECK (total_trips >= 0),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

CREATE TABLE public.vehicles (
    id SERIAL PRIMARY KEY,
    driver_id INTEGER NOT NULL UNIQUE REFERENCES public.drivers(id) ON DELETE CASCADE,
    plate_number VARCHAR(20) NOT NULL UNIQUE,
    make VARCHAR(50) NOT NULL,
    model VARCHAR(50) NOT NULL,
    year INTEGER NOT NULL,
    color VARCHAR(30) NOT NULL,
    capacity INTEGER NOT NULL DEFAULT 4 CHECK (capacity > 0),
    fuel_type VARCHAR(20) NOT NULL DEFAULT 'PETROL',
    insurance_expiry TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    inspection_expiry TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    is_active INTEGER NOT NULL DEFAULT 1 CHECK (is_active IN (0, 1)),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

CREATE TABLE public.trips (
    id SERIAL PRIMARY KEY,
    rider_id INTEGER NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    driver_id INTEGER REFERENCES public.drivers(id) ON DELETE CASCADE,
    vehicle_id INTEGER REFERENCES public.vehicles(id) ON DELETE CASCADE,
    trip_type VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'REQUESTED',
    pickup_lat BIGINT NOT NULL,
    pickup_lng BIGINT NOT NULL,
    pickup_address VARCHAR(500) NOT NULL,
    pickup_landmark VARCHAR(500),
    dropoff_lat BIGINT NOT NULL,
    dropoff_lng BIGINT NOT NULL,
    dropoff_address VARCHAR(500) NOT NULL,
    dropoff_landmark VARCHAR(500),
    base_fare BIGINT NOT NULL,
    distance_charge BIGINT NOT NULL,
    time_charge BIGINT NOT NULL,
    long_pickup_bonus BIGINT NOT NULL DEFAULT 0,
    platform_fee BIGINT NOT NULL,
    driver_net_payout BIGINT NOT NULL,
    estimated_distance_km INTEGER NOT NULL,
    estimated_duration_min INTEGER NOT NULL,
    actual_distance_km INTEGER,
    actual_duration_min INTEGER,
    payment_method VARCHAR(20) NOT NULL,
    payment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    mpesa_transaction_id VARCHAR(100),
    ride_pin VARCHAR(4),
    cancelled_by VARCHAR(20),
    cancellation_reason VARCHAR(500),
    cancellation_fee BIGINT NOT NULL DEFAULT 0,
    requested_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    offered_at TIMESTAMP WITHOUT TIME ZONE,
    accepted_at TIMESTAMP WITHOUT TIME ZONE,
    started_at TIMESTAMP WITHOUT TIME ZONE,
    completed_at TIMESTAMP WITHOUT TIME ZONE,
    cancelled_at TIMESTAMP WITHOUT TIME ZONE,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

CREATE TABLE public.trip_events (
    id SERIAL PRIMARY KEY,
    trip_id INTEGER REFERENCES public.trips(id) ON DELETE SET NULL,
    event_type VARCHAR(30) NOT NULL,
    previous_status VARCHAR(30),
    new_status VARCHAR(30),
    actor VARCHAR(20) NOT NULL,
    actor_id INTEGER NOT NULL,
    metadata VARCHAR(2000),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

CREATE TABLE public.wallet_ledger (
    id SERIAL PRIMARY KEY,
    user_id INTEGER REFERENCES public.users(id) ON DELETE SET NULL,
    driver_id INTEGER REFERENCES public.drivers(id) ON DELETE SET NULL,
    trip_id INTEGER REFERENCES public.trips(id) ON DELETE SET NULL,
    entry_type VARCHAR(10) NOT NULL,
    transaction_type VARCHAR(30) NOT NULL,
    amount BIGINT NOT NULL,
    balance_after BIGINT NOT NULL,
    payment_method VARCHAR(20),
    external_ref VARCHAR(100),
    idempotency_key VARCHAR(100) UNIQUE,
    description VARCHAR(500) NOT NULL,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

CREATE TABLE public.scheduled_trips (
    id SERIAL PRIMARY KEY,
    rider_id INTEGER NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    trip_id INTEGER REFERENCES public.trips(id) ON DELETE CASCADE,
    trip_type VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',
    pickup_lat BIGINT NOT NULL,
    pickup_lng BIGINT NOT NULL,
    pickup_address VARCHAR(500) NOT NULL,
    pickup_landmark VARCHAR(500),
    dropoff_lat BIGINT NOT NULL,
    dropoff_lng BIGINT NOT NULL,
    dropoff_address VARCHAR(500) NOT NULL,
    dropoff_landmark VARCHAR(500),
    scheduled_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    estimated_fare BIGINT NOT NULL,
    payment_method VARCHAR(20) NOT NULL,
    recurrence VARCHAR(20) NOT NULL DEFAULT 'ONE_TIME',
    recurrence_end_date TIMESTAMP WITHOUT TIME ZONE,
    assigned_driver_id INTEGER REFERENCES public.drivers(id) ON DELETE SET NULL,
    assigned_at TIMESTAMP WITHOUT TIME ZONE,
    cancelled_by VARCHAR(20),
    cancellation_reason VARCHAR(500),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

CREATE TABLE public.otp_codes (
    id SERIAL PRIMARY KEY,
    phone VARCHAR(20) NOT NULL,
    code VARCHAR(6) NOT NULL,
    purpose VARCHAR(30) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    max_attempts INTEGER NOT NULL DEFAULT 3 CHECK (max_attempts > 0),
    expires_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    is_used INTEGER NOT NULL DEFAULT 0 CHECK (is_used IN (0, 1)),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

-- Index foreign keys used for lookups, joins, and cascading deletes.
CREATE INDEX trips_rider_id_idx ON public.trips (rider_id);
CREATE INDEX trips_driver_id_idx ON public.trips (driver_id);
CREATE INDEX trips_vehicle_id_idx ON public.trips (vehicle_id);
CREATE INDEX trips_status_requested_at_idx ON public.trips (status, requested_at);
CREATE INDEX trip_events_trip_id_created_at_idx ON public.trip_events (trip_id, created_at);
CREATE INDEX wallet_ledger_user_id_created_at_idx ON public.wallet_ledger (user_id, created_at);
CREATE INDEX wallet_ledger_driver_id_created_at_idx ON public.wallet_ledger (driver_id, created_at);
CREATE INDEX wallet_ledger_trip_id_idx ON public.wallet_ledger (trip_id);
CREATE INDEX scheduled_trips_rider_id_idx ON public.scheduled_trips (rider_id);
CREATE INDEX scheduled_trips_driver_id_idx ON public.scheduled_trips (assigned_driver_id);
CREATE INDEX scheduled_trips_status_scheduled_at_idx ON public.scheduled_trips (status, scheduled_at);
CREATE INDEX otp_codes_phone_purpose_created_at_idx ON public.otp_codes (phone, purpose, created_at DESC);

-- Deny access through Supabase's Data API unless deliberately granted later.
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.drivers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.trips ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.trip_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallet_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.scheduled_trips ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.otp_codes ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE
    public.users,
    public.drivers,
    public.vehicles,
    public.trips,
    public.trip_events,
    public.wallet_ledger,
    public.scheduled_trips,
    public.otp_codes
FROM anon, authenticated;

REVOKE USAGE, SELECT ON SEQUENCE
    public.users_id_seq,
    public.drivers_id_seq,
    public.vehicles_id_seq,
    public.trips_id_seq,
    public.trip_events_id_seq,
    public.wallet_ledger_id_seq,
    public.scheduled_trips_id_seq,
    public.otp_codes_id_seq
FROM anon, authenticated;

-- Supabase projects may automatically grant new public objects to API roles.
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE SELECT, INSERT, UPDATE, DELETE ON TABLES FROM anon, authenticated;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE USAGE, SELECT ON SEQUENCES FROM anon, authenticated;
