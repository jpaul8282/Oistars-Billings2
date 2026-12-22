package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoAccounts
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.AccentGold
import com.example.ui.theme.NavyDark
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending

@Composable
fun DataSafetyPolicyDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = modifier
            .padding(16.dp)
            .fillMaxWidth()
            .testTag("data_safety_policy_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(StatusPaid.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = "Data Safety Verified",
                        tint = StatusPaid,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Data Safety Policy",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Google Play & GDPR Transparency Standards",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Key Highlight Badges
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SafetyPill(
                        label = "No Ads / Trackers",
                        icon = Icons.Default.NoAccounts,
                        color = StatusPaid,
                        modifier = Modifier.weight(1f)
                    )
                    SafetyPill(
                        label = "Encrypted Sync",
                        icon = Icons.Default.Lock,
                        color = OceanBlue,
                        modifier = Modifier.weight(1f)
                    )
                    SafetyPill(
                        label = "Owner-Scoped",
                        icon = Icons.Default.CheckCircle,
                        color = AccentGold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "Oistars Billings protects merchant and client data with strict owner-scoped access controls, encrypted device storage, and zero advertising or third-party tracking. Cloud sync and payment processing occur exclusively over TLS using your authenticated account.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                // Section 1: Data Collection & Handling
                PolicySectionCard(
                    title = "1. Data Collection & Purpose",
                    icon = Icons.Default.Policy,
                    items = listOf(
                        PolicyItem(
                            category = "Account Identity (Firebase Authentication)",
                            detail = "Your verified sign-in email, display name, and user ID isolate your billing workspace so only you can read or modify your records."
                        ),
                        PolicyItem(
                            category = "Financial & Business Records (Clients, Invoices, Payouts, VAT)",
                            detail = "Used solely to calculate invoice totals, quarterly VAT reports, SEPA EPC QR codes, and owner payouts. Bank IBAN/BIC fields are encrypted at rest with Android Keystore."
                        ),
                        PolicyItem(
                            category = "Device Security Keys & Masked Audit Trail (Aegis)",
                            detail = "An EC P-256 device key remains inside Android Keystore. Tamper-evident SHA-256 Merkle audit entries record security actions with masked IBANs only—never raw secrets or full bank numbers."
                        )
                    )
                )

                // Section 2: Cloud Services & Third-Party Processing
                PolicySectionCard(
                    title = "2. Cloud Services & Data Sharing",
                    icon = Icons.Default.Security,
                    items = listOf(
                        PolicyItem(
                            category = "Isolated Cloud Firestore Sync",
                            detail = "When you sync records, data is stored strictly under your private user path (users/{uid}/...) enforced by server-side security rules. We never sell or share data with advertisers or data brokers."
                        ),
                        PolicyItem(
                            category = "Stripe Payment & Payout Backend",
                            detail = "Card checkouts, balance queries, and payouts pass through authenticated Firebase Cloud Functions. Full card numbers (PAN/CVC) and Stripe secret keys are never stored on your device."
                        )
                    )
                )

                // Section 3: Security & Storage Safeguards
                PolicySectionCard(
                    title = "3. Security & Storage Architecture",
                    icon = Icons.Default.Lock,
                    items = listOf(
                        PolicyItem(
                            category = "Keystore Encryption & Backup Disabled",
                            detail = "Local SQLite Room storage runs in private app storage with allowBackup disabled. Sensitive payout profile details are encrypted using hardware-backed AES/GCM keys."
                        ),
                        PolicyItem(
                            category = "Biometric & ECDSA Step-Up Protection",
                            detail = "Optional BiometricPrompt app lock and Aegis ECDSA challenge-response protect payouts, IBAN/BIC updates, client deletions, and security policy changes."
                        )
                    )
                )

                // Section 4: Data Retention & User Erasure Rights
                PolicySectionCard(
                    title = "4. Data Retention & Right to Erasure",
                    icon = Icons.Default.Delete,
                    items = listOf(
                        PolicyItem(
                            category = "Record Deletion & Local Reset",
                            detail = "Deleting a client, invoice, subscription, or payment removes the operational record from device storage. Append-only Aegis Merkle audit blocks preserve integrity history without disclosing raw personal or bank data."
                        ),
                        PolicyItem(
                            category = "Complete Uninstall & Export",
                            detail = "You may export invoices and quarterly VAT summaries via PDF/CSV at any time. Uninstalling the app wipes the local database, preferences, and temporary export caches."
                        )
                    )
                )

                // Section 5: Permissions Transparency
                PolicySectionCard(
                    title = "5. Permissions Transparency",
                    icon = Icons.Default.Info,
                    items = listOf(
                        PolicyItem(
                            category = "Optional Notifications (Android 13+)",
                            detail = "POST_NOTIFICATIONS is requested only if you enable or trigger daily overdue invoice reminder alerts. No camera, microphone, GPS location, or contacts permissions are requested."
                        ),
                        PolicyItem(
                            category = "Google Play Policy Compliant",
                            detail = "Exports use temporary FileProvider URIs, zero advertising IDs, and no broad media storage permissions."
                        )
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismissRequest,
                colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("data_safety_policy_dismiss_btn")
            ) {
                Text("Understood & Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

data class PolicyItem(
    val category: String,
    val detail: String
)

@Composable
private fun PolicySectionCard(
    title: String,
    icon: ImageVector,
    items: List<PolicyItem>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = OceanBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            items.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.category,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = item.detail,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SafetyPill(
    label: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}
