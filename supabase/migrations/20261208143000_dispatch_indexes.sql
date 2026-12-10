CREATE INDEX trips_requested_at_idx
    ON public.trips (requested_at)
    WHERE status = 'REQUESTED';

CREATE INDEX trips_driver_active_status_idx
    ON public.trips (driver_id, status)
    WHERE driver_id IS NOT NULL;
