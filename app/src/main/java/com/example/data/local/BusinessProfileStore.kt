package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.BusinessProfile

/**
 * Local device-only store for BusinessProfile preferences.
 * Note: sharedpref is excluded from cloud backup via backup_rules.xml / allowBackup="false",
 * and sensitive payout IBAN data is encrypted at rest using Android Keystore AES-256-GCM
 * via [SecureFieldCipher].
 */
class BusinessProfileStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): BusinessProfile {
        val rawStoredIban = prefs.getString(KEY_IBAN_ENCRYPTED, null)
        val decryptedIban = if (!rawStoredIban.isNullOrBlank()) {
            SecureFieldCipher.decrypt(rawStoredIban).ifBlank { BusinessProfile.DEFAULT_IBAN }
        } else {
            BusinessProfile.DEFAULT_IBAN
        }

        return BusinessProfile(
            billingOwnerName = prefs.getString(KEY_OWNER_NAME, BusinessProfile.DEFAULT_OWNER_NAME)
                ?.takeIf { it.isNotBlank() } ?: BusinessProfile.DEFAULT_OWNER_NAME,
            billingOwnerEmail = prefs.getString(KEY_OWNER_EMAIL, BusinessProfile.DEFAULT_OWNER_EMAIL)
                ?.takeIf { it.isNotBlank() } ?: BusinessProfile.DEFAULT_OWNER_EMAIL,
            legalName = prefs.getString(KEY_LEGAL_NAME, BusinessProfile.DEFAULT_LEGAL_NAME)
                ?.takeIf { it.isNotBlank() } ?: BusinessProfile.DEFAULT_LEGAL_NAME,
            vatNumber = prefs.getString(KEY_VAT_NUMBER, BusinessProfile.DEFAULT_VAT_NUMBER)
                ?: BusinessProfile.DEFAULT_VAT_NUMBER,
            kvkNumber = prefs.getString(KEY_KVK_NUMBER, BusinessProfile.DEFAULT_KVK_NUMBER)
                ?: BusinessProfile.DEFAULT_KVK_NUMBER,
            businessAddress = prefs.getString(KEY_ADDRESS, BusinessProfile.DEFAULT_ADDRESS)
                ?: BusinessProfile.DEFAULT_ADDRESS,
            currency = prefs.getString(KEY_CURRENCY, BusinessProfile.DEFAULT_CURRENCY)
                ?.let { BusinessProfile.parseCurrencyCode(it) } ?: BusinessProfile.DEFAULT_CURRENCY,
            defaultTermsDays = prefs.getInt(KEY_DEFAULT_TERMS_DAYS, BusinessProfile.DEFAULT_TERMS_DAYS)
                .coerceIn(0, 365),
            bankName = prefs.getString(KEY_BANK_NAME, BusinessProfile.DEFAULT_BANK_NAME)
                ?.takeIf { it.isNotBlank() } ?: BusinessProfile.DEFAULT_BANK_NAME,
            ibanNumber = BusinessProfile.formatIbanDisplay(decryptedIban),
            bicCode = (prefs.getString(KEY_BIC_CODE, BusinessProfile.DEFAULT_BIC)
                ?.takeIf { it.isNotBlank() } ?: BusinessProfile.DEFAULT_BIC).uppercase(),
            defaultVatRate = prefs.getString(KEY_DEFAULT_VAT_RATE, null)?.toDoubleOrNull()
                ?.coerceIn(0.0, 100.0) ?: BusinessProfile.DEFAULT_VAT_RATE,
            autoEmailReceipts = prefs.getBoolean(KEY_AUTO_EMAIL_RECEIPTS, true),
            biometricLock = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false),
            isDarkTheme = prefs.getBoolean(KEY_DARK_THEME, false),
            appLanguage = prefs.getString(KEY_APP_LANGUAGE, BusinessProfile.DEFAULT_APP_LANGUAGE)
                ?.takeIf { it in BusinessProfile.SUPPORTED_LANGUAGES }
                ?: BusinessProfile.DEFAULT_APP_LANGUAGE,
            spatialEnabled = prefs.getBoolean(KEY_SPATIAL_ENABLED, true),
            spatialIntensity = prefs.getFloat(KEY_SPATIAL_INTENSITY, BusinessProfile.DEFAULT_SPATIAL_INTENSITY)
                .coerceIn(0.2f, 1.0f),
            spatialAmbientGrid = prefs.getBoolean(KEY_SPATIAL_AMBIENT_GRID, true),
            logoPath = prefs.getString(KEY_LOGO_PATH, "") ?: "",
            livePayoutMode = prefs.getBoolean(KEY_LIVE_PAYOUT_MODE, false),
            stripeOwnerEmail = prefs.getString(KEY_STRIPE_OWNER_EMAIL, BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL)
                ?.takeIf { it.isNotBlank() } ?: BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL,
            stripeCompanyName = prefs.getString(KEY_STRIPE_COMPANY_NAME, BusinessProfile.DEFAULT_STRIPE_COMPANY_NAME)
                ?.takeIf { it.isNotBlank() } ?: BusinessProfile.DEFAULT_STRIPE_COMPANY_NAME,
            stripeAccountId = prefs.getString(KEY_STRIPE_ACCOUNT_ID, "") ?: "",
            stripePayoutCountry = prefs.getString(KEY_STRIPE_PAYOUT_COUNTRY, BusinessProfile.DEFAULT_STRIPE_COUNTRY)
                ?.takeIf { it.isNotBlank() } ?: BusinessProfile.DEFAULT_STRIPE_COUNTRY,
            stripeConnectionRemoved = prefs.getBoolean(KEY_STRIPE_CONNECTION_REMOVED, false)
        )
    }

    fun save(profile: BusinessProfile): BusinessProfile {
        val sanitized = profile.copy(
            billingOwnerName = profile.billingOwnerName.trim().ifBlank { BusinessProfile.DEFAULT_OWNER_NAME },
            billingOwnerEmail = profile.billingOwnerEmail.trim().ifBlank { BusinessProfile.DEFAULT_OWNER_EMAIL },
            legalName = profile.legalName.trim().ifBlank { BusinessProfile.DEFAULT_LEGAL_NAME },
            vatNumber = profile.vatNumber.trim().uppercase(),
            kvkNumber = profile.kvkNumber.trim(),
            businessAddress = profile.businessAddress.trim(),
            currency = BusinessProfile.parseCurrencyCode(profile.currency),
            defaultTermsDays = profile.defaultTermsDays.coerceIn(0, 365),
            bankName = profile.bankName.trim().ifBlank { BusinessProfile.DEFAULT_BANK_NAME },
            ibanNumber = BusinessProfile.formatIbanDisplay(
                profile.ibanNumber.ifBlank { BusinessProfile.DEFAULT_IBAN }
            ),
            bicCode = profile.bicCode.replace(Regex("\\s+"), "").uppercase()
                .ifBlank { BusinessProfile.DEFAULT_BIC },
            defaultVatRate = profile.defaultVatRate.coerceIn(0.0, 100.0),
            stripeOwnerEmail = profile.stripeOwnerEmail.trim().ifBlank { BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL },
            stripeCompanyName = profile.stripeCompanyName.trim().ifBlank { BusinessProfile.DEFAULT_STRIPE_COMPANY_NAME },
            stripeAccountId = profile.stripeAccountId.trim(),
            stripePayoutCountry = profile.stripePayoutCountry.trim().uppercase().ifBlank { BusinessProfile.DEFAULT_STRIPE_COUNTRY }
        )

        val encryptedIban = SecureFieldCipher.encrypt(sanitized.normalizedIban)

        prefs.edit()
            .putString(KEY_OWNER_NAME, sanitized.billingOwnerName)
            .putString(KEY_OWNER_EMAIL, sanitized.billingOwnerEmail)
            .putString(KEY_LEGAL_NAME, sanitized.legalName)
            .putString(KEY_VAT_NUMBER, sanitized.vatNumber)
            .putString(KEY_KVK_NUMBER, sanitized.kvkNumber)
            .putString(KEY_ADDRESS, sanitized.businessAddress)
            .putString(KEY_CURRENCY, sanitized.currency)
            .putInt(KEY_DEFAULT_TERMS_DAYS, sanitized.defaultTermsDays)
            .putString(KEY_BANK_NAME, sanitized.bankName)
            .putString(KEY_IBAN_ENCRYPTED, encryptedIban)
            .putString(KEY_BIC_CODE, sanitized.bicCode)
            .putString(KEY_DEFAULT_VAT_RATE, sanitized.defaultVatRate.toString())
            .putBoolean(KEY_AUTO_EMAIL_RECEIPTS, sanitized.autoEmailReceipts)
            .putBoolean(KEY_BIOMETRIC_LOCK, sanitized.biometricLock)
            .putBoolean(KEY_DARK_THEME, sanitized.isDarkTheme)
            .putString(KEY_APP_LANGUAGE, sanitized.appLanguage.takeIf { it in BusinessProfile.SUPPORTED_LANGUAGES } ?: BusinessProfile.DEFAULT_APP_LANGUAGE)
            .putBoolean(KEY_SPATIAL_ENABLED, sanitized.spatialEnabled)
            .putFloat(KEY_SPATIAL_INTENSITY, sanitized.spatialIntensity.coerceIn(0.2f, 1.0f))
            .putBoolean(KEY_SPATIAL_AMBIENT_GRID, sanitized.spatialAmbientGrid)
            .putString(KEY_LOGO_PATH, sanitized.logoPath)
            .putBoolean(KEY_LIVE_PAYOUT_MODE, sanitized.livePayoutMode)
            .putString(KEY_STRIPE_OWNER_EMAIL, sanitized.stripeOwnerEmail)
            .putString(KEY_STRIPE_COMPANY_NAME, sanitized.stripeCompanyName)
            .putString(KEY_STRIPE_ACCOUNT_ID, sanitized.stripeAccountId)
            .putString(KEY_STRIPE_PAYOUT_COUNTRY, sanitized.stripePayoutCountry)
            .putBoolean(KEY_STRIPE_CONNECTION_REMOVED, sanitized.stripeConnectionRemoved)
            .apply()

        return sanitized
    }

    fun setDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
    }

    fun setBiometricLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, enabled).apply()
    }

    fun setAutoEmailReceipts(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_EMAIL_RECEIPTS, enabled).apply()
    }

    fun setAppLanguage(languageCode: String) {
        val safeCode = languageCode.takeIf { it in BusinessProfile.SUPPORTED_LANGUAGES }
            ?: BusinessProfile.DEFAULT_APP_LANGUAGE
        prefs.edit().putString(KEY_APP_LANGUAGE, safeCode).apply()
    }

    fun setSpatialEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPATIAL_ENABLED, enabled).apply()
    }

    fun setSpatialIntensity(intensity: Float) {
        prefs.edit().putFloat(KEY_SPATIAL_INTENSITY, intensity.coerceIn(0.2f, 1.0f)).apply()
    }

    fun setSpatialAmbientGrid(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPATIAL_AMBIENT_GRID, enabled).apply()
    }

    fun setLogoPath(path: String) {
        prefs.edit().putString(KEY_LOGO_PATH, path).apply()
    }

    fun setLivePayoutMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIVE_PAYOUT_MODE, enabled).apply()
    }

    companion object {
        const val PREFS_NAME = "oistars_business_profile_prefs"
        const val KEY_IBAN_ENCRYPTED = "iban_encrypted"

        private const val KEY_OWNER_NAME = "owner_name"
        private const val KEY_OWNER_EMAIL = "owner_email"
        private const val KEY_LEGAL_NAME = "legal_name"
        private const val KEY_VAT_NUMBER = "vat_number"
        private const val KEY_KVK_NUMBER = "kvk_number"
        private const val KEY_ADDRESS = "business_address"
        private const val KEY_CURRENCY = "currency"
        private const val KEY_DEFAULT_TERMS_DAYS = "default_terms_days"
        private const val KEY_BANK_NAME = "bank_name"
        private const val KEY_BIC_CODE = "bic_code"
        private const val KEY_DEFAULT_VAT_RATE = "default_vat_rate"
        private const val KEY_AUTO_EMAIL_RECEIPTS = "auto_email_receipts"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_SPATIAL_ENABLED = "spatial_enabled"
        private const val KEY_SPATIAL_INTENSITY = "spatial_intensity"
        private const val KEY_SPATIAL_AMBIENT_GRID = "spatial_ambient_grid"
        private const val KEY_LOGO_PATH = "business_logo_path"
        private const val KEY_LIVE_PAYOUT_MODE = "live_payout_mode"
        private const val KEY_STRIPE_OWNER_EMAIL = "stripe_owner_email"
        private const val KEY_STRIPE_COMPANY_NAME = "stripe_company_name"
        private const val KEY_STRIPE_ACCOUNT_ID = "stripe_account_id"
        private const val KEY_STRIPE_PAYOUT_COUNTRY = "stripe_payout_country"
        private const val KEY_STRIPE_CONNECTION_REMOVED = "stripe_connection_removed"
    }
}
