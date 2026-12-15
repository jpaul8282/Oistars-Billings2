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

test("Unauthenticated user: denied access to user collections and product writes, allowed to read products", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("products").doc("PROD-CLOUD-HOST").set({
      id: "PROD-CLOUD-HOST",
      name: "Enterprise Cloud Hosting",
      price: 249.0,
      stockQuantity: 45,
      description: "Dedicated cloud node",
      imageUrl: "",
      category: "Infrastructure",
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Products catalog is publicly readable, writes blocked
  await assertSucceeds(unauthDb.collection("products").get());
  await assertFails(
    unauthDb.collection("products").doc("PROD-HACK").set({
      id: "PROD-HACK",
      name: "Unauthorized Product",
      price: 10.0,
    })
  );

  // User data is strictly gated behind Firebase Auth
  await assertFails(unauthDb.collection("users").doc("jurgen-westerveld").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc("jurgen-westerveld")
      .collection("clients")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("orders")
      .doc("ORD-100")
      .set({
        id: "ORD-100",
        clientID: ALICE_UID,
        userId: ALICE_UID,
        amount: 249.0,
        totalAmount: 249.0,
        status: "PAID",
        timestamp: Date.now(),
      })
  );
});

test("Authenticated owner: valid Kotlin-mirrored user, client, invoice, cart, order, payout, and SOC records succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = Date.now();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice Tester",
      photoUrl: "",
      role: "BILLING_OWNER",
      lastLoginAt: now,
      registeredVia: "GOOGLE_SIGN_IN",
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("clients")
      .doc("CLI-001")
      .set({
        id: "CLI-001",
        userId: ALICE_UID,
        name: "Acme NL B.V.",
        contactPerson: "Jan de Vries",
        email: "ap@acme.nl",
        phone: "+31 20 555 0100",
        taxNumber: "NL123456789B01",
        address: "Keizersgracht 421, Amsterdam",
        country: "Netherlands",
        currency: "EUR",
        paymentTermsDays: 14,
        notes: "",
        accountStatus: "ACTIVE",
        totalInvoiced: 605.0,
        totalPaid: 0.0,
        outstandingBalance: 605.0,
        openInvoicesCount: 1,
        createdAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("invoices")
      .doc("INV-001")
      .set({
        id: "INV-001",
        userId: ALICE_UID,
        clientId: "CLI-001",
        clientName: "Acme NL B.V.",
        clientEmail: "ap@acme.nl",
        status: "PENDING",
        issueDate: now,
        dueDate: now + 86400000,
        currency: "EUR",
        itemsJson: "[]",
        subtotal: 500.0,
        taxTotal: 105.0,
        discountTotal: 0.0,
        totalAmount: 605.0,
        amountPaid: 0.0,
        paymentTerms: "Net 14",
        notes: "",
        paidAt: 0,
        createdAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cart")
      .doc("active_cart")
      .set({
        userId: ALICE_UID,
        updatedAt: now,
        items: [
          {
            productId: "PROD-CLOUD-HOST",
            productName: "Enterprise Cloud Hosting",
            quantity: 1,
            priceAtTime: 249.0,
            category: "Infrastructure",
          },
        ],
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("orders")
      .doc("ORD-10001")
      .set({
        id: "ORD-10001",
        clientID: ALICE_UID,
        userId: ALICE_UID,
        productIDs: ["PROD-CLOUD-HOST"],
        amount: 301.29,
        totalAmount: 301.29,
        status: "PAID",
        timestamp: now,
        createdAt: now,
        items: [
          {
            productId: "PROD-CLOUD-HOST",
            productName: "Product PROD-CLOUD-HOST",
            quantity: 1,
            priceAtTime: 301.29,
          },
        ],
        invoiceId: "INV-001",
        shippingAddress: "Amsterdam",
        customerEmail: "alice@example.com",
        customerName: "Alice Tester",
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("payouts")
      .doc("po_1Test001")
      .set({
        id: "po_1Test001",
        ownerId: ALICE_UID,
        ownerName: "Alice Tester",
        amount: 250.0,
        currency: "EUR",
        fee: 0.0,
        netAmount: 250.0,
        status: "PROCESSING",
        providerRail: "STRIPE",
        initiatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("payout_rules")
      .set({
        enabled: true,
        schedule: "Weekly (Every Friday at 17:00 CET)",
        minThreshold: 500.0,
        reserveFloat: 250.0,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("security_threats")
      .doc("THR-001")
      .set({
        id: "THR-001",
        title: "Credential stuffing probe",
        severity: "HIGH",
        containmentStatus: "MONITORED",
        aiRiskScore: 72,
        requiresHumanApproval: false,
        approvedBy: null,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("clients").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").get()
  );
});

test("Cross-user isolation and schema validation: Bob cannot read/write Alice data and invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = Date.now();

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("clients")
      .doc("CLI-ALICE")
      .set({
        id: "CLI-ALICE",
        userId: ALICE_UID,
        name: "Alice Client",
        createdAt: now,
      })
  );

  // Bob cannot list, read, update, or delete Alice's subcollections
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("clients").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("clients")
      .doc("CLI-ALICE")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("clients")
      .doc("CLI-ALICE")
      .update({ name: "Hijacked" })
  );

  // Role escalation rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      role: "SUPER_ADMIN",
    })
  );

  // Negative invoice amount rejected
  await assertFails(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("invoices")
      .doc("INV-BAD")
      .set({
        id: "INV-BAD",
        userId: BOB_UID,
        clientId: "CLI-1",
        clientName: "Test",
        totalAmount: -50.0,
      })
  );

  // Negative product price and product deletion rejected
  await assertFails(
    bobDb.collection("products").doc("PROD-BAD").set({
      id: "PROD-BAD",
      name: "Invalid",
      price: -1.0,
    })
  );
  await assertFails(bobDb.collection("products").doc("PROD-CLOUD-HOST").delete());
});

test("Server-managed payout_audit_logs are owner-read-only and payout_idempotency is closed to clients", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("payout_audit_logs")
      .doc("LOG-1")
      .set({
        id: "LOG-1",
        actorUid: ALICE_UID,
        action: "STRIPE_PAYOUT_CREATED",
        amount: 250.0,
        timestamp: Date.now(),
      });
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("payout_idempotency")
      .doc("idem_key_1")
      .set({ idempotencyKey: "idem_key_1", requestHash: "abc" });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Alice can read her own audit log, cannot forge/delete it
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("payout_audit_logs").doc("LOG-1").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payout_audit_logs").doc("LOG-FAKE").set({
      id: "LOG-FAKE",
      action: "FORGED",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payout_audit_logs").doc("LOG-1").delete()
  );

  // Bob cannot read Alice's payout audit logs
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("payout_audit_logs").doc("LOG-1").get()
  );

  // Clients cannot read or write server-only payout_idempotency ledger
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payout_idempotency").doc("idem_key_1").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payout_idempotency").doc("idem_hack").set({
      idempotencyKey: "idem_hack",
    })
  );
});

