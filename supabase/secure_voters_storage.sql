-- Additive, idempotent Firebase-role RLS for the existing public.voters table.
-- This file intentionally does not drop or replace existing policies or data.
-- Configure Firebase as a Supabase Third-Party Auth provider before applying it.

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM storage.buckets
        WHERE id IN ('vsm-app-pdf-imports', 'vsm-app-voter-backups')
          AND public
    ) THEN
        RAISE EXCEPTION 'An app bucket already exists as public; review its contents and make it private before applying VSM-App policies.';
    END IF;
END
$$;

ALTER TABLE public.voters ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'voters'
          AND policyname = 'vsm_voters_read_guard'
    ) THEN
        CREATE POLICY vsm_voters_read_guard ON public.voters
            AS RESTRICTIVE FOR SELECT TO public
            USING (coalesce(auth.jwt() ->> 'vsm_role', '') IN ('admin', 'user'));
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'voters'
          AND policyname = 'vsm_voters_insert_guard'
    ) THEN
        CREATE POLICY vsm_voters_insert_guard ON public.voters
            AS RESTRICTIVE FOR INSERT TO public
            WITH CHECK (coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin');
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'voters'
          AND policyname = 'vsm_voters_update_guard'
    ) THEN
        CREATE POLICY vsm_voters_update_guard ON public.voters
            AS RESTRICTIVE FOR UPDATE TO public
            USING (coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin')
            WITH CHECK (coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin');
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'voters'
          AND policyname = 'vsm_voters_delete_guard'
    ) THEN
        CREATE POLICY vsm_voters_delete_guard ON public.voters
            AS RESTRICTIVE FOR DELETE TO public
            USING (coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin');
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'voters'
          AND policyname = 'vsm_voters_select'
    ) THEN
        CREATE POLICY vsm_voters_select ON public.voters
            FOR SELECT TO authenticated
            USING (coalesce(auth.jwt() ->> 'vsm_role', '') IN ('admin', 'user'));
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'voters'
          AND policyname = 'vsm_voters_insert'
    ) THEN
        CREATE POLICY vsm_voters_insert ON public.voters
            FOR INSERT TO authenticated
            WITH CHECK (coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin');
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'voters'
          AND policyname = 'vsm_voters_update'
    ) THEN
        CREATE POLICY vsm_voters_update ON public.voters
            FOR UPDATE TO authenticated
            USING (coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin')
            WITH CHECK (coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin');
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'voters'
          AND policyname = 'vsm_voters_delete'
    ) THEN
        CREATE POLICY vsm_voters_delete ON public.voters
            FOR DELETE TO authenticated
            USING (coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin');
    END IF;
END
$$;

-- New, private app-owned buckets avoid changing existing bucket settings/data.
INSERT INTO storage.buckets (id, name, public)
VALUES ('vsm-app-pdf-imports', 'vsm-app-pdf-imports', false),
       ('vsm-app-voter-backups', 'vsm-app-voter-backups', false)
ON CONFLICT (id) DO NOTHING;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'storage' AND tablename = 'objects'
          AND policyname = 'vsm_storage_admin_guard'
    ) THEN
        CREATE POLICY vsm_storage_admin_guard ON storage.objects
            AS RESTRICTIVE FOR ALL TO public
            USING (
                bucket_id NOT IN ('vsm-app-pdf-imports', 'vsm-app-voter-backups')
                OR (
                    coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin'
                    AND (storage.foldername(name))[1] = auth.jwt() ->> 'sub'
                )
            )
            WITH CHECK (
                bucket_id NOT IN ('vsm-app-pdf-imports', 'vsm-app-voter-backups')
                OR (
                    coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin'
                    AND (storage.foldername(name))[1] = auth.jwt() ->> 'sub'
                )
            );
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'storage' AND tablename = 'objects'
          AND policyname = 'vsm_storage_admin_access'
    ) THEN
        CREATE POLICY vsm_storage_admin_access ON storage.objects
            FOR ALL TO authenticated
            USING (
                bucket_id IN ('vsm-app-pdf-imports', 'vsm-app-voter-backups')
                AND coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin'
                AND (storage.foldername(name))[1] = auth.jwt() ->> 'sub'
            )
            WITH CHECK (
                bucket_id IN ('vsm-app-pdf-imports', 'vsm-app-voter-backups')
                AND coalesce(auth.jwt() ->> 'vsm_role', '') = 'admin'
                AND (storage.foldername(name))[1] = auth.jwt() ->> 'sub'
            );
    END IF;
END
$$;
