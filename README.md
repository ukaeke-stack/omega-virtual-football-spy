# OMEGA VIRTUAL FOOTBALL SPY

**Native Android Intelligence & Historical Observation Workstation (`com.aistudio.omegavfs.qxtmkr`, `v2.0`, Room Schema `v12`)**

> **Non-Bookmaker Intelligence Charter:** OMEGA observes legally accessible, explicitly configured virtual football environments, preserves verified records from Day Zero, strictly isolates datasets across categories (`scheduled_virtual`, `instant_virtual`, `efootball`), and performs evidence-backed descriptive, statistical, and governed analytical modeling. It **never** places bets, recommends wagers/stakes, bypasses anti-bot or authentication protections, or fabricates match data.

---

## 1. Intended Capabilities & Operational Boundaries

OMEGA spans twelve architectural modules integrated into a single Jetpack Compose workstation:

- **Platform Registry & Connectors (Phase 2):** Supports **SportyBet**, **BetKing**, **Bet9ja**, **MSport**, and registered custom platforms via modular connectors (`AuthorizedApiConnector`, `PermittedWebObservationConnector`, `ManualImportValidator`).
- **Event Verification & Deduplication (Phase 3):** Canonical normalization, raw/normalized payload SHA-256 checksums, duplicate detection, and cross-platform identity review.
- **Historical Data Vault (Phase 4):** Append-only `historical_event_records`, chronological `historical_observations`, auditable `historical_corrections` (guarded by `ON DELETE RESTRICT` foreign keys), integrity checks, and CSV/JSON exports.
- **Pattern & Statistical Intelligence (Phases 5–6):** Exact scoreline distributions, team/H2H profiles, sequence/streak discovery, anomaly detection, Bayesian updates, temporal/transition tests, and Monte Carlo simulations.
- **Command Centre & Operations (Phase 7):** Role-gated natural-language intent routing, confirmation gates, WorkManager background jobs, and operational notifications.
- **Cross-Platform Intelligence & Reporting (Phases 8–9):** Correspondence verification, discrepancy tracking, versioned multi-phase reports, and secret-sanitized exports.
- **Governed Model Evolution (Phase 10):** Strict eligibility gating, chronological splits without cross-category/cross-platform leakage, deterministic Stage A models, drift detection, and promotion/rollback governance.
- **Hardening & Release Readiness (Phases 11–12):** Backend-enforced RBAC, SSRF/HTTPS validation, WAL transactions, health diagnostics, and recovery documentation.

### Supported Virtual Football Categories (Strictly Isolated)

| Category ID | Display Name | Scope |
|---|---|---|
| `scheduled_virtual` | Scheduled Virtual | Fixed-schedule virtual football leagues/fixtures |
| `instant_virtual` | Instant Virtual | On-demand instant virtual match rounds |
| `efootball` | eFootball | Virtual esports/eFootball match feeds |

---

## 2. Platform Connection Architecture

1. **All built-in platforms start as `NOT_CONFIGURED`** with no pre-wired scraping targets, hidden tokens, or fabricated match histories.
2. **Transport vs. Data Verification:** `HTTP_REACHABLE` indicates only network reachability; `DATA_VERIFIED` requires schema-validated virtual football payloads matching the selected integration mode.
3. **Supported Integration Modes:**
   - `AUTHORIZED_API` / `CUSTOM_PERMITTED_SOURCE` (HTTPS endpoint + token/header stored solely in Android Keystore vault).
   - `PERMITTED_WEB_OBSERVATION` (preferred no-key research route when a public page is available; explicit opt-in; only openly returned structured data; never bypasses CAPTCHAs or auth walls).
   - `MANUAL_IMPORT` (validated CSV/JSON batch ingestion with SHA-256 duplicate protection).
   - Undocumented/private bookmaker endpoints are not a production integration route. Use an API only when its access is documented or expressly authorised.

---

## 3. Application Architecture & Technology Stack

- **Language & UI:** Kotlin (`2.4.21`), Jetpack Compose (`Compose BOM 2026.06.01`), Material Design 3 adaptive navigation shell (22 destinations; wide sidebar rail + compact modal drawer).
- **Build Toolchain:** Gradle `9.3.1`, Android Gradle Plugin `9.1.1`, KSP `2.3.14`, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 24`.
- **Local Persistence & Background Execution:** Room `2.7.0` (`omega_vfs_intelligence.db`, Schema **v12**, WAL mode), WorkManager `2.10.1`, OkHttp `4.10.0`.
- **Cloud Auth & Sync:** Firebase BOM `35.1.0` (Firebase Auth + Cloud Firestore named DB), Jetpack Credential Manager (`1.5.0`) + Google Identity (`1.1.1`).
- **On-Device Secret Storage:** `OmegaCredentialVault` (AndroidKeyStore AES-256-GCM EncryptedSharedPreferences, excluded from Android backups and device transfers via `backup_rules.xml` and `data_extraction_rules.xml`).

---

## 4. Database & Migration Structure (Room v12)

- **Schema Version:** `12` (`OmegaDatabase.CURRENT_SCHEMA_VERSION = 12`).
- **Non-Destructive Sequential Chain:** Explicit registered migrations `MIGRATION_1_2` through `MIGRATION_11_12` (`fallbackToDestructiveMigration()` is never used).
- **Audit & Vault Hardening (`v12`):** `MIGRATION_11_12` enforces `ON DELETE RESTRICT` on `historical_observations`, `historical_corrections`, and `historical_source_references` so parent historical events cannot cascade-delete audit trails. Corrections record authoritative original DB values alongside timestamps and actor metadata.

---

## 5. Repository & Secrets Protection

This repository may be public. Treat every committed file as publicly readable and never commit credentials or signing material. Sensitive, environment-specific, and signing artifacts are excluded via `.gitignore`:

- `app/google-services.json` (Firebase client credentials & OAuth IDs; use `app/google-services.json.example`)
- `app/src/main/res/values/firebase_applet_config.xml` (Target Firestore database ID; use `app/firebase_applet_config.xml.example`)
- `.env` and `.env.*` (Secrets Gradle Plugin; only `.env.example` with commented placeholder is tracked)
- `debug.keystore`, `debug.keystore.base64`, `*.keystore`, `*.jks`, `*.pem`, `*.p12`, `*.pfx`, `*service-account*.json`, `local.properties`
- `.build-outputs/`, `build/`, `app/build/`, `*.log`, `*.apk`, `*.aab`

> **Never** commit signing keystores, keystore passwords, Firebase service accounts, `.env`, or platform API credentials. Keep `release` signing passwords strictly in environment variables.

---

## 6. Post-Clone Setup, Firebase & Signing Requirements

After cloning onto a clean machine, create local (untracked) configuration files before building:

1. **Firebase Config Templates:**
   - Copy `app/google-services.json.example` to `app/google-services.json` and populate values from your Firebase project (`package_name`: `com.aistudio.omegavfs.qxtmkr`), with **Google Sign-In** enabled in Firebase Auth and your **debug & release SHA-1/SHA-256** fingerprints registered.
   - Copy `app/firebase_applet_config.xml.example` to `app/src/main/res/values/firebase_applet_config.xml` and set your Firestore database ID (`firestore_database_id`).
   - Deploy `firestore.rules` to your confirmed target Firebase project (`firebase deploy --only firestore:rules`) after verifying rules against the emulator.
2. **Debug Signing Keystore (`debugConfig`):**
   - Generate a local `debug.keystore` at the repo root if absent:
     ```bash
     keytool -genkeypair -v -keystore debug.keystore -storepass android \
       -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
       -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
     ```
3. **Optional `.env`:** Copy `.env.example` to `.env` only if supplying optional runtime build secrets (all currently unused/commented).
4. **Release Signing:** Provide an external upload keystore and environment variables (`KEYSTORE_PATH` defaulting to `./my-upload-key.jks`, `STORE_PASSWORD`, `KEY_PASSWORD`, key alias `upload`) outside the repository.

---

## 7. Build & Test Instructions

- **Compile Kotlin & Build Debug APK:**
  ```bash
  ./gradlew :app:compileDebugKotlin
  ./gradlew :app:assembleDebug
  ```
- **Run Full Unit & Robolectric Regression Suite (includes Room v1→v12 migrations & Phase 1–12 tests):**
  ```bash
  ./gradlew :app:testDebugUnitTest --console=plain
  ```
- **Run Android Lint:**
  ```bash
  ./gradlew :app:lintDebug
  ./gradlew :app:lintVitalRelease
  ```
- **Run Firestore Security Rules Emulator Tests:**
  ```bash
  firebase emulators:exec --only firestore --project demo-no-project \
    "FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.test.js"
  ```
- **Build Signed Release App Bundle (requires external upload keystore + env vars):**
  ```bash
  export KEYSTORE_PATH=/secure/path/my-upload-key.jks
  export STORE_PASSWORD=...
  export KEY_PASSWORD=...
  ./gradlew :app:bundleRelease
  ```

---

## 8. Current Implementation Status & Known Limitations

- **External Data Feeds:** No live platform sources or bundled match datasets are active out of the box; all platforms remain `NOT_CONFIGURED` until an operator configures a permitted public page, an authorised API/feed, or a validated manual import. The current web observer extracts explicitly virtual JSON-LD records only; JavaScript-rendered pages without exposed supported markup remain reachable but not data-verified.
- **ML Model Training Status:** Clean installs report `NO_REAL_ELIGIBLE_DATA`. Advanced Stage B/C model classes (`XGBoost`, `LightGBM`, `CatBoost`, `HMM`) remain `PREPARED_BACKEND_ONLY` (native training libraries are not packaged in the Android APK).
- **Release Signing & Physical Device QA:** Unsigned release bundle packaging and release vital lint compile cleanly, while final `.aab`/`.apk` upload signing requires an external keystore and physical Android hardware / live emulator interactive QA remains external to the headless CI/build environment.
- **R8 Minification:** `isMinifyEnabled = false` in `app/build.gradle.kts` until a signed release build with `proguard-rules.pro` is smoke-tested on device.

### Further Documentation

- Data acquisition policy and access boundaries: `docs/DATA_ACQUISITION_POLICY.md`
- Developer contribution workflow: `CONTRIBUTING.md`
- Release, admin, user, Firebase & upgrade guides: `docs/RELEASE_DOCUMENTATION_AND_GUIDES.md`
- Backup & operational recovery runbook: `docs/OPERATIONAL_RECOVERY_RUNBOOK.md`

