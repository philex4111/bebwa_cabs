-- Bebwa authentication uses phone OTPs; user accounts do not store passwords.
-- This migration intentionally fails if user records exist so account data is
-- never silently discarded during the model change.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.users) THEN
        RAISE EXCEPTION 'Refusing to remove password hashes while public.users contains records';
    END IF;
END
$$;

ALTER TABLE public.users
    DROP COLUMN password_hash;
