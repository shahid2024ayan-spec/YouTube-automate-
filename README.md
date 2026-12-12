# YouTube Automate

Android-first YouTube workflow assistant. Module 1 is implemented and its debug APK has been built successfully by GitHub Actions.

## Current status
- [x] Module 1: Android app foundation and configurable creator settings — BUILD VERIFIED
- [ ] Module 2: Secure multi-user accounts and cloud database
- [ ] Module 3: Research, script, video and SEO workflow
- [ ] Module 4: YouTube OAuth, review and scheduling
- [ ] Module 5: JazzCash/Easypaisa integration and end-to-end testing

## Module 1 features
- Set channel niche/topic and content language.
- Configure daily Shorts and long-video counts.
- Configure Shorts seconds and long-video minutes.
- Configure preferred publishing time (24-hour format).
- Choose whether review is required before publishing.
- Settings persist locally on this Android device.
- No publishing or AI generation is claimed in this module.

## Build verification
- GitHub Actions workflow: **Build Android APK**
- Run: https://github.com/shahid2024ayan-spec/YouTube-automate-/actions/runs/49017143178
- Result: successful; Gradle `assembleDebug` completed and the APK artifact was uploaded.
- Package: `com.earnwithskills.youtubeautomate`

## Important security notes
- Never enter your Google password into this app. YouTube access will use Google's OAuth consent flow in a later module.
- No API keys or payment secrets belong in the Android app.
- JazzCash/Easypaisa live payments require merchant onboarding and a secure server-side integration. Payment is not active in Module 1.
- AI/video generation providers may impose usage limits or charges. There is no promise of unlimited free generation.

## Package
`com.earnwithskills.youtubeautomate`
