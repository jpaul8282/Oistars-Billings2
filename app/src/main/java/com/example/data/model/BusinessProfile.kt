package com.example.data.model

/**
 * Persisted business, tax, payout destination, and security profile shared across
 * Dashboard, Owner Payouts, Invoice previews, PDF exports, CSV exports, and App Lock.
 */
data class BusinessProfile(
    val billingOwnerName: String = DEFAULT_OWNER_NAME,
    val billingOwnerEmail: String = DEFAULT_OWNER_EMAIL,
    val legalName: String = DEFAULT_LEGAL_NAME,
    val vatNumber: String = DEFAULT_VAT_NUMBER,
    val kvkNumber: String = DEFAULT_KVK_NUMBER,
    val businessAddress: String = DEFAULT_ADDRESS,
    val currency: String = DEFAULT_CURRENCY,
    val defaultTermsDays: Int = DEFAULT_TERMS_DAYS,
    val bankName: String = DEFAULT_BANK_NAME,
    val ibanNumber: String = DEFAULT_IBAN,
    val bicCode: String = DEFAULT_BIC,
    val defaultVatRate: Double = DEFAULT_VAT_RATE,
    val autoEmailReceipts: Boolean = true,
    val biometricLock: Boolean = false,
    val isDarkTheme: Boolean = false,
    val appLanguage: String = DEFAULT_APP_LANGUAGE,
    val spatialEnabled: Boolean = true,
    val spatialIntensity: Float = DEFAULT_SPATIAL_INTENSITY,
    val spatialAmbientGrid: Boolean = true,
    val logoPath: String = "",
    val livePayoutMode: Boolean = false,
    val stripeOwnerEmail: String = DEFAULT_STRIPE_OWNER_EMAIL,
    val stripeCompanyName: String = DEFAULT_STRIPE_COMPANY_NAME,
    val stripeAccountId: String = "",
    val stripePayoutCountry: String = DEFAULT_STRIPE_COUNTRY,
    val stripeConnectionRemoved: Boolean = false
) {
    val normalizedIban: String
        get() = ibanNumber.replace(Regex("\\s+"), "").uppercase()

    val formattedIban: String
        get() = normalizedIban.chunked(4).joinToString(" ")

    val normalizedBic: String
        get() = bicCode.replace(Regex("\\s+"), "").uppercase()

    val currencyDisplayLabel: String
        get() = when (currency.uppercase()) {
            "USD" -> "USD ($)"
            "GBP" -> "GBP (£)"
            else -> "EUR (€)"
        }

    val ownerInitials: String
        get() = billingOwnerName
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercase() }
            .joinToString("")
            .ifBlank { "JW" }

    companion object {
        const val DEFAULT_OWNER_NAME = "Jürgen Paul Westerveld"
        const val DEFAULT_OWNER_EMAIL = "westerveldjp@gmail.com"
        const val DEFAULT_LEGAL_NAME = "Oistars International B.V."
        const val DEFAULT_VAT_NUMBER = "NL849302194B01"
        const val DEFAULT_KVK_NUMBER = "83920194"
        const val DEFAULT_ADDRESS = "Keizersgracht 421, 1016 EK Amsterdam"
        const val DEFAULT_CURRENCY = "EUR"
        const val DEFAULT_TERMS_DAYS = 14
        const val DEFAULT_BANK_NAME = "ING Bank N.V."
        const val DEFAULT_IBAN = "NL43 INGB 0006 3721 46"
        const val DEFAULT_BIC = "INGBNL2A"
        const val DEFAULT_VAT_RATE = 21.0
        const val DEFAULT_APP_LANGUAGE = "system"
        const val DEFAULT_SPATIAL_INTENSITY = 0.7f
        const val DEFAULT_STRIPE_OWNER_EMAIL = "joeyaleskantelt1@gmail.com"
        const val DEFAULT_STRIPE_COMPANY_NAME = "OISTARS"
        const val DEFAULT_STRIPE_COUNTRY = "NL"
        val SUPPORTED_LANGUAGES = listOf("system", "en", "nl")

        private val IBAN_REGEX = Regex("^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$")
        private val BIC_REGEX = Regex("^[A-Z]{4}[A-Z]{2}[A-Z0-9]{2}([A-Z0-9]{3})?$")

        fun parseCurrencyCode(displayOrCode: String): String = when {
            displayOrCode.startsWith("USD", ignoreCase = true) -> "USD"
            displayOrCode.startsWith("GBP", ignoreCase = true) -> "GBP"
            else -> "EUR"
        }

        fun formatIbanDisplay(rawIban: String): String =
            rawIban.replace(Regex("\\s+"), "").uppercase().chunked(4).joinToString(" ")

        fun isValidIbanFormat(rawIban: String): Boolean {
            val clean = rawIban.replace(Regex("\\s+"), "").uppercase()
            if (!IBAN_REGEX.matches(clean)) return false
            return isValidIbanChecksum(clean)
        }

        /**
         * Verifies the ISO 13616 MOD-97-10 check digits (remainder must equal 1).
         * Computes remainder incrementally to avoid numeric overflow on long IBANs.
         */
        fun isValidIbanChecksum(rawIban: String): Boolean {
            val clean = rawIban.replace(Regex("\\s+"), "").uppercase()
            if (!IBAN_REGEX.matches(clean)) return false
            val rearranged = clean.substring(4) + clean.substring(0, 4)
            var remainder = 0
            for (ch in rearranged) {
                when (ch) {
                    in '0'..'9' -> remainder = (remainder * 10 + (ch - '0')) % 97
                    in 'A'..'Z' -> {
                        val value = ch - 'A' + 10
                        remainder = (remainder * 10 + (value / 10)) % 97
                        remainder = (remainder * 10 + (value % 10)) % 97
                    }
                    else -> return false
                }
            }
            return remainder == 1
        }

        fun isValidBicFormat(rawBic: String): Boolean {
            val clean = rawBic.replace(Regex("\\s+"), "").uppercase()
            return BIC_REGEX.matches(clean)
        }
    }
}
