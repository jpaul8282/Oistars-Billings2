const test = require("node:test");
const assert = require("node:assert/strict");
const http = require("node:http");
const crypto = require("node:crypto");
const { createApp } = require("./index.js");

function createMockDb() {
  const store = new Map();

  function docRef(path) {
    return {
      id: path.split("/").pop(),
      path,
      collection(subName) {
        return collectionRef(`${path}/${subName}`);
      },
      async get() {
        const val = store.get(path);
        return {
          exists: val !== undefined,
          id: path.split("/").pop(),
          data: () => (val === undefined ? undefined : JSON.parse(JSON.stringify(val))),
        };
      },
      async set(data, options = {}) {
        const clone = JSON.parse(JSON.stringify(data));
        if (options && options.merge && store.has(path)) {
          store.set(path, { ...store.get(path), ...clone });
        } else {
          store.set(path, clone);
        }
      },
    };
  }

  function collectionRef(colPath) {
    let sortField = null;
    let sortDir = "asc";
    let limitNum = null;

    const api = {
      doc(id) {
        const docId = id || `auto_${crypto.randomUUID().slice(0, 8)}`;
        return docRef(`${colPath}/${docId}`);
      },
      async add(data) {
        const docId = `auto_${crypto.randomUUID().slice(0, 8)}`;
        await docRef(`${colPath}/${docId}`).set(data);
        return { id: docId };
      },
      orderBy(field, dir = "asc") {
        sortField = field;
        sortDir = dir;
        return api;
      },
      limit(n) {
        limitNum = n;
        return api;
      },
      async get() {
        const prefix = `${colPath}/`;
        let entries = [];
        for (const [k, v] of store.entries()) {
          if (k.startsWith(prefix) && !k.slice(prefix.length).includes("/")) {
            entries.push({
              id: k.slice(prefix.length),
              data: () => JSON.parse(JSON.stringify(v)),
            });
          }
        }
        if (sortField) {
          entries.sort((a, b) => {
            const av = Number(a.data()[sortField] || 0);
            const bv = Number(b.data()[sortField] || 0);
            return sortDir === "desc" ? bv - av : av - bv;
          });
        }
        if (limitNum !== null) {
          entries = entries.slice(0, limitNum);
        }
        return { docs: entries };
      },
    };
    return api;
  }

  return {
    collection: (name) => collectionRef(name),
    batch() {
      const ops = [];
      return {
        set(ref, data, options) {
          ops.push(() => ref.set(data, options));
        },
        update(ref, data) {
          ops.push(() => ref.set(data, { merge: true }));
        },
        async commit() {
          for (const op of ops) {
            await op();
          }
        },
      };
    },
    _dump(prefix) {
      const out = [];
      for (const [k, v] of store.entries()) {
        if (k.startsWith(prefix)) {
          out.push({ path: k, data: v });
        }
      }
      return out;
    },
  };
}

async function startTestServer(overrides = {}) {
  const db = overrides.db || createMockDb();
  const stripeCalls = [];

  const mockFetch =
    overrides.fetchImpl ||
    (async (url, options = {}) => {
      stripeCalls.push({ url, method: options.method || "GET", headers: options.headers || {}, body: options.body || "" });
      if (url.endsWith("/v1/balance")) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            available: [{ amount: 245050, currency: "eur" }],
            pending: [{ amount: 12000, currency: "eur" }],
          }),
        };
      }
      if (url.includes("/v1/account")) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            id: "acct_server_123",
            email: "owner@oistars.nl",
            payouts_enabled: true,
            external_accounts: {
              data: [
                {
                  id: "ba_ing_001",
                  object: "bank_account",
                  bank_name: "ING Bank N.V.",
                  last4: "2146",
                  currency: "eur",
                  default_for_currency: true,
                  status: "verified",
                },
              ],
            },
          }),
        };
      }
      if (url.endsWith("/v1/payment_intents")) {
        return {
          ok: true,
          status: 201,
          json: async () => ({
            id: "pi_test_999",
            client_secret: "pi_test_999_secret_abc",
            amount: 14900,
            currency: "eur",
            status: "requires_payment_method",
          }),
        };
      }
      if (url.endsWith("/v1/payouts") && options.method === "POST") {
        return {
          ok: true,
          status: 201,
          json: async () => ({
            id: "po_live_001",
            amount: 25000,
            currency: "eur",
            status: "in_transit",
            method: "instant",
            created: 1730000000,
            arrival_date: 1730000300,
            balance_transaction: "txn_001",
            metadata: { userId: "alice_uid", destinationBank: "ING Bank N.V." },
          }),
        };
      }
      if (url.endsWith("/v1/payouts/po_live_001") && (options.method || "GET") === "GET") {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            id: "po_live_001",
            amount: 25000,
            currency: "eur",
            status: "paid",
            method: "instant",
            created: 1730000000,
            arrival_date: 1730000300,
            balance_transaction: "txn_001",
            metadata: { userId: "alice_uid" },
          }),
        };
      }
      if (url.endsWith("/v1/payouts/po_live_001/cancel") && options.method === "POST") {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            id: "po_live_001",
            amount: 25000,
            currency: "eur",
            status: "canceled",
            method: "instant",
            created: 1730000000,
            arrival_date: 1730000300,
            metadata: { userId: "alice_uid" },
          }),
        };
      }
      return {
        ok: true,
        status: 200,
        json: async () => ({ data: [] }),
      };
    });

  const mockAuth = {
    async verifyIdToken(token) {
      if (token === "token-alice") return { uid: "alice_uid", email: "alice@oistars.nl" };
      if (token === "token-bob") return { uid: "bob_uid", email: "bob@oistars.nl" };
      throw new Error("Invalid Firebase token");
    },
  };

  const env = {
    STRIPE_SECRET_KEY: "sk_test_server_only_secret_1234567890",
    STRIPE_FITTRACK_BILLING: "pk_live_51NUY0ZLUEYS2OcJWY66OsopoN2bbF83PKBzBSOFJHy95idB2xtZmjGLFcAfdI0zgeT8mxpLuFadwyVj4GTwR23x300zyAumsyY",
    STRIPE_CONNECT_ACCOUNT_ID: "acct_server_123",
    STRIPE_WEBHOOK_SECRET: "whsec_test_secret_12345",
    PAYOUT_MIN_EUR: "5.00",
    PAYOUT_MAX_EUR: "5000.00",
    ...(overrides.env || {}),
  };

  const app = createApp({ env, db, auth: mockAuth, fetchImpl: mockFetch });
  const server = http.createServer(app);
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  const baseUrl = `http://127.0.0.1:${addr.port}`;

  return {
    baseUrl,
    db,
    stripeCalls,
    async close() {
      await new Promise((resolve) => server.close(resolve));
    },
  };
}

test("Rejects unauthenticated requests across Stripe and payout routes with 401", async () => {
  const ctx = await startTestServer();
  try {
    for (const [method, endpoint] of [
      ["GET", "/api/stripe/balance"],
      ["GET", "/api/stripe/payouts"],
      ["POST", "/api/stripe/payment-intents"],
      ["POST", "/api/stripe/payouts"],
      ["POST", "/api/payouts/initiate"],
    ]) {
      const resp = await fetch(`${ctx.baseUrl}${endpoint}`, {
        method,
        headers: { "Content-Type": "application/json" },
        ...(method === "POST" ? { body: JSON.stringify({ amount: 50 }) } : {}),
      });
      assert.equal(resp.status, 401, `Expected 401 for ${method} ${endpoint}`);
    }
    assert.equal(ctx.stripeCalls.length, 0);
  } finally {
    await ctx.close();
  }
});

test("Rejects cross-user ownership spoofing with 403 and ignores client x-stripe-key headers", async () => {
  const ctx = await startTestServer();
  try {
    const crossUserResp = await fetch(`${ctx.baseUrl}/api/stripe/payouts`, {
      method: "POST",
      headers: {
        Authorization: "Bearer token-alice",
        "Content-Type": "application/json",
        "x-stripe-key": "sk_live_attacker_override_key",
      },
      body: JSON.stringify({
        userId: "bob_uid",
        amount: 50.0,
        currency: "EUR",
      }),
    });
    assert.equal(crossUserResp.status, 403);
    assert.equal(ctx.stripeCalls.length, 0);

    // Legitimate call with spoofed header still uses ONLY server env key
    const validBalance = await fetch(`${ctx.baseUrl}/api/stripe/balance`, {
      headers: {
        Authorization: "Bearer token-alice",
        "x-stripe-key": "sk_live_attacker_override_key",
      },
    });
    assert.equal(validBalance.status, 200);
    const balJson = await validBalance.json();
    assert.equal(balJson.configured, true);
    assert.equal(balJson.availableEur, 2450.5);
    assert.equal(ctx.stripeCalls[0].headers.Authorization, "Bearer sk_test_server_only_secret_1234567890");
  } finally {
    await ctx.close();
  }
});

test("PaymentIntents endpoint returns publishableKey + clientSecret only (no secret key)", async () => {
  const ctx = await startTestServer();
  try {
    const resp = await fetch(`${ctx.baseUrl}/api/stripe/payment-intents`, {
      method: "POST",
      headers: {
        Authorization: "Bearer token-alice",
        "Content-Type": "application/json",
        "Idempotency-Key": "pi_idem_001",
      },
      body: JSON.stringify({
        amount: 149.0,
        currency: "EUR",
        customerEmail: "client@acme.nl",
      }),
    });
    assert.equal(resp.status, 201);
    const body = await resp.json();
    assert.equal(body.id, "pi_test_999");
    assert.equal(body.clientSecret, "pi_test_999_secret_abc");
    assert.ok(body.publishableKey.startsWith("pk_live_"));
    assert.equal(JSON.stringify(body).includes("sk_"), false);
  } finally {
    await ctx.close();
  }
});

test("Payouts enforce min/max limits, currency allowlist, idempotency replay/conflict, audit logs & reconciliation", async () => {
  const ctx = await startTestServer();
  try {
    // Below PAYOUT_MIN_EUR (5.00)
    const tooSmall = await fetch(`${ctx.baseUrl}/api/stripe/payouts`, {
      method: "POST",
      headers: {
        Authorization: "Bearer token-alice",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ amount: 2.0, currency: "EUR" }),
    });
    assert.equal(tooSmall.status, 400);

    // Above PAYOUT_MAX_EUR (5000.00)
    const tooLarge = await fetch(`${ctx.baseUrl}/api/stripe/payouts`, {
      method: "POST",
      headers: {
        Authorization: "Bearer token-alice",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ amount: 7500.0, currency: "EUR" }),
    });
    assert.equal(tooLarge.status, 422);

    // Unsupported currency
    const badCurrency = await fetch(`${ctx.baseUrl}/api/stripe/payouts`, {
      method: "POST",
      headers: {
        Authorization: "Bearer token-alice",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ amount: 100.0, currency: "USD" }),
    });
    assert.equal(badCurrency.status, 400);

    // Valid idempotent payout
    const payload = {
      amount: 250.0,
      currency: "EUR",
      method: "instant",
      reference: "Weekly Owner Draw",
    };
    const first = await fetch(`${ctx.baseUrl}/api/stripe/payouts`, {
      method: "POST",
      headers: {
        Authorization: "Bearer token-alice",
        "Content-Type": "application/json",
        "Idempotency-Key": "po_idem_alice_01",
      },
      body: JSON.stringify(payload),
    });
    assert.equal(first.status, 201);
    const firstJson = await first.json();
    assert.equal(firstJson.payout.id, "po_live_001");
    assert.equal(firstJson.payout.status, "PROCESSING");
    assert.equal(ctx.stripeCalls.length, 1);

    // Exact replay returns cached response without hitting Stripe again
    const replay = await fetch(`${ctx.baseUrl}/api/stripe/payouts`, {
      method: "POST",
      headers: {
        Authorization: "Bearer token-alice",
        "Content-Type": "application/json",
        "Idempotency-Key": "po_idem_alice_01",
      },
      body: JSON.stringify(payload),
    });
    assert.equal(replay.status, 201);
    const replayJson = await replay.json();
    assert.equal(replayJson.idempotentReplay, true);
    assert.equal(ctx.stripeCalls.length, 1);

    // Different amount with same Idempotency-Key rejected with 409 Conflict
    const conflict = await fetch(`${ctx.baseUrl}/api/stripe/payouts`, {
      method: "POST",
      headers: {
        Authorization: "Bearer token-alice",
        "Content-Type": "application/json",
        "Idempotency-Key": "po_idem_alice_01",
      },
      body: JSON.stringify({ ...payload, amount: 300.0 }),
    });
    assert.equal(conflict.status, 409);

    // Server-side reconciliation updates status from PROCESSING -> COMPLETED
    const reconcile = await fetch(`${ctx.baseUrl}/api/stripe/payouts/po_live_001/reconcile`, {
      method: "POST",
      headers: {
        Authorization: "Bearer token-alice",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({}),
    });
    assert.equal(reconcile.status, 200);
    const reconciledJson = await reconcile.json();
    assert.equal(reconciledJson.payout.status, "COMPLETED");

    // Audit trail created under users/alice_uid/payout_audit_logs
    const audits = ctx.db._dump("users/alice_uid/payout_audit_logs/");
    const actions = audits.map((a) => a.data.action);
    assert.ok(actions.includes("STRIPE_PAYOUT_CREATED"));
    assert.ok(actions.includes("PAYOUT_IDEMPOTENT_REPLAY"));
    assert.ok(actions.includes("PAYOUT_IDEMPOTENCY_CONFLICT"));
    assert.ok(actions.includes("STRIPE_PAYOUT_RECONCILED"));
  } finally {
    await ctx.close();
  }
});

test("Stripe webhook rejects invalid HMAC and reconciles signed payout.paid event", async () => {
  const ctx = await startTestServer();
  try {
    const eventPayload = JSON.stringify({
      id: "evt_001",
      type: "payout.paid",
      data: {
        object: {
          id: "po_whk_100",
          amount: 19900,
          currency: "eur",
          status: "paid",
          method: "instant",
          created: 1730000100,
          arrival_date: 1730000200,
          metadata: { userId: "alice_uid" },
        },
      },
    });

    const badResp = await fetch(`${ctx.baseUrl}/api/webhooks/stripe`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "stripe-signature": "t=1700000000,v1=deadbeef",
      },
      body: eventPayload,
    });
    assert.equal(badResp.status, 400);

    const ts = Math.floor(Date.now() / 1000);
    const sig = crypto
      .createHmac("sha256", "whsec_test_secret_12345")
      .update(`${ts}.${eventPayload}`)
      .digest("hex");

    const goodResp = await fetch(`${ctx.baseUrl}/api/webhooks/stripe`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "stripe-signature": `t=${ts},v1=${sig}`,
      },
      body: eventPayload,
    });
    assert.equal(goodResp.status, 200);

    const payouts = ctx.db._dump("users/alice_uid/payouts/");
    assert.equal(payouts.length, 1);
    assert.equal(payouts[0].data.status, "COMPLETED");
  } finally {
    await ctx.close();
  }
});
