package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VerifiedUser
import android.net.Uri
import com.example.ui.components.CONTACT_SERVICE_EMAIL
import com.example.ui.components.ContactServiceDialog
import com.example.ui.components.DataSafetyPolicyDialog
import com.example.ui.components.SecurityPolicyDialog
import com.example.ui.components.SettingsBackupAndBrandingCard
import com.example.ui.components.SettingsPreferencesCard
import com.example.ui.components.copyContactEmailToClipboard
import com.example.ui.components.launchContactEmailClient
import com.example.util.BackupSummary
import com.oistars.billings.R
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BusinessProfile
import com.example.ui.theme.AccentGold
import com.example.ui.theme.NavyDark
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingsScreen(
    userEmail: String,
    userName: String,
    onUpdateUserName: ((String) -> Unit)? = null,
    onUpdateUserEmail: ((String) -> Unit)? = null,
    businessProfile: BusinessProfile = BusinessProfile(
        billingOwnerName = userName.ifBlank { BusinessProfile.DEFAULT_OWNER_NAME },
        billingOwnerEmail = userEmail.ifBlank { BusinessProfile.DEFAULT_OWNER_EMAIL }
    ),
    onSaveBusinessProfile: ((BusinessProfile) -> Unit)? = null,
    onToggleBiometricLock: ((Boolean) -> Unit)? = null,
    onToggleAutoEmailReceipts: ((Boolean) -> Unit)? = null,
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    appLanguage: String = businessProfile.appLanguage,
    onSelectLanguage: ((String) -> Unit)? = null,
    onLogout: (() -> Unit)? = null,
    onNavigateToPayouts: (() -> Unit)? = null,
    onNavigateToSecurityCenter: (() -> Unit)? = null,
    spatialEnabled: Boolean = businessProfile.spatialEnabled,
    onToggleSpatialEnabled: ((Boolean) -> Unit)? = null,
    onOpenSpatialStudio: (() -> Unit)? = null,
    pendingSecurityAlertsCount: Int = 0,
    onSyncToCloud: (() -> Unit)? = null,
    syncStatusMessage: String? = null,
    onUpdateLogoPath: ((String) -> Unit)? = null,
    onExportEncryptedBackup: ((Uri, String, (Result<BackupSummary>) -> Unit) -> Unit)? = null,
    onRestoreEncryptedBackup: ((Uri, String, (Result<BackupSummary>) -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var billingOwnerName by remember(businessProfile.billingOwnerName) { mutableStateOf(businessProfile.billingOwnerName) }
    var billingOwnerEmail by remember(businessProfile.billingOwnerEmail) { mutableStateOf(businessProfile.billingOwnerEmail) }

    var legalName by remember(businessProfile.legalName) { mutableStateOf(businessProfile.legalName) }
    var vatNumber by remember(businessProfile.vatNumber) { mutableStateOf(businessProfile.vatNumber) }
    var kvkNumber by remember(businessProfile.kvkNumber) { mutableStateOf(businessProfile.kvkNumber) }
    var businessAddress by remember(businessProfile.businessAddress) { mutableStateOf(businessProfile.businessAddress) }
    var selectedCurrency by remember(businessProfile.currency) { mutableStateOf(businessProfile.currencyDisplayLabel) }
    var defaultTermsDays by remember(businessProfile.defaultTermsDays) { mutableStateOf(businessProfile.defaultTermsDays.toString()) }
    var bankName by remember(businessProfile.bankName) { mutableStateOf(businessProfile.bankName) }
    var ibanNumber by remember(businessProfile.ibanNumber) { mutableStateOf(businessProfile.formattedIban) }
    var bicCode by remember(businessProfile.bicCode) { mutableStateOf(businessProfile.normalizedBic) }
    var defaultVatRate by remember(businessProfile.defaultVatRate) { mutableStateOf(businessProfile.defaultVatRate.toString()) }
    var autoEmailReceipts by remember(businessProfile.autoEmailReceipts) { mutableStateOf(businessProfile.autoEmailReceipts) }
    var biometricLock by remember(businessProfile.biometricLock) { mutableStateOf(businessProfile.biometricLock) }

    var ibanError by remember { mutableStateOf<String?>(null) }
    var bicError by remember { mutableStateOf<String?>(null) }
    var currencyExpanded by remember { mutableStateOf(false) }
    var showDataSafetyDialog by remember { mutableStateOf(false) }
    var showHealthDisclaimerDialog by remember { mutableStateOf(false) }
    var showSecurityPolicyDialog by remember { mutableStateOf(false) }
    var showContactServiceDialog by remember { mutableStateOf(false) }
    var showSaveToast by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val currencies = listOf("EUR (€)", "USD ($)", "GBP (£)")

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
    Column(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // User Profile & Billing Owner Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("billing_owner_card"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(NavyDark),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = billingOwnerName.take(2).uppercase(),
                            color = AccentGold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = billingOwnerName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = billingOwnerEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = StatusPaid.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_owner_role),
                                color = StatusPaid,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.settings_edit_owner),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = billingOwnerName,
                    onValueChange = {
                        billingOwnerName = it
                        onUpdateUserName?.invoke(it)
                    },
                    label = { Text(stringResource(R.string.settings_owner_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("billing_owner_name_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = billingOwnerEmail,
                    onValueChange = {
                        billingOwnerEmail = it
                        onUpdateUserEmail?.invoke(it)
                    },
                    label = { Text(stringResource(R.string.settings_owner_email_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("billing_owner_email_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            billingOwnerName = BusinessProfile.DEFAULT_OWNER_NAME
                            billingOwnerEmail = BusinessProfile.DEFAULT_OWNER_EMAIL
                            onUpdateUserName?.invoke(BusinessProfile.DEFAULT_OWNER_NAME)
                            onUpdateUserEmail?.invoke(BusinessProfile.DEFAULT_OWNER_EMAIL)
                        }
                    ) {
                        Text(stringResource(R.string.settings_reset_owner, BusinessProfile.DEFAULT_OWNER_NAME), fontSize = 12.sp, color = OceanBlue)
                    }
                }
            }
        }

        // Section: Merchant & Legal Entity
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Business,
                        contentDescription = null,
                        tint = OceanBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_merchant_org),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedTextField(
                    value = legalName,
                    onValueChange = { legalName = it },
                    label = { Text(stringResource(R.string.settings_legal_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = vatNumber,
                        onValueChange = { vatNumber = it },
                        label = { Text(stringResource(R.string.settings_vat_id)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = kvkNumber,
                        onValueChange = { kvkNumber = it },
                        label = { Text(stringResource(R.string.settings_kvk)) },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                }

                OutlinedTextField(
                    value = businessAddress,
                    onValueChange = { businessAddress = it },
                    label = { Text(stringResource(R.string.settings_address)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = currencyExpanded,
                        onExpandedChange = { currencyExpanded = !currencyExpanded },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = selectedCurrency,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.settings_currency)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = currencyExpanded,
                            onDismissRequest = { currencyExpanded = false }
                        ) {
                            currencies.forEach { curr ->
                                DropdownMenuItem(
                                    text = { Text(curr) },
                                    onClick = {
                                        selectedCurrency = curr
                                        currencyExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = defaultTermsDays,
                        onValueChange = { defaultTermsDays = it },
                        label = { Text(stringResource(R.string.settings_default_terms)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Section: Payout Bank Account Details
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.AccountBalance,
                        contentDescription = null,
                        tint = StatusPaid,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_settlement_bank),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text(stringResource(R.string.settings_bank_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = ibanNumber,
                    onValueChange = {
                        ibanNumber = it
                        ibanError = null
                    },
                    label = { Text(stringResource(R.string.settings_iban)) },
                    isError = ibanError != null,
                    supportingText = ibanError?.let { msg -> { Text(msg, color = StatusOverdue) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_iban_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bicCode,
                        onValueChange = {
                            bicCode = it
                            bicError = null
                        },
                        label = { Text(stringResource(R.string.settings_bic)) },
                        isError = bicError != null,
                        supportingText = bicError?.let { msg -> { Text(msg, color = StatusOverdue) } },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_bic_input")
                    )
                    OutlinedTextField(
                        value = defaultVatRate,
                        onValueChange = { defaultVatRate = it },
                        label = { Text(stringResource(R.string.settings_std_vat)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    color = OceanBlue.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = AccentGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_wero_active),
                                fontSize = 11.sp,
                                color = OceanBlue,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.settings_wero_desc, bankName, BusinessProfile.formatIbanDisplay(ibanNumber)),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (onNavigateToPayouts != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    FilledTonalButton(
                        onClick = onNavigateToPayouts,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = OceanBlue.copy(alpha = 0.12f),
                            contentColor = OceanBlue
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_settings_open_payouts")
                    ) {
                        Icon(
                            Icons.Default.Payments,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_open_payouts),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Section: Preferences & Security (extracted component with Dark Theme + Language Switcher)
        SettingsPreferencesCard(
            isDarkTheme = isDarkTheme,
            onToggleDarkTheme = onToggleDarkTheme,
            appLanguage = appLanguage,
            onSelectLanguage = onSelectLanguage,
            autoEmailReceipts = autoEmailReceipts,
            onToggleAutoEmailReceipts = { enabled ->
                autoEmailReceipts = enabled
                onToggleAutoEmailReceipts?.invoke(enabled)
            },
            biometricLock = biometricLock,
            onToggleBiometricLock = { enabled ->
                biometricLock = enabled
                onToggleBiometricLock?.invoke(enabled)
            },
            pendingSecurityAlertsCount = pendingSecurityAlertsCount,
            onNavigateToSecurityCenter = onNavigateToSecurityCenter,
            spatialEnabled = spatialEnabled,
            onToggleSpatialEnabled = onToggleSpatialEnabled,
            onOpenSpatialStudio = onOpenSpatialStudio
        )

        // Section: Custom PDF Logo & Encrypted Local Backup
        SettingsBackupAndBrandingCard(
            logoPath = businessProfile.logoPath,
            onUpdateLogoPath = { onUpdateLogoPath?.invoke(it) },
            onExportEncryptedBackup = onExportEncryptedBackup,
            onRestoreEncryptedBackup = onRestoreEncryptedBackup
        )

        // Section: Policies & Health Disclaimers
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_compliance_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                SettingsNavRow(
                    icon = Icons.Default.VerifiedUser,
                    title = stringResource(R.string.settings_data_safety),
                    onClick = { showDataSafetyDialog = true }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                SettingsNavRow(
                    icon = Icons.Default.Security,
                    title = stringResource(R.string.settings_security_privacy),
                    onClick = { showSecurityPolicyDialog = true }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                SettingsNavRow(
                    icon = Icons.Default.HealthAndSafety,
                    title = stringResource(R.string.settings_health_disclaimer),
                    onClick = { showHealthDisclaimerDialog = true }
                )
            }
        }

        // Section: Contact Service & Customer Support
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("contact_service_card"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OceanBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SupportAgent,
                            contentDescription = stringResource(R.string.settings_contact_service),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.settings_contact_service),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.settings_support_desk),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_service_email_eyebrow),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = OceanBlue
                            )
                            Text(
                                text = CONTACT_SERVICE_EMAIL,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("contact_service_email_text")
                            )
                        }
                        OutlinedButton(
                            onClick = { copyContactEmailToClipboard(context) },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("btn_copy_contact_email")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.settings_copy_email_cd),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.settings_copy), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showContactServiceDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OceanBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_open_contact_service")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SupportAgent,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_contact_form), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            launchContactEmailClient(
                                context = context,
                                subject = "Oistars Billings Service Request",
                                body = "Hello Oistars Support,\n\n"
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_email_contact_service")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = null,
                            tint = OceanBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_direct_email), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }

        // Section: Local-First Storage
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_local_storage_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Surface(
                        color = StatusPaid.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(StatusPaid)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.settings_local_storage_badge),
                                color = StatusPaid,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.settings_local_storage_desc),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Action Buttons: Save Settings & Log Out
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    val validIban = BusinessProfile.isValidIbanFormat(ibanNumber)
                    val validBic = BusinessProfile.isValidBicFormat(bicCode)
                    ibanError = if (!validIban) context.getString(R.string.settings_iban_invalid) else null
                    bicError = if (!validBic) context.getString(R.string.settings_bic_invalid) else null
                    if (!validIban || !validBic) return@Button

                    val updatedProfile = businessProfile.copy(
                        billingOwnerName = billingOwnerName.trim().ifBlank { BusinessProfile.DEFAULT_OWNER_NAME },
                        billingOwnerEmail = billingOwnerEmail.trim().ifBlank { BusinessProfile.DEFAULT_OWNER_EMAIL },
                        legalName = legalName.trim().ifBlank { BusinessProfile.DEFAULT_LEGAL_NAME },
                        vatNumber = vatNumber.trim().uppercase(),
                        kvkNumber = kvkNumber.trim(),
                        businessAddress = businessAddress.trim(),
                        currency = BusinessProfile.parseCurrencyCode(selectedCurrency),
                        defaultTermsDays = (defaultTermsDays.toIntOrNull() ?: BusinessProfile.DEFAULT_TERMS_DAYS).coerceIn(0, 365),
                        bankName = bankName.trim().ifBlank { BusinessProfile.DEFAULT_BANK_NAME },
                        ibanNumber = BusinessProfile.formatIbanDisplay(ibanNumber),
                        bicCode = bicCode.replace(Regex("\\s+"), "").uppercase(),
                        defaultVatRate = (defaultVatRate.toDoubleOrNull() ?: BusinessProfile.DEFAULT_VAT_RATE).coerceIn(0.0, 100.0),
                        autoEmailReceipts = autoEmailReceipts,
                        biometricLock = biometricLock,
                        isDarkTheme = isDarkTheme
                    )
                    ibanNumber = updatedProfile.formattedIban
                    bicCode = updatedProfile.normalizedBic
                    onSaveBusinessProfile?.invoke(updatedProfile)
                    onUpdateUserName?.invoke(updatedProfile.billingOwnerName)
                    onUpdateUserEmail?.invoke(updatedProfile.billingOwnerEmail)
                    showSaveToast = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("save_settings_btn")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.settings_save_changes), fontWeight = FontWeight.Bold)
            }

            if (onLogout != null) {
                OutlinedButton(
                    onClick = { showLogoutConfirm = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusOverdue),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("logout_settings_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.settings_logout), fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(60.dp))
    }
    }

    // Save Confirmation Dialog
    if (showSaveToast) {
        AlertDialog(
            onDismissRequest = { showSaveToast = false },
            title = { Text(stringResource(R.string.settings_saved_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_saved_body,
                        legalName,
                        BusinessProfile.formatIbanDisplay(ibanNumber),
                        bicCode.uppercase()
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = { showSaveToast = false },
                    colors = ButtonDefaults.buttonColors(containerColor = OceanBlue)
                ) {
                    Text(stringResource(R.string.settings_ok))
                }
            }
        )
    }

    // Logout Confirmation Dialog
    if (showLogoutConfirm && onLogout != null) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text(stringResource(R.string.settings_logout_confirm_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.settings_logout_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirm = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusOverdue)
                ) {
                    Text(stringResource(R.string.settings_logout), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Health Disclaimer Dialog
    if (showHealthDisclaimerDialog) {
        AlertDialog(
            onDismissRequest = { showHealthDisclaimerDialog = false },
            title = { Text(stringResource(R.string.settings_health_disclaimer), fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_health_body_1),
                        fontSize = 13.sp
                    )
                    Text(
                        text = stringResource(R.string.settings_health_body_2),
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showHealthDisclaimerDialog = false }) {
                    Text(stringResource(R.string.settings_understood))
                }
            }
        )
    }

    // Security Policy Dialog
    if (showSecurityPolicyDialog) {
        SecurityPolicyDialog(
            onDismissRequest = { showSecurityPolicyDialog = false }
        )
    }

    // Google Play & GDPR Data Safety Policy Dialog
    if (showDataSafetyDialog) {
        DataSafetyPolicyDialog(
            onDismissRequest = { showDataSafetyDialog = false }
        )
    }

    // Contact Service Dialog (info@oistarswebshopbrands.com)
    if (showContactServiceDialog) {
        ContactServiceDialog(
            onDismissRequest = { showContactServiceDialog = false },
            defaultSenderName = billingOwnerName,
            defaultSenderEmail = billingOwnerEmail
        )
    }
}

@Composable
fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(text = title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(text = subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = OceanBlue)
        )
    }
}

@Composable
fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp)
        )
    }
}
