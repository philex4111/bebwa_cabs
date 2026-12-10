CREATE TABLE public.otp_request_limits (
    phone VARCHAR(20) NOT NULL,
    purpose VARCHAR(30) NOT NULL,
    window_started_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    request_count INTEGER NOT NULL CHECK (request_count >= 0),
    last_requested_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    PRIMARY KEY (phone, purpose)
);

ALTER TABLE public.otp_request_limits ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.otp_request_limits FROM anon, authenticated;
