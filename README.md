# YouTube Automate

Android-first YouTube workflow assistant. Modules 1 and 2 are implemented and build-verified. Module 3 AI Agent implementation is in progress on the `module-3-ai-agent` branch.

## Five-module roadmap
- [x] Module 1: Android foundation and creator settings — BUILD VERIFIED
- [x] Module 2: Neon authentication, encrypted sessions, private profile/settings — IMPLEMENTED + BUILD VERIFIED
- [ ] Module 3: AI Agent — topic research, bilingual script, video storyboard, captions and SEO — IMPLEMENTATION BRANCH
- [ ] Module 4: YouTube OAuth, approval workflow, scheduling and uploads
- [ ] Module 5: payments, end-to-end testing and final APK release

## Module 3 implementation
- Android AI Content Studio opened from the signed-in dashboard.
- Authenticated `POST /api/research`: Google News RSS headlines + Gemini analysis, with source links and explicit evergreen-hypothesis fallback.
- Authenticated `POST /api/generate`: bilingual scripts, hook, title, description, tags, hashtags, thumbnail prompt, timed scenes, stock search terms, captions, voiceover and editing notes.
- Authenticated `GET /api/jobs`: private creator library.
- Gemini API key remains server-side in Vercel environment variables.
- Neon Row Level Security isolates each creator's research and generated content.
- All generated content is stored as a draft; Module 3 does not upload or publish.
- Actual cloud MP4 rendering is a separate render-worker integration and is not represented as complete by the storyboard generator.

### Module 3 files
- `ai-backend/api/_lib.ts` — Neon JWT verification, Gemini helper, RSS parser and database helper.
- `ai-backend/api/research.ts` — niche research.
- `ai-backend/api/generate.ts` — script, video plan and SEO generation.
- `ai-backend/api/jobs.ts` — private content library.
- `backend/module-3-ai-schema.sql` — research and content tables with RLS.
- `app/src/main/java/com/earnwithskills/youtubeautomate/AiStudioActivity.kt` — Android AI Studio.

### Module 3 cloud setup status
- Vercel project created: `youtube-automate-ai-backend`.
- API deployed and responding at https://youtube-automate-ai-backend.vercel.app (unauthenticated requests correctly return HTTP 401).
- `NEON_JWKS_URL` and `NEON_DATA_API_URL` are configured in Vercel.
- `backend/module-3-ai-schema.sql` has been applied to the existing Neon `neondb` database; private research table and additional production fields are ready.
- Android AI Studio defaults to the verified backend URL.
- Still required before AI generation can run: add `GEMINI_API_KEY` as a Sensitive environment variable in Vercel, then redeploy. Do not put this key in GitHub, Android, or chat.
- Phone-level sign-in, research, generation and saved-library testing still pending.

Google News RSS is a lightweight no-key source, not a search-volume or viral-score API. Gemini free-tier availability and quotas depend on Google's account/model limits. Video production plans are generated in this module; actual cloud MP4 rendering and YouTube publishing remain future work.

## Module 1 features
- Channel niche/topic and content language.
- Daily Shorts and long-video quantities.
- Shorts and long-video target duration.
- Preferred publishing time.
- Review-before-publishing preference.

## Module 2 features
- Email/password sign-up and sign-in through Neon Managed Better Auth.
- Android Keystore AES-GCM encrypted session storage.
- Session restoration and sign-out.
- Creator profile/settings stored in Neon PostgreSQL via Data API.
- Owner-only PostgreSQL Row-Level Security.

## Backend
- Neon project: `youtube-automate`
- Database: `neondb`
- Auth: Neon Managed Better Auth
- Data API: enabled for `public` schema

## Build verification
- GitHub Actions workflow: **Build Android APK**
- Module 1 run: https://github.com/shahid2024ayan-spec/YouTube-automate-/actions/runs/49017143178
- Module 2 run: https://github.com/shahid2024ayan-spec/YouTube-automate-/actions/runs/49060424170
- Package: `com.earnwithskills.youtubeautomate`

## Security
- Never put AI or YouTube API keys in the Android APK or GitHub source.
- Never enter a Google password into this app; YouTube uses Google OAuth in Module 4.
- Real payment processing requires merchant onboarding and secure server integration.
- Before public production release, replace the current localhost auth callback allowance with a verified app/web origin.
