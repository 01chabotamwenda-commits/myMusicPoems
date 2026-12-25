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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPoemPayload(userId, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId,
    songTitle: "Harbor Lanterns",
    artist: "Claire Mercer",
    originalLyrics: "Golden light across the bay\nI watch the tide pull out again\nPull out again, pull out again",
    poemTitle: "Lanterns for the Leaving Tide",
    detectedMood: "Nostalgic",
    selectedMood: "MATCH_SONG",
    finalMood: "Nostalgic",
    poeticForm: "Lyric Stanzas",
    poemBody: "Golden light folds over the bay,\nwhile the patient tide withdraws its promise.",
    stanzas: ["Golden light folds over the bay,\nwhile the patient tide withdraws its promise."],
    repetitionNote: "Distilled the three-line refrain into a single closing cadence.",
    recitationNotes: "Read softly with unhurried phrasing, letting 'bay' linger.",
    pauseMarks: ["Unhurried opening; let silence settle after the final line."],
    suggestedRate: 0.88,
    suggestedPitch: 0.94,
    liked: false,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated user: cannot read or write poems", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("poems").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("poems").doc("poem_1")
      .set(validPoemPayload(ALICE_UID))
  );
});

test("Authenticated owner: valid create, list (including empty), favorite toggle, reshape update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const poemsRef = aliceDb.collection("users").doc(ALICE_UID).collection("poems");

  // Empty subcollection list must succeed
  await assertSucceeds(poemsRef.get());

  // Create without @DocumentId 'id' field
  await assertSucceeds(poemsRef.doc("poem_1").set(validPoemPayload(ALICE_UID)));

  // List matches repository query
  await assertSucceeds(poemsRef.get());

  // Toggle favorite partial update
  await assertSucceeds(
    poemsRef.doc("poem_1").update({
      liked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reshape mood partial update preserving createdAt
  await assertSucceeds(
    poemsRef.doc("poem_1").update({
      poemTitle: "Ashes on the Tide",
      selectedMood: "Melancholic",
      finalMood: "Melancholic",
      poeticForm: "Free Verse",
      poemBody: "The amber dims across the bay,\nquiet water keeping what I could not.",
      stanzas: ["The amber dims across the bay,\nquiet water keeping what I could not."],
      repetitionNote: "Softened the echo into a solitary closing image.",
      recitationNotes: "Lower your tone slightly and pause generously at each comma.",
      pauseMarks: ["Whispered breath before 'quiet water'."],
      suggestedRate: 0.80,
      suggestedPitch: 0.90,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete succeeds for owner
  await assertSucceeds(poemsRef.doc("poem_1").delete());
});

test("Security bounds: reject cross-user access, shadow fields, @DocumentId id, future timestamps, and immutable field mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).collection("poems").doc("bob_poem")
      .set(validPoemPayload(BOB_UID));
  });

  // Cross-user read/list/write/delete denied
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("poems").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("poems").doc("bob_poem").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("poems").doc("bob_poem").update({
    liked: true,
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("poems").doc("bob_poem").delete());

  // Spoofed userId denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("poems").doc("spoofed")
      .set(validPoemPayload(BOB_UID))
  );

  // Shadow field denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("poems").doc("shadow")
      .set(validPoemPayload(ALICE_UID, { adminFlag: true }))
  );

  // Writing @DocumentId 'id' inside document map denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("poems").doc("has_id")
      .set(validPoemPayload(ALICE_UID, { id: "has_id" }))
  );

  // Future timestamp denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("poems").doc("future_ts")
      .set(validPoemPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Mutating createdAt denied on update
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("poems").doc("bob_poem").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Out-of-bounds suggestedRate denied
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("poems").doc("bob_poem").update({
      suggestedRate: 2.5,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Invalid doc ID denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("poems").doc("bad id with spaces!")
      .set(validPoemPayload(ALICE_UID))
  );
});
