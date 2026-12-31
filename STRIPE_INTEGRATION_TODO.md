# Stripe Integration TODO & Owner Payout Setup

This checklist summarizes the completed **Easy Payout Destination** wiring, removal of the old connection (`STRIPE_FITTRACK_BILLING`), and the remaining credentials you need to configure to go live.

## 1. What Was Configured
- **Owner Stripe Account Email (Default):** `joeyaleskantelt1@gmail.com` (`STRIPE_OWNER_EMAIL` in `.env.example`, `functions/.env.example`, `BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL`, and `functions/index.js`).
- **Company Name (Default):** `OISTARS`.
- **Old Connection Removed:**
  - All references to `STRIPE_FITTRACK_BILLING` and `FITTRACK LIVE` / `FITTRACK READY` labels were removed from Android code, Cloud Functions, `.env.example`, `strings.xml` (EN & NL), and tests.
  - A hardcoded live publishable key fixture in `functions/stripe-backend.test.js` was replaced with a test fixture (`pk_test_...`).
  - Added **Remove Old Connection** in `LiveStripeConnectCard` and `PayoutDestinationDialog`, backed by `DELETE /api/stripe/payout-destination` and `POST /api/stripe/payout-destination/disconnect`. Once disconnected, `resolveAuthorizedConnectAccountId()` sets `stripeDisconnected: true` and refuses to fall back to any old `STRIPE_CONNECT_ACCOUNT_ID`.
- **Easy Payout Destination UI & Backend:**
  - `GET /api/stripe/payout-destination` — current connection state, owner email, company name, external banks.
  - `POST /api/stripe/payout-destination/onboarding-link` — creates/reuses Stripe Connect Express account (`joeyaleskantelt1@gmail.com`) and returns a validated `https://connect.stripe.com/...` onboarding link.
  - `POST /api/stripe/payout-destination/iban` — validates ISO 13616 IBAN checksum and attaches the external bank account as default for currency.
  - `POST /api/stripe/payout-destination/dashboard-link` — returns a validated Stripe Express login link.
  - `DELETE /api/stripe/payout-destination` (and `POST .../disconnect`) — clears the old connection and writes `STRIPE_CONNECTION_REMOVED` to `payout_audit_logs`.
- **Embedded Checkout Session (`ui_mode: "form"`):**
  - `POST /api/stripe/checkout-sessions` supports both existing hosted mode and embedded form mode (`uiMode: "form"`), sending `Stripe-Version: 2026-03-25.dahlia` and applying these Checkout Studio parameters:
    - `ui_mode: "form"`
    - `billing_address_collection: "auto"`
    - `phone_number_collection: { enabled: false }`
    - `automatic_tax: { enabled: false }`
    - `submit_type: "auto"`
    - `payment_method_collection: "always"` (when `mode === "subscription"`)
    - `saved_payment_method_options: { payment_method_save: "enabled" }`
    - `integration_identifier: "custom_embedded_web_0001"`
  - Webhook handler (`POST /api/webhooks/stripe`) handles `payout.*`, `payment_intent.succeeded`, `checkout.session.completed`, `checkout.session.async_payment_succeeded`, and `account.updated`.

## 2. Secrets You Need to Set
Never commit live secret keys (`sk_live_...`, `whsec_...`) into Android code or Git.

1. **AI Studio Secrets (Android client — publishable only):**
   - `STRIPE_PUBLISHABLE_KEY` — your `pk_test_...` or `pk_live_...` key from Stripe Dashboard.
   - `STRIPE_OWNER_EMAIL` — `joeyaleskantelt1@gmail.com` (already defaulted).
   - `BACKEND_BASE_URL` — your deployed Cloud Functions URL (e.g. `https://<region>-<project>.cloudfunctions.net/api`).

2. **Cloud Functions Backend Environment (`functions/.env` or Secret Manager):**
   - `STRIPE_SECRET_KEY` — your `sk_test_...` or `sk_live_...` key (server-only).
   - `STRIPE_PUBLISHABLE_KEY` — matching `pk_test_...` or `pk_live_...` key.
   - `STRIPE_WEBHOOK_SECRET` — `whsec_...` from Stripe Webhooks endpoint pointing to `/api/webhooks/stripe`.
   - `STRIPE_OWNER_EMAIL=joeyaleskantelt1@gmail.com`.
   - Remove or leave blank `STRIPE_CONNECT_ACCOUNT_ID` if you do not want a server-wide fallback account.

## 3. Recommended Rollout Steps
1. Open the app → **Owner Payouts** → tap **Payout Destination**.
2. Confirm owner email is **`joeyaleskantelt1@gmail.com`** and tap **Remove Old Connection** if any previous account ID was linked.
3. Deploy `functions/` with your Stripe test/live keys set in Secret Manager.
4. Tap **Connect Stripe Onboarding** to complete Express verification for `joeyaleskantelt1@gmail.com`.
5. Save your payout IBAN and verify the balance syncs cleanly under the new connection.
6. Test webhooks locally or with Stripe CLI:
   ```bash
   stripe listen --forward-to http://127.0.0.1:5001/<project>/us-central1/api/webhooks/stripe
   ```
7. Re-run backend verification:
   ```bash
   node --test functions/stripe-backend.test.js
   ```
