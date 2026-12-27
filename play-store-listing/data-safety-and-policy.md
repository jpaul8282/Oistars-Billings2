# Google Play Console Setup — Data Safety, Policy & Privacy Draft

Application ID: `com.oistars.billings`  
Version Code: `12`  
Version Name: `12.0`  
Min SDK: `24` | Target SDK: `36`  
Support Email: `info@oistarswebshopbrands.com`  
Owner: `Jürgen Paul Westerveld` (`westerveldjp@gmail.com`)

---

## 1. Store Graphics Checklist

Google Play Console accepts **PNG or JPEG** only (not SVG).

| Asset | File | Dimensions | Status |
|---|---|---|---|
| App Icon | `play-store-listing/assets/app-icon-512.png` | `512 × 512` PNG (opaque, sRGB) | Ready |
| Feature Graphic | `play-store-listing/assets/feature-graphic-1024x500.png` | `1024 × 500` PNG (opaque, sRGB) | Ready |
| Phone Screenshots | Capture from real device/emulator (min 2, recommended 4–8) | `1080 × 1920` or `1080 × 2400` PNG/JPG | Manual step |

Recommended screenshot sequence:
1. Dashboard — Financial Overview & monthly trend charts
2. Invoices & Quotes — status filters + one-tap quote conversion
3. Invoice Details — SEPA EPC069-12 QR code & Export PDF
4. Quarterly VAT Summary — rate breakdown & CSV export
5. Clients & Stores ledger
6. 3D-Spatial Studio — interactive prism & layer inspector
7. Settings — language switcher, IBAN validation & biometric lock

---

## 2. Store Settings & Declarations

- **App Name:** `Oistars Billings` (16 / 30 characters)
- **App or Game:** App
- **Category:** **Business** *(recommended over Finance unless you are a regulated financial institution handling customer deposits directly)*
- **Free or Paid:** Free (no in-app purchases, no subscriptions billed through Google Play)
- **Ads:** **No**, the app does not contain ads.
- **Content Rating (IARC):** Complete questionnaire truthfully → expected rating **Everyone / PEGI 3**. No violence, gambling, user-generated public content, or location sharing.
- **Target Audience:** **18 and over** (business invoicing utility).
- **Financial Features Declaration:** Declare that the app is an invoicing/bookkeeping utility and does **not** provide personal loans, banking accounts, crypto trading, or regulated money-transmission services.
- **Government App:** No.
- **Affiliations:** Do **not** claim official partnership or endorsement by ING Bank, Rabobank, ABN AMRO, bunq, Stripe, or Wero/EPI.
- **Contact Details:** Email `info@oistarswebshopbrands.com` (publicly shown on Play Store).

---

## 3. Declared Permissions (`AndroidManifest.xml`)

| Permission | Type | Why Declared |
|---|---|---|
| `android.permission.INTERNET` | Normal (install-time) | Optional payment/network integrations and links |
| `android.permission.ACCESS_NETWORK_STATE` | Normal (install-time) | Check connectivity before optional network requests |
| `android.permission.POST_NOTIFICATIONS` | Runtime (Android 13+) | Optional overdue invoice reminder notifications when triggered by the user |

- Broad storage permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`): **None**
- Location, Camera, Microphone, Contacts, SMS, Call Log: **None**
- Android Auto Backup: **Disabled** (`android:allowBackup="false"`)

---

## 4. Data Safety Form Guidance

The current release runs **local-first** with Google Sign-In removed. Billing records, client entries, invoices, quotes, VAT summaries, payout destination IBAN settings, and audit logs are stored **on the user's device**.

> **Important before submitting:** If you ship a build with Firebase Analytics, Crashlytics, Cloud Firestore sync, or live Stripe API calls enabled, update the Data Safety answers accordingly to match the exact data transmitted off-device by those SDKs.

Recommended answers for the current local-first build:

1. **Does your app collect or share any of the required user data types?**
   - Under Google Play's definition, data processed strictly on-device and **never sent off the device** is **not** marked as collected.
   - Verify whether any active Firebase SDK in `app/google-services.json` transmits diagnostics or app-instance IDs; if Firebase Core/Firestore is not called automatically on launch (Google Sign-In and auto-sync are disabled), review your release APK's SDK traffic in Play Console's Pre-launch report before declaring "No data collected".
2. **Is all user data encrypted in transit?**
   - **Yes** (any optional network calls use HTTPS/TLS).
3. **Do you provide a way for users to request that their data be deleted?**
   - Since there is no mandatory cloud account, users delete all local app data by clearing app storage or uninstalling the app.

---

## 5. Privacy Policy Draft (Host at a Public HTTPS URL)

> Google Play **requires** a live, publicly accessible HTTPS URL for your Privacy Policy before publishing. Publish the text below on your website (e.g., `https://oistarswebshopbrands.com/privacy-policy`) and paste that URL into Play Console → App content → Privacy policy.

```markdown
# Privacy Policy for Oistars Billings

Effective date: December 25, 2026

Oistars Billings ("the app") is provided by Oistars / Jürgen Paul Westerveld.
Contact: info@oistarswebshopbrands.com

## 1. Data Stored on Your Device
Oistars Billings operates local-first without requiring account sign-in. Information you enter—such as business profile details, client records, store names, invoices, quotes, VAT entries, payout IBAN/BIC settings, and audit logs—is stored locally on your device. Android automatic cloud backup is disabled (`allowBackup="false"`).

## 2. Permissions
- Notifications (`POST_NOTIFICATIONS`, optional): Requested only when you trigger overdue invoice reminder alerts.
- Network (`INTERNET`, `ACCESS_NETWORK_STATE`): Used only if you invoke optional external links or configured payment integrations.

## 3. Data Sharing and Advertising
Oistars Billings does not sell your personal information, does not display third-party ads, and does not share your billing records with data brokers. When you explicitly export a PDF invoice, CSV VAT summary, or Aegis Audit Log PDF, the file is shared only with the destination app you choose via Android's share sheet.

## 4. Security
The app supports optional device biometric/passkey locking (`BiometricPrompt`) to restrict access on your device, and validates payout IBAN format using the ISO 13616 MOD-97-10 checksum.

## 5. Deleting Your Data
Because billing records are stored locally on your device, you can remove them at any time by clearing the app's storage in Android Settings or uninstalling Oistars Billings.

## 6. Children's Privacy
Oistars Billings is a business invoicing application intended for adults (18+) and is not directed to children.

## 7. Changes & Contact
Updates to this policy will be posted at this URL with a revised effective date.
Questions: info@oistarswebshopbrands.com
```

---

## 6. Remaining Manual Steps in Google Play Console

1. Build and sign the release App Bundle (`app-release.aab`, Version Code `12`, Version `12.0`).
2. Upload the Privacy Policy draft above to a public HTTPS URL and enter it under **App content → Privacy policy**.
3. Create/open `com.oistars.billings` in Play Console, paste copy from `listing-en-US.md` and `listing-nl-NL.md`, and upload `app-icon-512.png`, `feature-graphic-1024x500.png`, plus 2–8 real device screenshots.
4. Complete **Data Safety**, **Content Rating**, **Target Audience**, **Ads**, and **Financial Features** declarations using Sections 2–4 above.
5. Submit to **Internal Testing** or **Closed Testing** first to review the Pre-launch report before rolling out to Production.
