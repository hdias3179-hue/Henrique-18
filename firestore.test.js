const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_viral_01";
const BOB_UID = "bob_viral_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(uid, ts) {
  return {
    userId: uid,
    title: "Podcast Tech #42",
    sourceUri: "content://media/external/video/media/101",
    sourceFileName: "podcast_42.mp4",
    durationMs: 180000,
    width: 1920,
    height: 1080,
    aiProvider: "GEMINI_FIREBASE",
    aiModel: "gemini-4-hydrogen",
    language: "pt-BR",
    targetDurationSec: 30,
    analysisSummary: "3 momentos virais identificados.",
    exportedCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validCutPayload(uid, projectId, ts) {
  return {
    userId: uid,
    projectId: projectId,
    title: "O segredo da IA em 2026",
    category: "VIRAL",
    viralScore: 94,
    hookReason: "Gancho forte nos primeiros 3 segundos.",
    startMs: 12000,
    endMs: 42000,
    aspectRatio: "NINE_SIXTEEN",
    cropOffsetX: 0.0,
    cropOffsetY: 0.0,
    zoomScale: 1.0,
    captionsEnabled: true,
    captionFont: "SPACE_GROTESK",
    captionColorHex: "#FFFFFF",
    highlightColorHex: "#00D4FF",
    captionSizeSp: 22,
    captionPosition: "BOTTOM",
    captions: [
      {
        startMs: 0,
        endMs: 2500,
        text: "Esse detalhe muda tudo no vídeo",
        keywords: ["detalhe", "tudo"],
      },
    ],
    createdAt: ts,
    updatedAt: ts,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write projects or cuts", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID, ts))
  );
});

test("Authenticated owner can create, list, update project and cuts, and rejects invalid/shadow writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const projectRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("proj_1");

  await assertSucceeds(projectRef.set(validProjectPayload(ALICE_UID, ts)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  // Create cut under existing project
  const cutRef = projectRef.collection("cuts").doc("cut_1");
  await assertSucceeds(cutRef.set(validCutPayload(ALICE_UID, "proj_1", ts)));
  await assertSucceeds(projectRef.collection("cuts").get());

  // Partial update on cut (framing + captions)
  await assertSucceeds(
    cutRef.update({
      aspectRatio: "ONE_ONE",
      cropOffsetX: 0.25,
      zoomScale: 1.4,
      captionFont: "BEBAS_NEUE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_shadow")
      .set({
        ...validProjectPayload(ALICE_UID, ts),
        isAdmin: true,
      })
  );

  // Reject @DocumentId "id" field in payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_id")
      .set({
        ...validProjectPayload(ALICE_UID, ts),
        id: "proj_id",
      })
  );

  // Reject immutable createdAt update
  await assertFails(
    projectRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_future")
      .set(validProjectPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );
});

test("Cross-user access to projects and cuts is denied", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .set(validProjectPayload(BOB_UID, ts));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .collection("cuts")
      .doc("bob_cut")
      .set(validCutPayload(BOB_UID, "bob_proj", ts));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .collection("cuts")
      .doc("bob_cut")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .update({ title: "Hacked", updatedAt: new Date(Date.now() - 1000) })
  );
});
