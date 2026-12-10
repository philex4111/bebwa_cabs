-- OTPs must not be stored in plaintext. The table was empty when this
-- migration was prepared; adding the required hash column will fail safely
-- if rows have since been inserted.
ALTER TABLE public.otp_codes
    DROP COLUMN code,
    ADD COLUMN code_hash VARCHAR(64) NOT NULL;
