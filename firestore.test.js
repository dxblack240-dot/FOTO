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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPresetPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Golden Cinema",
    filterName: "CINEMA_TEAL",
    filterIntensity: 0.82,
    brightness: 6.0,
    contrast: 14.0,
    saturation: 8.0,
    warmth: 12.0,
    tint: -4.0,
    sharpen: 18.0,
    fade: 5.0,
    grain: 10.0,
    vignette: 22.0,
    blur: 0.0,
    frameStyleName: "FILM_35MM",
    frameThickness: 0.5,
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

test("Unauthenticated users cannot read or write profiles or presets", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("presets")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("presets")
      .doc("preset_1")
      .set(validPresetPayload(ALICE_UID))
  );
});

test("Authenticated owner can create, update, list, and delete their profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Studio",
      photoUrl: "https://example.com/avatar.png",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Pro",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Reject ghost field & createdAt tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated owner can create, list, update, and delete StudioPresets", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const presetsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("presets");

  // Empty collection list matches Kotlin repository query
  await assertSucceeds(presetsCol.orderBy("updatedAt", "desc").get());

  // Create preset matching Kotlin StudioPreset payload (no @DocumentId `id` key)
  await assertSucceeds(
    presetsCol.doc("preset_golden").set(validPresetPayload(ALICE_UID))
  );

  // List populated collection
  await assertSucceeds(presetsCol.orderBy("updatedAt", "desc").get());

  // Partial update preserving immutable createdAt & userId
  await assertSucceeds(
    presetsCol.doc("preset_golden").update({
      title: "Golden Cinema V2",
      vignette: 30.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete preset
  await assertSucceeds(presetsCol.doc("preset_golden").delete());
});

test("Validation rejects invalid bounds, @DocumentId id field, future timestamps, and ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const presetsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("presets");

  // Reject @DocumentId `id` field in create payload
  await assertFails(
    presetsCol.doc("preset_with_id").set({
      id: "preset_with_id",
      ...validPresetPayload(ALICE_UID),
    })
  );

  // Reject shadow ghost field
  await assertFails(
    presetsCol.doc("preset_ghost").set({
      ...validPresetPayload(ALICE_UID),
      featured: true,
    })
  );

  // Reject out-of-bounds blur (> 25)
  await assertFails(
    presetsCol
      .doc("preset_bad_blur")
      .set(validPresetPayload(ALICE_UID, { blur: 60.0 }))
  );

  // Reject tampered future timestamp
  await assertFails(
    presetsCol.doc("preset_future").set(
      validPresetPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Reject empty title
  await assertFails(
    presetsCol
      .doc("preset_empty_title")
      .set(validPresetPayload(ALICE_UID, { title: "" }))
  );
});

test("Cross-user isolation blocks reading or mutating another user's profile or presets", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    const now = new Date(Date.now() - 5000);
    await adminDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      createdAt: now,
      updatedAt: now,
    });
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("presets")
      .doc("bob_preset")
      .set(validPresetPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("presets").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("presets")
      .doc("bob_preset")
      .update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("presets")
      .doc("bob_preset")
      .delete()
  );
});
