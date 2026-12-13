# YouTube AI Agent: setup (Roman Urdu)

Agent phone par chalta hai: research → niche + script → awaaz → video → aap ki approval → upload.

## Plugins (app/src/main/java/com/earnwithskills/youtubeautomate/plugins)

| Kaam | Plugin | Free service |
|---|---|---|
| Research | YouTubeResearch | YouTube Data API |
| Niche + script | GeminiScript | Gemini free tier (1 call per video) |
| Awaaz | PhoneVoice | Phone ka Text-to-Speech |
| Photos | PexelsVisuals | Pexels |
| Video | Media3Video | Phone par render |
| Upload | YouTubeUpload | YouTube Data API |

Naya plugin: `Plugins.kt` ka interface implement karein aur `agent/Agent.kt` mein wo class use karein.

## 1. APK
GitHub repo > Actions > "Build Android APK" > latest green run > Artifacts > download > zip kholein > APK install karein.
Purani APK pehle uninstall karein (signing key alag ho sakti hai).

## 2. Free keys (card na lagayein, billing on na karein)
- Gemini: https://aistudio.google.com/apikey
- Pexels: https://www.pexels.com/api/

Dono app mein paste karke "Save keys". Sirf Gemini key se bhi video ban jati hai.

## 3. YouTube connect (research + upload)
1. GitHub repo > Settings > Secrets and variables > Actions > New secret. Name `KEYSTORE_BASE64`, value: di gayi keystore text file ka poora content. Phir Actions mein latest run kholein aur "Re-run all jobs" dabayein.
2. https://console.cloud.google.com > New project > "YouTube Data API v3" enable karein.
3. OAuth consent screen: External, Testing mode, apna Gmail "Test users" mein add karein.
4. Credentials > Create OAuth client ID > **Android**:
   - Package: `com.earnwithskills.youtubeautomate`
   - SHA-1: keystore ke saath diya gaya fingerprint
5. App mein "Connect YouTube channel" dabayein aur channel chunein.

## Limits
- Free limits Google badal sakta hai. Limit aane par app ruk kar dobara try karti hai.
- Video banate waqt app khuli rakhein. Roz khud-ba-khud chalne wala schedule abhi nahi hai.
- Videos photo slideshow + awaaz + captions hain. Monetization ke liye script mein apni raaye zaroor shamil karein.
- `ai-backend/` OpenAI (paid) use karta hai; agent usay use nahi karta.
