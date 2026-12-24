-- ============================================================================
-- KOUSHIK MOBILE SHOWROOM — SAFE IDEMPOTENT SUPABASE MIGRATION SQL
-- File: supabase/migrations/001_koushik_mobile_schema.sql
--
-- What this migration does (non-destructive; preserves existing data):
--   1. Enables pgcrypto for server-side salted bcrypt password hashing.
--   2. Creates `users`, `attendance`, and `app_sessions` tables if missing
--      (and safely adds columns if tables already exist).
--   3. Configures `attendance-photos` Supabase Storage bucket.
--   4. Enables strict Row Level Security (RLS) so clients cannot read password
--      hashes or bypass role rules using the public anon key.
--   5. Creates SECURITY DEFINER RPC functions that enforce Owner / Manager /
--      Staff permissions on the server:
--        - Owner protection (cannot be removed/deactivated/downgraded).
--        - Manager cannot create Owner or Manager accounts.
--        - Staff can only check in/out and view their own attendance/profile.
--        - Prevents duplicate Check In and invalid Check Out per date.
--        - Forgot Password verifies User ID + Date of Birth securely without
--          ever revealing existing passwords.
--
-- Run safely in Supabase SQL Editor. Never put service_role key in the app.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. USERS TABLE
CREATE TABLE IF NOT EXISTS public.users (
    user_id TEXT PRIMARY KEY,
    full_name TEXT NOT NULL,
    role TEXT NOT NULL CHECK (role IN ('owner', 'manager', 'staff')),
    mobile_number TEXT NOT NULL,
    date_of_birth DATE NOT NULL,
    address TEXT NOT NULL DEFAULT '',
    joining_date DATE NOT NULL DEFAULT CURRENT_DATE,
    profile_photo_url TEXT,
    password_hash TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'inactive')),
    created_by TEXT REFERENCES public.users(user_id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Safe additive columns if integrating into an existing users table
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS address TEXT NOT NULL DEFAULT '';
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS joining_date DATE NOT NULL DEFAULT CURRENT_DATE;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS profile_photo_url TEXT;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS status TEXT NOT NULL DEFAULT 'active';
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS created_by TEXT;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

-- 2. ATTENDANCE TABLE
CREATE TABLE IF NOT EXISTS public.attendance (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL REFERENCES public.users(user_id) ON DELETE CASCADE,
    attendance_date DATE NOT NULL,
    check_in_time TIMESTAMPTZ,
    check_in_photo_url TEXT,
    check_in_lat DOUBLE PRECISION,
    check_in_lng DOUBLE PRECISION,
    check_in_accuracy DOUBLE PRECISION,
    check_in_address TEXT,
    check_out_time TIMESTAMPTZ,
    check_out_photo_url TEXT,
    check_out_lat DOUBLE PRECISION,
    check_out_lng DOUBLE PRECISION,
    check_out_accuracy DOUBLE PRECISION,
    check_out_address TEXT,
    total_duration_minutes INTEGER,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, attendance_date)
);

CREATE INDEX IF NOT EXISTS idx_attendance_user_date
    ON public.attendance (user_id, attendance_date DESC);

-- 3. SERVER-VERIFIED SESSION TOKENS TABLE
CREATE TABLE IF NOT EXISTS public.app_sessions (
    token TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES public.users(user_id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4. STORAGE BUCKET FOR SELFIES & PROFILE PHOTOS
INSERT INTO storage.buckets (id, name, public)
VALUES ('attendance-photos', 'attendance-photos', true)
ON CONFLICT (id) DO NOTHING;

-- 5. STRICT ROW LEVEL SECURITY (direct table access denied for anon)
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.attendance ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_sessions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS deny_direct_users ON public.users;
CREATE POLICY deny_direct_users ON public.users
    FOR ALL USING (false) WITH CHECK (false);

DROP POLICY IF EXISTS deny_direct_attendance ON public.attendance;
CREATE POLICY deny_direct_attendance ON public.attendance
    FOR ALL USING (false) WITH CHECK (false);

DROP POLICY IF EXISTS deny_direct_sessions ON public.app_sessions;
CREATE POLICY deny_direct_sessions ON public.app_sessions
    FOR ALL USING (false) WITH CHECK (false);

-- Allow authenticated/anon photo uploads strictly into attendance-photos bucket
DROP POLICY IF EXISTS koushik_photos_select ON storage.objects;
CREATE POLICY koushik_photos_select ON storage.objects
    FOR SELECT USING (bucket_id = 'attendance-photos');

DROP POLICY IF EXISTS koushik_photos_insert ON storage.objects;
CREATE POLICY koushik_photos_insert ON storage.objects
    FOR INSERT WITH CHECK (bucket_id = 'attendance-photos');

-- 6. INTERNAL SESSION VERIFICATION HELPER
CREATE OR REPLACE FUNCTION public._kms_require_session(p_token TEXT)
RETURNS public.users
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user public.users;
BEGIN
    SELECT u.* INTO v_user
    FROM public.app_sessions s
    JOIN public.users u ON u.user_id = s.user_id
    WHERE s.token = p_token
      AND s.expires_at > NOW()
      AND u.status = 'active';

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Unauthorized: invalid or expired session';
    END IF;
    RETURN v_user;
END;
$$;

-- 7. CHECK IF FIRST-TIME SETUP IS NEEDED
CREATE OR REPLACE FUNCTION public.kms_has_any_user()
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS(SELECT 1 FROM public.users LIMIT 1);
$$;

-- 8. ONE-TIME FIRST-RUN OWNER/MANAGER BOOTSTRAP
CREATE OR REPLACE FUNCTION public.kms_bootstrap_first_user(
    p_user_id TEXT,
    p_full_name TEXT,
    p_role TEXT,
    p_mobile TEXT,
    p_dob DATE,
    p_address TEXT,
    p_joining_date DATE,
    p_password TEXT,
    p_photo_url TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_token TEXT;
    v_user public.users;
BEGIN
    IF EXISTS(SELECT 1 FROM public.users LIMIT 1) THEN
        RAISE EXCEPTION 'Setup already completed';
    END IF;
    IF p_role NOT IN ('owner', 'manager') THEN
        RAISE EXCEPTION 'Initial account must be owner or manager';
    END IF;
    IF LENGTH(p_password) < 8 THEN
        RAISE EXCEPTION 'Password must be at least 8 characters';
    END IF;

    INSERT INTO public.users (
        user_id, full_name, role, mobile_number, date_of_birth,
        address, joining_date, profile_photo_url, password_hash, status
    ) VALUES (
        UPPER(TRIM(p_user_id)), TRIM(p_full_name), p_role, TRIM(p_mobile), p_dob,
        COALESCE(TRIM(p_address), ''), COALESCE(p_joining_date, CURRENT_DATE),
        p_photo_url, crypt(p_password, gen_salt('bf', 10)), 'active'
    ) RETURNING * INTO v_user;

    v_token := encode(gen_random_bytes(32), 'hex');
    INSERT INTO public.app_sessions (token, user_id, expires_at)
    VALUES (v_token, v_user.user_id, NOW() + INTERVAL '30 days');

    RETURN jsonb_build_object(
        'token', v_token,
        'user', to_jsonb(v_user) - 'password_hash'
    );
END;
$$;

-- 9. LOGIN RPC (never returns password_hash)
CREATE OR REPLACE FUNCTION public.kms_login(
    p_user_id TEXT,
    p_password TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user public.users;
    v_token TEXT;
BEGIN
    SELECT * INTO v_user
    FROM public.users
    WHERE user_id = UPPER(TRIM(p_user_id));

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Invalid User ID or password';
    END IF;
    IF v_user.status <> 'active' THEN
        RAISE EXCEPTION 'Account is deactivated. Contact Owner or Manager.';
    END IF;
    IF v_user.password_hash <> crypt(p_password, v_user.password_hash) THEN
        RAISE EXCEPTION 'Invalid User ID or password';
    END IF;

    v_token := encode(gen_random_bytes(32), 'hex');
    INSERT INTO public.app_sessions (token, user_id, expires_at)
    VALUES (v_token, v_user.user_id, NOW() + INTERVAL '30 days');

    RETURN jsonb_build_object(
        'token', v_token,
        'user', to_jsonb(v_user) - 'password_hash'
    );
END;
$$;

-- 10. SECURE FORGOT PASSWORD RESET (verifies ID + DOB + mobile without leaking passwords)
CREATE OR REPLACE FUNCTION public.kms_reset_password(
    p_user_id TEXT,
    p_dob DATE,
    p_mobile TEXT,
    p_new_password TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_updated INTEGER;
BEGIN
    IF LENGTH(p_new_password) < 8 THEN
        RAISE EXCEPTION 'Password must be at least 8 characters';
    END IF;

    UPDATE public.users
    SET password_hash = crypt(p_new_password, gen_salt('bf', 10)),
        updated_at = NOW()
    WHERE user_id = UPPER(TRIM(p_user_id))
      AND date_of_birth = p_dob
      AND mobile_number = TRIM(p_mobile);

    GET DIAGNOSTICS v_updated = ROW_COUNT;
    IF v_updated = 0 THEN
        RAISE EXCEPTION 'Verification details do not match';
    END IF;

    DELETE FROM public.app_sessions WHERE user_id = UPPER(TRIM(p_user_id));
    RETURN true;
END;
$$;

-- 11. CHANGE OWN PASSWORD
CREATE OR REPLACE FUNCTION public.kms_change_password(
    p_token TEXT,
    p_current_password TEXT,
    p_new_password TEXT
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
    IF LENGTH(p_new_password) < 8 THEN
        RAISE EXCEPTION 'Password must be at least 8 characters';
    END IF;
    IF v_actor.password_hash <> crypt(p_current_password, v_actor.password_hash) THEN
        RAISE EXCEPTION 'Current password is incorrect';
    END IF;

    UPDATE public.users
    SET password_hash = crypt(p_new_password, gen_salt('bf', 10)),
        updated_at = NOW()
    WHERE user_id = v_actor.user_id;

    RETURN true;
END;
$$;

-- 12. LIST USERS (Owner & Manager see all; Staff sees only self)
CREATE OR REPLACE FUNCTION public.kms_list_users(p_token TEXT)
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
        SELECT COALESCE(jsonb_agg(to_jsonb(u) - 'password_hash' ORDER BY
            CASE u.role WHEN 'owner' THEN 0 WHEN 'manager' THEN 1 ELSE 2 END,
            u.user_id ASC), '[]'::jsonb)
        INTO v_result
        FROM public.users u;
    ELSE
        v_result := jsonb_build_array(to_jsonb(v_actor) - 'password_hash');
    END IF;
    RETURN v_result;
END;
$$;

-- 13. CREATE USER (Owner -> Manager/Staff; Manager -> Staff ONLY)
CREATE OR REPLACE FUNCTION public.kms_create_user(
    p_token TEXT,
    p_user_id TEXT,
    p_full_name TEXT,
    p_role TEXT,
    p_mobile TEXT,
    p_dob DATE,
    p_address TEXT,
    p_joining_date DATE,
    p_password TEXT,
    p_status TEXT DEFAULT 'active',
    p_photo_url TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_actor public.users;
    v_created public.users;
BEGIN
    v_actor := public._kms_require_session(p_token);
    IF v_actor.role = 'staff' THEN
        RAISE EXCEPTION 'Permission denied: Staff cannot create accounts';
    END IF;
    IF p_role = 'owner' THEN
        RAISE EXCEPTION 'Permission denied: Owner accounts cannot be created here';
    END IF;
    IF v_actor.role = 'manager' AND p_role <> 'staff' THEN
        RAISE EXCEPTION 'Permission denied: Managers can only create Staff accounts';
    END IF;
    IF LENGTH(p_password) < 8 THEN
        RAISE EXCEPTION 'Password must be at least 8 characters';
    END IF;

    INSERT INTO public.users (
        user_id, full_name, role, mobile_number, date_of_birth, address,
        joining_date, profile_photo_url, password_hash, status, created_by
    ) VALUES (
        UPPER(TRIM(p_user_id)), TRIM(p_full_name), p_role, TRIM(p_mobile), p_dob,
        COALESCE(TRIM(p_address), ''), COALESCE(p_joining_date, CURRENT_DATE),
        p_photo_url, crypt(p_password, gen_salt('bf', 10)),
        CASE WHEN p_status IN ('active', 'inactive') THEN p_status ELSE 'active' END,
        v_actor.user_id
    ) RETURNING * INTO v_created;

    RETURN to_jsonb(v_created) - 'password_hash';
END;
$$;

-- 14. UPDATE STATUS (Owner protected)
CREATE OR REPLACE FUNCTION public.kms_set_user_status(
    p_token TEXT,
    p_target_user_id TEXT,
    p_status TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_actor public.users;
    v_target public.users;
BEGIN
    v_actor := public._kms_require_session(p_token);
    SELECT * INTO v_target FROM public.users WHERE user_id = UPPER(TRIM(p_target_user_id));
    IF NOT FOUND THEN
        RAISE EXCEPTION 'User not found';
    END IF;
    IF v_target.role = 'owner' THEN
        RAISE EXCEPTION 'Owner account is protected';
    END IF;
    IF v_actor.role = 'staff' THEN
        RAISE EXCEPTION 'Permission denied';
    END IF;
    IF v_actor.role = 'manager' AND v_target.role <> 'staff' THEN
        RAISE EXCEPTION 'Managers can only manage Staff accounts';
    END IF;
    IF p_status NOT IN ('active', 'inactive') THEN
        RAISE EXCEPTION 'Invalid status';
    END IF;

    UPDATE public.users SET status = p_status, updated_at = NOW()
    WHERE user_id = v_target.user_id;

    IF p_status = 'inactive' THEN
        DELETE FROM public.app_sessions WHERE user_id = v_target.user_id;
    END IF;
    RETURN true;
END;
$$;

-- 15. REMOVE USER (Owner protected; Manager only removes Staff)
CREATE OR REPLACE FUNCTION public.kms_remove_user(
    p_token TEXT,
    p_target_user_id TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_actor public.users;
    v_target public.users;
BEGIN
    v_actor := public._kms_require_session(p_token);
    SELECT * INTO v_target FROM public.users WHERE user_id = UPPER(TRIM(p_target_user_id));
    IF NOT FOUND THEN
        RAISE EXCEPTION 'User not found';
    END IF;
    IF v_target.role = 'owner' THEN
        RAISE EXCEPTION 'Owner account is protected and cannot be removed';
    END IF;
    IF v_actor.role = 'staff' THEN
        RAISE EXCEPTION 'Permission denied';
    END IF;
    IF v_actor.role = 'manager' AND v_target.role <> 'staff' THEN
        RAISE EXCEPTION 'Managers can only remove Staff accounts';
    END IF;

    DELETE FROM public.users WHERE user_id = v_target.user_id;
    RETURN true;
END;
$$;

-- 16. UPDATE PROFILE PHOTO (self, or Owner/Manager on managed user)
CREATE OR REPLACE FUNCTION public.kms_update_photo(
    p_token TEXT,
    p_target_user_id TEXT,
    p_photo_url TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_actor public.users;
    v_target public.users;
BEGIN
    v_actor := public._kms_require_session(p_token);
    SELECT * INTO v_target FROM public.users WHERE user_id = UPPER(TRIM(p_target_user_id));
    IF NOT FOUND THEN RAISE EXCEPTION 'User not found'; END IF;

    IF v_actor.user_id <> v_target.user_id THEN
        IF v_actor.role = 'staff' THEN RAISE EXCEPTION 'Permission denied'; END IF;
        IF v_actor.role = 'manager' AND v_target.role <> 'staff' THEN
            RAISE EXCEPTION 'Permission denied';
        END IF;
    END IF;

    UPDATE public.users SET profile_photo_url = p_photo_url, updated_at = NOW()
    WHERE user_id = v_target.user_id;
    RETURN true;
END;
$$;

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
