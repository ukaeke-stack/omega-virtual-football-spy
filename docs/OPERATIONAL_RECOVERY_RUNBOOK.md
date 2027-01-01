# OMEGA VIRTUAL FOOTBALL SPY — Operational Backup & Recovery Runbook

**Phase:** 12 (Cross-Phase Hardening & Release Readiness)  
**Room Schema Version:** `12` (`omega_vfs_intelligence.db`)  
**Journal Mode:** `WAL` (Write-Ahead Logging) with multi-instance invalidation  

---

## 1. Database Backup Strategy

### What Is Stored Where
- **Room SQLite (`omega_vfs_intelligence.db` + `-wal` / `-shm`):** Platforms, source configs, observation sessions, normalized/verified events, Historical Vault (`historical_event_records`, `historical_observations`, `historical_corrections`, `historical_source_references`), Pattern/Statistical/Cross-Platform results, Phase 9 report metadata/audit records, Phase 10 model registry/versions/evaluations/ledger/drift/promotions, and append-only `audit_trail`.
- **Cloud Firestore (named DB from `R.string.firestore_database_id`):** User profiles, admin role grants, synced platform configs, user settings, command history, and immutable user `audit_logs`.
- **AndroidKeyStore + Private SharedPreferences (`omega_credential_vault_prefs.xml`):** AES-256-GCM encrypted API credentials. **Explicitly excluded from cloud backup & device transfer** via `backup_rules.xml` and `data_extraction_rules.xml`.
- **App-Internal Files (`filesDir/omega_models/`, `filesDir/omega_reports/`):** Private serialized model artifacts (SHA-256 verified) and exported CSV/JSON/PDF/HTML reports. **Excluded from cloud backup** to prevent unintentional exposure.

### Safe Backup Procedure
1. Pause active acquisition schedules (`OperationalSchedulerService.setScheduleEnabled(..., false)`).
2. Issue `PRAGMA wal_checkpoint(FULL)` on `omega_vfs_intelligence.db` so all WAL frames are flushed into the main DB file before copying.
3. Copy `omega_vfs_intelligence.db` together with its SHA-256 checksum to encrypted backup storage (never unencrypted public storage).
4. Record the `schema_migrations` version (`12`) and checksum (`omega-v12-vault-restrict`) alongside the backup manifest.

> **Limitation:** Automated off-device encrypted SQLite backup upload is **not** enabled in Phase 11 because no external backup bucket or KMS key is provisioned in this environment. For production deployment, integrate an encrypted user-authorized export or server-side backup job with retention policies.

---

## 2. Historical Record Recovery
- **Silent overwrites prevented:** Corrections go through `HistoricalVaultManager.performCorrection(...)` inside a Room `withTransaction` block, deriving the **authoritative original value** from the stored record and appending both an immutable `historical_corrections` row and an `audit_trail` entry.
- **Corruption detection:** Run `OmegaSystemHealthChecker.inspect(db, vault)` which executes `PRAGMA quick_check` and `PRAGMA foreign_key_check`, checks WAL mode, and verifies observation counts.
- **Integrity audit:** Run `HistoricalVaultManager.runIntegrityCheck(db)` (batched/paginated, no N+1 queries) to detect missing observations, sequence inversions, and unresolved `event_discrepancy_records`.
- **Recovery from backup:** Restore verified `omega_vfs_intelligence.db` only after preserving the damaged file for forensic review; never delete or call `fallbackToDestructiveMigration()`.

---

## 3. Configuration Recovery
- App settings reside in both Room (`app_settings`) and Cloud Firestore (`users/{uid}/settings`).
- Upon fresh install and Google Sign-In, user settings and platform registrations can be re-synced from Firestore while keeping credentials strictly local.
- Default catalog entries (`virtual_categories`, `platforms`, `source_configs`, `report_templates`, `model_registry`, `experiment_configurations`) are seeded idempotently with `INSERT OR IGNORE`.

---

## 4. Credential Restoration Procedures
- Because `omega_credential_vault_prefs.xml` is encrypted with a device-bound `AndroidKeyStore` AES-256-GCM key and excluded from Android Auto Backup, **credentials do not transfer automatically across devices or reinstalls** (by design).
- To restore:
  1. Sign in with the authorized Google account.
  2. Navigate to each configured platform source and re-enter its authorized API token/key.
  3. Confirm `OmegaCredentialVault.isHardwareKeystoreBacked()` returns `true` on target device.
  4. Run a reachability check followed by explicit data verification (`HTTP_REACHABLE` ≠ `DATA_VERIFIED`).
- To revoke compromised credentials immediately: call `clearSecret(alias)` or `clearAllSecrets()` and rotate the token at the upstream provider.

---

## 5. Model Artifact Recovery
- Model artifacts live in `filesDir/omega_models/<versionId>.json` and are protected with strict canonical path confinement (`baseDir + File.separator`) and atomic write-then-rename.
- Every artifact is verified against `model_versions.artifact_sha256` before promotion via `ModelGovernanceCoordinator.verifyArtifactIntegrity(version)`.
- If an artifact file is missing or fails SHA-256 verification:
  1. **Do NOT bypass promotion gate checks.**
  2. Roll back the active model to the previous `APPROVED` version (`rollbackToPreviousApproved(...)`).
  3. Re-run the reproducible deterministic training pipeline on the identical `dataset_snapshots` record (same SHA-256 dataset fingerprint) to regenerate a verified artifact.

---

## 6. Report Recovery
- Generated reports are indexed in Room (`report_versions`, `report_export_metadata`, `report_evidence_references`, `report_audit_records`).
- If an exported file in `filesDir/omega_reports/` is removed, regenerate the report deterministically from its stored `ReportConfiguration` and `dataset_fingerprint`, verifying the new checksum and redaction status via `ExportSecretSanitizer`.

---

## 7. Failed Background-Job Recovery
- **Stale operational jobs:** `OperationalSchedulerService.recoverStaleRunningJobs(maxAgeMs = 30m)` transitions eligible orphaned operational jobs to `FAILED`, appends a `job_state_transitions` row, logs `STALE_JOB_RECOVERED` in `audit_trail`, and emits a deduplicated warning notification.
- **Acquisition task history:** `OmegaTaskHistoryRecoveryWorker` is enqueued uniquely when the Android workstation starts. It reconciles unfinished Room task-history rows against WorkManager's persisted state; the acquisition worker also performs reconciliation before each run.
- **Authoritative states:** `ENQUEUED`, `RUNNING`, and `BLOCKED` remain pending with their corresponding status. `SUCCEEDED`, `FAILED`, and `CANCELLED` close the matching unfinished row. Retry attempts reuse the same history row and preserve its original `scheduled_at_ms`.
- **Legacy duplicate rows:** When multiple unfinished Room rows point to one WorkManager request, the newest row is retained and older duplicates are closed as `CANCELLED` with an explicit superseded-row explanation.
- **Missing WorkManager records:** A missing/pruned WorkInfo record is not treated as proof of failure. The unfinished Room row is preserved for manual inspection; no age-only failure inference is made.
- **Retry exhaustion:** `OmegaConnectionCheckWorker`, `OperationalTaskWorker`, and `PatternAnalysisWorker` enforce bounded retries (`MAX_RETRIES = 3` on pattern analysis, `retryLimit.coerceIn(0, 5)` on acquisition/operational tasks) and honor `isStopped` / `CancellationException`.
- **Atomic acquisition persistence:** Worker and synchronous acquisition paths wrap Phase 3 event processing, connection history, platform status, diagnostics, session counters, and local activity/task records in a Room transaction. Remote audit callbacks execute after the local transaction commits.
- **Duplicate prevention:** Unique WorkManager work names with `ExistingWorkPolicy.KEEP` (one-time) / `ExistingPeriodicWorkPolicy.UPDATE` (periodic) and `inFlightPlatforms` concurrency guard in `AuthorizedApiConnector`.

---

## 8. Application Upgrade & Migration Recovery
- Schema migrations `MIGRATION_1_2` through `MIGRATION_11_12` are registered sequentially and non-destructively.
- `fallbackToDestructiveMigration()` is strictly prohibited.
- Before releasing any future schema version (e.g., v13+):
  1. Add an explicit `MIGRATION_12_13`.
  2. Verify migration with Robolectric migration tests asserting zero data loss.
  3. Record migration checksum in `schema_migrations`.
  4. Never modify already-shipped migration blocks.
