package com.oistars.billings

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.security.AegisCryptoEngine
import com.example.data.security.AegisIdentityManager
import com.example.data.security.AegisIdentityState
import com.example.data.security.AegisDidProfile
import com.example.data.security.AegisVerificationReport
import com.example.ui.components.AegisIdentityPanel
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AegisIdentityLayerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var manager: AegisIdentityManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(AegisIdentityManager.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        manager = AegisIdentityManager(context)
    }

    @Test
    fun `crypto engine computes deterministic sha256 and binary merkle roots`() {
        val h1 = AegisCryptoEngine.sha256Hex("block-1")
        assertEquals(64, h1.length)
        assertEquals(h1, AegisCryptoEngine.sha256Hex("block-1"))
        assertNotEquals(h1, AegisCryptoEngine.sha256Hex("block-2"))

        val emptyRoot = AegisCryptoEngine.computeMerkleRoot(emptyList())
        assertEquals(AegisCryptoEngine.sha256Hex("EMPTY_TREE"), emptyRoot)

        assertEquals(h1, AegisCryptoEngine.computeMerkleRoot(listOf(h1)))

        val h2 = AegisCryptoEngine.sha256Hex("block-2")
        assertEquals(
            AegisCryptoEngine.sha256Hex(h1 + h2),
            AegisCryptoEngine.computeMerkleRoot(listOf(h1, h2))
        )

        val h3 = AegisCryptoEngine.sha256Hex("block-3")
        val expectedOdd = AegisCryptoEngine.sha256Hex(
            AegisCryptoEngine.sha256Hex(h1 + h2) + AegisCryptoEngine.sha256Hex(h3 + h3)
        )
        assertEquals(expectedOdd, AegisCryptoEngine.computeMerkleRoot(listOf(h1, h2, h3)))
    }

    @Test
    fun `did provisioning isolates users and ecdsa challenge rejects tampering`() {
        val profileA = manager.ensureIdentityProvisioned("user-alpha", "Alpha Owner")
        val profileB = manager.ensureIdentityProvisioned("user-beta", "Beta Owner")

        assertTrue(profileA.did.startsWith("did:aegis:"))
        assertEquals("did:aegis:".length + 32, profileA.did.length)
        assertNotEquals(profileA.did, profileB.did)

        val nonce = AegisCryptoEngine.generateChallengeNonce(32)
        val sig = manager.signChallenge("user-alpha", nonce)
        assertTrue(manager.verifyChallenge("user-alpha", nonce, sig))
        assertFalse("Tampered nonce must fail verification", manager.verifyChallenge("user-alpha", nonce + "00", sig))
        assertFalse("Wrong user public key must fail verification", manager.verifyChallenge("user-beta", nonce, sig))
        assertFalse("Corrupted signature must fail verification", manager.verifyChallenge("user-alpha", nonce, "deadbeef"))
    }

    @Test
    fun `merkle audit chain verifies intact blocks and detects payload tampering`() {
        manager.ensureIdentityProvisioned("user-merkle", "Jürgen Paul Westerveld")
        manager.verifySessionChallenge("user-merkle", "Biometric Unlock")
        manager.appendAuditBlock("user-merkle", "CONTAINMENT_APPROVED", "Approved THR-40912")

        val chain = manager.state.value.auditChain
        assertEquals(3, chain.size)

        val intactReport = AegisCryptoEngine.verifyMerkleChain(chain)
        assertTrue(intactReport.isValid)
        assertEquals(3, intactReport.blocksChecked)

        // Tamper with middle block summary
        val tamperedChain = chain.toMutableList().apply {
            this[1] = this[1].copy(summary = "TAMPERED SUMMARY")
        }
        val tamperedReport = AegisCryptoEngine.verifyMerkleChain(tamperedChain)
        assertFalse(tamperedReport.isValid)
        assertTrue(tamperedReport.failureReason!!.contains("Tampered"))
    }

    @Test
    fun `blinded attestation proof never leaks raw secret and rotation issues new did`() {
        val original = manager.ensureIdentityProvisioned("user-zkp", "Jürgen Paul Westerveld")
        val rawSecret = "SUPER-SECRET-PIN-948271"

        val proof = manager.generateZeroDisclosureProof("user-zkp", "Owner Billing Authority", rawSecret)
        assertTrue(proof.isValid)
        assertTrue(proof.proofHash.startsWith("zkp:aegis:"))
        assertFalse(proof.proofHash.contains(rawSecret))
        assertFalse(proof.commitmentHex.contains(rawSecret))
        assertFalse(proof.challengeHex.contains(rawSecret))
        assertFalse(proof.responseHex.contains(rawSecret))
        assertFalse(manager.state.value.auditChain.last().summary.contains(rawSecret))

        val rotated = manager.rotateDeviceIdentity("user-zkp", "Jürgen Paul Westerveld")
        assertNotEquals(original.did, rotated.did)
        assertEquals("KEY_ROTATED", manager.state.value.auditChain.last().action)
    }

    @Test
    fun `aegis identity panel renders actions and invokes callbacks`() {
        var verifyCalled = false
        var merkleCalled = false
        var proofSubmitted: Pair<String, String>? = null

        val uiState = AegisIdentityState(
            profile = AegisDidProfile(
                did = "did:aegis:0123456789abcdef0123456789abcdef",
                alias = "Jürgen Paul Westerveld",
                publicKeyHex = "04abcd",
                isHardwareKeystore = true
            ),
            verificationReport = AegisVerificationReport(
                isValid = true,
                blocksChecked = 2,
                computedMerkleRoot = "abcdef1234567890abcdef1234567890"
            )
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AegisIdentityPanel(
                        state = uiState,
                        onVerifyChallenge = { verifyCalled = true },
                        onRotateIdentity = {},
                        onToggleChallengeStepUp = {},
                        onGenerateProof = { stmt, claim -> proofSubmitted = stmt to claim },
                        onVerifyMerkleChain = { merkleCalled = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("aegis_did_uri_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("aegis_verify_challenge_btn").performScrollTo().performClick()
        assertTrue(verifyCalled)

        composeTestRule.onNodeWithTag("aegis_proof_secret_input").performScrollTo().performTextInput("owner-secret-check")
        composeTestRule.onNodeWithTag("aegis_generate_proof_btn").performScrollTo().performClick()
        assertEquals("Owner Billing Authority" to "owner-secret-check", proofSubmitted)

        composeTestRule.onNodeWithText("INTACT").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("aegis_verify_merkle_btn").performScrollTo().performClick()
        assertTrue(merkleCalled)
        composeTestRule.onNodeWithTag("aegis_session_status_badge").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("aegis_sync_cloud_btn").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("aegis_export_json_btn").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("aegis_audit_filter_auth").performScrollTo().performClick()
    }

    @Test
    fun `aes 256 gcm round trip succeeds and rejects tampered ciphertext or wrong key`() {
        val key = AegisCryptoEngine.generateAes256Key()
        val wrongKey = AegisCryptoEngine.generateAes256Key()
        val payload = "sensitive-aegis-session-attestation"

        val encrypted = AegisCryptoEngine.encryptAesGcm(payload, key)
        assertEquals("AES-256-GCM", encrypted.algorithm)
        assertEquals(24, encrypted.ivHex.length)
        assertEquals(32, encrypted.authTagHex.length)
        assertEquals(payload, AegisCryptoEngine.decryptAesGcm(encrypted, key))

        val tamperedTag = encrypted.copy(
            authTagHex = if (encrypted.authTagHex.startsWith("00")) "ff" + encrypted.authTagHex.drop(2)
            else "00" + encrypted.authTagHex.drop(2)
        )
        assertTrue(runCatching { AegisCryptoEngine.decryptAesGcm(tamperedTag, key) }.isFailure)
        assertTrue(runCatching { AegisCryptoEngine.decryptAesGcm(encrypted, wrongKey) }.isFailure)
    }

    @Test
    fun `single use nonce replay guard rejects reused challenge and genesis deletion is caught`() {
        manager.ensureIdentityProvisioned("user-replay", "Jürgen Paul Westerveld")
        val nonce = AegisCryptoEngine.generateChallengeNonce(32)
        val sig = manager.signChallenge("user-replay", nonce)

        assertTrue("First use of nonce must succeed", manager.verifyChallengeOnce("user-replay", nonce, sig))
        assertFalse("Replayed nonce must be rejected", manager.verifyChallengeOnce("user-replay", nonce, sig))

        manager.appendAuditBlock("user-replay", "CONTAINMENT_APPROVED", "Block 2")
        val withoutGenesis = manager.state.value.auditChain.drop(1)
        val report = AegisCryptoEngine.verifyMerkleChain(withoutGenesis)
        assertFalse("Deleting genesis block must fail verification", report.isValid)
        assertTrue(report.failureReason!!.contains("Genesis"))
    }

    @Test
    fun `session authentication lifecycle verifies signatures anchors signout and exports json`() {
        val challenge = manager.authenticateSession("user-session", "Jürgen Paul Westerveld")
        assertTrue(challenge.verified)
        assertTrue(manager.state.value.sessionVerified)
        assertTrue(manager.state.value.replayGuardCount >= 1)
        assertEquals("SESSION_AUTHENTICATED", manager.state.value.auditChain.last().action)

        val verifiedReport = manager.verifyAuditChain("user-session")
        assertTrue(verifiedReport.isValid)
        assertTrue(verifiedReport.allSignaturesValid)
        assertTrue(verifiedReport.signaturesChecked >= 1)

        val exported = manager.exportAuditChainJson("user-session")
        val exportedJson = org.json.JSONObject(exported)
        assertEquals("aegis-merkle-audit/v1", exportedJson.getString("schema"))
        assertTrue(exportedJson.getBoolean("integrityValid"))
        assertTrue(exported.contains("SESSION_AUTHENTICATED"))

        manager.recordSessionSignOut("user-session")
        assertFalse(manager.state.value.sessionVerified)
        assertEquals(0, manager.state.value.replayGuardCount)
        assertEquals("SESSION_SIGNED_OUT", manager.state.value.auditChain.last().action)
    }
}
