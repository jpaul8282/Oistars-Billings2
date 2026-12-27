# Oistars Billings — Google Play Store Package

> Updated for **Version 12.0 (`versionCode = 12`)** and synced with `app/build.gradle.kts`, `AndroidManifest.xml`, and `metadata.json`.

All ready-to-paste Google Play Store assets and declarations now live in **`play-store-listing/`**:

- **English Listing (en-US):** `play-store-listing/listing-en-US.md`
- **Dutch Listing (nl-NL):** `play-store-listing/listing-nl-NL.md`
- **Data Safety, Policy & Privacy Draft:** `play-store-listing/data-safety-and-policy.md`
- **App Icon (512×512 PNG):** `play-store-listing/assets/app-icon-512.png`
- **Feature Graphic (1024×500 PNG):** `play-store-listing/assets/feature-graphic-1024x500.png`

## Current Build Metadata

| Field | Value |
|---|---|
| App Name | `Oistars Billings` |
| Application ID | `com.oistars.billings` |
| Version Name | `12.0` |
| Version Code | `12` |
| Min SDK / Target SDK | `24` / `36` |
| Category | Business |
| Support Email | `info@oistarswebshopbrands.com` |
| Auth Mode | Local-first (Google Sign-In removed; optional BiometricPrompt lock) |
| Android Backup | Disabled (`android:allowBackup="false"`) |

## Permissions (`AndroidManifest.xml`)

- `android.permission.INTERNET` (install-time)
- `android.permission.ACCESS_NETWORK_STATE` (install-time)
- `android.permission.POST_NOTIFICATIONS` (optional runtime permission for overdue invoice reminders)

## Remaining Manual Steps in Google Play Console

1. Upload your signed release bundle (`app-release.aab`, `versionCode 12`).
2. Host the Privacy Policy from `play-store-listing/data-safety-and-policy.md` at a public HTTPS URL and paste the URL in Play Console.
3. Upload `play-store-listing/assets/app-icon-512.png`, `play-store-listing/assets/feature-graphic-1024x500.png`, and 2–8 PNG/JPEG phone screenshots captured directly from the running app.
4. Paste the English and Dutch store text from `listing-en-US.md` and `listing-nl-NL.md`.
5. Complete **Data Safety**, **Content Rating**, **Target Audience (18+)**, **Ads (No)**, and **Financial Features** declarations, then test via Internal/Closed Testing first.

> Note: Google Play Console rejects SVG uploads. The legacy vector files in `assets/` are kept only for design reference; use the PNG files in `play-store-listing/assets/` for upload.
