# AEDFinder Android — PROJECT.md

Living plan and progress reference for the Android client. Keep this file current:
every change appends a progress-log row and updates milestones/open items.

## Overview

Native Android client for **AEDFinder** — an AED (automated external defibrillator)
locator and emergency-alert app for Universiti Utara Malaysia (UUM). A bystander can
find the nearest AED, call 999, or send a SOS alert to the campus hospital.

- Repository: `BlackButcher04/AEDFinder-App` (branch `master`)
- Package / applicationId: `my.uum.aedfinder`
- Smallest supported device: API 24 (Android 7.0)

## Source documents

| Document | Location |
|---|---|
| UX/UI design (Figma, AEDFinder Mobile — UX/UI v1) | fileKey `BdyMEgpaR1xfdNhfYXtl9i` |
| Release build guide (PDF) | `docs/AEDFinder-Android-Studio-Release-Build-Guide.pdf` |
| Terms & privacy (shipped asset, source copy) | `app/src/main/assets/terms_and_privacy.md`, PHP repo `docs/TERMS_AND_PRIVACY.md` |
| Project README (tokens, deviations, endpoints) | `README.md` |
| Server repo | `C:\laragon\www\aedfinder` — `BlackButcher04/AED-Finder` |

## Stack and environment

- **Java + XML** (user requirement), minSdk 24, compileSdk 37, targetSdk 34, Java 17 source/target on JDK 21.
- AGP **9.5.3**, Gradle **9.6.0**, Material **1.14.0**, AppCompat **1.8.0**. No Play Services, no map SDK.
- Networking: `HttpURLConnection` + `org.json` on a background `ExecutorService`, results posted to `Handler(Looper.getMainLooper())`.
- **Single-activity shell** (`MainActivity`) with five fragments: Home, Find AED, Emergency, Alerts, Profile.
- Build machine is offline: `aapt2FromMavenOverride` (SDK build-tools 36.0.0), `android.builtInKotlin=false`, Kotlin stdlib forced to 2.2.10, R8 disabled (`optimization { enable = false }`), lint release checks off.
- **Signing**: `keystore.properties` + `keystore/aedfinder-release.jks`, both gitignored. Losing the keystore means the app can never be updated under the same identity.

## Architecture and data

| Area | Key files |
|---|---|
| Shell | `MainActivity`, `OnboardingActivity`, `LoginActivity`, `RegisterActivity`, `TermsActivity` |
| Emergency | `EmergencyFragment`, `AlertSentActivity`, `CprGuideActivity`, `net/ApiClient` |
| Find AED | `FindAedFragment`, `AedDetailActivity`, `ui/TileMapView`, `ui/AedAdapter` |
| Alerts | `AlertsFragment`, `ui/AlertAdapter`, `model/AlertRow` |
| Profile | `ProfileFragment`, `ProfileEditActivity`, `model/Profile` |
| Location | `location/FixProvider`, `location/ManualZone` (GPS via `LocationManager`, manual zone fallback) |
| Session / config | `prefs/Session`, `model/AppConfig`, `util/Servers` |
| Terms | `terms/Terms`, `assets/terms_and_privacy.md` |

API surface used: `GET /api/bootstrap`, `POST /api/auth/{register,login,logout}`,
`GET /api/aed/{nearest,search}`, `GET/POST /api/alerts`, `GET /api/alerts/{id}`,
`GET /api/profile`, `POST /api/profile` (server also accepts `PATCH`; POST is used
because `HttpURLConnection` rejects PATCH off Android).

Default server origin: `https://app.aedfinder.my` (`res/values/strings.xml`,
`default_base_url`). Per-device override lives in Profile → Server; a saved override
wins over the default.

## Milestones

| Version | Tag | What shipped |
|---|---|---|
| 1.0 | — | Initial five-tab client, terms gate, manual/add flow |
| 1.1 | — | Onboarding, auth, AED detail, CPR guide, required states, operator address |
| 1.2 | — | Real tile map (custom `TileMapView`, no SDK), versionCode 3 |
| 1.3 | — | Alerts list (`GET /api/alerts`), profile placeholder filled later, movable map |
| 1.4 | `v1.4.0` | Profile read/write, emergency info |
| 1.5 | `v1.5.0` | Launcher icon, adaptive-icon fixes, GitHub release |
| 1.6 | `v1.6.0` | Production default origin `https://app.aedfinder.my`, Studio build guide PDF |

Tag rule: **one annotated tag per commit**, `vMAJOR.MINOR.PATCH`; a pre-push hook
(`.githooks/pre-push`) refuses any push whose HEAD has no tag. Never move or delete
a tag; fix a mistake with a new commit and a new tag.

## Release process

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts:34-35`.
2. `.\gradlew.bat :app:assembleRelease --offline` (auto-signed from `keystore.properties`).
3. Verify with `apksigner verify` + `aapt2 dump badging`; copy to
   `dist/AEDFinder-<ver>-release.apk` (`dist/` is gitignored).
4. Commit → annotated tag → `git push origin master --follow-tags` → GitHub Release
   with the APK attached (`gh release create …`).

## Progress log

| Date | Change | Files | Verification | Notes |
|---|---|---|---|---|
| 2026-12-06 | Launcher icon | manifest, mipmaps, `ic_launcher_background.xml`, anydpi-v26 XMLs | built, installed, launcher screenshot | background matched to artwork red `#F42526`; monochrome removed |
| 2026-12-06 | v1.4 profile + v1.3 alerts/map committed earlier | — | 8 unit tests, on-device flows | see git log `de38e2b`, `52bf020`, `b2fe7e4` |
| 2026-12-22 | v1.6 release prep | `strings.xml` (`default_base_url`), `build.gradle.kts`, `libs.versions.toml`, `AndroidManifest.xml`, `PROJECT.md`, `docs/…Guide.pdf` | `assembleRelease` exit 0, unit tests pass, `apksigner` exit 0, badging `versionCode='7' versionName='1.6'`, resource dump shows `https://app.aedfinder.my` | removed dead `.MainActivity2` manifest entry and unused deps (`activity-ktx`, `constraintlayout`); rebuilt APK SHA-256 `04C765FF…78E0`; tag `v1.6.0`, GitHub release |

## Decisions

- **No map SDK**: offline Gradle cache has none (osmdroid/MapLibre/Mapbox); `TileMapView` draws tiles from server `map.tile_url` with Esri attribution, drag + pinch + double-tap.
- **Server-side query ownership**: alert lists are scoped by token; guests' SOS carry `reporter_user_id = NULL` and can never appear in Alerts.
- **Profile uses POST** to save because `HttpURLConnection` rejects PATCH outside Android; server accepts both.
- **App icon is red** (#F42526) while UI brand is navy/blue — deliberate urgency cue, noted deviation from the design tokens.
- **Optimization disabled** (R8 not in offline cache) — release APK is unshrunk, for demo/coursework use.
- **Terms consent is device-local** (`aedfinder_terms` preferences); server-side recording is not implemented.

## Open issues and next steps

- [ ] Consent recorded server-side (`PUBLIC_USER.terms_version`, `terms_accepted_at`, audit row) — policy gap
- [ ] R8-shrunk release build — needs a machine with network
- [ ] Dark theme and landscape-specific layouts
- [ ] Guest dispatch polling (server change required)
- [ ] Replace manual server address with permanent hosted URL — done in 1.6 default, override still available
- [ ] Clean test data (`ALT-2026-0007/0008/0009`, local ids 9–16)
- [ ] Debian server must be deployed at v1.0.2+ for Alerts/Profile routes
