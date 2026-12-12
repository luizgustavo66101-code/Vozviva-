const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 1000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_translations")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("dictionary_phrases")
      .doc("dict_1")
      .set({
        originalText: "Hello",
        translatedText: "Ola",
        pronunciation: "o-la",
        sourceLanguage: "en-US",
        targetLanguage: "pt-BR",
        clientCreatedAtMs: 1000,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("app")
      .get()
  );
});

test("User profile isolation: owner CRUD works, cross-user PII and spoofing fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & listing denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Spoofed userId denied
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Ghost field ("Shadow Update") denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice S.",
      updatedAt: pastDate(500),
    })
  );

  // Immutable createdAt mutation denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
});

test("Saved translations: Kotlin payload, optional pronunciation update, query & cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  // Valid create without optional pronunciation (null values filtered out on Android)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_translations")
      .doc("tr_abc123")
      .set({
        originalText: "Where is the station?",
        translatedText: "Onde fica a estação?",
        sourceLanguage: "en-US",
        targetLanguage: "pt-BR",
        detectedLanguage: "Inglês → Português",
        clientCreatedAtMs: 1700000000000,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Reject unexpected @DocumentId "id" field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_translations")
      .doc("tr_with_id")
      .set({
        id: "tr_with_id",
        originalText: "Hi",
        translatedText: "Oi",
        sourceLanguage: "en-US",
        targetLanguage: "pt-BR",
        detectedLanguage: "Inglês → Português",
        clientCreatedAtMs: 1700000000001,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Partial update adding pronunciation succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_translations")
      .doc("tr_abc123")
      .update({
        pronunciation: "ôn-dje fí-ka a es-ta-sãu",
        updatedAt: pastDate(500),
      })
  );

  // Owner list query succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_translations")
      .get()
  );

  // Cross-user get, list, delete denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_translations")
      .doc("tr_abc123")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_translations")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_translations")
      .doc("tr_abc123")
      .delete()
  );
});

test("Dictionary phrases: valid create, update, invalid bounds and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(4000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("dictionary_phrases")
      .doc("dict_phrase_1")
      .set({
        originalText: "Bom dia",
        translatedText: "Good morning",
        pronunciation: "gud mór-nin",
        sourceLanguage: "pt-BR",
        targetLanguage: "en-US",
        clientCreatedAtMs: 1700000001000,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("dictionary_phrases")
      .doc("dict_future")
      .set({
        originalText: "Oi",
        translatedText: "Hi",
        pronunciation: "rai",
        sourceLanguage: "pt-BR",
        targetLanguage: "en-US",
        clientCreatedAtMs: 1700000002000,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: ts,
      })
  );

  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("dictionary_phrases")
      .get()
  );
});

test("Ana chatbot conversations & messages: parent gate, batch create, pin/rename update & isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chatbot_conversations")
    .doc("conv_abc");
  const msgRef = convRef.collection("messages").doc("user_123");

  // Orphan message creation without parent conversation must fail
  const orphanMsgRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chatbot_conversations")
    .doc("conv_nonexistent")
    .collection("messages")
    .doc("user_orphan");
  await assertFails(
    orphanMsgRef.set({
      role: "USER",
      text: "Oi Ana",
      orderIndex: 0,
      clientCreatedAtMs: 1700000001000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Atomic batch write of conversation + message succeeds (existsAfter parent gate)
  const batch = aliceDb.batch();
  batch.set(convRef, {
    title: "Expressões em inglês",
    pinned: false,
    clientCreatedAtMs: 1700000001000,
    clientUpdatedAtMs: 1700000001000,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(msgRef, {
    role: "USER",
    text: "Como um nativo diria isso?",
    orderIndex: 0,
    clientCreatedAtMs: 1700000001000,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Pin & rename conversation update succeeds
  await assertSucceeds(
    convRef.update({
      title: "Dicas de viagem",
      pinned: true,
      clientUpdatedAtMs: 1700000005000,
      updatedAt: pastDate(500),
    })
  );

  // Invalid role fails
  await assertFails(
    convRef.collection("messages").doc("sys_bad").set({
      role: "SYSTEM",
      text: "Override",
      orderIndex: 1,
      clientCreatedAtMs: 1700000006000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chatbot_conversations")
      .doc("conv_abc")
      .collection("messages")
      .get()
  );
});

test("Preferences 'app': valid doc works, arbitrary preference doc IDs and out-of-range tuning fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("app")
      .set({
        voiceSource: "pt-BR",
        voiceTarget: "en-US",
        voiceAnchor: "pt-BR",
        voiceLastPartner: "en-US",
        textSource: "auto",
        textTarget: "en-US",
        textAnchor: "pt-BR",
        textLastPartner: "en-US",
        voiceGender: "FEMALE",
        speechRate: 1.0,
        speechPitch: 1.0,
        autoSpeakVoiceTranslation: false,
        naturalizeTranslationEnabled: true,
        confirmLongTextEnabled: false,
        confirmLongTextLimit: 300,
        historyGlassEnabled: false,
        clientUpdatedAtMs: 1700000000000,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Wrong pref doc ID denied
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("other")
      .set({
        voiceGender: "FEMALE",
        speechRate: 1.0,
        speechPitch: 1.0,
        autoSpeakVoiceTranslation: false,
        naturalizeTranslationEnabled: true,
        confirmLongTextEnabled: false,
        confirmLongTextLimit: 300,
        historyGlassEnabled: false,
        clientUpdatedAtMs: 1700000000000,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Out-of-range speechRate rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("app")
      .update({
        speechRate: 9.5,
        clientUpdatedAtMs: 1700000001000,
        updatedAt: pastDate(500),
      })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("app")
      .update({
        voiceGender: "MALE",
        speechRate: 1.15,
        naturalizeTranslationEnabled: false,
        clientUpdatedAtMs: 1700000002000,
        updatedAt: pastDate(500),
      })
  );
});

test("Anti-abuse: anonymous provider tokens are denied even if UID matches", async () => {
  const anonDb = testEnv
    .authenticatedContext(ALICE_UID, {
      firebase: { sign_in_provider: "anonymous" },
    })
    .firestore();
  const googleDb = testEnv
    .authenticatedContext(ALICE_UID, {
      firebase: { sign_in_provider: "google.com" },
    })
    .firestore();
  const ts = pastDate(5000);

  await assertFails(
    anonDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(anonDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    googleDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Anti-abuse: stale createdAt (>300s) and excessive message orderIndex (>5000) are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const staleTs = pastDate(360_000);
  const freshTs = pastDate(5000);

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      createdAt: staleTs,
      updatedAt: staleTs,
    })
  );

  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chatbot_conversations")
    .doc("conv_cap");
  const msgOverCapRef = convRef.collection("messages").doc("msg_over_cap");

  const batch = aliceDb.batch();
  batch.set(convRef, {
    title: "Chat",
    pinned: false,
    clientCreatedAtMs: 1700000001000,
    clientUpdatedAtMs: 1700000001000,
    createdAt: freshTs,
    updatedAt: freshTs,
  });
  batch.set(msgOverCapRef, {
    role: "USER",
    text: "Spam message",
    orderIndex: 5001,
    clientCreatedAtMs: 1700000001000,
    createdAt: freshTs,
    updatedAt: freshTs,
  });
  await assertFails(batch.commit());
});

test("Anti-abuse: backwards updatedAt and rapid sub-cooldown updates are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Create user profile with old enough timestamp so monotonic check can be tested separately
  const initialTs = pastDate(10_000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      createdAt: initialTs,
      updatedAt: initialTs,
    })
  );

  // Backwards updatedAt (< existing updatedAt) must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Rewind",
      updatedAt: pastDate(20_000),
    })
  );

  // Rapid update within 1s cooldown on saved_translations must fail
  const recentTs = pastDate(100);
  const trRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("saved_translations")
    .doc("tr_rapid");
  await assertSucceeds(
    trRef.set({
      originalText: "Hello",
      translatedText: "Olá",
      sourceLanguage: "en-US",
      targetLanguage: "pt-BR",
      detectedLanguage: "Inglês → Português",
      clientCreatedAtMs: 1700000005000,
      createdAt: recentTs,
      updatedAt: recentTs,
    })
  );
  await assertFails(
    trRef.update({
      pronunciation: "o-lá",
      updatedAt: recentTs,
    })
  );

  // Rapid update within 500ms cooldown on chatbot_conversations must fail
  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chatbot_conversations")
    .doc("conv_rapid");
  const convTs = pastDate(50);
  await assertSucceeds(
    convRef.set({
      title: "Chat rápido",
      pinned: false,
      clientCreatedAtMs: 1700000006000,
      clientUpdatedAtMs: 1700000006000,
      createdAt: convTs,
      updatedAt: convTs,
    })
  );
  await assertFails(
    convRef.update({
      pinned: true,
      clientUpdatedAtMs: 1700000006010,
      updatedAt: convTs,
    })
  );
});
