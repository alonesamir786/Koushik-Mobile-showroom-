-- Mobile-friendly setup part 3 of 3. Run parts in order.

-- 17. LIST ATTENDANCE (Owner & Manager see all; Staff sees ONLY own)
CREATE OR REPLACE FUNCTION public.kms_list_attendance(p_token TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_actor public.users;
    v_result JSONB;
BEGIN
    v_actor := public._kms_require_session(p_token);
    IF v_actor.role IN ('owner', 'manager') THEN
        SELECT COALESCE(jsonb_agg(to_jsonb(a) ORDER BY a.attendance_date DESC, a.check_in_time DESC), '[]'::jsonb)
        INTO v_result
        FROM public.attendance a;
    ELSE
        SELECT COALESCE(jsonb_agg(to_jsonb(a) ORDER BY a.attendance_date DESC, a.check_in_time DESC), '[]'::jsonb)
        INTO v_result
        FROM public.attendance a
        WHERE a.user_id = v_actor.user_id;
    END IF;
    RETURN v_result;
END;
$$;

-- 18. CHECK IN (Owner exempt; prevents duplicate check-in)
CREATE OR REPLACE FUNCTION public.kms_check_in(
    p_token TEXT,
    p_date DATE,
    p_photo_url TEXT,
    p_lat DOUBLE PRECISION,
    p_lng DOUBLE PRECISION,
    p_accuracy DOUBLE PRECISION,
    p_address TEXT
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
    IF EXISTS(SELECT 1 FROM public.attendance WHERE user_id = v_actor.user_id AND attendance_date = p_date) THEN
        RAISE EXCEPTION 'Already checked in today';
    END IF;

    INSERT INTO public.attendance (
        user_id, attendance_date, check_in_time, check_in_photo_url,
        check_in_lat, check_in_lng, check_in_accuracy, check_in_address
    ) VALUES (
        v_actor.user_id, p_date, NOW(), p_photo_url,
        p_lat, p_lng, p_accuracy, p_address
    ) RETURNING * INTO v_row;

    RETURN to_jsonb(v_row);
END;
$$;

-- 19. CHECK OUT (prevents invalid/duplicate check-out and calculates duration)
CREATE OR REPLACE FUNCTION public.kms_check_out(
    p_token TEXT,
    p_date DATE,
    p_photo_url TEXT,
    p_lat DOUBLE PRECISION,
    p_lng DOUBLE PRECISION,
    p_accuracy DOUBLE PRECISION,
    p_address TEXT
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
BEGIN
    v_actor := public._kms_require_session(p_token);
    SELECT * INTO v_row
    FROM public.attendance
    WHERE user_id = v_actor.user_id AND attendance_date = p_date;

    IF NOT FOUND OR v_row.check_in_time IS NULL THEN
        RAISE EXCEPTION 'Cannot check out without checking in first';
    END IF;
    IF v_row.check_out_time IS NOT NULL THEN
        RAISE EXCEPTION 'Already checked out today';
    END IF;

    v_minutes := GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (NOW() - v_row.check_in_time)) / 60)::INTEGER);

    UPDATE public.attendance
    SET check_out_time = NOW(),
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

-- 20. DELETE ATTENDANCE (Owner & Manager ONLY; Staff denied)
CREATE OR REPLACE FUNCTION public.kms_delete_attendance(
    p_token TEXT,
    p_attendance_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_actor public.users;
BEGIN
    v_actor := public._kms_require_session(p_token);
    IF v_actor.role NOT IN ('owner', 'manager') THEN
        RAISE EXCEPTION 'Permission denied: only Owner or Manager can delete attendance';
    END IF;
    DELETE FROM public.attendance WHERE id = p_attendance_id;
    RETURN true;
END;
$$;

-- 21. LOGOUT
CREATE OR REPLACE FUNCTION public.kms_logout(p_token TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    DELETE FROM public.app_sessions WHERE token = p_token;
    RETURN true;
END;
$$;

-- Grant execute permissions on public RPC endpoints to anon role
GRANT EXECUTE ON FUNCTION public.kms_has_any_user() TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_bootstrap_first_user(TEXT,TEXT,TEXT,TEXT,DATE,TEXT,DATE,TEXT,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_login(TEXT,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_reset_password(TEXT,DATE,TEXT,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_change_password(TEXT,TEXT,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_list_users(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_create_user(TEXT,TEXT,TEXT,TEXT,TEXT,DATE,TEXT,DATE,TEXT,TEXT,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_set_user_status(TEXT,TEXT,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_remove_user(TEXT,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_update_photo(TEXT,TEXT,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_list_attendance(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_check_in(TEXT,DATE,TEXT,DOUBLE PRECISION,DOUBLE PRECISION,DOUBLE PRECISION,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_check_out(TEXT,DATE,TEXT,DOUBLE PRECISION,DOUBLE PRECISION,DOUBLE PRECISION,TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_delete_attendance(TEXT,UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.kms_logout(TEXT) TO anon, authenticated;
