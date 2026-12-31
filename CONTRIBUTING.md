# Contributing to OMEGA VIRTUAL FOOTBALL SPY

Thank you for maintaining and auditing **OMEGA VIRTUAL FOOTBALL SPY**. Follow these guidelines to preserve build reproducibility, database integrity, and repository security.

---

## 1. Local Development Setup

### Prerequisites
- JDK 17 or JDK 21 (compatible with Gradle `9.3.1` & Android Gradle Plugin `9.1.1`)
- Android SDK with platform `android-37` and Build-Tools installed
- Optional for security rules tests: Node.js + Firebase CLI (`firebase` + Firestore Emulator)

### Post-Clone Configuration (Required Before Building)
Sensitive environment and Firebase configuration files are excluded by `.gitignore` and must be created locally after cloning:

1. **Firebase Client Config:**
   - Copy `app/google-services.json.example` to `app/google-services.json` and fill in your Firebase project values for package `com.aistudio.omegavfs.qxtmkr`.
   - Copy `app/firebase_applet_config.xml.example` to `app/src/main/res/values/firebase_applet_config.xml` and set `firestore_database_id`.
2. **Debug Keystore:**
   - If `debug.keystore` does not exist at the repository root, generate one locally:
     ```bash
     keytool -genkeypair -v -keystore debug.keystore -storepass android \
       -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
       -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
     ```
3. **Optional Runtime Properties:**
   - Copy `.env.example` to `.env` only if supplying optional Secrets Gradle Plugin properties. Keep `.env` untracked.

---

## 2. Security & Secret Hygiene Rules

- **Never commit secrets:** Do not commit `.env`, `app/google-services.json`, `app/src/main/res/values/firebase_applet_config.xml`, `*.keystore`, `*.jks`, `*.pem`, `*.p12`, `*service-account*.json`, API tokens, or signing passwords.
- **No synthetic leaks in production code:** Keep test fixtures strictly inside `app/src/test/` and `firestore.test.js`. Never bundle fake match histories or hardcoded live sportsbook endpoints in `app/src/main/`.
- **Preserve access & network controls:** Keep cleartext HTTP disabled (`network_security_config.xml`), RBAC fail-closed (`firestore.rules` + `UserRole`), and AndroidKeyStore backup exclusions (`backup_rules.xml`, `data_extraction_rules.xml`).

---

## 3. Database & Schema Integrity Rules

- Current Room schema version is **v12** (`MIGRATION_1_2` through `MIGRATION_11_12` in `OmegaDatabase.kt`).
- **Never** enable `fallbackToDestructiveMigration()` or modify already-shipped migrations (`MIGRATION_1_2` through `MIGRATION_11_12`).
- Any future schema change requires:
  1. Incrementing `OmegaDatabase` version + `CURRENT_SCHEMA_VERSION`.
  2. Writing a non-destructive `Migration` inside `OmegaDatabase.kt` and logging it in `schema_migrations`.
  3. Adding a Robolectric migration test in `OmegaDatabaseMigrationTest.kt` / `Phase12ReleaseValidationTest.kt`.

---

## 4. Verification Before Pushing

Run all local checks before committing or pushing to a private GitHub remote:

```bash
# 1. Compile Kotlin & build Debug APK
./gradlew :app:compileDebugKotlin
./gradlew :app:assembleDebug

# 2. Run full JVM & Robolectric test suite
./gradlew :app:testDebugUnitTest --console=plain

# 3. Run Android Lint checks
./gradlew :app:lintDebug
./gradlew :app:lintVitalRelease

# 4. Run Firestore security rules tests
firebase emulators:exec --only firestore --project demo-no-project \
  "FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.test.js"

# 5. Confirm no secrets or build outputs are staged
git status
```
