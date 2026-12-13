-- Module 3: AI research and generated content library
-- Safe to run more than once in the existing youtube-automate / neondb database.

-- Ensure the base content table exists for clean installations too.
CREATE TABLE IF NOT EXISTS public.ai_content_jobs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL DEFAULT auth.uid() REFERENCES neon_auth."user"(id) ON DELETE CASCADE,
    content_type text NOT NULL CHECK (content_type IN ('short', 'long')),
    topic text NOT NULL,
    language text NOT NULL CHECK (language IN ('English', 'Urdu', 'Roman Urdu', 'English + Urdu')),
    target_duration_seconds integer NOT NULL CHECK (target_duration_seconds BETWEEN 15 AND 3600),
    status text NOT NULL DEFAULT 'draft',
    idea text NOT NULL DEFAULT '',
    script text NOT NULL DEFAULT '',
    title text NOT NULL DEFAULT '',
    description text NOT NULL DEFAULT '',
    tags jsonb NOT NULL DEFAULT '[]'::jsonb,
    thumbnail_prompt text NOT NULL DEFAULT '',
    provider text NOT NULL DEFAULT 'gemini',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.ai_research_runs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL DEFAULT auth.uid()
        REFERENCES neon_auth."user"(id) ON DELETE CASCADE,
    niche text NOT NULL,
    language text NOT NULL DEFAULT 'English + Urdu',
    source_items jsonb NOT NULL DEFAULT '[]'::jsonb,
    research_result jsonb NOT NULL DEFAULT '{}'::jsonb,
    provider text NOT NULL DEFAULT 'google-news-rss+gemini',
    created_at timestamptz NOT NULL DEFAULT now()
);

-- Module 2 already created ai_content_jobs in this database. Add Module 3
-- production fields without replacing or deleting any existing creator data.
ALTER TABLE public.ai_content_jobs
    ADD COLUMN IF NOT EXISTS hook text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS hashtags jsonb NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS outline jsonb NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS scenes jsonb NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS captions jsonb NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS research_sources jsonb NOT NULL DEFAULT '[]'::jsonb;

ALTER TABLE public.ai_research_runs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ai_content_jobs ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='ai_research_runs' AND policyname='ai_research_runs_select_own') THEN
    CREATE POLICY ai_research_runs_select_own ON public.ai_research_runs
      FOR SELECT TO authenticated USING ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='ai_research_runs' AND policyname='ai_research_runs_insert_own') THEN
    CREATE POLICY ai_research_runs_insert_own ON public.ai_research_runs
      FOR INSERT TO authenticated WITH CHECK ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='ai_content_jobs' AND policyname='ai_content_jobs_select_own') THEN
    CREATE POLICY ai_content_jobs_select_own ON public.ai_content_jobs
      FOR SELECT TO authenticated USING ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='ai_content_jobs' AND policyname='ai_content_jobs_insert_own') THEN
    CREATE POLICY ai_content_jobs_insert_own ON public.ai_content_jobs
      FOR INSERT TO authenticated WITH CHECK ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='ai_content_jobs' AND policyname='ai_content_jobs_update_own') THEN
    CREATE POLICY ai_content_jobs_update_own ON public.ai_content_jobs
      FOR UPDATE TO authenticated USING ((SELECT auth.uid()) = user_id)
      WITH CHECK ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='ai_content_jobs' AND policyname='ai_content_jobs_delete_own') THEN
    CREATE POLICY ai_content_jobs_delete_own ON public.ai_content_jobs
      FOR DELETE TO authenticated USING ((SELECT auth.uid()) = user_id);
  END IF;
END $$;

GRANT USAGE ON SCHEMA public TO authenticated;
GRANT SELECT, INSERT ON public.ai_research_runs TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.ai_content_jobs TO authenticated;
