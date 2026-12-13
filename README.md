# SynAI-Android
AI for everyone and everything

---

# SynAI – Android app (Kotlin + Jetpack Compose)

Bring-your-own-AI chat + agent app.
* **Any endpoint**: paste a URL + API key (OpenAI-compatible: OpenAI, Gemini, Groq, OpenRouter, DeepSeek, Ollama, LM Studio, vLLM… or Anthropic). "Fetch models" and "Test" buttons included.
* **On-device SLM**: import/download a MediaPipe `.task` model (Gemma family) and chat offline.
* **Agent mode**: model-agnostic tool loop (web_search, fetch_url, calculator, datetime, device_info, notes). Tool calls are visible to the user. No dangerous tools (no SMS/calls/contacts/files).
* **Ads**: AdMob adaptive banner + frequency-capped interstitial, with UMP consent (GDPR) built in. Debug builds always use Google's TEST ads.
* No backend, no server costs: keys are stored encrypted (Android Keystore) on the phone.

## 1. Open & run
1. Install Android Studio (latest stable). `File > Open` this folder; accept Gradle sync / SDK 36 prompts.
2. Run on an **arm64 phone** (needed for the on-device model; emulators on x86 can't load it). Chat with a cloud endpoint works anywhere.
3. If a dependency version is flagged as unavailable, let Studio bump it (Alt+Enter) – versions move fast.

> This project was generated without access to an Android SDK, so it has **not been compiled yet**. Expect to fix a few small compile errors on the first sync – paste them to Claude and they're quick fixes.

## 2. Make it yours (before the first upload)
| What | Where |
|---|---|
| Unique `applicationId` (can never change after publishing) | `app/build.gradle.kts` |
| Support email + privacy-policy URL | `res/values/strings.xml` |
| App name | `res/values/strings.xml` |
| Real AdMob IDs | `gradle.properties` (`ADMOB_*`) – used by **release** builds only |

AdMob: create an account at admob.google.com → add the app → create one *Banner* and one *Interstitial* unit → paste the 3 IDs. Never click your own live ads (account ban); debug builds are safe.

## 3. Publish on Google Play
1. Play Console developer account (one-time fee; identity verification).
2. `Build > Generate Signed App Bundle (AAB)` → keep the keystore + passwords safe forever (or enrol in Play App Signing).
3. Store listing assets are in `store/` (512 icon, 1024×500 feature graphic). Add ≥2 phone screenshots.
4. **Required forms**
   * **Privacy policy** (public URL). It must say: prompts are sent to the endpoint the user configures; API keys stay on-device; AdMob collects advertising ID/device data.
   * **Data safety**: declare "Device or other IDs" + "App interactions/diagnostics" collected by AdMob; user content (chat text) is sent to user-chosen third-party servers.
   * **Ads declaration**: "Yes, contains ads". **Target audience**: 18+ (avoid the Families programme).
   * **Content rating questionnaire**; mention generative AI.
   * **Generative-AI policy**: the app already has an in-app *Report response* (flag icon) – keep it and monitor that email address.
5. New personal developer accounts normally must run a **closed test** with a minimum number of testers for ~14 days before requesting production access – check the current numbers in Play Console.
6. Target API 36 is already set (required for new apps since 31 Aug 2026). Native libraries must be 16 KB-page-size aligned; if Play Console warns about MediaPipe, update `tasks-genai` to the newest version.

## 4. Earning more
* Banner + interstitial are in `ads/Ads.kt` (every 4th reply, ≥3 min apart). Tune `EVERY_N_REPLIES` / `MIN_GAP_MS`.
* Next steps: rewarded ads ("watch to unlock 20 agent runs"), and a paid "Remove ads" via Play Billing.
* Keep ads away from the Send button and never show them mid-typing (Play policy on accidental clicks).

## 5. Safety notes
* Agent output from web pages is untrusted; `fetch_url` blocks private/LAN addresses. Don't add tools that send messages, delete data, or spend money without a confirmation dialog.
* `usesCleartextTraffic` is on so users can reach `http://` LAN servers like Ollama.

## Project map
```
app/src/main/java/com/samartha/synai/
  MainActivity.kt        entry, consent + ads init
  data/                  models, encrypted key store, chat persistence
  llm/LlmClient.kt       OpenAI-compatible + Anthropic streaming, model listing
  llm/OnDevice.kt        MediaPipe on-device engine + model import/download
  agent/Agent.kt         tool protocol + tools
  ads/Ads.kt             UMP consent, banner, interstitial
  ui/                    Compose screens (chat, settings, connections, onboarding)
```

## Getting an APK
* **Android Studio:** open the folder, let Gradle sync, then `Build > Build Bundle(s) / APK(s) > Build APK(s)`. File: `app/build/outputs/apk/debug/app-debug.apk`. Or plug in your phone (USB debugging on) and press Run.
* **No install – GitHub Actions:** push this folder to a GitHub repo, open the *Actions* tab, run **Build APK**, and download the `SynAI-debug-apk` artifact. If the build fails, the log shows the compile errors.
* **Play Store** needs a signed **AAB** (`Build > Generate Signed App Bundle`), not a debug APK.
