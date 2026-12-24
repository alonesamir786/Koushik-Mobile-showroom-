-- Mobile-friendly setup part 1 of 3. Run parts in order.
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
