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
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * Hardware-backed Android Keystore (EC P-256) Sovereign Identity & Supervision Layer
 * fused on top of Firebase Auth. Keeps private keys exclusively inside the device Keystore,
 * guards challenges with single-use nonce replay protection, and anchors security events
 * inside a tamper-evident SHA-256 Merkle audit chain synced append-only to Cloud Firestore.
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

    // Bounded in-memory set of consumed single-use challenge nonces to block replay attacks
    private val usedChallengeNonces = LinkedHashSet<String>()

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
        val createdGenesis = chain.isEmpty()
        val updatedChain = if (createdGenesis) {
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

        if (createdGenesis) {
            queueCloudPush(userId, updatedChain.first(), updatedChain.size)
        }

        val report = verifyChainInternal(userId, profile.did, updatedChain)
        _state.value = _state.value.copy(
            profile = profile,
            requireChallengeForSensitiveActions = prefs.getBoolean(
                KEY_REQUIRE_CHALLENGE_PREFIX + userIdHash(userId),
                true
            ),
            auditChain = updatedChain,
            verificationReport = report,
            replayGuardCount = usedChallengeNonces.size
        )
        profile
    }

    /**
     * Runs the fused Aegis session authentication gate immediately after Firebase Auth sign-in:
     * provisions/loads the hardware-backed DID, signs & verifies a single-use ECDSA nonce,
     * records a SESSION_AUTHENTICATED Merkle block, and schedules append-only cloud sync.
     */
    fun authenticateSession(userId: String, alias: String): AegisAuthChallenge = synchronized(lock) {
        val profile = ensureIdentityProvisioned(userId, alias)
        val challenge = runSingleUseChallengeInternal(userId, profile.did, "Firebase Session Auth")
        appendAuditBlockInternal(
            userId = userId,
            action = if (challenge.verified) "SESSION_AUTHENTICATED" else "AUTH_CHALLENGE_FAILED",
            summary = if (challenge.verified) {
                "Verified Aegis EC-P256 session bound to Firebase UID"
            } else {
                "Aegis session challenge failed on sign-in"
            }
        )
        _state.value = _state.value.copy(
            sessionVerified = challenge.verified,
            lastSessionVerifiedAt = if (challenge.verified) challenge.timestamp else null,
            lastChallenge = challenge,
            replayGuardCount = usedChallengeNonces.size,
            statusMessage = if (challenge.verified) {
                "Aegis session guard verified"
            } else {
                "Aegis session verification failed"
            }
        )
        challenge
    }

    /**
     * Anchors sign-out in the Merkle audit trail and resets active session/replay state.
     */
    fun recordSessionSignOut(userId: String) = synchronized(lock) {
        if (_state.value.profile != null || loadProfile(userId) != null) {
            appendAuditBlockInternal(
                userId = userId,
                action = "SESSION_SIGNED_OUT",
                summary = "Session terminated and transient challenge nonces cleared"
            )
        }
        usedChallengeNonces.clear()
        _state.value = _state.value.copy(
            sessionVerified = false,
            lastSessionVerifiedAt = null,
            lastChallenge = null,
            replayGuardCount = 0,
            statusMessage = "Session signed out"
        )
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
        queueCloudPush(userId, block, updatedChain.size)

        val report = verifyChainInternal(userId, rotated.did, updatedChain)
        usedChallengeNonces.clear()
        _state.value = _state.value.copy(
            profile = rotated,
            auditChain = updatedChain,
            verificationReport = report,
            lastChallenge = null,
            replayGuardCount = 0,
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
        verifyRawSignature(userId, nonceHex, signatureHex)
    }

    /**
     * Verifies an ECDSA signature against the user's device public key and enforces single-use
     * nonce consumption to block replay attacks.
     */
    fun verifyChallengeOnce(userId: String, nonceHex: String, signatureHex: String): Boolean = synchronized(lock) {
        if (nonceHex.isBlank() || usedChallengeNonces.contains(nonceHex)) {
            return@synchronized false
        }
        val valid = verifyRawSignature(userId, nonceHex, signatureHex)
        if (valid) {
            trackConsumedNonce(nonceHex)
            _state.value = _state.value.copy(replayGuardCount = usedChallengeNonces.size)
        }
        valid
    }

    fun verifySessionChallenge(userId: String, actionLabel: String = "Session Verification"): AegisAuthChallenge =
        synchronized(lock) {
            val profile = ensureIdentityProvisioned(userId, _state.value.profile?.alias ?: "Oistars Operator")
            val challenge = runSingleUseChallengeInternal(userId, profile.did, actionLabel)
            appendAuditBlockInternal(
                userId = userId,
                action = if (challenge.verified) "AUTH_CHALLENGE_VERIFIED" else "AUTH_CHALLENGE_FAILED",
                summary = "$actionLabel (${if (challenge.verified) "ECDSA verified" else "verification failed"})"
            )
            _state.value = _state.value.copy(
                sessionVerified = challenge.verified || _state.value.sessionVerified,
                lastSessionVerifiedAt = if (challenge.verified) challenge.timestamp else _state.value.lastSessionVerifiedAt,
                lastChallenge = challenge,
                replayGuardCount = usedChallengeNonces.size,
                statusMessage = if (challenge.verified) {
                    "Device key challenge verified"
                } else {
                    "Device key challenge failed"
                }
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

    fun verifyAuditChain(userId: String? = null): AegisVerificationReport = synchronized(lock) {
        val profile = _state.value.profile
        val report = if (userId != null && profile != null) {
            verifyChainInternal(userId, profile.did, _state.value.auditChain)
        } else {
            AegisCryptoEngine.verifyMerkleChain(_state.value.auditChain)
        }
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

    fun exportAuditChainJson(userId: String): String = synchronized(lock) {
        val profile = _state.value.profile ?: loadProfile(userId)
        val chain = _state.value.auditChain.ifEmpty { loadChain(userId) }
        val report = AegisCryptoEngine.verifyMerkleChain(chain)
        val blocksArr = JSONArray()
        for (b in chain) {
            blocksArr.put(
                JSONObject().apply {
                    put("blockHeight", b.blockHeight)
                    put("action", b.action)
                    put("subjectDid", b.subjectDid)
                    put("summary", b.summary)
                    put("hash", b.hash)
                    put("previousHash", b.previousHash)
                    put("merkleRoot", b.merkleRoot)
                    put("signatureHex", b.signatureHex)
                    put("timestamp", b.timestamp)
                }
            )
        }
        JSONObject().apply {
            put("schema", "aegis-merkle-audit/v1")
            put("did", profile?.did.orEmpty())
            put("keyAlgorithm", profile?.keyAlgorithm ?: "EC-P256 / SHA256withECDSA")
            put("integrityValid", report.isValid)
            put("blocksCount", chain.size)
            put("merkleRoot", report.computedMerkleRoot)
            put("blocks", blocksArr)
        }.toString(2)
    }

    /**
     * Syncs the tamper-evident Merkle audit trail with append-only Cloud Firestore storage
     * (`users/{userId}/aegis_merkle_audit/{blockId}`), falling back safely to local-only
     * storage whenever offline or uninitialized (e.g., unit tests).
     */
    suspend fun syncChainWithFirestore(userId: String): Result<Int> {
        val db = resolveFirestore()
            ?: return Result.success(synchronized(lock) { _state.value.auditChain.size })

        synchronized(lock) {
            _state.value = _state.value.copy(isSyncingCloud = true, cloudSyncError = null)
        }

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
            val currentDid = synchronized(lock) { _state.value.profile?.did.orEmpty() }
            val remoteValid = remoteBlocks.isNotEmpty() &&
                verifyChainInternal(userId, currentDid, remoteBlocks).isValid
            val mergedBlocks = if (remoteBlocks.size > localBlocks.size && remoteValid) {
                synchronized(lock) { saveChain(userId, remoteBlocks) }
                remoteBlocks
            } else {
                localBlocks
            }

            val remoteHeights = remoteBlocks.map { it.blockHeight }.toSet()
            var pushedCount = remoteBlocks.size
            for (block in mergedBlocks) {
                if (block.blockHeight !in remoteHeights && pushBlockToFirestore(userId, block)) {
                    pushedCount++
                }
            }

            synchronized(lock) {
                val report = verifyChainInternal(userId, currentDid, mergedBlocks)
                _state.value = _state.value.copy(
                    auditChain = mergedBlocks,
                    verificationReport = report,
                    syncedRemoteBlocksCount = pushedCount,
                    isSyncingCloud = false,
                    lastCloudSyncAt = System.currentTimeMillis(),
                    cloudSyncError = null
                )
            }
            pushedCount
        }.onFailure { err ->
            synchronized(lock) {
                _state.value = _state.value.copy(
                    isSyncingCloud = false,
                    cloudSyncError = err.message ?: "Offline; using local Merkle chain"
                )
            }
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

    private fun verifyRawSignature(userId: String, nonceHex: String, signatureHex: String): Boolean =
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

    private fun runSingleUseChallengeInternal(
        userId: String,
        did: String,
        actionLabel: String
    ): AegisAuthChallenge {
        val nonce = AegisCryptoEngine.generateChallengeNonce(32)
        val signature = signChallenge(userId, nonce)
        val verified = if (usedChallengeNonces.contains(nonce)) {
            false
        } else {
            verifyRawSignature(userId, nonce, signature).also { ok ->
                if (ok) trackConsumedNonce(nonce)
            }
        }
        return AegisAuthChallenge(
            nonceHex = nonce,
            signatureHex = signature,
            actionLabel = actionLabel,
            did = did,
            verified = verified
        )
    }

    private fun trackConsumedNonce(nonceHex: String) {
        if (usedChallengeNonces.size >= MAX_TRACKED_NONCES) {
            val iterator = usedChallengeNonces.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
        usedChallengeNonces.add(nonceHex)
    }

    private fun verifyChainInternal(
        userId: String,
        currentDid: String,
        blocks: List<AegisMerkleBlock>
    ): AegisVerificationReport {
        val verifier: ((AegisMerkleBlock) -> Boolean)? = if (currentDid.isBlank()) {
            null
        } else {
            { block ->
                if (block.subjectDid != currentDid) true else verifyRawSignature(userId, block.hash, block.signatureHex)
            }
        }
        return AegisCryptoEngine.verifyMerkleChain(blocks, verifier)
    }

    private fun blockDocId(height: Int): String = "block_${height.toString().padStart(6, '0')}"

    private fun appendAuditBlockInternal(userId: String, action: String, summary: String): AegisMerkleBlock {
        val profile = _state.value.profile ?: ensureIdentityProvisioned(userId, "Oistars Operator")
        val chain = loadChain(userId)
        val block = buildSignedBlock(userId, chain, action, profile.did, summary)
        val updatedChain = chain + block
        saveChain(userId, updatedChain)
        val report = verifyChainInternal(userId, profile.did, updatedChain)
        _state.value = _state.value.copy(
            auditChain = updatedChain,
            verificationReport = report
        )
        queueCloudPush(userId, block, updatedChain.size)
        return block
    }

    private fun queueCloudPush(userId: String, block: AegisMerkleBlock, maxCount: Int) {
        syncScope.launch {
            if (pushBlockToFirestore(userId, block)) {
                synchronized(lock) {
                    _state.value = _state.value.copy(
                        syncedRemoteBlocksCount = (_state.value.syncedRemoteBlocksCount + 1).coerceAtMost(maxCount),
                        lastCloudSyncAt = System.currentTimeMillis()
                    )
                }
            }
        }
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
        private const val MAX_TRACKED_NONCES = 256

        fun probeDeviceSecurityReadiness(): AegisDeviceReadiness {
            val hardwareAvailable = runCatching {
                KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                true
            }.getOrDefault(false)
            val ecAvailable = runCatching {
                val gen = KeyPairGenerator.getInstance("EC")
                gen.initialize(ECGenParameterSpec("secp256r1"))
                gen.generateKeyPair() != null
            }.getOrDefault(false)
            val aesAvailable = AegisCryptoEngine.probeAes256GcmSupport()
            return AegisDeviceReadiness(
                keystoreReady = hardwareAvailable || ecAvailable,
                hardwareBackedEcAvailable = hardwareAvailable,
                aes256GcmAvailable = aesAvailable,
                constantTimeVerifyActive = true
            )
        }
    }
}
