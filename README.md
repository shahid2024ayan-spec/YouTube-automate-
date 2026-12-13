# YouTube Automate

Android-first YouTube workflow assistant. Modules 1 and 2 are implemented and build-verified. Module 3 AI Agent implementation is in progress on the `module-3-ai-agent` branch.

## Five-module roadmap
- [x] Module 1: Android foundation and creator settings — BUILD VERIFIED
- [x] Module 2: Neon authentication, encrypted sessions, private profile/settings — IMPLEMENTED + BUILD VERIFIED
- [ ] Module 3: AI Agent — research, bilingual scripts, captions and SEO implemented; real MP4 cloud renderer and authenticated Gemini phone test remain
- [ ] Module 4: YouTube OAuth flow, channel status, draft approval and schedule endpoints/screens implemented; OAuth credentials, MP4 renderer and scheduled upload worker remain
- [ ] Module 5: PKR plan catalogue and manual JazzCash/Easypaisa payment-request foundation implemented; merchant verification, admin review flow, end-to-end tests and final APK remain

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

## Modules 4–5 implementation branch

Branch: `modules-3-4-5-completion`

### Module 4
- Android YouTube connection and approval screen: `YouTubeConnectActivity.kt`.
- OAuth authorize endpoint: `POST /api/youtube-authorize`.
- OAuth callback deep link: `GET /api/youtube-callback` → `youtubeautomate://oauth`.
- Secure token exchange and encrypted refresh-token storage: `POST /api/youtube-complete`.
- Channel status: `GET /api/youtube-status`.
- Explicit draft approval: `POST /api/youtube-approve`.
- Schedule approved drafts: `POST /api/youtube-schedule`.
- No upload or public publishing happens merely by connecting the channel. Actual MP4 rendering and scheduled publishing worker are not yet implemented.

### Module 5
- Plan catalogue: `GET /api/billing-plans`.
- Payment request: `POST /api/billing-request` for JazzCash/Easypaisa transaction references.
- Private billing status: `GET /api/billing-status`.
- This is a manual payment-review foundation, not a live payment gateway. A plan is not activated from a user-submitted reference alone. Merchant account details, payment verification/admin tooling and activation workflow remain prerequisites.

### Required Vercel environment variables
Existing:
- `NEON_JWKS_URL`
- `NEON_DATA_API_URL`

Still required:
- `GEMINI_API_KEY` — AI research and content generation.
- `YOUTUBE_CLIENT_ID`
- `YOUTUBE_CLIENT_SECRET`
- `YOUTUBE_REDIRECT_URI` — must exactly match Google Cloud OAuth client redirect URI, e.g. `https://youtube-automate-ai-backend.vercel.app/api/youtube-callback`.
- `OAUTH_STATE_SECRET` — long random secret (32+ bytes).
- `YOUTUBE_TOKEN_ENCRYPTION_KEY` — base64-encoded random 32-byte key for refresh-token encryption.

Do not put secrets in GitHub source, Android code or chat. Set them in Vercel project Settings → Environment Variables, then redeploy the backend.

Google Cloud setup: enable YouTube Data API v3, configure the OAuth consent screen, and create a Web application OAuth client. Add the callback URL above to Authorized redirect URIs. If the app is in Testing mode, add the Google account as a test user.

The Android app's custom callback scheme is `youtubeautomate://oauth`; it is registered in AndroidManifest.xml.

### Important remaining work
- Cloud MP4 rendering worker and durable video storage.
- YouTube upload/publish worker, schedule runner and retry/idempotency handling.
- Admin-side payment verification and subscription activation.
- Final authenticated device tests, integration tests, production build and release.
