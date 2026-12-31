const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_farmer_1";
const BOB_UID = "bob_farmer_2";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot access any user subcollection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/plots`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/diagnoses`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/voiceNotes`).get());
});

test("Owner can CRUD FarmPlot with valid Kotlin-aligned payload and rejects invalid writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const nowPast = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/plots/plot_1`).set({
      userId: ALICE_UID,
      name: "North Tomato Bed",
      cropType: "Tomato",
      areaAcres: 2.5,
      soilType: "LOAM",
      moisturePercent: 48,
      growthStage: "Flowering",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Partial moisture update succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/plots/plot_1`).update({
      moisturePercent: 62,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/plots/plot_1`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/plots/plot_1`).update({ moisturePercent: 10 })
  );

  // Extra ghost field or @DocumentId `id` rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/plots/plot_2`).set({
      id: "plot_2",
      userId: ALICE_UID,
      name: "Bad Plot",
      cropType: "Corn",
      areaAcres: 1.0,
      soilType: "CLAY",
      moisturePercent: 50,
      growthStage: "Seedling",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/plots/plot_3`).set({
      userId: ALICE_UID,
      name: "Future Plot",
      cropType: "Wheat",
      areaAcres: 3.0,
      soilType: "SILT",
      moisturePercent: 40,
      growthStage: "Seedling",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: nowPast,
    })
  );

  // List own plots succeeds (even unfiltered under user path wildcard)
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/plots`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/plots`).get());
});

test("Owner can CRUD FarmTask, CropDiagnosis, and VoiceFieldNote", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const nowPast = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tasks/task_1`).set({
      userId: ALICE_UID,
      title: "Drip irrigate tomatoes",
      category: "IRRIGATION",
      plotName: "North Tomato Bed",
      dueDateLabel: "Today",
      completed: false,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tasks/task_1`).update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/diagnoses/diag_1`).set({
      userId: ALICE_UID,
      cropName: "Tomato",
      conditionName: "Early Blight",
      severity: "MODERATE",
      confidencePercent: 87,
      summary: "Dark concentric spots on lower leaves consistent with early blight.",
      symptoms: ["Concentric leaf spots", "Lower leaf yellowing"],
      organicTreatments: ["Apply copper fungicide or neem oil spray weekly"],
      chemicalTreatments: ["Chlorothalonil per label directions"],
      preventionTips: ["Mulch soil and avoid overhead watering"],
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/voiceNotes/note_1`).set({
      userId: ALICE_UID,
      title: "Morning Walk",
      transcript: "Spotted slight wilting on row four of the tomatoes near the fence.",
      sourceType: "LIVE_MIC",
      durationSeconds: 18,
      cropTag: "Tomato",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );
});
