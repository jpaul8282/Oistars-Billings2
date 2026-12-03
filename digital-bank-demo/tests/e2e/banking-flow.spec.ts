import crypto from 'node:crypto';
import { expect, test } from '@playwright/test';
import Stripe from 'stripe';

test('register -> top up (verified Stripe test webhook) -> transfer -> export CSV', async ({
  page,
  request,
}) => {
  const uniqueSuffix = crypto.randomUUID().slice(0, 8);
  const senderEmail = `e2e-sender-${uniqueSuffix}@demo.oistars.nl`;
  const recipientEmail = `e2e-recipient-${uniqueSuffix}@demo.oistars.nl`;
  const demoPass = 'E2eStrong!Password#2026';

  // 1. Create a recipient account via API so we have a valid internal destination IBAN
  const recipientReg = await request.post('/api/auth/register', {
    headers: { 'X-Requested-With': 'DigitalBankDemo' },
    data: {
      fullName: 'E2E Recipient',
      email: recipientEmail,
      password: demoPass,
      preferredLocale: 'en',
    },
  });
  expect(recipientReg.status()).toBe(201);
  const recipientJson = (await recipientReg.json()) as {
    primaryAccount: { iban: string };
  };
  const recipientIban = recipientJson.primaryAccount.iban;

  // 2. Register the main E2E customer in the browser UI
  await page.goto('/register');
  await page.getByLabel(/Full name/i).fill('E2E Customer');
  await page.getByLabel(/Email address/i).fill(senderEmail);
  await page.getByLabel(/Password/i).fill(demoPass);
  await page.getByRole('button', { name: /Create Account/i }).click();

  await expect(page).toHaveURL(/\/dashboard/);

  // Inspect newly created EUR checking account via authenticated page request
  const accountsRes = await page.request.get('/api/accounts');
  expect(accountsRes.status()).toBe(200);
  const accountsData = (await accountsRes.json()) as {
    user?: unknown;
    accounts: Array<{ id: string; iban: string; currency: string; balanceMinor: string }>;
  };
  const primaryAccount = accountsData.accounts[0]!;
  expect(primaryAccount.currency).toBe('EUR');

  const meRes = await page.request.get('/api/auth/me');
  const meData = (await meRes.json()) as { user: { id: string } };

  // 3. Top up via Stripe test webhook (signed checkout.session.completed event)
  const webhookSecret = process.env.STRIPE_WEBHOOK_SECRET || 'whsec_test_e2e_secret';
  const stripe = new Stripe(process.env.STRIPE_SECRET_KEY || 'sk_test_placeholder_for_signing');

  const eventPayload = JSON.stringify({
    id: `evt_test_e2e_${uniqueSuffix}`,
    object: 'event',
    type: 'checkout.session.completed',
    livemode: false,
    data: {
      object: {
        id: `cs_test_e2e_${uniqueSuffix}`,
        object: 'checkout.session',
        payment_status: 'paid',
        amount_total: 25000,
        currency: 'eur',
        payment_intent: `pi_test_e2e_${uniqueSuffix}`,
        payment_method_types: ['ideal'],
        metadata: {
          userId: meData.user.id,
          accountId: primaryAccount.id,
          currency: 'EUR',
          amountMinor: '25000',
          topupIdempotencyKey: `topup-e2e-${uniqueSuffix}`,
          paymentMethodLabel: 'ideal',
        },
      },
    },
  });

  const sigHeader = stripe.webhooks.generateTestHeaderString({
    payload: eventPayload,
    secret: webhookSecret,
  });

  const webhookRes = await request.post('/api/webhooks/stripe', {
    headers: {
      'stripe-signature': sigHeader,
      'content-type': 'application/json',
    },
    data: eventPayload,
  });
  expect(webhookRes.status()).toBe(200);

  await page.reload();
  await expect(page.getByText('€250.00')).toBeVisible();

  // 4. Execute internal IBAN transfer (€120.00 -> under €500 step-up threshold) with mandatory review screen
  await page.goto('/transfers');
  await page.getByLabel(/Recipient IBAN/i).fill(recipientIban);
  await page.getByLabel(/Amount/i).fill('120.00');
  await page.getByLabel(/Reference \/ Description/i).fill('Playwright E2E transfer');
  await page.getByRole('button', { name: /Review Transfer/i }).click();

  await expect(page.getByText(/Mandatory Transfer Review/i)).toBeVisible();
  await expect(page.getByText('E2E Recipient')).toBeVisible();
  await page.getByRole('button', { name: /Confirm & Execute Transfer/i }).click();

  await expect(page.getByText(/Transfer Executed/i)).toBeVisible();

  // 5. History & CSV Export verification
  await page.goto('/transactions');
  await expect(page.getByText('Playwright E2E transfer')).toBeVisible();

  const downloadPromise = page.waitForEvent('download');
  await page.getByRole('button', { name: /Export CSV/i }).click();
  const download = await downloadPromise;
  expect(download.suggestedFilename()).toContain('.csv');
});
