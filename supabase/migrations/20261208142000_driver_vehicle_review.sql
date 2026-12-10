-- Admin review is explicit; vehicles are inactive until approved.
ALTER TABLE public.drivers
    ADD COLUMN reviewed_by INTEGER REFERENCES public.users(id) ON DELETE SET NULL,
    ADD COLUMN reviewed_at TIMESTAMP WITHOUT TIME ZONE,
    ADD COLUMN rejection_reason VARCHAR(500);

ALTER TABLE public.vehicles
    ADD COLUMN verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN reviewed_by INTEGER REFERENCES public.users(id) ON DELETE SET NULL,
    ADD COLUMN reviewed_at TIMESTAMP WITHOUT TIME ZONE,
    ADD COLUMN rejection_reason VARCHAR(500),
    ALTER COLUMN is_active SET DEFAULT 0;

CREATE INDEX vehicles_verification_created_at_idx
    ON public.vehicles (verification_status, created_at);

CREATE INDEX drivers_verification_created_at_idx
    ON public.drivers (verification_status, created_at);
