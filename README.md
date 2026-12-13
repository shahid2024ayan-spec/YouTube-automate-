# YouTube Automate

Android-first YouTube workflow assistant. Modules 1 and 2 are implemented; the Module 2 debug APK has passed the GitHub Actions build.

## Current status
- [x] Module 1: Android app foundation and configurable creator settings — BUILD VERIFIED
- [x] Module 2: Neon Managed Better Auth, encrypted Android session storage, per-user cloud profile/settings and PostgreSQL RLS — IMPLEMENTED + BUILD VERIFIED
- [ ] Module 3: Research, script, video and SEO workflow
- [ ] Module 4: YouTube OAuth, review and scheduling
- [ ] Module 5: JazzCash/Easypaisa integration and end-to-end testing

**Module 2 device check:** A real sign-up/sign-in and cloud round-trip still needs to be tested on a phone using a user's own email account. No test account has been created on the user's behalf.

## Module 1 features
- Set channel niche/topic and content language.
- Configure daily Shorts and long-video counts.
- Configure Shorts seconds and long-video minutes.
- Configure preferred publishing time (24-hour format).
- Choose whether review is required before publishing.
- Settings are cached locally on this Android device and synced to the signed-in account in Module 2.

## Module 2 features
- Email/password sign-up and sign-in using Neon Managed Better Auth.
- Session cookie and JWT are encrypted at rest with Android Keystore AES-GCM.
- Session restoration and sign-out.
- Creator profile and settings stored in Neon PostgreSQL through the Neon Data API.
- Each account is restricted to its own rows by PostgreSQL Row-Level Security (RLS).
- Database schema and policies are documented in `backend/neon-schema.sql`.

## Backend
- Neon project: `youtube-automate`
- PostgreSQL: 17
- Region: AWS Asia Pacific (Singapore)
- Database: `neondb`
- Auth: Neon Managed Better Auth (email/password)
- Data API: enabled for the `public` schema
- Application tables: `creator_profiles`, `creator_settings`
- RLS: enabled on both tables with separate SELECT/INSERT/UPDATE/DELETE owner policies.

The Auth and Data API base URLs are configured in the Android source. They are public service endpoints, not database credentials. No database password or server secret is embedded in the APK.

## Build verification
- GitHub Actions workflow: **Build Android APK**
- Module 1 run: https://github.com/shahid2024ayan-spec/YouTube-automate-/actions/runs/49017143178
- Module 2 run: https://github.com/shahid2024ayan-spec/YouTube-automate-/actions/runs/49060424170
- Module 2 result: successful; Gradle `assembleDebug` completed and the APK artifact was uploaded.
- Package: `com.earnwithskills.youtubeautomate`
- Version: `0.2.0`

## Important security notes
- Never enter your Google password into this app. YouTube access will use Google's OAuth consent flow in a later module.
- No API keys or payment secrets belong in the Android app.
- JazzCash/Easypaisa live payments require merchant onboarding and a secure server-side integration. Payment is not active yet.
- AI/video generation providers may impose usage limits or charges. There is no promise of unlimited free generation.
- The initial native auth client uses the Neon branch's localhost development origin allowance. Before public production release, replace it with a verified app/web origin and turn off localhost allowance.

## Package
`com.earnwithskills.youtubeautomate`
