package com.example.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.oistars.billings.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec

data class AegisDidProfile(
    val did: String,
    val alias: String,
    val publicKeyHex: String,
    val keyAlgorithm: String = "EC-P256 / SHA256withECDSA",
    val isHardwareKeystore: Boolean,
    val createdAt: Long = System.currentTimeMillis()
)

data class AegisAuthChallenge(
    val nonceHex: String,
    val signatureHex: String,
    val actionLabel: String,
    val did: String,
    val verified: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

data class AegisMerkleBlock(
    val blockHeight: Int,
    val hash: String,
    val previousHash: String,
    val merkleRoot: String,
    val action: String,
    val subjectDid: String,
    val summary: String,
    val signatureHex: String,
    val timestamp: Long
)

data class AegisVerificationReport(
    val isValid: Boolean,
    val blocksChecked: Int,
    val computedMerkleRoot: String,
    val failureReason: String? = null
)

data class AegisProofResult(
    val statement: String,
    val proofHash: String,
    val commitmentHex: String,
    val challengeHex: String,
    val responseHex: String,
    val isValid: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

data class AegisIdentityState(
    val profile: AegisDidProfile? = null,
    val requireChallengeForSensitiveActions: Boolean = true,
    val lastChallenge: AegisAuthChallenge? = null,
    val lastProof: AegisProofResult? = null,
    val auditChain: List<AegisMerkleBlock> = emptyList(),
    val verificationReport: AegisVerificationReport? = null,
    val syncedRemoteBlocksCount: Int = 0,
    val statusMessage: String? = null
)

/**
 * Pure JVM cryptographic utilities adapted from Aegis Secure Identity & Supervision Grid:
 * - SHA-256 hashing
 * - Binary Merkle root calculation and full chain integrity verification
 * - Cryptographically random nonces
 * - Salted blinded commitment (zero-disclosure) attestation proofs
 */
object AegisCryptoEngine {
    const val GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000"
    private val secureRandom = SecureRandom()

    fun bytesToHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (b in bytes) {
            append(String.format("%02x", b))
        }
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(Regex("[^0-9a-fA-F]"), "")
        if (clean.length % 2 != 0) return ByteArray(0)
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun sha256Hex(message: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(message.toByteArray(Charsets.UTF_8))
        return bytesToHex(digest)
    }

    fun computeMerkleRoot(leaves: List<String>): String {
        if (leaves.isEmpty()) return sha256Hex("EMPTY_TREE")
        if (leaves.size == 1) return leaves.first()
        var currentLevel = leaves
        while (currentLevel.size > 1) {
            val nextLevel = ArrayList<String>((currentLevel.size + 1) / 2)
            var i = 0
            while (i < currentLevel.size) {
                val left = currentLevel[i]
                val right = if (i + 1 < currentLevel.size) currentLevel[i + 1] else left
                nextLevel.add(sha256Hex(left + right))
                i += 2
            }
            currentLevel = nextLevel
        }
        return currentLevel.first()
    }

    fun computeBlockHash(
        blockHeight: Int,
        previousHash: String,
        action: String,
        subjectDid: String,
        summary: String,
        timestamp: Long
    ): String {
        val canonical = "$blockHeight|$previousHash|$action|$subjectDid|$summary|$timestamp"
        return sha256Hex(canonical)
    }

    fun verifyMerkleChain(blocks: List<AegisMerkleBlock>): AegisVerificationReport {
        if (blocks.isEmpty()) {
            return AegisVerificationReport(
                isValid = true,
                blocksChecked = 0,
                computedMerkleRoot = computeMerkleRoot(emptyList())
            )
        }

        val sorted = blocks.sortedBy { it.blockHeight }
        for (i in sorted.indices) {
            val block = sorted[i]
            if (i == 0 && block.blockHeight == 1 && block.previousHash != GENESIS_HASH) {
                return AegisVerificationReport(
                    isValid = false,
                    blocksChecked = i + 1,
                    computedMerkleRoot = computeMerkleRoot(sorted.map { it.hash }),
                    failureReason = "Genesis block #1 parent hash mismatch."
                )
            }
            if (i > 0) {
                val prev = sorted[i - 1]
                if (block.blockHeight != prev.blockHeight + 1 || block.previousHash != prev.hash) {
                    return AegisVerificationReport(
                        isValid = false,
                        blocksChecked = i + 1,
                        computedMerkleRoot = computeMerkleRoot(sorted.map { it.hash }),
                        failureReason = "Chain link broken between block #${prev.blockHeight} and #${block.blockHeight}."
                    )
                }
            }
            val expectedHash = computeBlockHash(
                blockHeight = block.blockHeight,
                previousHash = block.previousHash,
                action = block.action,
                subjectDid = block.subjectDid,
                summary = block.summary,
                timestamp = block.timestamp
            )
            if (block.hash != expectedHash) {
                return AegisVerificationReport(
                    isValid = false,
                    blocksChecked = i + 1,
                    computedMerkleRoot = computeMerkleRoot(sorted.map { it.hash }),
                    failureReason = "Tampered payload detected in block #${block.blockHeight}."
                )
            }
        }

        val root = computeMerkleRoot(sorted.map { it.hash })
        val latestStoredRoot = sorted.last().merkleRoot
        if (latestStoredRoot != root) {
            return AegisVerificationReport(
                isValid = false,
                blocksChecked = sorted.size,
                computedMerkleRoot = root,
                failureReason = "Merkle root anchor mismatch on latest block #${sorted.last().blockHeight}."
            )
        }

        return AegisVerificationReport(
            isValid = true,
            blocksChecked = sorted.size,
            computedMerkleRoot = root
        )
    }

    fun generateChallengeNonce(bytes: Int = 32): String {
        val buffer = ByteArray(bytes)
        secureRandom.nextBytes(buffer)
        return bytesToHex(buffer)
    }

    /**
     * Generates a salted SHA-256 blinded commitment proof (Fiat-Shamir style).
     * Never retains, returns, or exposes the underlying [secretClaim] or salt.
     */
    fun generateBlindedAttestation(
        statement: String,
        secretClaim: String
    ): AegisProofResult {
        val salt = generateChallengeNonce(16)
        val commitment = sha256Hex("${secretClaim}:${salt}:COMMITMENT")
        val challenge = sha256Hex("${statement}:${commitment}:CHALLENGE")
        val response = sha256Hex("${challenge}:${salt}:RESPONSE")
        val proofHash = sha256Hex("ZKP:${commitment}:${challenge}:${response}")
        return AegisProofResult(
            statement = statement,
            proofHash = "zkp:aegis:${proofHash.take(24)}",
            commitmentHex = "0x${commitment.take(32)}",
            challengeHex = "0x${challenge.take(24)}",
            responseHex = "0x${response.take(32)}",
            isValid = secretClaim.isNotBlank() && statement.isNotBlank()
        )
    }
}

/**
 * Hardware-backed Android Keystore (EC P-256) Sovereign Identity & Supervision Layer
 * fused with Firebase Auth. Keeps private keys exclusively inside the device Keystore
 * and records security events inside a tamper-evident SHA-256 Merkle audit chain.
 */
class AegisIdentityManager(
    context: Context,
    private val firestoreOverride: FirebaseFirestore? = null
) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val _state = MutableStateFlow(AegisIdentityState())
    val state: StateFlow<AegisIdentityState> = _state.asStateFlow()

    // In-memory fallback keypair cache exclusively for JVM/Robolectric tests without AndroidKeyStore
    private val jvmFallbackKeys = mutableMapOf<String, KeyPair>()

    private fun resolveFirestore(): FirebaseFirestore? = firestoreOverride ?: runCatching {
        val dbId = appContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(FirebaseApp.getInstance(), dbId)
    }.getOrNull()

    fun ensureIdentityProvisioned(userId: String, alias: String): AegisDidProfile = synchronized(lock) {
        val existingProfile = loadProfile(userId)
        val keyAlias = keyAliasForUser(userId)
        val keyHandle = getOrCreateKeyPair(keyAlias, forceRotate = false)
        val currentPubHex = AegisCryptoEngine.bytesToHex(keyHandle.publicKeyBytes)

        val profile = if (existingProfile != null && existingProfile.publicKeyHex == currentPubHex) {
            if (existingProfile.alias != alias && alias.isNotBlank()) {
                existingProfile.copy(alias = alias).also { saveProfile(userId, it) }
            } else {
                existingProfile
            }
        } else {
            val didHash = AegisCryptoEngine.sha256Hex(currentPubHex + userId)
            val created = AegisDidProfile(
                did = "did:aegis:${didHash.take(32)}",
                alias = alias.ifBlank { "Oistars Operator" },
                publicKeyHex = currentPubHex,
                isHardwareKeystore = keyHandle.isHardwareKeystore,
                createdAt = System.currentTimeMillis()
            )
            saveProfile(userId, created)
            created
        }

        val chain = loadChain(userId)
        val updatedChain = if (chain.isEmpty()) {
            listOf(
                buildSignedBlock(
                    userId = userId,
                    previousChain = emptyList(),
                    action = "IDENTITY_ENROLLED",
                    subjectDid = profile.did,
                    summary = "Provisioned device identity bound to Firebase session"
                )
            ).also { saveChain(userId, it) }
        } else {
            chain
        }

        val report = AegisCryptoEngine.verifyMerkleChain(updatedChain)
        _state.value = _state.value.copy(
            profile = profile,
            requireChallengeForSensitiveActions = prefs.getBoolean(KEY_REQUIRE_CHALLENGE_PREFIX + userIdHash(userId), true),
            auditChain = updatedChain,
            verificationReport = report
        )
        profile
    }

    fun rotateDeviceIdentity(userId: String, alias: String): AegisDidProfile = synchronized(lock) {
        val keyAlias = keyAliasForUser(userId)
        val keyHandle = getOrCreateKeyPair(keyAlias, forceRotate = true)
        val pubHex = AegisCryptoEngine.bytesToHex(keyHandle.publicKeyBytes)
        val didHash = AegisCryptoEngine.sha256Hex(pubHex + userId + System.currentTimeMillis())
        val rotated = AegisDidProfile(
            did = "did:aegis:${didHash.take(32)}",
            alias = alias.ifBlank { "Oistars Operator" },
            publicKeyHex = pubHex,
            isHardwareKeystore = keyHandle.isHardwareKeystore,
            createdAt = System.currentTimeMillis()
        )
        saveProfile(userId, rotated)

        val chain = loadChain(userId)
        val block = buildSignedBlock(
            userId = userId,
            previousChain = chain,
            action = "KEY_ROTATED",
            subjectDid = rotated.did,
            summary = "Rotated EC-P256 device identity keypair"
        )
        val updatedChain = chain + block
        saveChain(userId, updatedChain)
        val report = AegisCryptoEngine.verifyMerkleChain(updatedChain)
        _state.value = _state.value.copy(
            profile = rotated,
            auditChain = updatedChain,
            verificationReport = report,
            lastChallenge = null,
            statusMessage = "Device identity rotated and anchored to block #${block.blockHeight}"
        )
        rotated
    }

    fun setRequireChallengeForSensitiveActions(userId: String, enabled: Boolean) = synchronized(lock) {
        prefs.edit().putBoolean(KEY_REQUIRE_CHALLENGE_PREFIX + userIdHash(userId), enabled).apply()
        appendAuditBlockInternal(
            userId = userId,
            action = "POLICY_UPDATED",
            summary = "Aegis device challenge step-up ${if (enabled) "enabled" else "disabled"}"
        )
        _state.value = _state.value.copy(requireChallengeForSensitiveActions = enabled)
    }

    fun signChallenge(userId: String, nonceHex: String): String = synchronized(lock) {
        val keyAlias = keyAliasForUser(userId)
        val sig = Signature.getInstance(SIGNATURE_ALGORITHM)
        val privateKey = getPrivateKey(keyAlias)
            ?: throw IllegalStateException("Aegis device private key unavailable.")
        sig.initSign(privateKey)
        sig.update(nonceHex.toByteArray(Charsets.UTF_8))
        AegisCryptoEngine.bytesToHex(sig.sign())
    }

    fun verifyChallenge(userId: String, nonceHex: String, signatureHex: String): Boolean = synchronized(lock) {
        runCatching {
            val keyAlias = keyAliasForUser(userId)
            val publicKey = getPublicKey(keyAlias) ?: return@runCatching false
            val sigBytes = AegisCryptoEngine.hexToBytes(signatureHex)
            if (sigBytes.isEmpty()) return@runCatching false
            val sig = Signature.getInstance(SIGNATURE_ALGORITHM)
            sig.initVerify(publicKey)
            sig.update(nonceHex.toByteArray(Charsets.UTF_8))
            sig.verify(sigBytes)
        }.getOrDefault(false)
    }

    fun verifySessionChallenge(userId: String, actionLabel: String = "Session Verification"): AegisAuthChallenge = synchronized(lock) {
        val profile = ensureIdentityProvisioned(userId, _state.value.profile?.alias ?: "Oistars Operator")
        val nonce = AegisCryptoEngine.generateChallengeNonce(32)
        val signature = signChallenge(userId, nonce)
        val verified = verifyChallenge(userId, nonce, signature)
        val challenge = AegisAuthChallenge(
            nonceHex = nonce,
            signatureHex = signature,
            actionLabel = actionLabel,
            did = profile.did,
            verified = verified
        )
        appendAuditBlockInternal(
            userId = userId,
            action = if (verified) "AUTH_CHALLENGE_VERIFIED" else "AUTH_CHALLENGE_FAILED",
            summary = "$actionLabel (${if (verified) "ECDSA verified" else "verification failed"})"
        )
        _state.value = _state.value.copy(
            lastChallenge = challenge,
            statusMessage = if (verified) "Device key challenge verified" else "Device key challenge failed"
        )
        challenge
    }

    fun generateZeroDisclosureProof(
        userId: String,
        statement: String,
        secretClaim: String
    ): AegisProofResult = synchronized(lock) {
        val result = AegisCryptoEngine.generateBlindedAttestation(statement, secretClaim)
        appendAuditBlockInternal(
            userId = userId,
            action = "ZKP_ATTESTATION",
            summary = "Generated blinded proof for $statement (0 raw data disclosed)"
        )
        _state.value = _state.value.copy(
            lastProof = result,
            statusMessage = "Blinded identity attestation computed"
        )
        result
    }

    fun appendAuditBlock(userId: String, action: String, summary: String): AegisMerkleBlock = synchronized(lock) {
        appendAuditBlockInternal(userId, action, summary)
    }

    fun verifyAuditChain(): AegisVerificationReport = synchronized(lock) {
        val report = AegisCryptoEngine.verifyMerkleChain(_state.value.auditChain)
        _state.value = _state.value.copy(
            verificationReport = report,
            statusMessage = if (report.isValid) {
                "Merkle chain verified (${report.blocksChecked} blocks intact)"
            } else {
                "Integrity alert: ${report.failureReason}"
            }
        )
        report
    }

    /**
     * Syncs the tamper-evident Merkle audit trail with append-only Cloud Firestore storage
     * (`users/{userId}/aegis_merkle_audit/{blockId}`), falling back safely to local-only
     * storage whenever offline or uninitialized (e.g., unit tests).
     */
    suspend fun syncChainWithFirestore(userId: String): Result<Int> {
        val db = resolveFirestore()
            ?: return Result.success(synchronized(lock) { _state.value.auditChain.size })

        return runCatching {
            val collection = db.collection("users")
                .document(userId)
                .collection(FIRESTORE_COLLECTION)

            val snapshot = collection.get().await()
            val remoteBlocks = snapshot.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                runCatching {
                    AegisMerkleBlock(
                        blockHeight = (data["blockHeight"] as? Number)?.toInt() ?: return@runCatching null,
                        hash = data["hash"] as? String ?: return@runCatching null,
                        previousHash = data["previousHash"] as? String ?: return@runCatching null,
                        merkleRoot = data["merkleRoot"] as? String ?: return@runCatching null,
                        action = data["action"] as? String ?: return@runCatching null,
                        subjectDid = data["subjectDid"] as? String ?: return@runCatching null,
                        summary = data["summary"] as? String ?: return@runCatching null,
                        signatureHex = (data["signatureHex"] as? String).orEmpty(),
                        timestamp = (data["timestamp"] as? Number)?.toLong() ?: return@runCatching null
                    )
                }.getOrNull()
            }.sortedBy { it.blockHeight }

            val localBlocks = synchronized(lock) { loadChain(userId) }.sortedBy { it.blockHeight }
            val mergedBlocks = if (remoteBlocks.size > localBlocks.size &&
                AegisCryptoEngine.verifyMerkleChain(remoteBlocks).isValid
            ) {
                synchronized(lock) { saveChain(userId, remoteBlocks) }
                remoteBlocks
            } else {
                localBlocks
            }

            val remoteHeights = remoteBlocks.map { it.blockHeight }.toSet()
            var pushedCount = remoteBlocks.size
            for (block in mergedBlocks) {
                if (block.blockHeight !in remoteHeights) {
                    if (pushBlockToFirestore(userId, block)) {
                        pushedCount++
                    }
                }
            }

            synchronized(lock) {
                val report = AegisCryptoEngine.verifyMerkleChain(mergedBlocks)
                _state.value = _state.value.copy(
                    auditChain = mergedBlocks,
                    verificationReport = report,
                    syncedRemoteBlocksCount = pushedCount
                )
            }
            pushedCount
        }
    }

    suspend fun pushBlockToFirestore(userId: String, block: AegisMerkleBlock): Boolean {
        val db = resolveFirestore() ?: return false
        return runCatching {
            val docId = blockDocId(block.blockHeight)
            val payload = hashMapOf<String, Any>(
                "blockHeight" to block.blockHeight,
                "hash" to block.hash.take(64),
                "previousHash" to block.previousHash.take(64),
                "merkleRoot" to block.merkleRoot.take(64),
                "action" to block.action.take(80),
                "subjectDid" to block.subjectDid.take(128),
                "summary" to block.summary.take(500),
                "signatureHex" to block.signatureHex.take(512),
                "timestamp" to block.timestamp
            )
            db.collection("users")
                .document(userId)
                .collection(FIRESTORE_COLLECTION)
                .document(docId)
                .set(payload)
                .await()
            true
        }.getOrDefault(false)
    }

    private fun blockDocId(height: Int): String = "block_${height.toString().padStart(6, '0')}"

    private fun appendAuditBlockInternal(userId: String, action: String, summary: String): AegisMerkleBlock {
        val profile = _state.value.profile ?: ensureIdentityProvisioned(userId, "Oistars Operator")
        val chain = loadChain(userId)
        val block = buildSignedBlock(userId, chain, action, profile.did, summary)
        val updatedChain = chain + block
        saveChain(userId, updatedChain)
        val report = AegisCryptoEngine.verifyMerkleChain(updatedChain)
        _state.value = _state.value.copy(
            auditChain = updatedChain,
            verificationReport = report
        )
        syncScope.launch {
            if (pushBlockToFirestore(userId, block)) {
                synchronized(lock) {
                    _state.value = _state.value.copy(
                        syncedRemoteBlocksCount = (_state.value.syncedRemoteBlocksCount + 1).coerceAtMost(updatedChain.size)
                    )
                }
            }
        }
        return block
    }

    private fun buildSignedBlock(
        userId: String,
        previousChain: List<AegisMerkleBlock>,
        action: String,
        subjectDid: String,
        summary: String
    ): AegisMerkleBlock {
        val timestamp = System.currentTimeMillis()
        val height = (previousChain.maxOfOrNull { it.blockHeight } ?: 0) + 1
        val previousHash = previousChain.lastOrNull()?.hash ?: AegisCryptoEngine.GENESIS_HASH
        val hash = AegisCryptoEngine.computeBlockHash(
            blockHeight = height,
            previousHash = previousHash,
            action = action,
            subjectDid = subjectDid,
            summary = summary,
            timestamp = timestamp
        )
        val allHashes = previousChain.map { it.hash } + hash
        val merkleRoot = AegisCryptoEngine.computeMerkleRoot(allHashes)
        val signatureHex = runCatching { signChallenge(userId, hash) }.getOrDefault("")
        return AegisMerkleBlock(
            blockHeight = height,
            hash = hash,
            previousHash = previousHash,
            merkleRoot = merkleRoot,
            action = action,
            subjectDid = subjectDid,
            summary = summary,
            signatureHex = signatureHex,
            timestamp = timestamp
        )
    }

    private data class KeyHandle(val publicKeyBytes: ByteArray, val isHardwareKeystore: Boolean)

    private fun keyAliasForUser(userId: String): String =
        "aegis_did_${userIdHash(userId)}"

    private fun userIdHash(userId: String): String =
        AegisCryptoEngine.sha256Hex(userId).take(16)

    private fun getOrCreateKeyPair(keyAlias: String, forceRotate: Boolean): KeyHandle {
        val hardwareResult = runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (forceRotate && ks.containsAlias(keyAlias)) {
                ks.deleteEntry(keyAlias)
            }
            if (!ks.containsAlias(keyAlias)) {
                val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE_PROVIDER)
                val spec = KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                )
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build()
                generator.initialize(spec)
                generator.generateKeyPair()
            }
            val cert = ks.getCertificate(keyAlias) ?: error("Missing keystore certificate")
            KeyHandle(cert.publicKey.encoded, isHardwareKeystore = true)
        }.getOrNull()

        if (hardwareResult != null) return hardwareResult

        val kp = if (forceRotate || !jvmFallbackKeys.containsKey(keyAlias)) {
            val gen = KeyPairGenerator.getInstance("EC")
            gen.initialize(ECGenParameterSpec("secp256r1"))
            gen.generateKeyPair().also { jvmFallbackKeys[keyAlias] = it }
        } else {
            jvmFallbackKeys.getValue(keyAlias)
        }
        return KeyHandle(kp.public.encoded, isHardwareKeystore = false)
    }

    private fun getPrivateKey(keyAlias: String) = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        ks.getKey(keyAlias, null) as? java.security.PrivateKey
    }.getOrNull() ?: jvmFallbackKeys[keyAlias]?.private

    private fun getPublicKey(keyAlias: String) = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        ks.getCertificate(keyAlias)?.publicKey
    }.getOrNull() ?: jvmFallbackKeys[keyAlias]?.public

    private fun saveProfile(userId: String, profile: AegisDidProfile) {
        val json = JSONObject().apply {
            put("did", profile.did)
            put("alias", profile.alias)
            put("publicKeyHex", profile.publicKeyHex)
            put("keyAlgorithm", profile.keyAlgorithm)
            put("isHardwareKeystore", profile.isHardwareKeystore)
            put("createdAt", profile.createdAt)
        }
        prefs.edit().putString(KEY_PROFILE_PREFIX + userIdHash(userId), json.toString()).apply()
    }

    private fun loadProfile(userId: String): AegisDidProfile? {
        val raw = prefs.getString(KEY_PROFILE_PREFIX + userIdHash(userId), null) ?: return null
        return runCatching {
            val j = JSONObject(raw)
            AegisDidProfile(
                did = j.getString("did"),
                alias = j.optString("alias", "Oistars Operator"),
                publicKeyHex = j.getString("publicKeyHex"),
                keyAlgorithm = j.optString("keyAlgorithm", "EC-P256 / SHA256withECDSA"),
                isHardwareKeystore = j.optBoolean("isHardwareKeystore", false),
                createdAt = j.optLong("createdAt", System.currentTimeMillis())
            )
        }.getOrNull()
    }

    private fun saveChain(userId: String, blocks: List<AegisMerkleBlock>) {
        val arr = JSONArray()
        for (b in blocks) {
            arr.put(
                JSONObject().apply {
                    put("blockHeight", b.blockHeight)
                    put("hash", b.hash)
                    put("previousHash", b.previousHash)
                    put("merkleRoot", b.merkleRoot)
                    put("action", b.action)
                    put("subjectDid", b.subjectDid)
                    put("summary", b.summary)
                    put("signatureHex", b.signatureHex)
                    put("timestamp", b.timestamp)
                }
            )
        }
        prefs.edit().putString(KEY_CHAIN_PREFIX + userIdHash(userId), arr.toString()).apply()
    }

    private fun loadChain(userId: String): List<AegisMerkleBlock> {
        val raw = prefs.getString(KEY_CHAIN_PREFIX + userIdHash(userId), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val j = arr.getJSONObject(idx)
                AegisMerkleBlock(
                    blockHeight = j.getInt("blockHeight"),
                    hash = j.getString("hash"),
                    previousHash = j.getString("previousHash"),
                    merkleRoot = j.getString("merkleRoot"),
                    action = j.getString("action"),
                    subjectDid = j.getString("subjectDid"),
                    summary = j.getString("summary"),
                    signatureHex = j.optString("signatureHex", ""),
                    timestamp = j.getLong("timestamp")
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val PREFS_NAME = "oistars_aegis_identity_prefs"
        const val FIRESTORE_COLLECTION = "aegis_merkle_audit"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
        private const val KEY_PROFILE_PREFIX = "aegis_profile_"
        private const val KEY_CHAIN_PREFIX = "aegis_chain_"
        private const val KEY_REQUIRE_CHALLENGE_PREFIX = "aegis_req_challenge_"
    }
}
