-- Modules 3-5 extension. Additive and safe to re-run.
CREATE TABLE IF NOT EXISTS public.youtube_accounts (
  user_id uuid PRIMARY KEY REFERENCES neon_auth."user"(id) ON DELETE CASCADE,
  channel_id text NOT NULL,
  channel_title text NOT NULL DEFAULT '',
  refresh_token_ciphertext text NOT NULL,
  refresh_token_iv text NOT NULL,
  connected_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS public.payment_requests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL DEFAULT auth.uid() REFERENCES neon_auth."user"(id) ON DELETE CASCADE,
  plan_code text NOT NULL CHECK (plan_code IN ('starter','creator','studio')),
  amount_pkr integer NOT NULL CHECK (amount_pkr > 0),
  payment_method text NOT NULL CHECK (payment_method IN ('jazzcash','easypaisa')),
  transaction_reference text NOT NULL,
  status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','verified','rejected')),
  admin_note text NOT NULL DEFAULT '',
  created_at timestamptz NOT NULL DEFAULT now(),
  reviewed_at timestamptz
);
CREATE TABLE IF NOT EXISTS public.creator_subscriptions (
  user_id uuid PRIMARY KEY REFERENCES neon_auth."user"(id) ON DELETE CASCADE,
  plan_code text NOT NULL CHECK (plan_code IN ('starter','creator','studio')),
  status text NOT NULL DEFAULT 'inactive' CHECK (status IN ('inactive','active','expired','cancelled')),
  starts_at timestamptz,
  expires_at timestamptz,
  payment_request_id uuid REFERENCES public.payment_requests(id),
  updated_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.ai_content_jobs
  ADD COLUMN IF NOT EXISTS scheduled_at timestamptz,
  ADD COLUMN IF NOT EXISTS approved_at timestamptz,
  ADD COLUMN IF NOT EXISTS rendered_video_url text,
  ADD COLUMN IF NOT EXISTS youtube_video_id text,
  ADD COLUMN IF NOT EXISTS published_at timestamptz;
ALTER TABLE public.youtube_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payment_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.creator_subscriptions ENABLE ROW LEVEL SECURITY;
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='youtube_accounts' AND policyname='youtube_accounts_select_own') THEN
    CREATE POLICY youtube_accounts_select_own ON public.youtube_accounts FOR SELECT TO authenticated USING ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='youtube_accounts' AND policyname='youtube_accounts_insert_own') THEN
    CREATE POLICY youtube_accounts_insert_own ON public.youtube_accounts FOR INSERT TO authenticated WITH CHECK ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='youtube_accounts' AND policyname='youtube_accounts_update_own') THEN
    CREATE POLICY youtube_accounts_update_own ON public.youtube_accounts FOR UPDATE TO authenticated USING ((SELECT auth.uid()) = user_id) WITH CHECK ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='payment_requests' AND policyname='payment_requests_select_own') THEN
    CREATE POLICY payment_requests_select_own ON public.payment_requests FOR SELECT TO authenticated USING ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='payment_requests' AND policyname='payment_requests_insert_own') THEN
    CREATE POLICY payment_requests_insert_own ON public.payment_requests FOR INSERT TO authenticated WITH CHECK ((SELECT auth.uid()) = user_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename='creator_subscriptions' AND policyname='creator_subscriptions_select_own') THEN
    CREATE POLICY creator_subscriptions_select_own ON public.creator_subscriptions FOR SELECT TO authenticated USING ((SELECT auth.uid()) = user_id);
  END IF;
END $$;
GRANT USAGE ON SCHEMA public TO authenticated;
GRANT SELECT, INSERT, UPDATE ON public.youtube_accounts TO authenticated;
GRANT SELECT, INSERT ON public.payment_requests TO authenticated;
GRANT SELECT ON public.creator_subscriptions TO authenticated;
GRANT SELECT, UPDATE ON public.ai_content_jobs TO authenticated;
