-- Preserve route-estimate precision. These estimate fields are empty for all
-- existing trips in the initial deployment, so convert stored whole-unit
-- estimates without changing their meaning.
ALTER TABLE public.trips
    RENAME COLUMN estimated_distance_km TO estimated_distance_meters;
ALTER TABLE public.trips
    ALTER COLUMN estimated_distance_meters TYPE BIGINT
    USING (estimated_distance_meters::BIGINT * 1000);

ALTER TABLE public.trips
    RENAME COLUMN estimated_duration_min TO estimated_duration_seconds;
ALTER TABLE public.trips
    ALTER COLUMN estimated_duration_seconds TYPE BIGINT
    USING (estimated_duration_seconds::BIGINT * 60);
