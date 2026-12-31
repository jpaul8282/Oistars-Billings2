package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.AegisIdentityState
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusOverdueDark
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPaidDark
import com.oistars.billings.R

@Composable
fun AegisIdentityPanel(
    state: AegisIdentityState,
    onVerifyChallenge: () -> Unit,
    onRotateIdentity: () -> Unit,
    onToggleChallengeStepUp: (Boolean) -> Unit,
    onGenerateProof: (statement: String, secretClaim: String) -> Unit,
    onVerifyMerkleChain: () -> Unit,
    modifier: Modifier = Modifier,
    onSyncMerkleCloud: () -> Unit = {},
    onExportAuditJson: () -> String? = { null },
    onExportAuditPdf: () -> Unit = {}
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val successColor = if (isDark) StatusPaidDark else StatusPaid
    val dangerColor = if (isDark) StatusOverdueDark else StatusOverdue
    val clipboardManager = LocalClipboardManager.current

    var copiedDid by remember { mutableStateOf(false) }
    var copiedAuditJson by remember { mutableStateOf(false) }
    var selectedStatement by remember { mutableStateOf("Owner Billing Authority") }
    var secretClaimInput by remember { mutableStateOf("") }
    var auditSearchQuery by remember { mutableStateOf("") }
    var selectedAuditFilter by remember { mutableStateOf("ALL") }

    val statements = listOf(
        "Owner Billing Authority",
        "Payout Approval Clearance",
        "Verified Device Session"
    )
    val auditFilters = listOf("ALL", "AUTH", "KEYS", "AUDIT")
    val filteredBlocks = remember(state.auditChain, auditSearchQuery, selectedAuditFilter) {
        val q = auditSearchQuery.trim().lowercase()
        state.auditChain.asReversed().filter { block ->
            val matchesCategory = when (selectedAuditFilter) {
                "AUTH" -> block.action.contains("SESSION") || block.action.contains("AUTH") || block.action.contains("ZKP")
                "KEYS" -> block.action.contains("KEY") || block.action.contains("IDENTITY") || block.action.contains("POLICY")
                "AUDIT" -> !block.action.contains("SESSION") && !block.action.contains("AUTH") && !block.action.contains("KEY") && !block.action.contains("IDENTITY")
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                block.action.lowercase().contains(q) ||
                block.summary.lowercase().contains(q) ||
                block.hash.lowercase().contains(q) ||
                "#${block.blockHeight}".contains(q)
            matchesCategory && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("aegis_identity_panel"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Sovereign DID Keyring Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(OceanBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.aegis_title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (state.profile?.isHardwareKeystore == true) {
                                    stringResource(R.string.aegis_hw_keystore)
                                } else {
                                    stringResource(R.string.aegis_sw_keystore)
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        color = successColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.aegis_active_badge),
                            color = successColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                val didText = state.profile?.did ?: stringResource(R.string.aegis_provisioning)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = didText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("aegis_did_uri_text")
                        )
                        IconButton(
                            onClick = {
                                if (state.profile != null) {
                                    clipboardManager.setText(AnnotatedString(state.profile.did))
                                    copiedDid = true
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("aegis_copy_did_btn")
                        ) {
                            Icon(
                                imageVector = if (copiedDid) Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.aegis_copy_did_cd),
                                tint = if (copiedDid) successColor else OceanBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Aegis Auth Layer Badges
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val sessionActive = state.sessionVerified
                    Surface(
                        color = (if (sessionActive) successColor else OceanBlue).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("aegis_session_status_badge")
                    ) {
                        Text(
                            text = stringResource(
                                if (sessionActive) R.string.aegis_session_verified else R.string.aegis_session_pending
                            ),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sessionActive) successColor else OceanBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = OceanBlue.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.aegis_replay_guard, state.replayGuardCount),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = OceanBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "AES-256-GCM",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.aegis_stepup_title),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.aegis_stepup_sub),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.requireChallengeForSensitiveActions,
                        onCheckedChange = onToggleChallengeStepUp,
                        colors = SwitchDefaults.colors(checkedTrackColor = OceanBlue),
                        modifier = Modifier.testTag("aegis_stepup_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onVerifyChallenge,
                        colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("aegis_verify_challenge_btn")
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.aegis_verify_challenge), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onRotateIdentity,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("aegis_rotate_key_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.aegis_rotate), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                state.lastChallenge?.let { ch ->
                    Surface(
                        color = (if (ch.verified) successColor else dangerColor).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("aegis_challenge_result")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (ch.verified) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (ch.verified) successColor else dangerColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(
                                        if (ch.verified) R.string.aegis_challenge_ok else R.string.aegis_challenge_fail
                                    ),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ch.verified) successColor else dangerColor
                                )
                            }
                            Text(
                                text = stringResource(R.string.aegis_nonce, ch.nonceHex.take(24)),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.aegis_signature, ch.signatureHex.take(28)),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. Blinded Zero-Disclosure Attestation Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.aegis_zk_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.aegis_zk_sub),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    statements.forEach { label ->
                        FilterChip(
                            selected = selectedStatement == label,
                            onClick = { selectedStatement = label },
                            label = {
                                Text(
                                    text = label.substringBefore(" "),
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = secretClaimInput,
                    onValueChange = { secretClaimInput = it },
                    label = { Text(stringResource(R.string.aegis_zk_claim_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("aegis_proof_secret_input")
                )

                Button(
                    onClick = {
                        if (secretClaimInput.isNotBlank()) {
                            onGenerateProof(selectedStatement, secretClaimInput)
                            secretClaimInput = ""
                        }
                    },
                    enabled = secretClaimInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("aegis_generate_proof_btn")
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.aegis_zk_generate), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                state.lastProof?.let { proof ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("aegis_proof_result")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.aegis_zk_verified, proof.statement),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = successColor
                            )
                            Text(stringResource(R.string.aegis_zk_commitment, proof.commitmentHex), fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(R.string.aegis_zk_challenge, proof.challengeHex), fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(R.string.aegis_zk_hash, proof.proofHash), fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        // 3. Tamper-Evident Merkle Audit Chain Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.aegis_merkle_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    val valid = state.verificationReport?.isValid ?: true
                    Surface(
                        color = (if (valid) successColor else dangerColor).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(if (valid) R.string.aegis_merkle_intact else R.string.aegis_merkle_alert),
                            color = if (valid) successColor else dangerColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                val rootText = state.verificationReport?.computedMerkleRoot?.take(28) ?: "—"
                val sigInfo = state.verificationReport?.let { rep ->
                    if (rep.signaturesChecked > 0) stringResource(R.string.aegis_merkle_signed, rep.signaturesChecked) else ""
                }.orEmpty()
                Text(
                    text = stringResource(R.string.aegis_merkle_root, rootText, state.auditChain.size, sigInfo),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = when {
                        state.isSyncingCloud -> stringResource(R.string.aegis_cloud_syncing)
                        state.cloudSyncError != null -> stringResource(R.string.aegis_cloud_offline, state.syncedRemoteBlocksCount)
                        else -> stringResource(R.string.aegis_cloud_synced, state.syncedRemoteBlocksCount, state.auditChain.size)
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("aegis_cloud_sync_status")
                )

                OutlinedButton(
                    onClick = onVerifyMerkleChain,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("aegis_verify_merkle_btn")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.aegis_verify_chain), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSyncMerkleCloud,
                        enabled = !state.isSyncingCloud,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("aegis_sync_cloud_btn")
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (state.isSyncingCloud) R.string.aegis_syncing else R.string.aegis_sync_cloud),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val json = onExportAuditJson()
                            if (!json.isNullOrBlank()) {
                                clipboardManager.setText(AnnotatedString(json))
                                copiedAuditJson = true
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("aegis_export_json_btn")
                    ) {
                        Icon(
                            if (copiedAuditJson) Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (copiedAuditJson) R.string.aegis_copied_json else R.string.aegis_copy_json),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Button(
                    onClick = onExportAuditPdf,
                    colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("aegis_export_pdf_btn")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.aegis_export_pdf),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                OutlinedTextField(
                    value = auditSearchQuery,
                    onValueChange = { auditSearchQuery = it },
                    label = { Text(stringResource(R.string.aegis_filter_label)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("aegis_audit_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    auditFilters.forEach { category ->
                        FilterChip(
                            selected = selectedAuditFilter == category,
                            onClick = { selectedAuditFilter = category },
                            label = { Text(category, fontSize = 10.sp, maxLines = 1) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("aegis_audit_filter_${category.lowercase()}")
                        )
                    }
                }

                if (filteredBlocks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.aegis_filter_empty),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    filteredBlocks.take(8).forEachIndexed { idx, block ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "#${block.blockHeight} • ${block.action}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = block.hash.take(10),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                            }
                            Text(
                                text = block.summary,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
