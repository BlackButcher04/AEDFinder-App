# AEDFinder — Android client

Native Android client for the AEDFinder API: a bystander presses SOS, the
phone reports its location, and the server answers with the nearest
defibrillator and an alert reference the hospital can see.

- **Java + XML layouts** (no Compose), `minSdk 24`, `targetSdk 34`, `compileSdk 37`
- **No Google Play Services.** Location comes from `android.location.LocationManager`
- **No networking library.** `HttpURLConnection`; the only JSON parser is `org.json`
- Server contract: `docs/ANDROID_HANDOFF.md` and `BUILD_PLAN.md` §6 in the
  **AED-Finder** repository (the PHP/portal repo). This repo is the client only.

## Screens

The UI follows the Figma file *AEDFinder Mobile — UX/UI v1*
(`BdyMEgpaR1xfdNhfYXtl9i`): a five-tab shell ("02 · Screens") and the token
set on "00 · Foundations".

| Screen | Class | State |
|---|---|---|
| Welcome | `OnboardingActivity` | Built — entry point, real "N available" count, skips itself for returning users |
| Log in | `LoginActivity` | Built — `POST /api/auth/login`, token stored |
| Register | `RegisterActivity` | Built — `POST /api/auth/register` (emergency contact included, blood type not accepted by the API yet) |
| Home | `HomeFragment` | Built — greeting, SOS block, search entry, nearest AED card, guide row |
| Find AED | `FindAedFragment` | Built — search, filters, AED cards, location-off banner (M-15a) |
| Emergency | `EmergencyFragment` | Built — type, GPS or zone, reporter, notes, confirm dialog, bounded retry, queued state (M-15b) |
| AED detail | `AedDetailActivity` | Built — status, details, how to find it, Maps and 999 |
| CPR & AED guide | `CprGuideActivity` | Built — static guidance from the design |
| Emergency alert sent | `AlertSentActivity` | Built — reference, nearest AED, progress, no-AED state (M-15c) |
| Alerts | `AlertsFragment` | Built — the signed-in reporter's own alerts from `GET /api/alerts`, newest first; tapping a row opens the alert screen |
| Profile | `ProfileFragment` | Placeholder body; sign-in and the server address live here |

`MainActivity` hosts the tabs with a `BottomNavigationView` styled from the
design (84dp bar, 26dp top radius, 11sp labels, 22dp icons).

### Design tokens

Colour, type, spacing and radii come straight from Foundations:
`brand/navy #17365D`, `primary/600 #2563EB`, `danger/600 #DC2626`,
`success/700 #047857`, `caution/700 #C2410C`, `ink/900…#94A3B8`,
`line/200 #E2E8F0`, `surface/50 #F8FAFC`; Inter scale 28/24/20/16/14/12/11;
spacing 4/8/12/16/20/24/32/40; radii 12 (control) / 24 (card) / 26 (sheet).
Status badges carry a distinct hue per state **and** the word, because
Foundations explicitly fixes the earlier prototype where PENDING and IN_USE
shared one amber.

One honest deviation, recorded in a code comment: **Inter is not bundled** (no
font asset ships and this machine is offline), so the platform sans-serif is
used at the same sizes and weights.

The map is real: `TileMapView` draws raster tiles from the server's
`map.tile_url` — the same Esri template the portal's Leaflet map uses — with
the required attribution rendered beneath it. No map SDK and no Play Services,
because none of osmdroid/MapLibre/Mapbox is in this machine's offline Gradle
cache. When tiles cannot be fetched it says so and leaves the distance list
authoritative; a map is enrichment, never the thing an emergency depends on.

Screenshots: `docs/screenshots/v2/` (redesign) and `docs/screenshots/`
(previous build), captured on the API 37 emulator against the live dev server.

## Running it

### 1. Start the API (server repo, not this one)

```powershell
cd C:\laragon\www\aedfinder
php -S 127.0.0.1:8080 -t public tools\dev-router.php
```

The app defaults to `http://10.0.2.2:8080`, which is the emulator's alias for
that loopback listener. Tap **Server: …** on the Home screen to point it
elsewhere (Tailscale address, tunnel hostname, a named tunnel). The value is
remembered in `SharedPreferences`.

Only the **origin** matters. Pasting a portal link
(`https://host/portal/login`) is normalised to `https://host`, because the
portal answers `/portal/login/api/alerts` with its HTML login page and **HTTP
200** — a "successful" response that is not JSON. Without normalisation that
mistake surfaces as a parse error instead of a wrong address, which is how it
was found.

### 2. Android Studio

1. **File → Open** → this folder (`E:\AlertSystem\AEDFinder`).
2. **Turn Offline mode on** in the Gradle tool window *before the first sync*.
   This machine has no route to `dl.google.com`/Maven Central; every artifact is
   already in `~/.gradle/caches`, but a sync that tries the network will hang and
   then fail confusingly.
3. Gradle JDK: the default (`jbr-25`) builds this project. If sync complains
   about the JVM, point it at `C:\Program Files\Java\jdk-21.0.13.0.3`.
4. Run the `app` configuration on the `Pixel_10` AVD.

### 3. Command line

```powershell
.\gradlew.bat :app:assembleDebug --offline
.\gradlew.bat :app:testDebugUnitTest --offline
```

## Build environment: four machine-specific workarounds

This workstation is offline and has an unusual toolchain; all four fixes are
commented in place. **On a machine with network access, delete them** and let
Gradle do the normal thing.

| Where | What | Why |
|---|---|---|
| `gradle.properties` | `android.aapt2FromMavenOverride=…build-tools\36.0.0\aapt2.exe` | AGP downloads its resource compiler as `com.android.tools.build:aapt2`; that artifact is not cached, so resource linking otherwise fails |
| `gradle.properties` | `android.builtInKotlin=false` | AGP 9 applies the Kotlin Gradle plugin to this pure-Java module by default, which resolves `kotlin-build-tools-impl` — not cached. Deprecated in AGP 9, removed in 10; revisit when upgrading |
| `app/build.gradle.kts` | `resolutionStrategy.force(kotlin-stdlib 2.2.10)` | appcompat 1.8.0 asks for stdlib 2.1.20; the cache has 2.2.10. Stdlib is backward compatible and this module has no Kotlin code |
| `gradle/libs.versions.toml` | Espresso 3.7.0 / ext-junit 1.3.0 | 3.5.1 still injects input through `InputManager.getInstance()`, removed from the platform, so it dies on API 37 with `NoSuchMethodException` |

**Instrumented tests must be run through `adb`**, not
`connectedDebugAndroidTest`: that task needs `com.android.tools.utp:gradle-work-action`,
which is not in the offline cache.

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb shell am instrument -w -e class my.uum.aedfinder.SosFlowTest `
  my.uum.aedfinder.test/androidx.test.runner.AndroidJUnitRunner
```

## Design decisions

These answer the four open questions in `ANDROID_HANDOFF.md` §6.

1. **Java + XML**, as BUILD_PLAN §6 specifies. Build scripts are Kotlin DSL
   because that is what AGP 9 / Studio generate; the app code is Java.
2. **Package `my.uum.aedfinder`.**
3. **Offline SOS queue: bounded retries, no persistence.** Three attempts five
   seconds apart, then an explicit **Retry** and **Call 999**. A queue that
   replays an hour later would be worse than no queue — the report would be
   stale and the reporter long gone.
4. **Map: a hand-rolled tile view, not an SDK.** `TileMapView` projects
   lat/lng with Web Mercator, fetches tiles from `map.tile_url`, caches a small
   LRU plus a short-lived disk cache, and draws pins for each AED and the user.
   Deliberately simple gestures — drag to pan, pinch or double-tap to zoom in
   whole levels, no rotation and no fling — because the design shows a fixed
   map and an emergency screen is a poor place for fiddly gestures. Esri's attribution is
   rendered as the licence requires, and bulk pre-fetching is avoided: that is
   demo use, not a Play Store licence.

Other decisions worth knowing:

- **Manual location first.** Campus zones (main library, sports complex, health
  centre, student centre) need no permission, no GPS and no fix, so an indoor
  room cannot stop the demo. Their coordinates are the seeded `AED_LOCATION`
  rows, and no accuracy figure is sent for a zone — inventing one would
  misrepresent a human statement as a measurement.
- **Distance is never computed on the client.** The server's `distance_km` is
  parsed from either a JSON number or a string (PDO returns strings).
- **A guest report cannot be followed live.** `POST /api/alerts` accepts no
  token, but `GET /api/alerts/{id}` only allows the reporter — and a guest has
  `reporter_user_id = NULL`. Rather than show a broken poller, the Result screen
  explains that signing in enables dispatch tracking.
- **The app pre-empts server validation**: `(0,0)` is treated as a failed fix, an
  accuracy worse than 100 m is refused before sending, and 429 points at 999.
- **Tokens are in plain `SharedPreferences`.** Adequate for coursework on an
  unrooted device; a real deployment needs `EncryptedSharedPreferences` or the
  Keystore. This is called out in `Session.java`.
- **Light theme only.** The Appendix A tokens are contrast-checked against a
  light surface; `values-night/themes.xml` deliberately mirrors the light theme
  so night mode cannot produce an unverified palette.

## Pre-setting the API URL

The app ships with a default origin and lets the user change it in Profile.
"Prefixing" the URL is therefore a build-time or runtime choice, not a code
change:

| Where | What | Effect |
|---|---|---|
| `app/src/main/res/values/strings.xml` → `default_base_url` | e.g. `https://your-named-tunnel.example` | What a fresh install uses before anyone edits it. **Requires a rebuild** |
| Profile → Server | typed at runtime | Overrides the default on that device |
| `SYSTEM_CONFIG.api.base_url` (portal → Settings → API) | the deployed server's own address | **Informational today**: `/api/bootstrap` serves it, but `Session` does not read it, so the app ignores it |

So after a permanent link exists, either change `default_base_url` and rebuild,
or implement adoption: `ApiClient.bootstrap()` already fetches the value, so the
app could take it when the probe succeeds and fall back otherwise. Adoption is
the right long-term shape — one server-side change then reaches every install —
but it must refuse the placeholder `https://aedfinder.example`, or a bad value
locks the app out.

## Release signing

The release variant is signed with a project keystore. Both the keystore and
its passwords are **gitignored** — they are not in this repository and must not
be committed.

| Item | Value |
|---|---|
| Keystore | `keystore/aedfinder-release.jks` (PKCS12, 10,000-day validity) |
| `keystore.properties` | `storeFile`, `storePassword`, `keyAlias`, `keyPassword` (gitignored) |
| Key alias | `aedfinder` |
| Certificate | `CN=AEDFinder, OU=Mobile Client, O=Universiti Utara Malaysia, L=Sintok, ST=Kedah, C=MY` |
| Key | RSA 2048, SHA384withRSA |
| Certificate SHA-256 | `0ab5af6dd661d1cc672fb0c6cd159d19136cdce1e143b35dbc0d8f6bd5e2b0fe` |
| Signature scheme | APK Signature Scheme **v2** |

Build and verify:

```powershell
.\gradlew.bat :app:assembleRelease --offline
& "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0\apksigner.bat" verify --verbose --print-certs `
  app\build\outputs\apk\release\app-release.apk
```

**Back the keystore up** together with `keystore.properties` (the password is
also recorded in the group's credential store). Losing them means no future
update can be published under the same application identity.

Two deliberate compromises, both caused by this machine having no network:

1. **The release APK is not R8-shrunk.** `optimization.enable = false` in
   `app/build.gradle.kts`, because `com.android.tools:r8` is not in the offline
   Gradle cache. Re-enable it on a networked machine before publishing.
2. **`lintVitalRelease` is skipped** (`lint.checkReleaseBuilds = false`), for
   the same reason: `com.android.tools.lint:lint-gradle` is not cached. Lint is
   a quality gate, not a build step — run it before release.

One behavioural difference to remember: the release build obeys
`src/main/res/xml/network_security_config.xml`, i.e. **TLS only**. Point it at
an `https://` host (the Cloudflare tunnel, the named tunnel). The cleartext
exemptions for `10.0.2.2`, `127.0.0.1` and the Tailscale address exist only in
the debug variant.

## Terms, consent and location permission

The policy ships in the app: `app/src/main/assets/terms_and_privacy.md` is a
verbatim copy of `docs/TERMS_AND_PRIVACY.md` from the server repository
(version 1.0, effective 1 December 2026). Bundling it means the user can read
what they are accepting without a connection.

- **Where it is shown:** `TermsActivity`, opened from Log in, Register and
  Profile. It is rendered by `Terms.format()`, which reflows the 80-column
  Markdown for a phone rather than dumping it raw.
- **Consent gate:** Log in and Register both require the checkbox; submitting
  without it fails with "Accept the Terms and Privacy Policy to continue."
  Acceptance is recorded only after the account action succeeds — a failed
  sign-in is not consent.
- **Recorded:** version and UTC timestamp, on the device
  (`aedfinder_terms` preferences), shown on Profile as
  "Accepted version 1.0 on …". Changing `Terms.VERSION` invalidates the stored
  acceptance and re-asks.
- **Location rationale first:** on first launch the Welcome screen explains
  why location is needed *before* the system prompt appears, with
  "Allow location" and "Not now". Declining leaves the manual campus zone path
  intact. The Find AED banner's **Enable location** shows the same rationale
  again, so a first-launch dismissal is not a dead end.
- **Denied twice:** Android silently stops showing the prompt, and it may
  return without invoking `onRequestPermissionsResult`. The banner therefore
  counts denials itself and, after the second, explains that only Settings can
  grant it and offers **Open settings**. Without that the button looks broken
  while doing nothing. `shouldShowRequestPermissionRationale` is not used for
  this: on Android 11+ it can still return `true` after the platform has
  suppressed the dialog.

Two things to know when testing this on a device that already ran the app:

- **The rationale is first-launch only** (`aedfinder_onboarding` →
  `location_asked`). A reinstall *over* the app keeps preferences, so the
  dialog will not reappear; uninstall first, or `adb shell pm clear`.
- **Android will not re-show the system prompt** once the permission is
  decided. Reset it with
  `adb shell pm revoke my.uum.aedfinder android.permission.ACCESS_FINE_LOCATION`
  (and `ACCESS_COARSE_LOCATION`), or Settings → Apps → AEDFinder → Permissions.

**One thing to finish before this is publishable.**

1. **Consent is not recorded server-side.** The policy itself flags this:
   *"the database has no table storing who accepted which version and when …
   Adding it is a schema and API change."* Until that lands, acceptance is
   provable only on the device it was made on. The suggested shape is
   `PUBLIC_USER.terms_version` + `terms_accepted_at`, written by
   `POST /api/auth/register` and `/api/auth/login` (or a dedicated
   `POST /api/profile/consent`), which also gives the portal an auditable
   record — consistent with the append-only `AUDIT_TRAIL` the rest of the
   system relies on.

The operator details are complete in the policy: **OS Group 06**,
**group06os@uum.com**, and Universiti Utara Malaysia, 06010 UUM Sintok, Kedah
Darul Aman, Malaysia.
2. **Consent is not recorded server-side.** The policy itself flags this:
   *"the database has no table storing who accepted which version and when …
   Adding it is a schema and API change."* Until that lands, acceptance is
   provable only on the device it was made on. The suggested shape is
   `PUBLIC_USER.terms_version` + `terms_accepted_at`, written by
   `POST /api/auth/register` and `/api/auth/login` (or a dedicated
   `POST /api/profile/consent`), which also gives the portal an auditable
   record — consistent with the append-only `AUDIT_TRAIL` the rest of the
   system relies on.

## Server endpoints this client uses

| Endpoint | Auth | Used for |
|---|---|---|
| `GET /api/bootstrap` | public | Timeouts, 999 number, map centre, tile template + attribution |
| `POST /api/auth/register`, `/login`, `/logout` | token for logout | Accounts |
| `GET /api/aed/nearest`, `/api/aed/search` | public | Find AED, Home's nearest card |
| `POST /api/alerts` | optional token | SOS; a token makes the report followable |
| `GET /api/alerts` | **token required** | The Alerts tab — the reporter's own alerts only |
| `GET /api/alerts/{id}` | **token required** | Live status and dispatch polling |

`GET /api/alerts` was added for this client: it selects from
`v_alert_board` where `reporter_user_id` matches the token's user, newest
first, capped at 50. Ownership is enforced by the query, not by the caller, so
it cannot leak another reporter's alert — and guest reports, which carry no
reporter id, can never appear in it.

## Verification performed

| Check | Result |
|---|---|
| `gradlew :app:assembleDebug --offline` | APK built, `aapt2 dump badging` confirms `my.uum.aedfinder`, minSdk 24, targetSdk 34 |
| `gradlew :app:testDebugUnitTest --offline` | 8 tests, 0 failures (`ManualZoneTest`: zone bounds, uniqueness, phone rules; `ServersTest`: base-URL normalisation) |
| `SosFlowTest` on the API 37 emulator | **OK (1 test)** — Home tab → Emergency tab → manual zone → confirm → Alert sent, real `POST /api/alerts` |
| Server-side proof | New `EMERGENCY_ALERT` rows with the app's coordinates, `accuracy_m = NULL` for zone reports, `nearest_aed_id` resolved |
| Deployed server via Cloudflare tunnel | SOS posted from the app returned `ALT-2026-0007`, a row that exists only on the deployed database — so the client is not limited to the local dev server |
| Sign-in against the deployed API | App signed in as the seeded public user (`public@aedfinder.local`); token stored, session shown on Home |
| Sign-in against the local API | Welcome → Log in → Home showed "Hi, Nurul" with initials, proving the token reached the session |
| Hospital dispatch loop | Staff dispatched `UNIT-01` to `ALT-2026-0008` in the portal; the app changed from `PENDING` to `ACTIVE` and showed `Ambulance: UNIT-01` within one 5 s poll, unprompted |
| Signed release APK | `assembleRelease --offline` → 5.6 MB APK, `apksigner verify` passes on APK Signature Scheme v2 with the certificate above |
| Screens | `docs/screenshots/v2/`: welcome, login, register, home, find-aed, find-aed-no-location, emergency, aed-detail, cpr-guide, alert-sent, profile, terms, terms-gate, permission-rationale |

The alerts created during verification (ids 9–13 on the dev database) are real
rows in the demo dataset. Delete them if the seeded board must stay at 1
PENDING / 2 ACTIVE / 3 CLOSED.

## Not done

- An R8-shrunk release build (the signed APK is built unshrunk, see above)
- Persisted offline queue (deliberate, see above)
- Live dispatch status for guest reports (requires a server change)
- Landscape-specific layouts and a dark theme
