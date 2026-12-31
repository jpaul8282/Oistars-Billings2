package com.oistars.billings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BusinessProfileStore
import com.example.data.model.BusinessProfile
import com.example.data.service.PayoutLiveService
import com.example.data.service.StripeHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StripePayoutDestinationTest {

    @Test
    fun defaultOwnerStripeAccountIsJoeyAndCompanyIsOistars() {
        val profile = BusinessProfile()
        assertEquals("joeyaleskantelt1@gmail.com", profile.stripeOwnerEmail)
        assertEquals("OISTARS", profile.stripeCompanyName)
        assertEquals("NL", profile.stripePayoutCountry)
        assertFalse(profile.stripeConnectionRemoved)
        assertEquals("", profile.stripeAccountId)
    }

    @Test
    fun businessProfileStorePersistsStripeDestinationAndRemovalState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BusinessProfileStore(context)
        val saved = store.save(
            BusinessProfile(
                stripeOwnerEmail = "joeyaleskantelt1@gmail.com",
                stripeCompanyName = "OISTARS",
                stripeAccountId = "acct_old_123",
                stripePayoutCountry = "NL",
                stripeConnectionRemoved = false
            )
        )
        assertEquals("acct_old_123", saved.stripeAccountId)
        val loaded = store.load()
        assertEquals("joeyaleskantelt1@gmail.com", loaded.stripeOwnerEmail)
        assertEquals("OISTARS", loaded.stripeCompanyName)
        assertEquals("acct_old_123", loaded.stripeAccountId)

        store.save(loaded.copy(stripeAccountId = "", stripeConnectionRemoved = true))
        val afterRemove = store.load()
        assertEquals("", afterRemove.stripeAccountId)
        assertTrue(afterRemove.stripeConnectionRemoved)
        assertEquals("joeyaleskantelt1@gmail.com", afterRemove.stripeOwnerEmail)
    }

    @Test
    fun payoutLiveServiceUsesCleanPublishableKeyLabelAndClearsOldConnection() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val service = PayoutLiveService(
            context = context,
            stripePublishableKeyOverride = "pk_test_oistars_fixture_123456",
            destinationProvider = {
                BusinessProfile(
                    stripeOwnerEmail = "joeyaleskantelt1@gmail.com",
                    stripeAccountId = "acct_old_999",
                    stripeConnectionRemoved = false
                )
            }
        )
        val initial = service.stripeBalanceState.value
        assertEquals("STRIPE_PUBLISHABLE_KEY", initial.destinationLabel)
        assertEquals("joeyaleskantelt1@gmail.com", initial.ownerEmail)
        assertEquals("acct_old_999", initial.accountId)

        service.resetStripeConnectionLocally("joeyaleskantelt1@gmail.com")
        val cleared = service.stripeBalanceState.value
        assertNull(cleared.accountId)
        assertTrue(cleared.connectionRemoved)
        assertFalse(cleared.isConfigured)
        assertEquals("joeyaleskantelt1@gmail.com", cleared.ownerEmail)
    }

    @Test
    fun stripeHostedUrlValidationAllowsOnlyHttpsStripeDomains() {
        assertTrue(StripeHelpers.isValidStripeHostedUrl("https://connect.stripe.com/setup/e/acct_123"))
        assertTrue(StripeHelpers.isValidStripeHostedUrl("https://stripe.com/dashboard"))
        assertFalse(StripeHelpers.isValidStripeHostedUrl("http://connect.stripe.com/setup"))
        assertFalse(StripeHelpers.isValidStripeHostedUrl("https://evil.example.com/stripe.com"))
        assertFalse(StripeHelpers.isValidStripeHostedUrl("javascript:alert(1)"))
    }
}
