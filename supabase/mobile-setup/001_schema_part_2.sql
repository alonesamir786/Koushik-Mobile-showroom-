-- Mobile-friendly setup part 2 of 3. Run parts in order.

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
