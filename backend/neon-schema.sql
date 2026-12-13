-- YouTube Automate Module 2 schema
-- Applied to Neon project youtube-automate / database neondb.
-- Neon Managed Better Auth must be provisioned first; it provides auth.uid()
-- and the authenticated database role used by the Data API.

CREATE TABLE IF NOT EXISTS public.creator_profiles (
    user_id uuid PRIMARY KEY DEFAULT auth.uid()
        REFERENCES neon_auth."user"(id) ON DELETE CASCADE,
    display_name text NOT NULL DEFAULT '',
    channel_name text NOT NULL DEFAULT 'My YouTube Channel',
    channel_id text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.creator_settings (
    user_id uuid PRIMARY KEY DEFAULT auth.uid()
        REFERENCES neon_auth."user"(id) ON DELETE CASCADE,
    niche text NOT NULL DEFAULT 'Earn with Skills',
    language text NOT NULL DEFAULT 'English + Urdu'
        CHECK (language IN ('English', 'Urdu', 'Roman Urdu', 'English + Urdu')),
    shorts_per_day smallint NOT NULL DEFAULT 2
        CHECK (shorts_per_day BETWEEN 0 AND 10),
    long_per_day smallint NOT NULL DEFAULT 1
        CHECK (long_per_day BETWEEN 0 AND 5),
    short_duration_seconds smallint NOT NULL DEFAULT 45
        CHECK (short_duration_seconds BETWEEN 15 AND 180),
    long_duration_minutes smallint NOT NULL DEFAULT 8
        CHECK (long_duration_minutes BETWEEN 1 AND 60),
    preferred_publish_time time NOT NULL DEFAULT '18:00',
    require_review boolean NOT NULL DEFAULT true,
    updated_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.creator_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.creator_settings ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS creator_profiles_select_own ON public.creator_profiles;
CREATE POLICY creator_profiles_select_own ON public.creator_profiles
    FOR SELECT TO authenticated USING ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS creator_profiles_insert_own ON public.creator_profiles;
CREATE POLICY creator_profiles_insert_own ON public.creator_profiles
    FOR INSERT TO authenticated WITH CHECK ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS creator_profiles_update_own ON public.creator_profiles;
CREATE POLICY creator_profiles_update_own ON public.creator_profiles
    FOR UPDATE TO authenticated USING ((SELECT auth.uid()) = user_id)
    WITH CHECK ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS creator_profiles_delete_own ON public.creator_profiles;
CREATE POLICY creator_profiles_delete_own ON public.creator_profiles
    FOR DELETE TO authenticated USING ((SELECT auth.uid()) = user_id);

DROP POLICY IF EXISTS creator_settings_select_own ON public.creator_settings;
CREATE POLICY creator_settings_select_own ON public.creator_settings
    FOR SELECT TO authenticated USING ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS creator_settings_insert_own ON public.creator_settings;
CREATE POLICY creator_settings_insert_own ON public.creator_settings
    FOR INSERT TO authenticated WITH CHECK ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS creator_settings_update_own ON public.creator_settings;
CREATE POLICY creator_settings_update_own ON public.creator_settings
    FOR UPDATE TO authenticated USING ((SELECT auth.uid()) = user_id)
    WITH CHECK ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS creator_settings_delete_own ON public.creator_settings;
CREATE POLICY creator_settings_delete_own ON public.creator_settings
    FOR DELETE TO authenticated USING ((SELECT auth.uid()) = user_id);

GRANT USAGE ON SCHEMA public TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO authenticated;
