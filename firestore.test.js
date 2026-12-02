const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_001";
const BOB_UID = "bob_user_002";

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

const pastDate = (offsetMs = 5000) => new Date(Date.now() - offsetMs);

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/transactions`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/accounts`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/creditCards`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/loans`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/budgets`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/alerts`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/preferences`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_1").set({
      userId: ALICE_UID,
      merchant: "Coffee",
      amount: 5.5,
      type: "EXPENSE",
      category: "Dining",
      accountLabel: "Checking",
      transactionEpochMs: Date.now() - 1000,
      source: "MANUAL",
      notes: "",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Owner can create, list, update, and delete transactions matching Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const txRef = aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_101");

  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      merchant: "Whole Foods Market",
      amount: 84.25,
      type: "EXPENSE",
      category: "Groceries",
      accountLabel: "Sapphire Visa",
      transactionEpochMs: Date.now() - 3600000,
      source: "GMAIL",
      notes: "Imported from Gmail alert",
      gmailMessageId: "gmail_msg_abc123",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching repository snapshot listener
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).orderBy("transactionEpochMs", "desc").get()
  );

  // Partial update preserves createdAt and userId
  await assertSucceeds(
    txRef.update({
      category: "Dining",
      notes: "Updated note",
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost/extra fields (shadow update test)
  await assertFails(
    txRef.update({
      isVerified: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    txRef.update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Reject tampered future timestamp on create
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_future").set({
      userId: ALICE_UID,
      merchant: "Future Store",
      amount: 20,
      type: "EXPENSE",
      category: "Shopping",
      accountLabel: "Checking",
      transactionEpochMs: Date.now(),
      source: "MANUAL",
      notes: "",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: pastDate(),
    })
  );

  // Reject @DocumentId "id" key inside payload
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_bad_id").set({
      id: "tx_bad_id",
      userId: ALICE_UID,
      merchant: "Bad Payload",
      amount: 10,
      type: "EXPENSE",
      category: "Other",
      accountLabel: "Checking",
      transactionEpochMs: Date.now(),
      source: "MANUAL",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(txRef.delete());
});

test("Cross-user isolation blocks Bob from accessing or deleting Alice's records", async () => {
  const created = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${ALICE_UID}/accounts/acc_1`).set({
      userId: ALICE_UID,
      accountName: "Primary Checking",
      institution: "Chase",
      lastFour: "4821",
      accountType: "CHECKING",
      balance: 4520.5,
      statementPeriod: "Nov 2026",
      monthlyInflow: 6200,
      monthlyOutflow: 3100,
      source: "GMAIL",
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/loans/loan_1`).set({
      userId: ALICE_UID,
      loanName: "Auto Loan",
      loanType: "AUTO",
      originalPrincipal: 24000,
      remainingBalance: 16400,
      annualInterestRate: 5.4,
      monthlyPayment: 465,
      remainingMonths: 39,
      dueDayOfMonth: 15,
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/accounts`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/accounts/acc_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/accounts/acc_1`).delete());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/loans/loan_1`).update({
    remainingBalance: 0,
    updatedAt: pastDate(1000),
  }));
});

test("Owner can manage accounts, creditCards, budgets, loans, alerts, and preferences", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(8000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/accounts/acc_main`).set({
      userId: ALICE_UID,
      accountName: "High Yield Savings",
      institution: "Ally",
      lastFour: "9012",
      accountType: "SAVINGS",
      balance: 14200,
      statementPeriod: "Nov 2026",
      monthlyInflow: 1200,
      monthlyOutflow: 0,
      source: "MANUAL",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/creditCards/cc_sapphire`).set({
      userId: ALICE_UID,
      cardName: "Sapphire Preferred",
      issuer: "Chase",
      lastFour: "7741",
      statementBalance: 1280.4,
      minimumDue: 40,
      creditLimit: 12000,
      dueDateEpochMs: Date.now() + 86400000 * 5,
      paid: false,
      reminderDays: 3,
      source: "GMAIL",
      gmailMessageId: "gmail_cc_001",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/creditCards/cc_sapphire`).update({
      paid: true,
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/budgets/budget_Dining`).set({
      userId: ALICE_UID,
      category: "Dining",
      monthlyLimit: 450,
      alertThresholdPercent: 80,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/loans/loan_home`).set({
      userId: ALICE_UID,
      loanName: "Home Mortgage",
      loanType: "MORTGAGE",
      originalPrincipal: 320000,
      remainingBalance: 285000,
      annualInterestRate: 6.1,
      monthlyPayment: 1940,
      remainingMonths: 280,
      dueDayOfMonth: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/alerts/alert_1`).set({
      userId: ALICE_UID,
      title: "New Transaction Detected",
      message: "Whole Foods Market: $84.25 via Gmail Auto-Scan",
      alertType: "TRANSACTION",
      alertEpochMs: Date.now() - 2000,
      read: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/alerts/alert_1`).update({
      read: true,
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/preferences/default`).set({
      userId: ALICE_UID,
      biometricLockEnabled: true,
      privacyMaskEnabled: false,
      gmailConnected: true,
      gmailAutoScanEnabled: true,
      gmailEmail: "alice@example.com",
      lastGmailSyncEpochMs: Date.now() - 3000,
      notificationsEnabled: true,
      largeExpenseThreshold: 250,
      dueReminderDays: 3,
      themeMode: "SYSTEM",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Disconnect Gmail & clear sync metadata succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/preferences/default`).update({
      gmailConnected: false,
      gmailAutoScanEnabled: false,
      gmailEmail: "",
      updatedAt: pastDate(400),
    })
  );
});
