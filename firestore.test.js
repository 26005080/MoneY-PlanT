const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

function validTransactionPayload(uid, overrides = {}) {
  const now = Date.now();
  return {
    userId: uid,
    type: "DEPOSIT",
    date: "2026-12-04",
    reason: "Salary",
    note: "Monthly cash saving",
    items: [
      { id: "item-1", kind: "NOTE", denomination: 1000, count: 2 },
      { id: "item-2", kind: "NOTE", denomination: 500, count: 3 },
    ],
    clientCreatedAt: now - 5000,
    clientUpdatedAt: now - 5000,
    createdAt: new Date(Date.now() - 1000),
    updatedAt: new Date(Date.now() - 1000),
    ...overrides,
  };
}

function validProfilePayload(uid, overrides = {}) {
  return {
    userId: uid,
    language: "bn",
    themeMode: "SYSTEM",
    oneTakaNoteEnabled: false,
    coinsEnabled: false,
    savingsGoalAmount: 100000,
    reminderEnabled: false,
    reminderFrequency: "OFF",
    reminderHour: 20,
    reminderMinute: 0,
    appLockEnabled: false,
    clientUpdatedAt: Date.now() - 1000,
    createdAt: new Date(Date.now() - 1000),
    updatedAt: new Date(Date.now() - 1000),
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write transactions or settings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx-1").set(validTransactionPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("profile").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("profile").set(validProfilePayload(ALICE_UID))
  );
});

test("Owner can create, list, get, partial update, tombstone, and delete own transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const txCol = aliceDb.collection("users").doc(ALICE_UID).collection("transactions");
  const payload = validTransactionPayload(ALICE_UID);

  await assertSucceeds(txCol.doc("tx-uuid-001").set(payload));
  await assertSucceeds(txCol.get());
  await assertSucceeds(txCol.doc("tx-uuid-001").get());

  // Partial update changing reason, items, clientUpdatedAt, updatedAt
  await assertSucceeds(
    txCol.doc("tx-uuid-001").update({
      reason: "Business",
      items: [{ id: "item-1", kind: "NOTE", denomination: 1000, count: 3 }],
      clientUpdatedAt: payload.clientCreatedAt + 2000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Tombstone soft delete update
  await assertSucceeds(
    txCol.doc("tx-uuid-001").update({
      deletedAt: payload.clientCreatedAt + 4000,
      clientUpdatedAt: payload.clientCreatedAt + 4000,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Hard delete (for Delete my cloud data)
  await assertSucceeds(txCol.doc("tx-uuid-001").delete());
});

test("Rejects shadow fields, invalid types, forged userId, immutable createdAt edit, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const txCol = aliceDb.collection("users").doc(ALICE_UID).collection("transactions");

  // Shadow/extra field
  await assertFails(
    txCol.doc("tx-shadow").set(validTransactionPayload(ALICE_UID, { isVerified: true }))
  );

  // @DocumentId `id` inside body
  await assertFails(
    txCol.doc("tx-with-id").set(validTransactionPayload(ALICE_UID, { id: "tx-with-id" }))
  );

  // Forged userId
  await assertFails(
    txCol.doc("tx-forged").set(validTransactionPayload(BOB_UID))
  );

  // Future timestamp
  await assertFails(
    txCol.doc("tx-future").set(validTransactionPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Valid create, then immutable createdAt / clientCreatedAt update must fail
  const basePayload = validTransactionPayload(ALICE_UID);
  await assertSucceeds(txCol.doc("tx-immut").set(basePayload));
  await assertFails(
    txCol.doc("tx-immut").update({
      clientCreatedAt: basePayload.clientCreatedAt + 100,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    txCol.doc("tx-immut").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Cross-user isolation blocks Alice from reading or writing Bob's transactions and profile", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("users").doc(BOB_UID).collection("transactions").doc("bob-tx").set(
      validTransactionPayload(BOB_UID)
    );
    await adminDb.collection("users").doc(BOB_UID).collection("settings").doc("profile").set(
      validProfilePayload(BOB_UID)
    );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("transactions").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("transactions").doc("bob-tx").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("transactions").doc("bob-tx").update({
      note: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("transactions").doc("bob-tx").delete());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("settings").doc("profile").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("settings").doc("profile").set(validProfilePayload(BOB_UID))
  );
});

test("Owner can create, update, read, and delete settings/profile only with valid schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("profile");

  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID)));
  await assertSucceeds(profileRef.get());
  await assertSucceeds(
    profileRef.update({
      language: "en",
      savingsGoalAmount: 250000,
      coinsEnabled: true,
      clientUpdatedAt: Date.now() - 500,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Invalid setting doc id
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("other").set(validProfilePayload(ALICE_UID))
  );

  // Invalid language enum
  await assertFails(
    profileRef.update({
      language: "fr",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertSucceeds(profileRef.delete());
});
