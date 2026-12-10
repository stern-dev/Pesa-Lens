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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

function futureDate(msOffset = 60000) {
  return new Date(Date.now() + msOffset);
}

function validUserProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Amina Wanjiku",
    currencyCode: "KES",
    countryCode: "KE",
    timezoneId: "Africa/Nairobi",
    dateFormatPattern: "dd/MM/yyyy",
    onboardingDone: false,
    sampleDataActive: false,
    healthWeightsVersion: 1,
    weightCashFlow: 25,
    weightSavings: 20,
    weightDebt: 20,
    weightSpending: 15,
    weightObligations: 10,
    weightProgress: 10,
    customCategories: [],
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeAuditEntry(rev, action, uid, summary, tsMillis = Date.now() - 1000) {
  return {
    entryId: `rev_${rev}_${tsMillis}`,
    action,
    actorUid: uid,
    actorLabel: "Amina Wanjiku",
    summary,
    timestampMillis: tsMillis,
    revision: rev,
  };
}

function validAuditFields(uid, summary, action = "CREATE", rev = 1) {
  return {
    createdBy: uid,
    lastModifiedBy: uid,
    revision: rev,
    lastModifiedAction: action,
    lastModifiedSummary: summary,
    auditTrail: [makeAuditEntry(rev, action, uid, summary)],
  };
}

function validAccount(ts, uid = ALICE_UID) {
  return {
    name: "M-PESA Wallet",
    accountType: "MPESA",
    institution: "Safaricom",
    balance: 24500,
    currency: "KES",
    localeTag: "en-KE",
    reconciledAtMillis: Date.now() - 1000,
    includeInAvailableCash: true,
    sampleRecord: false,
    ...validAuditFields(uid, "Created M-PESA account (KES) with balance KSh 24,500"),
    createdAt: ts,
    updatedAt: ts,
  };
}

function validTransaction(ts, uid = ALICE_UID) {
  return {
    dateMillis: Date.now() - 3600000,
    description: "Naivas Supermarket",
    amount: 4250,
    currency: "KES",
    localeTag: "en-KE",
    txType: "EXPENSE",
    category: "Food",
    accountId: "acc_mpesa",
    referenceNumber: "SH72K9P10A",
    source: "MANUAL",
    recurring: false,
    essential: true,
    sampleRecord: false,
    ...validAuditFields(uid, "Manual expense: KSh 4,250 (Food)"),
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied on user profiles and subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, ts)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_1").set(validAccount(ts))
  );
});

test("Cross-user read, list, update, and delete are strictly denied", async () => {
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(BOB_UID).set(validUserProfile(BOB_UID, ts));
    await adminDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob_acc").set(validAccount(ts, BOB_UID));
    await adminDb.collection("users").doc(BOB_UID).collection("transactions").doc("bob_tx").set(validTransaction(ts, BOB_UID));
    await adminDb.collection("users").doc(BOB_UID).collection("simulations").doc("bob_sim").set({
      title: "Bob Loan Check",
      templateType: "LOAN_SIMULATOR",
      assumptionsSummary: "Test loan",
      primaryAmount: 50000,
      secondaryAmount: 0,
      durationMonths: 12,
      ratePct: 14,
      cashImpact: -4489,
      monthlySurplusDelta: -4489,
      newRunwayMonths: 3.1,
      verdict: "CAUTION",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("accounts").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("transactions").doc("bob_tx").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob_acc").update({
      balance: 999999,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("simulations").doc("bob_sim").delete());
});

test("UserProfile create, partial updates, and validation guards match Kotlin repository", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const userRef = aliceDb.collection("users").doc(ALICE_UID);

  // Valid create
  await assertSucceeds(userRef.set(validUserProfile(ALICE_UID, created)));
  await assertSucceeds(userRef.get());

  // Valid partial updates from PesaLensRepository
  await assertSucceeds(
    userRef.update({
      currencyCode: "UGX",
      countryCode: "UG",
      timezoneId: "Africa/Kampala",
      dateFormatPattern: "dd/MM/yyyy",
      onboardingDone: true,
      updatedAt: pastDate(2000),
    })
  );

  await assertSucceeds(
    userRef.update({
      weightCashFlow: 30,
      weightSavings: 20,
      weightDebt: 15,
      weightSpending: 15,
      weightObligations: 10,
      weightProgress: 10,
      healthWeightsVersion: 2,
      updatedAt: pastDate(1500),
    })
  );

  await assertSucceeds(
    userRef.update({
      customCategories: ["Tithe", "Chama"],
      updatedAt: pastDate(1000),
    })
  );

  // Reject immutable createdAt / userId mutation, future timestamps, and extra fields
  await assertFails(
    userRef.update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    userRef.update({
      userId: BOB_UID,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    userRef.update({
      onboardingDone: true,
      updatedAt: futureDate(),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc("extra_id_user").set({
      ...validUserProfile("extra_id_user", created),
      id: "extra_id_user",
    })
  );
});

test("Accounts, Transactions, and ImportBatches create, update, queries, and rejection rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  const created = pastDate(10000);

  // Account create + reconcile update + invalid enum/currency/locale/audit checks
  const accRef = userRef.collection("accounts").doc("sample_mpesa");
  await assertSucceeds(accRef.set(validAccount(created)));
  await assertSucceeds(
    accRef.update({
      balance: 31200,
      reconciledAtMillis: Date.now() - 500,
      lastModifiedBy: ALICE_UID,
      revision: 2,
      lastModifiedAction: "RECONCILE",
      lastModifiedSummary: "Reconciled balance: KSh 24,500 -> KSh 31,200 (+KSh 6,700)",
      auditTrail: [
        makeAuditEntry(1, "CREATE", ALICE_UID, "Created M-PESA account"),
        makeAuditEntry(2, "RECONCILE", ALICE_UID, "Reconciled balance: KSh 24,500 -> KSh 31,200 (+KSh 6,700)"),
      ],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    userRef.collection("accounts").doc("bad_acc").set({
      ...validAccount(created),
      accountType: "CRYPTO_UNKNOWN",
    })
  );
  await assertFails(
    userRef.collection("accounts").doc("bad_cur").set({
      ...validAccount(created),
      currency: "ke1",
    })
  );
  await assertFails(
    userRef.collection("accounts").doc("bad_locale").set({
      ...validAccount(created),
      localeTag: "english",
    })
  );
  await assertFails(
    userRef.collection("accounts").doc("forged_actor").set({
      ...validAccount(created),
      createdBy: BOB_UID,
    })
  );
  await assertFails(
    accRef.update({
      createdBy: BOB_UID,
      updatedAt: pastDate(500),
    })
  );

  // Transaction create (omitting optional nulls) + edit update + invalid amount/audit checks
  const txRef = userRef.collection("transactions").doc("tx_001");
  await assertSucceeds(txRef.set(validTransaction(created)));
  await assertSucceeds(
    txRef.update({
      description: "Naivas Fresh Groceries",
      category: "Food",
      notes: "",
      recurring: true,
      essential: true,
      lastModifiedBy: ALICE_UID,
      revision: 2,
      lastModifiedAction: "UPDATE",
      lastModifiedSummary: "Description: 'Naivas Supermarket' -> 'Naivas Fresh Groceries'",
      auditTrail: [
        makeAuditEntry(1, "CREATE", ALICE_UID, "Manual expense: KSh 4,250 (Food)"),
        makeAuditEntry(2, "UPDATE", ALICE_UID, "Description changed"),
      ],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    txRef.update({
      amount: 0,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    userRef.collection("transactions").doc("tx_null_opt").set({
      ...validTransaction(created),
      notes: null, // explicit null rejected because Kotlin uses filterValues { it != null }
    })
  );

  // ImportBatch create allowed; update forbidden (immutable audit log)
  const batchRef = userRef.collection("importBatches").doc("batch_001");
  await assertSucceeds(
    batchRef.set({
      fileName: "mpesa_october.csv",
      sourceFormat: "MPESA_CSV",
      totalRows: 18,
      approvedCount: 16,
      skippedCount: 1,
      duplicateCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    batchRef.update({
      approvedCount: 17,
      updatedAt: pastDate(500),
    })
  );

  // Repository queries alignment
  await assertSucceeds(userRef.collection("accounts").get());
  await assertSucceeds(userRef.collection("transactions").orderBy("dateMillis", "desc").get());
  await assertSucceeds(userRef.collection("importBatches").orderBy("createdAt", "desc").get());
  await assertSucceeds(userRef.collection("transactions").where("sampleRecord", "==", false).get());
});

test("Income, Budgets, Goals, Obligations, Debts, Simulations, and ForecastSnapshots match Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  const created = pastDate(10000);

  // IncomeSource
  await assertSucceeds(
    userRef.collection("incomeSources").doc("inc_1").set({
      name: "Monthly Salary",
      incomeCategory: "EMPLOYMENT",
      expectedAmount: 118000,
      frequency: "MONTHLY",
      accountId: "",
      recurring: true,
      active: true,
      sampleRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // BudgetPlan with currency localization and audit trail
  const budRef = userRef.collection("budgets").doc("bud_1");
  await assertSucceeds(
    budRef.set({
      category: "Food",
      limitAmount: 18000,
      currency: "KES",
      localeTag: "en-KE",
      periodType: "MONTHLY",
      alertThresholdPct: 80,
      essential: true,
      sampleRecord: false,
      ...validAuditFields(ALICE_UID, "Created Monthly budget for Food: KSh 18,000"),
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    budRef.update({
      limitAmount: 22000,
      currency: "UGX",
      localeTag: "en-UG",
      lastModifiedBy: ALICE_UID,
      revision: 2,
      lastModifiedAction: "UPDATE",
      lastModifiedSummary: "Limit updated to USh 22,000",
      auditTrail: [
        makeAuditEntry(1, "CREATE", ALICE_UID, "Created Monthly budget"),
        makeAuditEntry(2, "UPDATE", ALICE_UID, "Limit updated to USh 22,000"),
      ],
      updatedAt: pastDate(1000),
    })
  );

  // SavingsGoal + partial contribution update
  const goalRef = userRef.collection("savingsGoals").doc("goal_1");
  await assertSucceeds(
    goalRef.set({
      title: "Emergency Fund (3 Months)",
      goalType: "EMERGENCY_FUND",
      targetAmount: 195000,
      currentAmount: 90000,
      targetDateMillis: Date.now() + 180 * 86400000,
      frequency: "MONTHLY",
      plannedContribution: 15000,
      emergencyFund: true,
      sampleRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    goalRef.update({
      currentAmount: 105000,
      updatedAt: pastDate(1000),
    })
  );

  // UpcomingObligation + paid toggle
  const obRef = userRef.collection("obligations").doc("ob_1");
  await assertSucceeds(
    obRef.set({
      title: "Apartment Rent",
      obligationType: "RENT",
      amount: 28000,
      dueDateMillis: Date.now() + 7 * 86400000,
      frequency: "MONTHLY",
      essential: true,
      paid: false,
      accountId: "",
      sampleRecord: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    obRef.update({
      paid: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(userRef.collection("obligations").orderBy("dueDateMillis", "asc").get());

  // DebtAccount with currency localization + audit trail + repayment update + immutable originalPrincipal guard
  const debtRef = userRef.collection("debts").doc("debt_1");
  await assertSucceeds(
    debtRef.set({
      lender: "Stima SACCO Loan",
      debtType: "BANK",
      originalPrincipal: 180000,
      outstandingPrincipal: 112000,
      currency: "KES",
      localeTag: "en-KE",
      annualInterestRate: 12.0,
      interestMethod: "REDUCING_BALANCE",
      repaymentFrequency: "MONTHLY",
      repaymentAmount: 9500,
      feesAmount: 1200,
      startDateMillis: Date.now() - 180 * 86400000,
      dueDateMillis: Date.now() + 365 * 86400000,
      durationMonths: 24,
      verifiedTerms: true,
      status: "ACTIVE",
      sampleRecord: false,
      ...validAuditFields(ALICE_UID, "Added Bank Loan (Stima SACCO Loan): KSh 180,000 @ 12.0% p.a."),
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    debtRef.update({
      outstandingPrincipal: 102500,
      status: "ACTIVE",
      lastModifiedBy: ALICE_UID,
      revision: 2,
      lastModifiedAction: "REPAYMENT",
      lastModifiedSummary: "Repayment of KSh 9,500",
      auditTrail: [
        makeAuditEntry(1, "CREATE", ALICE_UID, "Added Bank Loan"),
        makeAuditEntry(2, "REPAYMENT", ALICE_UID, "Repayment of KSh 9,500"),
      ],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    debtRef.update({
      originalPrincipal: 50000,
      updatedAt: pastDate(500),
    })
  );

  // SavedSimulation
  await assertSucceeds(
    userRef.collection("simulations").doc("sim_1").set({
      title: "Purchase Affordability — KSh 75,000",
      templateType: "PURCHASE_AFFORDABILITY",
      assumptionsSummary: "Cash purchase tested against emergency buffer",
      primaryAmount: 75000,
      secondaryAmount: 0,
      durationMonths: 6,
      ratePct: 0,
      cashImpact: -75000,
      monthlySurplusDelta: 0,
      newRunwayMonths: 1.8,
      verdict: "CAUTION",
      aiExplanation: "This purchase fits cash balances but tightens runway below 2 months.",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(userRef.collection("simulations").orderBy("createdAt", "desc").get());

  // ForecastSnapshot (create allowed, update denied)
  const snapRef = userRef.collection("forecastSnapshots").doc("snap_1");
  await assertSucceeds(
    snapRef.set({
      horizonDays: 90,
      baselineCash: 84500,
      projectedEndingCash: 142000,
      projectedIncome: 380000,
      projectedExpenses: 322500,
      scenarioMode: "EXPECTED",
      targetDateMillis: Date.now() + 90 * 86400000,
      assumptionsNote: "Expected scenario over 90 days",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    snapRef.update({
      projectedEndingCash: 200000,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(userRef.collection("forecastSnapshots").orderBy("createdAt", "desc").get());
});

test("Audit trail boundaries, legacy record upgrades, and invalid audit payloads are enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  const created = pastDate(20000);

  // Seed legacy Budget and Debt docs lacking currency, localeTag, createdBy, and auditTrail
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).collection("budgets").doc("legacy_bud").set({
      category: "Transport",
      limitAmount: 9000,
      periodType: "MONTHLY",
      alertThresholdPct: 80,
      essential: true,
      sampleRecord: false,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb.collection("users").doc(ALICE_UID).collection("debts").doc("legacy_debt").set({
      lender: "Legacy Facility",
      debtType: "PERSONAL",
      originalPrincipal: 50000,
      outstandingPrincipal: 25000,
      annualInterestRate: 10,
      interestMethod: "REDUCING_BALANCE",
      repaymentFrequency: "MONTHLY",
      repaymentAmount: 5000,
      feesAmount: 0,
      startDateMillis: Date.now() - 86400000,
      dueDateMillis: Date.now() + 86400000 * 180,
      durationMonths: 12,
      verifiedTerms: false,
      status: "ACTIVE",
      sampleRecord: false,
      createdAt: created,
      updatedAt: created,
    });
  });

  // Backfilling localization & audit trail on first edit must succeed
  await assertSucceeds(
    userRef.collection("budgets").doc("legacy_bud").update({
      limitAmount: 10500,
      currency: "KES",
      localeTag: "en-KE",
      createdBy: ALICE_UID,
      lastModifiedBy: ALICE_UID,
      revision: 2,
      lastModifiedAction: "UPDATE",
      lastModifiedSummary: "Limit: KSh 9,000 -> KSh 10,500",
      auditTrail: [makeAuditEntry(2, "UPDATE", ALICE_UID, "Limit: KSh 9,000 -> KSh 10,500")],
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    userRef.collection("debts").doc("legacy_debt").update({
      outstandingPrincipal: 20000,
      currency: "KES",
      localeTag: "en-KE",
      createdBy: ALICE_UID,
      lastModifiedBy: ALICE_UID,
      revision: 2,
      lastModifiedAction: "REPAYMENT",
      lastModifiedSummary: "Repayment of KSh 5,000",
      auditTrail: [makeAuditEntry(2, "REPAYMENT", ALICE_UID, "Repayment of KSh 5,000")],
      updatedAt: pastDate(1000),
    })
  );

  // Reject oversized auditTrail (> 25 entries) and invalid AuditAction
  const oversizedTrail = Array.from({ length: 26 }, (_, idx) =>
    makeAuditEntry(idx + 1, "UPDATE", ALICE_UID, `Edit #${idx + 1}`)
  );
  await assertFails(
    userRef.collection("budgets").doc("legacy_bud").update({
      auditTrail: oversizedTrail,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    userRef.collection("budgets").doc("legacy_bud").update({
      lastModifiedAction: "INVALID_ACTION",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    userRef.collection("budgets").doc("legacy_bud").update({
      lastModifiedSummary: "Future timestamp attempt",
      updatedAt: futureDate(),
    })
  );
});
