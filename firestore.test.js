const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_operator_1";
const BOB_UID = "bob_operator_2";
const ADMIN_UID = "omega_super_admin";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("admins").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("platforms").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("commands").get());
});

test("User profile creation enforces READ_ONLY default and blocks self-escalation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "READ_ONLY",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin cannot self-assign ADMINISTRATOR or SUPER_ADMINISTRATOR
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
      role: "ADMINISTRATOR",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice cannot escalate her own role via update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "SUPER_ADMINISTRATOR",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-admin cannot list all users
  await assertFails(aliceDb.collection("users").get());
});

test("Bootstrapped admin email requires email_verified == true and enforces RBAC", async () => {
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "ukaeke@gmail.com",
    email_verified: false,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    spoofedAdminDb.collection("users").doc("spoof_uid").set({
      userId: "spoof_uid",
      email: "ukaeke@gmail.com",
      displayName: "Spoof",
      role: "SUPER_ADMINISTRATOR",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unverified account cannot even create a READ_ONLY profile with spoofed email
  await assertFails(
    spoofedAdminDb.collection("users").doc("spoof_uid").set({
      userId: "spoof_uid",
      email: "ukaeke@gmail.com",
      displayName: "Spoof",
      role: "READ_ONLY",
      createdAt: now,
      updatedAt: now,
    })
  );

  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "ukaeke@gmail.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    realAdminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: "ukaeke@gmail.com",
      displayName: "Omega Admin",
      role: "SUPER_ADMINISTRATOR",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    realAdminDb.collection("admins").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: "ukaeke@gmail.com",
      role: "SUPER_ADMINISTRATOR",
      grantedBy: "SYSTEM_BOOTSTRAP",
      createdAt: now,
    })
  );

  await assertSucceeds(realAdminDb.collection("users").get());

  // A previously provisioned administrator loses all privileged access when the
  // Firebase token no longer carries email_verified == true.
  const unverifiedAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "ukaeke@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(unverifiedAdminDb.collection("users").get());
  await assertFails(unverifiedAdminDb.collection("admins").get());
  await assertFails(
    unverifiedAdminDb.collection("admins").doc("another_admin").set({
      userId: "another_admin",
      email: "another@example.com",
      role: "ADMINISTRATOR",
      grantedBy: ADMIN_UID,
      createdAt: now,
    })
  );

  // Provision Alice as READ_ONLY, then verify Super Admin promotes her to ADMINISTRATOR
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "READ_ONLY",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    realAdminDb.collection("users").doc(ALICE_UID).update({
      role: "ADMINISTRATOR",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    realAdminDb.collection("admins").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      role: "ADMINISTRATOR",
      grantedBy: ADMIN_UID,
      createdAt: now,
    })
  );

  // Regular ADMINISTRATOR (Alice) cannot self-escalate to SUPER_ADMINISTRATOR
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "SUPER_ADMINISTRATOR",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Regular ADMINISTRATOR (Alice) cannot demote or delete the bootstrapped SUPER_ADMINISTRATOR
  await assertFails(
    aliceDb.collection("users").doc(ADMIN_UID).update({
      role: "READ_ONLY",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(aliceDb.collection("admins").doc(ADMIN_UID).delete());
});

test("Cross-user isolation on platforms, commands, settings, and append-only audit_logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  // Alice creates her profile so audit role parity checks against her real stored role
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "READ_ONLY",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice writes her own platform, command, setting, and audit log
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("sportybet").set({
      platformId: "sportybet",
      name: "SportyBet",
      connectionStatus: "NOT_CONFIGURED",
      integrationType: "PERMITTED_MANUAL_IMPORT_OR_ENDPOINT",
      endpointUrl: "",
      monitoringEnabled: false,
      monitoringStatus: "IDLE",
      dataAvailability: "PHASE_2_PENDING",
      dataQualityScore: 0,
      eventsObservedCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("commands").doc("cmd_1").set({
      userId: ALICE_UID,
      rawCommand: "Show system status",
      interpretedIntent: "SYSTEM_STATUS",
      targetPlatform: "ALL",
      targetCategory: "UNSPECIFIED",
      targetTimeframe: "CURRENT",
      executionStatus: "EXECUTED",
      resultSummary: "4 platforms registered, 0 connected.",
      limitations: "Phase 1 foundation.",
      evidenceRefs: "platforms:4",
      createdAt: now,
    })
  );

  // Commands are immutable (update denied)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("commands").doc("cmd_1").update({
      resultSummary: "Tampered",
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("general_timezone").set({
      settingKey: "general.timezone",
      settingValue: "UTC",
      section: "GENERAL",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("audit_1").set({
      actorUid: ALICE_UID,
      actorRole: "READ_ONLY",
      action: "CONNECTION_TESTED",
      targetType: "PLATFORM",
      targetId: "sportybet",
      outcome: "NOT_CONFIGURED",
      details: "No endpoint configured.",
      createdAt: now,
    })
  );

  // Audit log cannot spoof actorRole
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("audit_spoof").set({
      actorUid: ALICE_UID,
      actorRole: "SUPER_ADMINISTRATOR",
      action: "FAKE_ADMIN_ACTION",
      targetType: "PLATFORM",
      targetId: "sportybet",
      outcome: "SUCCESS",
      details: "Spoofed role",
      createdAt: now,
    })
  );

  // Audit logs are strictly append-only (update and delete denied even for owner)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("audit_1").update({
      outcome: "TAMPERED",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("audit_1").delete()
  );

  // Bob cannot read or write Alice's data
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("platforms").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("commands").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("settings").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("audit_logs").get());

  // Ghost field / Shadow Update rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("sportybet").update({
      ghostField: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Phase 2 platform status transitions & fields accepted (while invalid status is rejected)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("sportybet").update({
      connectionStatus: "HTTP_REACHABLE",
      platformCategory: "SPORTSBOOK_VIRTUAL_HUB",
      isEnabled: true,
      reliabilityScore: 45,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("sportybet").update({
      connectionStatus: "DATA_VERIFIED",
      reliabilityScore: 100,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("platforms").doc("sportybet").update({
      connectionStatus: "FAKE_STATUS",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Phase 11: Audit logs before profile creation restrict actorRole to READ_ONLY", async () => {
  const newUserUid = "brand_new_uid";
  const newUserDb = testEnv.authenticatedContext(newUserUid, {
    email: "newuser@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  // Without /users/{uid}, READ_ONLY audit log is permitted
  await assertSucceeds(
    newUserDb.collection("users").doc(newUserUid).collection("audit_logs").doc("audit_pre_ro").set({
      actorUid: newUserUid,
      actorRole: "READ_ONLY",
      action: "FIRST_LOGIN",
      targetType: "SESSION",
      targetId: newUserUid,
      outcome: "SUCCESS",
      details: "Pre-profile READ_ONLY log",
      createdAt: now,
    })
  );

  // Without /users/{uid}, spoofing ADMINISTRATOR or SUPER_ADMINISTRATOR must fail
  await assertFails(
    newUserDb.collection("users").doc(newUserUid).collection("audit_logs").doc("audit_pre_admin").set({
      actorUid: newUserUid,
      actorRole: "ADMINISTRATOR",
      action: "SPOOFED_ADMIN",
      targetType: "SYSTEM",
      targetId: "omega",
      outcome: "SUCCESS",
      details: "Attempted pre-profile role spoofing",
      createdAt: now,
    })
  );
  await assertFails(
    newUserDb.collection("users").doc(newUserUid).collection("audit_logs").doc("audit_pre_super").set({
      actorUid: newUserUid,
      actorRole: "SUPER_ADMINISTRATOR",
      action: "SPOOFED_SUPER",
      targetType: "SYSTEM",
      targetId: "omega",
      outcome: "SUCCESS",
      details: "Attempted pre-profile super admin spoofing",
      createdAt: now,
    })
  );
});
