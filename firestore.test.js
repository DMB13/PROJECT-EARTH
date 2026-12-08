const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("characters")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("shared_trades")
      .where("participantUids", "array-contains", ALICE_UID)
      .get()
  );
});

test("User settings: owner create, partial update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      language: "EN",
      highContrast: false,
      reducedMotion: false,
      colorBlindSafe: false,
      textScale: 1.0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      language: "SW",
      activeCharacterId: "chr_01",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      language: "EN",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Characters subcollection: Kotlin-aligned create, list, update, and @DocumentId guard", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 3000);

  const validCharacter = {
    userId: ALICE_UID,
    firstName: "Amani",
    surname: "Kagera",
    gender: "Non-binary",
    birthYear: 1998,
    nationality: "Tanzania",
    birthplace: "Kayanga",
    primaryLanguage: "SW",
    occupation: "Farmer",
    simIdCode: "SIM-TZ-8821",
    startLocationName: "Kayanga Central Market",
    latitude: -1.5236,
    longitude: 31.1408,
    elevationMeters: 1624.0,
    appearanceJson: "{\"skinTone\":3}",
    profileJson: "{\"education\":\"Secondary\"}",
    inventoryJson: "[]",
    createdAt: ts,
    updatedAt: ts,
  };

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("characters")
      .doc("chr_01")
      .set(validCharacter)
  );

  // Unfiltered subcollection list succeeds for owner
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("characters")
      .get()
  );

  // Partial position update succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("characters")
      .doc("chr_01")
      .update({
        latitude: -1.524,
        longitude: 31.1412,
        insideBuildingId: "bld_market_01",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject @DocumentId 'id' inside document payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("characters")
      .doc("chr_02")
      .set({ ...validCharacter, id: "chr_02" })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("characters")
      .doc("chr_03")
      .set({ ...validCharacter, createdAt: new Date(Date.now() + 60000) })
  );

  // Cross-user access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("characters")
      .get()
  );
});

test("Worlds subcollection: save and update simulation snapshot", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("kayanga_main")
      .set({
        userId: ALICE_UID,
        seed: 20261124,
        worldEpochMinutes: 480,
        timeScale: 60,
        weatherCondition: "CLEAR",
        temperatureC: 22.5,
        residentsJson: "[]",
        ledgerJson: "{}",
        legalCasesJson: "[]",
        eventLogJson: "[]",
        worldFlagsJson: "{}",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Seed is immutable
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("kayanga_main")
      .update({
        seed: 999,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("kayanga_main")
      .get()
  );
});

test("Shared trades: participant-scoped queries, state machine, and non-participant denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("shared_trades")
      .doc("trd_01")
      .set({
        senderUid: ALICE_UID,
        recipientUid: BOB_UID,
        participantUids: [ALICE_UID, BOB_UID],
        senderName: "Amani Kagera",
        itemName: "Kagera Coffee (kg)",
        quantity: 5,
        priceTzs: 25000,
        message: "Fresh harvest from Nyakahanga",
        status: "OPEN",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Aligned participant query succeeds
  await assertSucceeds(
    bobDb
      .collection("shared_trades")
      .where("participantUids", "array-contains", BOB_UID)
      .get()
  );

  // Unfiltered list fails
  await assertFails(aliceDb.collection("shared_trades").get());

  // Non-participant denied
  await assertFails(
    charlieDb.collection("shared_trades").doc("trd_01").get()
  );

  // Sender cannot accept their own offer
  await assertFails(
    aliceDb
      .collection("shared_trades")
      .doc("trd_01")
      .update({
        status: "ACCEPTED",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Recipient can accept
  await assertSucceeds(
    bobDb
      .collection("shared_trades")
      .doc("trd_01")
      .update({
        status: "ACCEPTED",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Terminal state lock: cannot update after ACCEPTED
  await assertFails(
    aliceDb
      .collection("shared_trades")
      .doc("trd_01")
      .update({
        status: "CANCELLED",
        updatedAt: new Date(Date.now() - 500),
      })
  );
});
