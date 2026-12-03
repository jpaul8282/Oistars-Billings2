# Architecture Overview & Entity-Relationship Diagram (ERD)

> **Demo Disclaimer:** Simulated internal double-entry ledger + Stripe **TEST MODE** only. No real money movement and no real bank credentials.

## 1. System Architecture

```
┌───────────────────────────────────────────────────────────────────────────┐
│                         Next.js App Router (UI)                           │
│  Auth (/login, /register, /2fa) • Dashboard • Transfers • Cards • Admin   │
└───────────────────────────────┬───────────────────────────┬───────────────┘
                                │ same-origin + httpOnly     │ Stripe.js /
                                │ session cookie + CSRF      │ Checkout
                                ▼                            ▼
┌───────────────────────────────────────────┐   ┌───────────────────────────┐
│        Next.js Route Handlers (/api/*)    │   │     Stripe (TEST MODE)    │
│  - Zod input validation & error mapping   │   │  - Checkout (iDEAL/Card)  │
│  - Sliding-window rate limiter            │   │  - Webhooks (HMAC sig)    │
│  - Origin/CSRF verification + strict CORS │   └────────────┬──────────────┘
│  - Argon2id + TOTP 2FA (step-up > €500)   │                │
└───────────────────────┬───────────────────┘                │ POST /api/webhooks/stripe
                        │                                    ▼
                        │                    ┌──────────────────────────────┐
                        │                    │  Verified Webhook Processor  │
                        │                    │  - StripeWebhookEvent dedup  │
                        │                    │  - Atomic ledger credit      │
                        │                    └───────────────┬──────────────┘
                        ▼                                    ▼
┌───────────────────────────────────────────────────────────────────────────┐
│              PostgreSQL 16 (Prisma ORM + Row-Level Locking)               │
│  - SELECT ... FOR UPDATE on BankAccount rows inside DB transactions       │
│  - Integer minor units (BigInt cents) — zero floating-point arithmetic    │
│  - Balanced Double-Entry Ledger (DEBIT + CREDIT per LedgerTransaction)    │
│  - Immutable AuditLog + Idempotency keys                                  │
└───────────────────────────────────────────────────────────────────────────┘
```

## 2. Entity-Relationship Diagram (ERD)

```
+------------------+       1:N       +-------------------+
|      User        |---------------->|      Session      |
+------------------+                 +-------------------+
| id (PK)          |                 | id (PK)           |
| email (UQ)       |                 | userId (FK)       |
| passwordHash     |                 | tokenHash (UQ)    |
| fullName         |                 | twoFactorVerified |
| role (CUST|ADMIN)|                 | expiresAt         |
| totpSecretEnc    |                 +-------------------+
| totpEnabled      |
| failedLogins     |       1:N       +-------------------+
| lockedUntil      |---------------->|    BankAccount    |
| isFrozen         |                 +-------------------+
| preferredLocale  |                 | id (PK)           |
| theme            |                 | userId (FK)       |
+------------------+                 | iban (UQ)         |
        |                            | currency (EUR/..) |
        | 1:N                        | balanceMinor (i64)|
        v                            | status (ACT|FRZ)  |
+------------------+                 | isPrimary         |
|    AuditLog      |                 +-------------------+
+------------------+                   |       |       |
| id (PK)          |                   | 1:N   |       | 1:N
| actorUserId (FK) |                   v       |       v
| targetUserId(FK) |   +---------------+--+    |   +-------------------+
| action           |   |   VirtualCard    |    |   |    LedgerEntry    |
| metadata (JSONB) |   +------------------+    |   +-------------------+
| createdAt        |   | id (PK)          |    |   | id (PK)           |
+------------------+   | userId (FK)      |    |   | transactionId(FK) |
                       | accountId (FK)   |    |   | accountId (FK)    |
                       | last4            |    |   | direction (DB|CR) |
                       | monthlyLimitMinor|    |   | amountMinor (i64) |
                       | spentThisMonth   |    |   | balanceAfterMinor |
                       | isFrozen         |    |   +-------------------+
                       +------------------+    |             ^
                                               |             | 1:N
                                               |   +-------------------+
                                               +-->| LedgerTransaction |
                                                   +-------------------+
                                                   | id (PK)           |
                                                   | idempotencyKey(UQ)|
                                                   | type / status     |
                                                   | currency          |
                                                   | amountMinor (i64) |
                                                   | fromAccountId(FK) |
                                                   | toAccountId (FK)  |
                                                   | stripePaymentInt. |
                                                   | flaggedReason     |
                                                   +-------------------+

+-----------------------+
| StripeWebhookEvent    |
+-----------------------+
| id (PK, evt_...)      |
| type                  |
| processedAt           |
+-----------------------+
```

## 3. Core Invariants

1. **Integer Minor Units Only**: All balances, limits, and ledger entries are stored as `BIGINT` (`BigInt` in Prisma) representing cents/pence.
2. **Balanced Double-Entry**: Every posted `LedgerTransaction` writes matched `DEBIT` and `CREDIT` `LedgerEntry` rows inside a single Serializable / `SELECT ... FOR UPDATE` PostgreSQL transaction. External Stripe top-ups credit the user account and debit the system settlement clearing account (`SYSTEM_CLEARING_<CURRENCY>`).
3. **Auth & Step-Up 2FA**: Passwords use Argon2id, TOTP secrets are encrypted at rest with AES-256-GCM, sessions use CSPRNG tokens hashed with SHA-256 in `httpOnly` cookies, and transfers above €500 (50,000 cents) require `twoFactorVerified` / fresh TOTP verification.
