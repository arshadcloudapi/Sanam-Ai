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
const ADMIN_UID = "arshad_admin_789";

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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("app_config").doc("public").get());
  await assertFails(unauthDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      preferredLanguage: "ENGLISH",
      voiceEnabled: true,
      speechRate: 1.0,
      aiCharacterMode: "DUO",
      hasPersonalApiKey: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("UserProfile: owner can create and partially update; cross-user & ghost fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  // Valid create (no optional null fields, matches Kotlin toMap())
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Khan",
      email: "alice@example.com",
      preferredLanguage: "URDU",
      voiceEnabled: true,
      speechRate: 1.0,
      aiCharacterMode: "DUO",
      hasPersonalApiKey: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "ROMAN_URDU",
      hasPersonalApiKey: true,
      apiKeyLastFour: "9XyZ",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject ghost field / role escalation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject listing users collection
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("PrivateApiSetting: owner isolated, only gemini_api allowed, non-listable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("private_settings")
      .doc("gemini_api")
      .set({
        userId: ALICE_UID,
        encryptedKeyBlob: "v1:iv:cipherpayload",
        keyHint: "AIza••••9XyZ",
        connectionStatus: "CONNECTED",
        usePersonalKey: true,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("private_settings")
      .doc("gemini_api")
      .update({
        connectionStatus: "INVALID_KEY",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject listing private_settings
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("private_settings")
      .get()
  );

  // Reject arbitrary setting doc id
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("private_settings")
      .doc("other_doc")
      .set({
        userId: ALICE_UID,
        encryptedKeyBlob: "abc",
        keyHint: "1234",
        connectionStatus: "NOT_TESTED",
        usePersonalKey: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Cross-user read denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("private_settings")
      .doc("gemini_api")
      .get()
  );
});

test("ChatSessions and Messages: owner CRUD and parent-session gate enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  // Orphan message without parent session fails
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chat_sessions")
      .doc("session_1")
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        sessionId: "session_1",
        role: "USER",
        text: "Salam Sanam!",
        language: "ROMAN_URDU",
        modelSource: "FIREBASE_AI",
        createdAt: ts,
      })
  );

  // Create parent session
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chat_sessions")
      .doc("session_1")
      .set({
        userId: ALICE_UID,
        title: "Morning Chat",
        language: "ROMAN_URDU",
        lastMessagePreview: "Salam Sanam!",
        messageCount: 1,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Create message under existing session
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chat_sessions")
      .doc("session_1")
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        sessionId: "session_1",
        role: "USER",
        text: "Salam Sanam!",
        language: "ROMAN_URDU",
        modelSource: "FIREBASE_AI",
        createdAt: ts,
      })
  );

  // Owner list succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chat_sessions")
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chat_sessions")
      .doc("session_1")
      .collection("messages")
      .get()
  );

  // Message updates are forbidden (immutable)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chat_sessions")
      .doc("session_1")
      .collection("messages")
      .doc("msg_1")
      .update({ text: "Tampered" })
  );

  // Cross-user chat access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chat_sessions")
      .get()
  );
});

test("AppConfig & Admin isolation: regular users can only read app_config/public", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(ADMIN_UID).set({ role: "owner" });
    await db.collection("app_config").doc("public").set({
      latestVersionCode: 2,
      latestVersionName: "1.1.0",
      mandatoryUpdate: false,
      whatsNew: "Faster Urdu voice & Gemini updates",
      apkDownloadUrl: "https://example.com/sanam-ai.apk",
      announcementActive: true,
      announcementTitle: "Welcome to SANAM AI",
      announcementMessage: "Urdu, Roman Urdu & English supported!",
      voiceEnabled: true,
      whatsappEnabled: true,
      whatsappSupportNumber: "+923001234567",
      whatsappDefaultMessage: "Assalam-o-Alaikum SANAM AI Support",
      maintenanceMode: false,
      updatedAt: new Date(Date.now() - 2000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Regular user can read public config
  await assertSucceeds(aliceDb.collection("app_config").doc("public").get());
  // Regular user cannot list app_config or write to it or read admins
  await assertFails(aliceDb.collection("app_config").get());
  await assertFails(
    aliceDb.collection("app_config").doc("public").update({
      maintenanceMode: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceDb.collection("admins").doc(ADMIN_UID).get());

  // Admin from ARSHAD ADMIN PANEL can update app_config/public
  await assertSucceeds(
    adminDb.collection("app_config").doc("public").update({
      latestVersionCode: 3,
      latestVersionName: "1.2.0",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
