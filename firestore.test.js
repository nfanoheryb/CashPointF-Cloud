const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_agent_1";
const BOB_UID = "bob_agent_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated users are denied access across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 5000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("closings").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      userId: ALICE_UID,
      dateKey: "2026-12-20",
      operator: "MVOLA",
      txType: "DEPOT",
      customerRef: "0341234567",
      amount: 50000,
      commission: 500,
      deviceId: "DEV_001",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Account profile create, partial update, immutable guards, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 2000);
  const profileRef = aliceDb.collection("users").doc(ALICE_UID).collection("account").doc("profile");

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      accountId: "CPF-102938",
      gmail: "alice@gmail.com",
      shopName: "CashPoint Analakely",
      passwordHash: "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
      passwordSalt: "BBBBBBBBBBBBBBBBBBBBBB==",
      openingCash: 500000,
      openingMvola: 300000,
      openingAirtel: 200000,
      openingOrange: 250000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed fields
  await assertSucceeds(
    profileRef.update({
      shopName: "CashPoint Analakely II",
      openingCash: 650000,
      updatedAt: updated,
    })
  );

  // Reject cross-user read & write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("account").doc("profile").update({
      shopName: "Hacked",
      updatedAt: updated,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: updated,
    })
  );

  // Reject shadow/ghost field
  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Reject future timestamp
  await assertFails(
    profileRef.update({
      shopName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Device sessions allow lifecycle updates (2-device takeover) and block cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);
  const now = new Date(Date.now() - 1000);
  const dev1Ref = aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("DEV_1");

  await assertSucceeds(
    dev1Ref.set({
      userId: ALICE_UID,
      deviceName: "Samsung SM-A546E",
      active: true,
      activatedAt: past,
      lastSeenAt: past,
    })
  );

  // List active devices matches Kotlin repository query
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").where("active", "==", true).get()
  );

  // Deactivate older device when 3rd device opens
  await assertSucceeds(
    dev1Ref.update({
      active: false,
      revokedByDeviceName: "Redmi Note 13",
      revokedAt: now,
      lastSeenAt: now,
    })
  );

  // Reject Bob reading or modifying Alice's devices
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("DEV_1").update({
      active: false,
    })
  );
});

test("Transactions enforce schema, hidden internal fields, optional omissions, and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const txRef = aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_abc_1");

  // Full Kotlin create payload including hidden internal fields (never shown on screen)
  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      dateKey: "2026-12-20",
      operator: "MVOLA",
      txType: "DEPOT",
      customerRef: "0341122334",
      amount: 100000,
      commission: 1000,
      note: "Dépôt client fidèle",
      smsRef: "MV20261220XYZ",
      internalNetDelta: 100000,
      internalAuditRate: 1.0,
      internalReserve: 100,
      internalBatchCode: "B-20261220",
      internalFormulaHash: "SHA256_OK_CHECK",
      internalSyncFlag: 1,
      deviceId: "DEV_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update
  await assertSucceeds(
    txRef.update({
      amount: 120000,
      commission: 1200,
      internalNetDelta: 120000,
      internalReserve: 120,
      updatedAt: updated,
    })
  );

  // List query
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );

  // Reject @DocumentId 'id' inside write payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_bad_id").set({
      id: "tx_bad_id",
      userId: ALICE_UID,
      dateKey: "2026-12-20",
      operator: "CASH",
      txType: "DEPOT",
      customerRef: "Client",
      amount: 5000,
      commission: 0,
      deviceId: "DEV_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject invalid operator enum or negative amount
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_bad_op").set({
      userId: ALICE_UID,
      dateKey: "2026-12-20",
      operator: "OTHER_NET",
      txType: "DEPOT",
      customerRef: "034",
      amount: 1000,
      commission: 0,
      deviceId: "DEV_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_neg").set({
      userId: ALICE_UID,
      dateKey: "2026-12-20",
      operator: "ORANGE",
      txType: "RETRAIT",
      customerRef: "032",
      amount: -5000,
      commission: 0,
      deviceId: "DEV_1",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Cross-user denial
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_abc_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_abc_1").delete());
});

test("Daily closings enforce dateKey match and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);
  const closingRef = aliceDb.collection("users").doc(ALICE_UID).collection("closings").doc("2026-12-20");

  await assertSucceeds(
    closingRef.set({
      userId: ALICE_UID,
      dateKey: "2026-12-20",
      countedCash: 550000,
      countedMvola: 250000,
      countedAirtel: 200000,
      countedOrange: 250000,
      totalCommission: 4500,
      variance: 0,
      note: "Balanced",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    closingRef.update({
      countedCash: 549000,
      variance: -1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Mismatched document ID vs dateKey must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("closings").doc("2026-12-21").set({
      userId: ALICE_UID,
      dateKey: "2026-12-20",
      countedCash: 1000,
      countedMvola: 0,
      countedAirtel: 0,
      countedOrange: 0,
      totalCommission: 0,
      variance: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("closings").doc("2026-12-20").get());
});
