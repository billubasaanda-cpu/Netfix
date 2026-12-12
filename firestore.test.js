const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_netfix_123";
const BOB_UID = "bob_netfix_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    displayName: "Gamer Alice",
    preferredGame: "bgmi",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validReportPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    gameProfileId: "bgmi",
    gameDisplayName: "BGMI",
    transportLabel: "5G NR",
    repairCompleted: true,
    beforeHealthScore: 54,
    afterHealthScore: 88,
    beforePingMs: 112,
    afterPingMs: 42,
    beforeJitterMs: 28,
    afterJitterMs: 7,
    beforePacketLoss: 12,
    afterPacketLoss: 0,
    beforeDnsMs: 135,
    afterDnsMs: 29,
    totalIssuesDetected: 3,
    fixedCount: 2,
    partialCount: 1,
    manualCount: 0,
    cannotFixCount: 0,
    summaryNote: "Health +34% • 2 fixed, 1 partial, 0 manual",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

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

test("Unauthenticated users are denied all profile and scan_reports reads/writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scan_reports").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scan_reports")
      .doc("rep_1")
      .set(validReportPayload(ALICE_UID))
  );
});

test("Owner can create, read, and partially update their UserProfile; immutable and ghost fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID)));
  await assertSucceeds(profileRef.get());

  // Partial update of preferredGame & updatedAt succeeds
  await assertSucceeds(
    profileRef.update({
      preferredGame: "valorant",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field ("role")
  await assertFails(
    profileRef.update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid enum value
  await assertFails(
    profileRef.update({
      preferredGame: "unknown_game",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .update({
        preferredGame: "minecraft",
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Listing /users collection is denied
  await assertFails(aliceDb.collection("users").get());
});

test("Owner can create, list (including empty), update summaryNote, and delete scan_reports", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const reportsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("scan_reports");

  // Listing an empty user-scoped subcollection must succeed
  await assertSucceeds(reportsCol.orderBy("createdAt", "desc").limit(50).get());

  // Full report with optional latency fields present
  await assertSucceeds(reportsCol.doc("rep_1").set(validReportPayload(ALICE_UID)));

  // Offline scan payload where optional ping/jitter/dns fields are omitted (matching Kotlin .filterValues { it != null })
  const offlinePayload = validReportPayload(ALICE_UID, {
    repairCompleted: false,
    beforeHealthScore: 0,
    afterHealthScore: 0,
  });
  delete offlinePayload.beforePingMs;
  delete offlinePayload.afterPingMs;
  delete offlinePayload.beforeJitterMs;
  delete offlinePayload.afterJitterMs;
  delete offlinePayload.beforeDnsMs;
  delete offlinePayload.afterDnsMs;
  await assertSucceeds(reportsCol.doc("rep_offline").set(offlinePayload));

  // Query matching Kotlin repository: orderBy("createdAt", DESCENDING).limit(50)
  await assertSucceeds(reportsCol.orderBy("createdAt", "desc").limit(50).get());

  // Partial update of summaryNote succeeds
  await assertSucceeds(
    reportsCol.doc("rep_1").update({
      summaryNote: "Updated after Gemini AI review",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject @DocumentId 'id' inside payload (schema parity)
  await assertFails(
    reportsCol.doc("rep_bad_id").set(validReportPayload(ALICE_UID, { id: "rep_bad_id" }))
  );

  // Reject out-of-range health score
  await assertFails(
    reportsCol.doc("rep_bad_score").set(validReportPayload(ALICE_UID, { afterHealthScore: 150 }))
  );

  // Reject owner spoofing inside payload
  await assertFails(
    reportsCol.doc("rep_spoof").set(validReportPayload(BOB_UID))
  );

  // Owner delete succeeds
  await assertSucceeds(reportsCol.doc("rep_1").delete());
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID));
    await adminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scan_reports")
      .doc("alice_rep")
      .set(validReportPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("scan_reports").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scan_reports")
      .doc("alice_rep")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scan_reports")
      .doc("alice_rep")
      .delete()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scan_reports")
      .doc("bob_inject")
      .set(validReportPayload(BOB_UID))
  );
});
