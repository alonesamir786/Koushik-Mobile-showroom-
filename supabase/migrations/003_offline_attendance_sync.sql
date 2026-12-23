-- Persist client event times and IDs so offline attendance uploads are retry-safe.

DROP FUNCTION IF EXISTS public.kms_check_in(TEXT, DATE, TEXT, DOUBLE PRECISION, DOUBLE PRECISION, DOUBLE PRECISION, TEXT);
CREATE OR REPLACE FUNCTION public.kms_check_in(
    p_token TEXT,
    p_date DATE,
    p_photo_url TEXT,
    p_lat DOUBLE PRECISION,
    p_lng DOUBLE PRECISION,
    p_accuracy DOUBLE PRECISION,
    p_address TEXT,
    p_client_time TIMESTAMPTZ DEFAULT NULL,
    p_attendance_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_actor public.users;
    v_row public.attendance;
BEGIN
    v_actor := public._kms_require_session(p_token);
    IF v_actor.role = 'owner' THEN
        RAISE EXCEPTION 'Owner accounts do not perform check-in';
    END IF;

    SELECT * INTO v_row
    FROM public.attendance
    WHERE user_id = v_actor.user_id AND attendance_date = p_date;

    IF FOUND THEN
        IF p_attendance_id IS NOT NULL
            AND v_row.id = p_attendance_id
            AND v_row.check_in_time = p_client_time THEN
            RETURN to_jsonb(v_row);
        END IF;
        RAISE EXCEPTION 'Already checked in today';
    END IF;

    INSERT INTO public.attendance (
        id, user_id, attendance_date, check_in_time, check_in_photo_url,
        check_in_lat, check_in_lng, check_in_accuracy, check_in_address
    ) VALUES (
        COALESCE(p_attendance_id, gen_random_uuid()), v_actor.user_id, p_date,
        COALESCE(p_client_time, NOW()), p_photo_url,
        p_lat, p_lng, p_accuracy, p_address
    ) RETURNING * INTO v_row;

    RETURN to_jsonb(v_row);
END;
$$;

DROP FUNCTION IF EXISTS public.kms_check_out(TEXT, DATE, TEXT, DOUBLE PRECISION, DOUBLE PRECISION, DOUBLE PRECISION, TEXT);
CREATE OR REPLACE FUNCTION public.kms_check_out(
    p_token TEXT,
    p_date DATE,
    p_photo_url TEXT,
    p_lat DOUBLE PRECISION,
    p_lng DOUBLE PRECISION,
    p_accuracy DOUBLE PRECISION,
    p_address TEXT,
    p_client_time TIMESTAMPTZ DEFAULT NULL,
    p_attendance_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_actor public.users;
    v_row public.attendance;
    v_minutes INTEGER;
    v_check_out_time TIMESTAMPTZ := COALESCE(p_client_time, NOW());
BEGIN
    v_actor := public._kms_require_session(p_token);
    SELECT * INTO v_row
    FROM public.attendance
    WHERE user_id = v_actor.user_id AND attendance_date = p_date
    FOR UPDATE;

    IF NOT FOUND OR v_row.check_in_time IS NULL THEN
        RAISE EXCEPTION 'Cannot check out without checking in first';
    END IF;

    IF v_row.check_out_time IS NOT NULL THEN
        IF p_attendance_id IS NOT NULL
            AND v_row.id = p_attendance_id
            AND v_row.check_out_time = v_check_out_time THEN
            RETURN to_jsonb(v_row);
        END IF;
        RAISE EXCEPTION 'Already checked out today';
    END IF;

    v_minutes := GREATEST(
        0,
        FLOOR(EXTRACT(EPOCH FROM (v_check_out_time - v_row.check_in_time)) / 60)::INTEGER
    );

    UPDATE public.attendance
    SET check_out_time = v_check_out_time,
        check_out_photo_url = p_photo_url,
        check_out_lat = p_lat,
        check_out_lng = p_lng,
        check_out_accuracy = p_accuracy,
        check_out_address = p_address,
        total_duration_minutes = v_minutes
    WHERE id = v_row.id
    RETURNING * INTO v_row;

    RETURN to_jsonb(v_row);
END;
$$;

GRANT EXECUTE ON FUNCTION public.kms_check_in(TEXT, DATE, TEXT, DOUBLE PRECISION, DOUBLE PRECISION, DOUBLE PRECISION, TEXT, TIMESTAMPTZ, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_check_out(TEXT, DATE, TEXT, DOUBLE PRECISION, DOUBLE PRECISION, DOUBLE PRECISION, TEXT, TIMESTAMPTZ, UUID) TO anon, authenticated;
