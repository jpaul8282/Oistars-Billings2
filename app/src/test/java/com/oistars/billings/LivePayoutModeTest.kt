package com.oistars.billings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BusinessProfileStore
import com.example.data.model.BusinessProfile
import com.example.data.service.IngLiveAccountState
import com.example.data.service.PayoutModeReadiness
import com.example.data.service.StripeLiveBalanceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LivePayoutModeTest {

    @Test
    fun readiness_blocksWhenLocalLoopbackOrUnauthenticatedOrTestMode() {
        val profile = BusinessProfile(
            ibanNumber = "NL91 ABNA 0417 1643 00",
            bicCode = "ABNANL2A"
        )
        val readiness = PayoutModeReadiness.evaluate(
            profile = profile,
            stripeState = StripeLiveBalanceState(isConfigured = true, isLiveMode = false),
            ingState = IngLiveAccountState(isConfigured = true, isSandbox = true),
            backendBaseUrl = "http://10.0.2.2:5001",
            hasAuthSession = false,
            stripePublishableKey = "pk_test_1234567890abcdef"
        )

        assertTrue(readiness.validIban)
        assertTrue(readiness.validBic)
        assertFalse(readiness.backendUrlConfigured)
        assertFalse(readiness.authSessionReady)
        assertFalse(readiness.hasLiveRail)
        assertFalse(readiness.canDispatchLive)
    }

    @Test
    fun readiness_blocksWhenIbanInvalidEvenIfLiveRailConfigured() {
        val profile = BusinessProfile(
            ibanNumber = "NL00 ABNA 0417 1643 00",
            bicCode = "ABNANL2A"
        )
        val readiness = PayoutModeReadiness.evaluate(
            profile = profile,
            stripeState = StripeLiveBalanceState(isConfigured = true, isLiveMode = true),
            ingState = IngLiveAccountState(),
            backendBaseUrl = "https://api.example.com",
            hasAuthSession = true
        )

        assertFalse(readiness.validIban)
        assertTrue(readiness.backendUrlConfigured)
        assertTrue(readiness.hasLiveRail)
        assertFalse(readiness.canDispatchLive)
    }

    @Test
    fun readiness_allowsLiveDispatchWhenAllPrerequisitesMet() {
        val profile = BusinessProfile(
            ibanNumber = "NL91 ABNA 0417 1643 00",
            bicCode = "ABNANL2A"
        )
        val readiness = PayoutModeReadiness.evaluate(
            profile = profile,
            stripeState = StripeLiveBalanceState(isConfigured = true, isLiveMode = true),
            ingState = IngLiveAccountState(),
            backendBaseUrl = "https://europe-west1-oistars.cloudfunctions.net",
            hasAuthSession = true
        )

        assertTrue(readiness.validIban)
        assertTrue(readiness.validBic)
        assertTrue(readiness.backendUrlConfigured)
        assertTrue(readiness.authSessionReady)
        assertTrue(readiness.stripeLiveReady)
        assertTrue(readiness.canDispatchLive)
    }

    @Test
    fun businessProfileStore_persistsLivePayoutMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BusinessProfileStore(context)

        assertEquals(false, store.load().livePayoutMode)

        store.setLivePayoutMode(true)
        assertTrue(store.load().livePayoutMode)

        store.setLivePayoutMode(false)
        assertFalse(store.load().livePayoutMode)
    }
}
