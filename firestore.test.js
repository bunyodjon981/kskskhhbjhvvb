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
const ADMIN_UID = "admin_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "bunyodjon370@gmail.com",
    email_verified: true,
  });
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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("service_packages").where("active", "==", true).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(unauth.collection("ig_pool_accounts").where("active", "==", true).get());
});

test("User wallet profile: starts at 0, prevents self top-up, allows admin top-up & atomic refund", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const admDb = adminContext().firestore();
  const now = new Date(Date.now() - 1000);

  // Cannot create profile with non-zero balance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      activeIgUserId: "",
      activeIgUsername: "",
      activeIgProfilePic: "",
      balanceSom: 5000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid creation with 0 balance
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      activeIgUserId: "111",
      activeIgUsername: "alice_ig",
      activeIgProfilePic: "",
      balanceSom: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ balanceSom: 100 }));

  // Alice cannot top up her own balance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      balanceSom: 10000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can top up Alice's balance and send notification
  await assertSucceeds(
    admDb.collection("users").doc(ALICE_UID).update({
      balanceSom: 5000,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    admDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      title: "Hisob to'ldirildi",
      message: "+5000 so'm qo'shildi",
      amountDelta: 5000,
      newBalance: 5000,
      read: false,
      createdAt: new Date(Date.now() - 400),
    })
  );

  // Alice can deduct balance when creating a RUNNING order
  const batchCreate = aliceDb.batch();
  batchCreate.update(aliceDb.collection("users").doc(ALICE_UID), {
    balanceSom: 4000,
    updatedAt: new Date(Date.now() - 300),
  });
  batchCreate.set(aliceDb.collection("orders").doc("order_1"), {
    userId: ALICE_UID,
    serviceType: "VIDEO_LIKE",
    packageId: "default_like_5",
    packageTitle: "5 ta like",
    quantity: 5,
    completedCount: 0,
    totalPriceSom: 1000,
    refundedSom: 0,
    targetInput: "https://www.instagram.com/reel/ABC/",
    targetId: "123",
    targetTitle: "reel",
    targetPreviewUrl: "",
    commentMode: "",
    status: "RUNNING",
    actorAccountIds: [],
    createdAt: new Date(Date.now() - 300),
    updatedAt: new Date(Date.now() - 300),
  });
  await assertSucceeds(batchCreate.commit());

  // Atomic cancel + refund succeeds
  const batchRefund = aliceDb.batch();
  batchRefund.update(aliceDb.collection("orders").doc("order_1"), {
    status: "CANCELLED",
    refundedSom: 1000,
    updatedAt: new Date(Date.now() - 200),
  });
  batchRefund.update(aliceDb.collection("users").doc(ALICE_UID), {
    balanceSom: 5000,
    lastRefundOrderId: "order_1",
    updatedAt: new Date(Date.now() - 200),
  });
  await assertSucceeds(batchRefund.commit());

  // Terminal order cannot be mutated again by user
  await assertFails(
    aliceDb.collection("orders").doc("order_1").update({
      status: "RUNNING",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Service packages: admin manages catalog, users can only read active packages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const admDb = adminContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("service_packages").doc("pkg_1").set({
      serviceType: "VIDEO_LIKE",
      title: "5 ta like",
      quantity: 5,
      priceSom: 1000,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    admDb.collection("service_packages").doc("pkg_1").set({
      serviceType: "VIDEO_LIKE",
      title: "5 ta like",
      quantity: 5,
      priceSom: 1000,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("service_packages").where("active", "==", true).get());
  await assertFails(aliceDb.collection("service_packages").get());
});

test("Pool IG accounts: owner creates, anyone running order can deactivate expired session, cross-user hijack fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("ig_pool_accounts").doc("12345").set({
      igUserId: "12345",
      username: "alice_ig",
      fullName: "Alice",
      profilePicUrl: "",
      sessionId: "sess_abc",
      csrfToken: "csrf_abc",
      cookiesRaw: "sessionid=sess_abc;",
      addedByUid: ALICE_UID,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can query active pool accounts
  await assertSucceeds(bobDb.collection("ig_pool_accounts").where("active", "==", true).get());

  // Bob cannot overwrite Alice's sessionId
  await assertFails(
    bobDb.collection("ig_pool_accounts").doc("12345").update({
      sessionId: "hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob CAN deactivate an expired session
  await assertSucceeds(
    bobDb.collection("ig_pool_accounts").doc("12345").update({
      active: false,
      updatedAt: new Date(Date.now() - 400),
    })
  );
});
