# Oistars Digital Bank Demo (MVP)

> **Demo Disclaimer:** This application uses a **simulated internal double-entry ledger** and **Stripe TEST MODE (`sk_test_...` / `pk_test_...`) ONLY**. No real money moves and no real bank credentials are used.

See [ARCHITECTURE.md](./ARCHITECTURE.md) for the system diagram, Entity-Relationship Diagram (ERD), and ledger/security invariants.

---

## 1. Local Development Setup

### Prerequisites

- Node.js 22+
- Docker & Docker Compose (for PostgreSQL 16)
- Stripe CLI (for forwarding local webhook events)

### Steps

1. **Start PostgreSQL 16**:

   ```bash
   cd digital-bank-demo
   docker compose up -d
   ```

2. **Configure environment variables**:

   ```bash
   cp .env.example .env
   ```

   Fill `.env` with local/test values:
   - `DATABASE_URL="postgresql://bank_demo:bank_demo_local@localhost:5432/digital_bank_demo"`
   - `TOTP_ENCRYPTION_KEY="<32+ random characters>"`
   - `SESSION_SECRET="<32+ random characters>"` (required in production; ephemeral key generated automatically in local dev/test)
   - `APP_ORIGIN="http://localhost:3000"`
   - `STRIPE_SECRET_KEY="sk_test_..."`
   - `NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY="pk_test_..."`
   - `STRIPE_WEBHOOK_SECRET="whsec_..."`

3. **Install dependencies, run migrations, and seed 3 months of demo data**:

   ```bash
   npm install
   npx prisma generate
   npx prisma migrate deploy
   npm run prisma:seed
   ```

4. **Run the development server**:
   ```bash
   npm run dev
   ```
   Open `http://localhost:3000`.

---

## 2. Demo Seed Accounts

Created automatically by `npm run prisma:seed` (default password: `DemoBank!2026#Pass`, or set `SEED_DEMO_PASSWORD` before running seed):

| Role       | Email                               | Accounts Seeded                | Purpose                                                              |
| :--------- | :---------------------------------- | :----------------------------- | :------------------------------------------------------------------- |
| `CUSTOMER` | `sophie.vandenberg@demo.oistars.nl` | EUR Checking + USD Sub-Account | Primary sender/receiver with 3 months history & 1 flagged >€5,000 tx |
| `CUSTOMER` | `bram.bakker@demo.oistars.nl`       | EUR Checking                   | Internal IBAN recipient                                              |
| `CUSTOMER` | `lotte.jansen@demo.oistars.nl`      | EUR Checking                   | Internal IBAN recipient                                              |
| `ADMIN`    | `admin@demo.oistars.nl`             | EUR Checking                   | Access `/admin` (Users, Freeze, Flagged Queue, Audit Log)            |

---

## 3. Stripe CLI Webhook Forwarding & Test Flows

Accounts are **never** credited on Checkout Session creation—credits happen **only** inside `/api/webhooks/stripe` after HMAC signature verification (`stripe.webhooks.constructEvent`) and `StripeWebhookEvent` idempotency recording.

### Start Stripe CLI Listener

```bash
stripe login
stripe listen --forward-to http://localhost:3000/api/webhooks/stripe
```

Copy the printed webhook signing secret (`whsec_...`) into `STRIPE_WEBHOOK_SECRET` in `.env` and restart `npm run dev`.

### Test Mode Payment Flows

1. **Test Card**:
   - In `/topup`, select **Card** (or All), enter e.g. `50.00`, and proceed to Stripe Checkout.
   - Use Stripe test card `4242 4242 4242 4242`, any future expiry, any CVC (`424`).
   - Stripe fires `checkout.session.completed` (`payment_status: paid`); the webhook credits your balance immediately.
2. **iDEAL (EUR only)**:
   - Select an `EUR` account and choose **iDEAL** in `/topup`.
   - On Stripe's hosted test bank page, pick any test bank (e.g. `ING`) and click **Authorize Test Payment**.
   - Webhook `checkout.session.completed` settles and credits your EUR balance.
3. **SEPA Direct Debit (EUR async)**:
   - Select `EUR` + **SEPA Direct Debit** in `/topup` and use Stripe test IBAN `NL39RABO0300065264` (or `DE89370400440532013000`).
   - Stripe initially sends `checkout.session.completed` with `payment_status: unpaid` (logged as pending without crediting), and credits only upon `checkout.session.async_payment_succeeded` (simulate via `stripe trigger checkout.session.async_payment_succeeded` or Stripe Dashboard test clock).

---

## 4. PSD2 / SCA Assumptions & GDPR Flow

### PSD2 / Strong Customer Authentication (SCA) Demo Assumptions

- **Two-factor login**: Accounts with TOTP enabled require knowledge (Argon2id password) + possession (6-digit TOTP authenticator code) before accessing protected endpoints.
- **Step-up SCA on high-value transfers (`> €500`)**:
  - `POST /api/transfers/review` binds a specific `fromAccountId`, `toAccountId`, `amountMinor`, and `description` into an HMAC-signed short-lived `reviewToken` (dynamic linking simulation).
  - Transfers strictly above `€500.00` (`50,000` cents) require TOTP 2FA enrollment and a fresh step-up verification code before `POST /api/transfers` executes.
- **Demo Scope Limitations**: External SEPA SCT / SCT Inst clearing, Qualified Website Authentication Certificates (QWAC/QSEAL), dedicated Open Banking XS2A AIS/PIS consent APIs, and hardware FIDO2/WebAuthn authenticators are out of scope for this local demo.

### GDPR Export & Erasure (Anonymization) Flow

- **Right to Data Portability (Art. 20)**: `GET /api/account/export` (available under `/security`) exports the signed-in user's profile, bank accounts, virtual cards, ledger entries, and personal audit events as JSON while excluding `passwordHash` and `totpSecretEnc`.
- **Right to Erasure vs. Financial Ledger Retention (Art. 17(3)(b)/(c))**: `POST /api/account/delete` requires password re-authentication and zero account balances. To preserve double-entry accounting integrity (`SUM(DEBIT) == SUM(CREDIT)`), personal identifiers (`email`, `fullName`, credentials, TOTP secrets, active sessions) are erased/anonymized while immutable financial ledger rows are retained without PII.

---

## 5. Quality & Test Commands

```bash
npm run lint        # ESLint
npm run format      # Prettier check
npm run typecheck   # TypeScript strict check
npm test            # Vitest unit tests (ledger, double-entry, IBAN, webhooks)
npm run test:e2e    # Playwright E2E (register -> Stripe webhook top-up -> transfer -> CSV export)
```

---

## 6. "Before Going to Production" Checklist

- [ ] **Real Core Banking / Safeguarding Partner**: Replace simulated ledger & clearing accounts with a licensed EMI/credit institution safeguarding architecture and real SEPA/SWIFT settlement rails.
- [ ] **Distributed Rate Limiting & Lock Store**: Move sliding-window rate limits from in-memory `Map` to Redis (`@upstash/ratelimit` or cluster Redis) so limits hold across multiple Next.js instances.
- [ ] **Secret Management & KMS**: Store `SESSION_SECRET`, `TOTP_ENCRYPTION_KEY`, and `STRIPE_SECRET_KEY` in a cloud KMS/Secret Manager (never `.env` files on disk) with envelope encryption & key rotation for TOTP secrets.
- [ ] **Audit Log WORM Storage**: Stream `AuditLog` events to append-only / WORM storage (e.g., S3 Object Lock or Cloud Audit Logs) so even DB superusers cannot alter historical logs.
- [ ] **KYC / AML / Sanctions Screening**: Integrate identity verification (eID/document check), PEP/sanctions screening, and formal SAR/STR case workflows before onboarding real customers.
- [ ] **Production PSD2 SCA Compliance**: Upgrade step-up authentication to WebAuthn/FIDO2 passkeys or device-bound push signing bound dynamically to payee IBAN + amount.
- [ ] **Database Hardening**: Enforce SSL/TLS (`sslmode=require`), connection pooling (`PgBouncer` / RDS Proxy), automated encrypted PITR backups, and periodic ledger reconciliation jobs verifying `SUM(DEBIT) = SUM(CREDIT)` across all entries.
- [ ] **Stripe Live Readiness**: Configure restricted live keys, enable Radar fraud rules, set up dead-letter retry queues for webhook outages, and verify idempotency across multi-region deployments.
