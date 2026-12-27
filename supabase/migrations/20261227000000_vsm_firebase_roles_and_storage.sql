-- This migration assumes public.profiles and public.voters already exist.
-- Firebase Auth must be configured as a Supabase Third-Party Auth provider first.
ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS firebase_uid text,
    ADD COLUMN IF NOT EXISTS role text NOT NULL DEFAULT 'worker';

CREATE UNIQUE INDEX IF NOT EXISTS profiles_firebase_uid_unique
    ON public.profiles (firebase_uid)
    WHERE firebase_uid IS NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'profiles_role_allowed'
          AND conrelid = 'public.profiles'::regclass
    ) THEN
        ALTER TABLE public.profiles
            ADD CONSTRAINT profiles_role_allowed CHECK (role IN ('admin', 'worker'));
    END IF;
END
$$;

CREATE OR REPLACE FUNCTION public.vsm_current_role()
RETURNS text
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT p.role
    FROM public.profiles AS p
    WHERE p.firebase_uid = (auth.jwt() ->> 'sub')
    LIMIT 1
$$;

REVOKE ALL ON FUNCTION public.vsm_current_role() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.vsm_current_role() TO authenticated;

ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.voters ENABLE ROW LEVEL SECURITY;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.profiles TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.voters TO authenticated;

DROP POLICY IF EXISTS profiles_read_self ON public.profiles;
CREATE POLICY profiles_read_self ON public.profiles
    FOR SELECT TO authenticated
    USING (firebase_uid = (auth.jwt() ->> 'sub'));

DROP POLICY IF EXISTS profiles_admin_read_all ON public.profiles;
CREATE POLICY profiles_admin_read_all ON public.profiles
    FOR SELECT TO authenticated
    USING (public.vsm_current_role() = 'admin');

DROP POLICY IF EXISTS profiles_admin_manage ON public.profiles;
CREATE POLICY profiles_admin_manage ON public.profiles
    FOR ALL TO authenticated
    USING (public.vsm_current_role() = 'admin')
    WITH CHECK (public.vsm_current_role() = 'admin');

DROP POLICY IF EXISTS voters_admin_manage ON public.voters;
CREATE POLICY voters_admin_manage ON public.voters
    FOR ALL TO authenticated
    USING (public.vsm_current_role() = 'admin')
    WITH CHECK (public.vsm_current_role() = 'admin');

DROP POLICY IF EXISTS voters_worker_read ON public.voters;
CREATE POLICY voters_worker_read ON public.voters
    FOR SELECT TO authenticated
    USING (public.vsm_current_role() IN ('admin', 'worker'));

DROP POLICY IF EXISTS voters_worker_insert ON public.voters;
CREATE POLICY voters_worker_insert ON public.voters
    FOR INSERT TO authenticated
    WITH CHECK (public.vsm_current_role() = 'worker');

DROP POLICY IF EXISTS voters_worker_update ON public.voters;
CREATE POLICY voters_worker_update ON public.voters
    FOR UPDATE TO authenticated
    USING (public.vsm_current_role() = 'worker')
    WITH CHECK (public.vsm_current_role() = 'worker');

UPDATE storage.buckets
SET public = false
WHERE id = 'vsm-pdfs';

DROP POLICY IF EXISTS vsm_pdfs_authenticated_read ON storage.objects;
CREATE POLICY vsm_pdfs_authenticated_read ON storage.objects
    FOR SELECT TO authenticated
    USING (
        bucket_id = 'vsm-pdfs'
        AND public.vsm_current_role() IN ('admin', 'worker')
    );

DROP POLICY IF EXISTS vsm_pdfs_admin_upload ON storage.objects;
CREATE POLICY vsm_pdfs_admin_upload ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'vsm-pdfs'
        AND public.vsm_current_role() = 'admin'
    );

DROP POLICY IF EXISTS vsm_pdfs_admin_update ON storage.objects;
CREATE POLICY vsm_pdfs_admin_update ON storage.objects
    FOR UPDATE TO authenticated
    USING (bucket_id = 'vsm-pdfs' AND public.vsm_current_role() = 'admin')
    WITH CHECK (bucket_id = 'vsm-pdfs' AND public.vsm_current_role() = 'admin');

DROP POLICY IF EXISTS vsm_pdfs_admin_delete ON storage.objects;
CREATE POLICY vsm_pdfs_admin_delete ON storage.objects
    FOR DELETE TO authenticated
    USING (
        bucket_id = 'vsm-pdfs'
        AND public.vsm_current_role() = 'admin'
    );
