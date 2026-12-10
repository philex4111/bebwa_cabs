-- Driver identity values are encrypted by the application before persistence.
-- Refuse to silently retain or mis-index any pre-existing plaintext records.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.drivers) THEN
        RAISE EXCEPTION 'Driver rows exist; migrate and encrypt their identity fields before applying this migration';
    END IF;
END
$$;

ALTER TABLE public.drivers
    ALTER COLUMN license_number TYPE VARCHAR(200),
    ALTER COLUMN psv_badge_number TYPE VARCHAR(200),
    ALTER COLUMN national_id TYPE VARCHAR(100),
    DROP CONSTRAINT IF EXISTS drivers_license_number_key,
    DROP CONSTRAINT IF EXISTS drivers_psv_badge_number_key,
    DROP CONSTRAINT IF EXISTS drivers_national_id_key,
    ADD COLUMN license_number_hash VARCHAR(64) NOT NULL UNIQUE,
    ADD COLUMN psv_badge_number_hash VARCHAR(64) UNIQUE,
    ADD COLUMN national_id_hash VARCHAR(64) NOT NULL UNIQUE;
