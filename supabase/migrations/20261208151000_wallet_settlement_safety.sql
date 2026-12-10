-- Provider transaction references must never settle more than one ledger entry.
CREATE UNIQUE INDEX wallet_ledger_external_ref_unique_idx
    ON public.wallet_ledger (external_ref)
    WHERE external_ref IS NOT NULL;

-- A trip can create at most one driver earnings credit, even if a callback is replayed.
CREATE UNIQUE INDEX wallet_ledger_trip_earning_unique_idx
    ON public.wallet_ledger (trip_id)
    WHERE trip_id IS NOT NULL AND transaction_type = 'RIDE_EARNING';
