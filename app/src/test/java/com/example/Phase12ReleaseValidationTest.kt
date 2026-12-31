package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OmegaDatabase
import com.example.data.model.NavDestination
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory
import com.example.data.phase10.DatasetEligibilityStatus
import com.example.data.phase10.ExecutionStage
import com.example.data.phase10.ImplementationStatus
import com.example.data.phase10.ModelGovernanceCoordinator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase12ReleaseValidationTest {

    @Test
    fun `full sequential Room migration chain v1 through v12 preserves data and validates schema`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "omega_phase12_full_chain_v1_v12.db"
        ctx.deleteDatabase(dbName)

        // 1. Create a genuine v1 SQLite database and insert sentinel v1 records
        val v1Config = SupportSQLiteOpenHelper.Configuration.builder(ctx)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `platforms` (
                            `platform_id` TEXT NOT NULL PRIMARY KEY,
                            `name` TEXT NOT NULL,
                            `connection_status` TEXT NOT NULL,
                            `integration_type` TEXT NOT NULL,
                            `endpoint_url` TEXT NOT NULL,
                            `monitoring_enabled` INTEGER NOT NULL,
                            `monitoring_status` TEXT NOT NULL,
                            `data_availability` TEXT NOT NULL,
                            `data_quality_score` INTEGER NOT NULL,
                            `events_observed_count` INTEGER NOT NULL,
                            `category_coverage` TEXT NOT NULL,
                            `last_successful_observation_ms` INTEGER,
                            `last_attempted_observation_ms` INTEGER,
                            `latest_error` TEXT,
                            `error_history` TEXT NOT NULL,
                            `updated_at_ms` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_platforms_name` ON `platforms` (`name`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `virtual_categories` (
                            `category_id` TEXT NOT NULL PRIMARY KEY,
                            `display_name` TEXT NOT NULL,
                            `description` TEXT NOT NULL,
                            `created_at_ms` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `observation_records` (
                            `record_id` TEXT NOT NULL PRIMARY KEY,
                            `platform_id` TEXT NOT NULL,
                            `category_id` TEXT NOT NULL,
                            `source_event_id` TEXT,
                            `competition_name` TEXT,
                            `home_team` TEXT NOT NULL,
                            `away_team` TEXT NOT NULL,
                            `home_score` INTEGER,
                            `away_score` INTEGER,
                            `event_status` TEXT NOT NULL,
                            `verification_status` TEXT NOT NULL,
                            `collection_method` TEXT NOT NULL,
                            `source_reference` TEXT NOT NULL,
                            `raw_payload` TEXT NOT NULL,
                            `normalized_payload` TEXT NOT NULL,
                            `observed_at_ms` INTEGER NOT NULL,
                            `version` INTEGER NOT NULL,
                            `supersedes_record_id` TEXT,
                            FOREIGN KEY(`platform_id`) REFERENCES `platforms`(`platform_id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                            FOREIGN KEY(`category_id`) REFERENCES `virtual_categories`(`category_id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_records_platform_id` ON `observation_records` (`platform_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_records_category_id` ON `observation_records` (`category_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_records_observed_at_ms` ON `observation_records` (`observed_at_ms`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_observation_records_verification_status` ON `observation_records` (`verification_status`)")

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `command_logs` (
                            `command_id` TEXT NOT NULL PRIMARY KEY,
                            `user_id` TEXT NOT NULL,
                            `raw_command` TEXT NOT NULL,
                            `interpreted_intent` TEXT NOT NULL,
                            `target_platform` TEXT NOT NULL,
                            `target_category` TEXT NOT NULL,
                            `target_timeframe` TEXT NOT NULL,
                            `execution_status` TEXT NOT NULL,
                            `result_summary` TEXT NOT NULL,
                            `limitations` TEXT NOT NULL,
                            `evidence_refs` TEXT NOT NULL,
                            `executed_at_ms` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_logs_user_id` ON `command_logs` (`user_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_command_logs_executed_at_ms` ON `command_logs` (`executed_at_ms`)")

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `system_activities` (
                            `activity_id` TEXT NOT NULL PRIMARY KEY,
                            `activity_type` TEXT NOT NULL,
                            `platform_id` TEXT,
                            `category_id` TEXT,
                            `summary` TEXT NOT NULL,
                            `severity` TEXT NOT NULL,
                            `created_at_ms` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_system_activities_created_at_ms` ON `system_activities` (`created_at_ms`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_system_activities_platform_id` ON `system_activities` (`platform_id`)")

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `system_notifications` (
                            `notification_id` TEXT NOT NULL PRIMARY KEY,
                            `title` TEXT NOT NULL,
                            `message` TEXT NOT NULL,
                            `severity` TEXT NOT NULL,
                            `category` TEXT NOT NULL,
                            `is_read` INTEGER NOT NULL,
                            `is_cleared` INTEGER NOT NULL,
                            `audit_preserved` INTEGER NOT NULL,
                            `created_at_ms` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_system_notifications_created_at_ms` ON `system_notifications` (`created_at_ms`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_system_notifications_is_read` ON `system_notifications` (`is_read`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_system_notifications_is_cleared` ON `system_notifications` (`is_cleared`)")

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `app_settings` (
                            `setting_key` TEXT NOT NULL PRIMARY KEY,
                            `setting_value` TEXT NOT NULL,
                            `section` TEXT NOT NULL,
                            `updated_at_ms` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )

                    // Seed legacy v1 records that MUST survive v1 -> v11
                    db.execSQL(
                        """
                        INSERT INTO `platforms` VALUES (
                            'sportybet', 'SportyBet', 'NOT_CONFIGURED', 'MANUAL_IMPORT', '', 0, 'IDLE',
                            'PHASE_2_READY_UNVERIFIED', 0, 0, 'Scheduled Virtual, Instant Virtual, eFootball',
                            NULL, NULL, NULL, '', 1000
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO `virtual_categories` VALUES ('scheduled_virtual', 'Scheduled Virtual', 'Scheduled matches', 1000)"
                    )
                    db.execSQL(
                        "INSERT INTO `app_settings` VALUES ('general.timezone', 'UTC', 'GENERAL', 1000)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(v1Config).writableDatabase.close()

        // 2. Open with Room at version 12 using ALL registered migrations (1->2 through 11->12)
        val migratedDb = Room.databaseBuilder(ctx, OmegaDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .addMigrations(
                OmegaDatabase.MIGRATION_1_2,
                OmegaDatabase.MIGRATION_2_3,
                OmegaDatabase.MIGRATION_3_4,
                OmegaDatabase.MIGRATION_4_5,
                OmegaDatabase.MIGRATION_5_6,
                OmegaDatabase.MIGRATION_6_7,
                OmegaDatabase.MIGRATION_7_8,
                OmegaDatabase.MIGRATION_8_9,
                OmegaDatabase.MIGRATION_9_10,
                OmegaDatabase.MIGRATION_10_11,
                OmegaDatabase.MIGRATION_11_12
            )
            .build()

        try {
            val platform = migratedDb.platformDao().getById("sportybet")
            assertNotNull("Legacy v1 platform record must survive full 1->12 migration", platform)
            assertEquals("SportyBet", platform!!.name)
            assertEquals("UTC", migratedDb.appSettingDao().getAll().first { it.settingKey == "general.timezone" }.settingValue)

            val recordedVersions = migratedDb.schemaMigrationDao().getAll().map { it.migrationVersion }.toSet()
            assertEquals((2..12).toSet(), recordedVersions)
            assertTrue("Phase 10 model catalog must be seeded by MIGRATION_10_11", migratedDb.modelRegistryDao().getAll().size >= 4)
        } finally {
            migratedDb.close()
            ctx.deleteDatabase(dbName)
        }
    }

    @Test
    fun `production release config manifest permissions and navigation routes are consistent`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("com.aistudio.omegavfs.qxtmkr", BuildConfig.APPLICATION_ID)
        assertTrue(BuildConfig.VERSION_CODE >= 1)
        assertTrue(BuildConfig.VERSION_NAME.isNotBlank())

        // Verify all 22 navigation destinations have unique non-blank routes & titles
        val routes = NavDestination.entries.map { it.route }
        assertEquals("All NavDestination routes must be unique", routes.size, routes.toSet().size)
        assertTrue(routes.all { it.isNotBlank() })
        assertTrue(NavDestination.entries.all { it.title.isNotBlank() })

        // Verify manifest declares minimal permissions only (no dangerous storage or install permissions)
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        }
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(perms.contains(android.Manifest.permission.INTERNET))
        assertTrue(perms.contains(android.Manifest.permission.ACCESS_NETWORK_STATE))
        assertFalse(perms.contains("android.permission.READ_EXTERNAL_STORAGE"))
        assertFalse(perms.contains("android.permission.WRITE_EXTERNAL_STORAGE"))
        assertFalse(perms.contains("android.permission.MANAGE_EXTERNAL_STORAGE"))
        assertFalse(perms.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
    }

    @Test
    fun `clean install truthfully reports NOT_CONFIGURED platforms and NO_REAL_ELIGIBLE_DATA for ML`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "omega_phase12_truthfulness.db"
        ctx.deleteDatabase(dbName)
        val db = Room.databaseBuilder(ctx, OmegaDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .addCallback(object : androidx.room.RoomDatabase.Callback() {
                override fun onCreate(sqlDb: SupportSQLiteDatabase) {
                    super.onCreate(sqlDb)
                    OmegaDatabase.seedDayZero(sqlDb)
                }
            })
            .build()
        try {
            val platforms = db.platformDao().getAll()
            assertEquals(4, platforms.size)
            assertTrue(platforms.all { it.connectionStatus == PlatformConnectionStatus.NOT_CONFIGURED.name })
            assertEquals(0, db.historicalEventRecordDao().getTotalCount())

            // Assess ML dataset eligibility on clean vault -> must truthfully report NOT_TRAINABLE with 0 eligible records
            val coordinator = ModelGovernanceCoordinator(db)
            val (prepared, snapshot) = coordinator.assessAndPersistDataset(
                categoryScope = VirtualCategory.SCHEDULED_VIRTUAL.id,
                platformScope = "ALL",
                actorUid = "uid-audit",
                actorRole = com.example.data.model.UserRole.ANALYST
            ).getOrThrow()
            assertEquals(DatasetEligibilityStatus.NOT_TRAINABLE, prepared.eligibilityStatus)
            assertEquals(0, snapshot.eligibleRecordCount)
            assertTrue(prepared.blockingReasons.isNotEmpty())

            // Verify Stage B ML (XGBoost, LightGBM, CatBoost) and Stage C HMM remain PREPARED_BACKEND_ONLY
            val backendOnlyModels = db.modelRegistryDao().getAll().filter {
                it.executionStage == ExecutionStage.STAGE_B_ML.name || it.algorithmId == "HIDDEN_MARKOV_MODEL"
            }
            assertEquals(4, backendOnlyModels.size)
            assertTrue(backendOnlyModels.all { it.implementationStatus == ImplementationStatus.PREPARED_BACKEND_ONLY.name })
        } finally {
            db.close()
            ctx.deleteDatabase(dbName)
        }
    }
}
