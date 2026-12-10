ALTER TABLE public.trips
    ADD COLUMN ride_pin_hash VARCHAR(64),
    ADD COLUMN ride_pin_failed_attempts INTEGER NOT NULL DEFAULT 0;

-- New trips store only a keyed hash. Legacy active trips retain ride_pin until
-- the rider and driver finish them; successful PIN verification clears it.
