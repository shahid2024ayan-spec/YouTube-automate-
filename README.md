# YouTube Automate

Android-first YouTube workflow assistant. Module 1 provides a native settings app with local persistence. Later modules will add secure accounts, AI-assisted content creation, YouTube OAuth/upload scheduling, payments, and analytics.

## Current status
- [x] Module 1: Android app foundation and configurable creator settings
- [ ] Module 2: Secure multi-user accounts and cloud database
- [ ] Module 3: Research, script, video and SEO workflow
- [ ] Module 4: YouTube OAuth, review and scheduling
- [ ] Module 5: JazzCash/Easypaisa integration and end-to-end testing

## Module 1 features
- Set channel/niche, language, content formats and daily limits.
- Configure Shorts and long-video durations.
- Configure preferred publishing time.
- Settings are stored locally on this Android device.
- Publishing is review-first; this module does not upload or publish videos.

## Build
Open this repository in Android Studio, or run the GitHub Actions workflow **Build Android APK**. The workflow builds a debug APK and publishes it as an artifact.

## Important security notes
- Never enter your Google password into this app. YouTube access will use Google's OAuth consent flow in a later module.
- No API keys or payment secrets belong in the Android app.
- JazzCash/Easypaisa live payments require merchant onboarding and a secure server-side integration. Payment is not active in Module 1.
- AI/video generation providers may impose usage limits or charges. There is no promise of unlimited free generation.

## Package
`com.earnwithskills.youtubeautomate`
