# OMEGA VIRTUAL FOOTBALL SPY — Release Documentation & Operational Guides (Phase 12)

**Application ID:** `com.aistudio.omegavfs.qxtmkr`  
**Version Name / Code:** `1.0` / `1`  
**SDK Compatibility:** `minSdk = 24` (Android 7.0), `targetSdk = 37`, `compileSdk = 37`  
**Local Database Schema:** Room SQLite `v12` (`omega_vfs_intelligence.db`)

---

## 1. Architecture Overview & Phases 1–12 Summary

| Phase | Module | Current State |
|---|---|---|
| **Phase 1** | Foundation, Google Auth (Credential Manager), RBAC, Overview Dashboard, Collapsible Navigation, Settings, System Health | Implemented & Automated-Tested |
| **Phase 2** | Platform Connections, Modular Connectors (`AuthorizedApiConnector`, `PermittedWebObservationConnector`, `ManualImportValidator`), AES-256-GCM Credential Vault, WorkManager Acquisition | Implemented & Automated-Tested (`NOT_CONFIGURED` by default) |
| **Phase 3** | Event Identification, Normalization, Verification Pipeline, Duplicate Detection & Cross-Platform Candidate Matching | Implemented & Automated-Tested |
| **Phase 4** | Historical Data Vault (`historical_event_records`, append-only `historical_observations`, controlled `historical_corrections`, integrity checks, CSV/JSON exports) | Implemented & Automated-Tested |
| **Phase 5** | Pattern Intelligence Engine (score distributions, team profiles, H2H, sequences, temporal patterns, anomalies) | Implemented & Automated-Tested |
| **Phase 6** | Advanced Statistical Intelligence (descriptive distributions, Bayesian estimation, temporal/transition tests, Monte Carlo) | Implemented & Automated-Tested |
| **Phase 7** | Command Centre NLP Intent Routing, Job Execution Lifecycle, Scheduled Operations & Confirmation Gates | Implemented & Automated-Tested |
| **Phase 8** | Cross-Platform Intelligence (correspondence verification, discrepancy analysis, coverage/sync metrics) | Implemented & Automated-Tested |
| **Phase 9** | Analytics, Reporting & Intelligence Exports (versioned reports, templates, evidence references, sanitized CSV/JSON exports) | Implemented & Automated-Tested |
| **Phase 10** | Governed Autonomous Learning & Model Evolution (eligibility gates, chronological splits, leakage checks, Stage A training, promotion/rollback) | Implemented (`NO_REAL_ELIGIBLE_DATA`; Stage B/C `PREPARED_BACKEND_ONLY`) |
| **Phase 11** | Security, Reliability & Performance Hardening (RBAC escalation guard, `firestore.rules` audit fix, auth rate-limiting, SSRF/HTTPS enforcement, WAL + transactions, pagination, health checks, recovery runbook) | Implemented & Automated-Tested |
| **Phase 12** | Final Production Validation, Release Configuration, Emulator Rules Verification, Integration Audit & Delivery Docs | Conditionally Complete (upload keystore & device testing pending) |

---

## 2. Release Changelog (`v1.0` / `versionCode 1`)

- Consolidated Phases 1–11 into a unified 22-destination Jetpack Compose workstation with adaptive wide/compact navigation and Back-stack handling.
- Hardened Firestore rules (`isValidAuditLog` role-spoofing fix verified against Firebase Firestore Emulator).
- Hardened API 24 compatibility (`TemporalPatternAnalyzer` refactored from `java.time.Instant` to UTC `Calendar`, resolving 6 Android Lint `NewApi` errors).
- Updated in-app version diagnostics (`BuildConfig.VERSION_NAME`), Help & Docs Phase 1–12 accuracy, and `PlatformConnectionsScreen` config fallback wiring.
- Added baseline `proguard-rules.pro` keep rules for Room, WorkManager, OkHttp, Firebase, and enums (minification currently remains `false` by default until signed release R8 verification on device).

---

## 3. Installation & Upgrade Guide

### Fresh Installation (Debug / Sideload Testing)
1. Enable Developer Options & USB Debugging on target device (Android 7.0 API 24 through Android 15/37).
2. Install verified APK: `adb install app/build/outputs/apk/debug/app-debug.apk` (or signed `app-release.apk` once generated).
3. Launch **Omega Spy** and sign in with an authorized Google account (bootstrap Super Admin: `ukaeke@gmail.com`).

### Upgrade Installation (Prior Room v1–v11 Builds)
- Keep the **same `applicationId` (`com.aistudio.omegavfs.qxtmkr`) and signing certificate**.
- On launch, `OmegaDatabase` executes any pending registered migrations (`MIGRATION_1_2` through `MIGRATION_11_12`) inside Room transactions without `fallbackToDestructiveMigration`.
- Existing `platforms`, `virtual_categories`, `app_settings`, `observation_records`, `historical_event_records`, and `audit_trail` records are preserved (`ON DELETE RESTRICT` enforced on Historical Vault child tables in `v12`).

---

## 4. Firebase Configuration & Deployment Guide

1. **Client Config Files (Not Committed):**
   - `app/google-services.json` must match package `com.aistudio.omegavfs.qxtmkr`.
   - `app/src/main/res/values/firebase_applet_config.xml` must contain the target `firestore_database_id`.
   - Register the **release** keystore SHA-1 and SHA-256 fingerprints in Firebase Console alongside debug fingerprints, otherwise Google Sign-In (`CredentialManager`) will fail on release APKs.
2. **Pre-Deployment Emulator Test:**
   ```bash
   firebase emulators:exec --only firestore --project demo-no-project \
     "FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.test.js"
   ```
3. **Deploying `firestore.rules` (Requires Explicit Authorization):**
   - Verify target project in `.firebaserc` / CLI (`firebase use <project-id>`).
   - Verify named database ID in `firebase.json`.
   - Deploy **only after explicit authorization**:
     ```bash
     firebase deploy --only firestore:rules
     ```

---

## 5. Platform Connection Configuration Guide

Supported targets: **SportyBet**, **BetKing**, **Bet9ja**, **MSport**, and registered **Custom Platforms**.
1. Navigate to **Platform Connections**, choose a platform, and enable only legally permitted integrations:
   - `AUTHORIZED_API` / `CUSTOM_PERMITTED_SOURCE`: HTTPS API URL + auth scheme (`NONE`, `BEARER_TOKEN`, `API_KEY_HEADER`). Secret tokens are stored solely in `OmegaCredentialVault`.
   - `PERMITTED_WEB_OBSERVATION`: Permitted HTTPS web endpoint + explicit `allowWebObservation = true` opt-in.
   - `MANUAL_IMPORT`: CSV or JSON batch ingestion via **Import CSV/JSON** with strict schema validation and SHA-256 deduplication.
2. **Connection Status Semantics:**
   - `NOT_CONFIGURED`: Initial default; no endpoints configured.
   - `HTTP_REACHABLE`: Transport connectivity succeeded, **not** data integration.
   - `DATA_VERIFIED`: Genuine virtual football payload parsed and schema-validated.
   - `AUTHENTICATION_REQUIRED` / `ACCESS_RESTRICTED` / `TEMPORARILY_UNAVAILABLE` / `DISCONNECTED` / `ERROR`: Honest failure states (OMEGA never bypasses CAPTCHAs, login walls, or anti-bot protections).

---

## 6. Administrator & User Guides

### Roles & Permissions (Backend-Enforced)
- **READ_ONLY** (default for new accounts): View dashboards, events, vault records, reports, and read-only commands.
- **ANALYST**: Start/pause/stop observation sessions, run manual imports, review events, submit controlled vault corrections, run P5/P6/P8/P9/P10 analyses, issue non-admin commands.
- **ADMINISTRATOR**: Analyst capabilities + platform management + role assignment for `ANALYST`/`READ_ONLY`.
- **SUPER_ADMINISTRATOR** (`ukaeke@gmail.com` bootstrap): Full role management (cannot be demoted/deleted by other admins).

### Core Operator Workflows
- **Command Centre:** Type natural-language instructions (e.g., `"Show system status"`, `"Analyze patterns"`, `"Run health check"`). Privileged/destructive commands create confirmation gates.
- **Historical Vault:** Browse verified events, view append-only observation timelines, submit auditable field corrections, run SQL integrity checks, and export sanitized CSV/JSON bundles.
- **Model Intelligence:** Assess dataset eligibility first. Until real verified events satisfy minimum sample counts, status stays `NO_REAL_ELIGIBLE_DATA`.

---

## 7. Backup & Recovery Summary

- See `docs/OPERATIONAL_RECOVERY_RUNBOOK.md` for detailed procedures covering local WAL checkpointing, database integrity pragmas (`quick_check`, `foreign_key_check`), failed job recovery (`recoverStaleRunningJobs`), credential restoration, and migration failure handling.
- **Exclusions (`backup_rules.xml`, `data_extraction_rules.xml`):** `omega_credential_vault_prefs.xml`, `omega_models`, and `omega_reports` are excluded from Android Auto Backup; credentials and models are excluded from device-to-device transfer.
- **Off-Device Encrypted Backup:** Not provisioned yet because an external backup storage provider and user-authorized credentials are required. Operators must export encrypted local artifacts manually if off-device archival is needed prior to provider provisioning.

---

## 8. Troubleshooting & Known Limitations

- **Google Sign-In fails on release APK:** Register release keystore SHA-1/SHA-256 in Firebase Console and re-download `google-services.json`.
- **Platforms show `NOT_CONFIGURED` / Model shows `NO_REAL_ELIGIBLE_DATA`:** Expected honest baseline until permitted sources are configured and real verified outcomes are ingested.
- **Stage B/C Algorithms Disabled:** `XGBoost`, `LightGBM`, `CatBoost`, and `HMM` are `PREPARED_BACKEND_ONLY` (native libraries are not bundled in Android APK).
- **Release R8 Minification Disabled:** `isMinifyEnabled = false` is retained until a signed release build with `proguard-rules.pro` can be smoke-tested on a physical Android device.

---

## 9. Physical Device & Android 15 Verification Checklist (`PENDING DEVICE VERIFICATION`)

Because no physical Android device or ADB emulator is attached in this build container, all items below must be executed before store/fleet rollout:
1. Fresh install APK on Android 15 (API 35/37) and Android 7.0–14 (`minSdk 24+`).
2. Upgrade install over prior app version preserving SQLite data.
3. Live Google Sign-In via Credential Manager + cold restart session persistence.
4. RBAC role switch in Administration + `READ_ONLY` denial checks.
5. Navigation across all 22 destinations, tablet sidebar expand/collapse, mobile drawer scroll, keyboard layout, and Android Predictive Back.
6. Manual CSV/JSON import → Event Verification → Historical Vault → Pattern/Statistical/Cross-Platform → Report Export → Model Eligibility check.
7. Background WorkManager periodic/one-time job across Doze mode and app termination/restart recovery.
8. System notifications delivery & deep-linking.
9. Verify `network_security_config.xml` blocks cleartext `http://` traffic and AndroidKeyStore hardware key backing is reported in System Health.
10. Verify TalkBack screen reader traversal, 48dp touch targets, and Android backup exclusions (`adb shell bmgr backupnow com.aistudio.omegavfs.qxtmkr`).
