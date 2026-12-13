-- Module 3: AI research and generated content library
-- Run this SQL once in the existing youtube-automate / neondb database.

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

CREATE TABLE IF NOT EXISTS public.ai_content_jobs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL DEFAULT auth.uid()
        REFERENCES neon_auth."user"(id) ON DELETE CASCADE,
    content_type text NOT NULL CHECK (content_type IN ('short', 'long')),
    topic text NOT NULL,
    language text NOT NULL CHECK (language IN ('English', 'Urdu', 'Roman Urdu', 'English + Urdu')),
    target_duration_seconds integer NOT NULL CHECK (target_duration_seconds BETWEEN 15 AND 3600),
    status text NOT NULL DEFAULT 'draft' CHECK (status IN ('draft', 'ready', 'rendering', 'rendered', 'approved', 'rejected', 'uploaded', 'failed')),
    idea text NOT NULL DEFAULT '',
    hook text NOT NULL DEFAULT '',
    title text NOT NULL DEFAULT '',
    script text NOT NULL DEFAULT '',
    description text NOT NULL DEFAULT '',
    tags text[] NOT NULL DEFAULT '{}',
    hashtags text[] NOT NULL DEFAULT '{}',
    thumbnail_prompt text NOT NULL DEFAULT '',
    outline jsonb NOT NULL DEFAULT '[]'::jsonb,
    scenes jsonb NOT NULL DEFAULT '[]'::jsonb,
    captions jsonb NOT NULL DEFAULT '[]'::jsonb,
    research_sources jsonb NOT NULL DEFAULT '[]'::jsonb,
    provider text NOT NULL DEFAULT 'gemini',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.ai_research_runs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ai_content_jobs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS ai_research_runs_select_own ON public.ai_research_runs;
CREATE POLICY ai_research_runs_select_own ON public.ai_research_runs
  FOR SELECT TO authenticated USING ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS ai_research_runs_insert_own ON public.ai_research_runs;
CREATE POLICY ai_research_runs_insert_own ON public.ai_research_runs
  FOR INSERT TO authenticated WITH CHECK ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS ai_content_jobs_select_own ON public.ai_content_jobs;
CREATE POLICY ai_content_jobs_select_own ON public.ai_content_jobs
  FOR SELECT TO authenticated USING ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS ai_content_jobs_insert_own ON public.ai_content_jobs;
CREATE POLICY ai_content_jobs_insert_own ON public.ai_content_jobs
  FOR INSERT TO authenticated WITH CHECK ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS ai_content_jobs_update_own ON public.ai_content_jobs;
CREATE POLICY ai_content_jobs_update_own ON public.ai_content_jobs
  FOR UPDATE TO authenticated USING ((SELECT auth.uid()) = user_id)
  WITH CHECK ((SELECT auth.uid()) = user_id);
DROP POLICY IF EXISTS ai_content_jobs_delete_own ON public.ai_content_jobs;
CREATE POLICY ai_content_jobs_delete_own ON public.ai_content_jobs
  FOR DELETE TO authenticated USING ((SELECT auth.uid()) = user_id);

GRANT USAGE ON SCHEMA public TO authenticated;
GRANT SELECT, INSERT ON public.ai_research_runs TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.ai_content_jobs TO authenticated;
