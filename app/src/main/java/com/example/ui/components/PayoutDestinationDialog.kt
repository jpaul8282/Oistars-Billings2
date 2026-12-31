package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BusinessProfile
import com.example.data.service.StripeLiveBalanceState
import com.oistars.billings.R

private val SUPPORTED_COUNTRIES = listOf("NL", "BE", "DE", "FR", "ES", "IT", "IE", "GB", "US")
private val SUPPORTED_CURRENCIES = listOf("EUR", "GBP", "USD")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayoutDestinationDialog(
    businessProfile: BusinessProfile,
    stripeState: StripeLiveBalanceState,
    onDismiss: () -> Unit,
    onSaveDestination: (
        ownerEmail: String,
        companyName: String,
        country: String,
        iban: String,
        bankName: String,
        currency: String
    ) -> Unit,
    onStartStripeOnboarding: (
        ownerEmail: String,
        companyName: String,
        country: String
    ) -> Unit,
    onSaveStripeIban: (
        iban: String,
        currency: String,
        country: String,
        accountHolderName: String,
        accountHolderType: String
    ) -> Unit,
    onOpenExpressDashboard: () -> Unit,
    onRemoveOldConnection: (nextOwnerEmail: String) -> Unit
) {
    var ownerEmail by remember(businessProfile.stripeOwnerEmail) {
        mutableStateOf(
            businessProfile.stripeOwnerEmail.ifBlank { BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL }
        )
    }
    var companyName by remember(businessProfile.stripeCompanyName) {
        mutableStateOf(
            businessProfile.stripeCompanyName.ifBlank { BusinessProfile.DEFAULT_STRIPE_COMPANY_NAME }
        )
    }
    var country by remember(businessProfile.stripePayoutCountry) {
        mutableStateOf(
            businessProfile.stripePayoutCountry.ifBlank { BusinessProfile.DEFAULT_STRIPE_COUNTRY }
        )
    }
    var currency by remember(businessProfile.currency) {
        mutableStateOf(businessProfile.currency.ifBlank { "EUR" }.uppercase())
    }
    var bankName by remember(businessProfile.bankName) {
        mutableStateOf(businessProfile.bankName)
    }
    var iban by remember(businessProfile.formattedIban) {
        mutableStateOf(businessProfile.formattedIban)
    }
    var accountHolderName by remember(businessProfile.stripeCompanyName) {
        mutableStateOf(
            businessProfile.stripeCompanyName.ifBlank { BusinessProfile.DEFAULT_STRIPE_COMPANY_NAME }
        )
    }
    var accountHolderType by remember { mutableStateOf("company") }
    var countryExpanded by remember { mutableStateOf(false) }
    var currencyExpanded by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var inlineError by remember { mutableStateOf<String?>(null) }

    val emailLooksValid = remember(ownerEmail) {
        ownerEmail.trim().matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$"))
    }
    val ibanLooksValid = remember(iban) {
        BusinessProfile.isValidIbanFormat(iban)
    }
    val invalidEmailMsg = stringResource(R.string.payout_dest_invalid_email)
    val invalidIbanMsg = stringResource(R.string.payout_dest_invalid_iban)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("payout_destination_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = stringResource(R.string.payout_dest_title),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.payout_dest_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.payout_dest_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_payout_dest_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.payout_dest_close_cd)
                        )
                    }
                }

                // Current status chip card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (stripeState.connectionRemoved) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    } else if (!stripeState.accountId.isNullOrBlank()) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (stripeState.connectionRemoved) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    stripeState.connectionRemoved -> stringResource(R.string.payout_dest_status_removed)
                                    !stripeState.accountId.isNullOrBlank() -> stringResource(
                                        R.string.payout_dest_status_connected,
                                        stripeState.accountId
                                    )
                                    else -> stringResource(R.string.payout_dest_status_ready)
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.payout_dest_owner_summary, ownerEmail),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                inlineError?.let { errText ->
                    Text(
                        text = errText,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("payout_dest_error_text")
                    )
                }

                // Step 1: Owner Stripe account
                Text(
                    text = stringResource(R.string.payout_dest_step1_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = ownerEmail,
                    onValueChange = {
                        ownerEmail = it
                        inlineError = null
                    },
                    label = { Text(stringResource(R.string.payout_dest_owner_email_label)) },
                    leadingIcon = {
                        Icon(Icons.Default.Email, contentDescription = null)
                    },
                    singleLine = true,
                    isError = ownerEmail.isNotBlank() && !emailLooksValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_stripe_owner_email")
                )

                OutlinedTextField(
                    value = companyName,
                    onValueChange = { companyName = it },
                    label = { Text(stringResource(R.string.payout_dest_company_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_stripe_company_name")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExposedDropdownMenuBox(
                        expanded = countryExpanded,
                        onExpandedChange = { countryExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = country,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.payout_dest_country_label)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryExpanded)
                            },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("dropdown_stripe_country")
                        )
                        ExposedDropdownMenu(
                            expanded = countryExpanded,
                            onDismissRequest = { countryExpanded = false }
                        ) {
                            SUPPORTED_COUNTRIES.forEach { code ->
                                DropdownMenuItem(
                                    text = { Text(code) },
                                    onClick = {
                                        country = code
                                        countryExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = currencyExpanded,
                        onExpandedChange = { currencyExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = currency,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.payout_dest_currency_label)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyExpanded)
                            },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("dropdown_stripe_currency")
                        )
                        ExposedDropdownMenu(
                            expanded = currencyExpanded,
                            onDismissRequest = { currencyExpanded = false }
                        ) {
                            SUPPORTED_CURRENCIES.forEach { code ->
                                DropdownMenuItem(
                                    text = { Text(code) },
                                    onClick = {
                                        currency = code
                                        currencyExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (!emailLooksValid) {
                            inlineError = invalidEmailMsg
                            return@Button
                        }
                        inlineError = null
                        onStartStripeOnboarding(ownerEmail.trim(), companyName.trim(), country)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_start_stripe_onboarding")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.payout_dest_start_onboarding))
                }

                HorizontalDivider()

                // Step 2: Payout Bank Account (IBAN)
                Text(
                    text = stringResource(R.string.payout_dest_step2_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text(stringResource(R.string.payout_dest_bank_name_label)) },
                    leadingIcon = { Icon(Icons.Default.AccountBalance, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_payout_bank_name")
                )

                OutlinedTextField(
                    value = iban,
                    onValueChange = {
                        iban = it
                        inlineError = null
                    },
                    label = { Text(stringResource(R.string.payout_dest_iban_label)) },
                    singleLine = true,
                    isError = iban.isNotBlank() && !ibanLooksValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_payout_iban")
                )

                OutlinedTextField(
                    value = accountHolderName,
                    onValueChange = { accountHolderName = it },
                    label = { Text(stringResource(R.string.payout_dest_holder_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_payout_holder")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = accountHolderType == "company",
                        onClick = { accountHolderType = "company" },
                        label = { Text(stringResource(R.string.payout_dest_type_company)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chip_holder_company")
                    )
                    FilterChip(
                        selected = accountHolderType == "individual",
                        onClick = { accountHolderType = "individual" },
                        label = { Text(stringResource(R.string.payout_dest_type_individual)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chip_holder_individual")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (!emailLooksValid) {
                                inlineError = invalidEmailMsg
                                return@OutlinedButton
                            }
                            if (!ibanLooksValid) {
                                inlineError = invalidIbanMsg
                                return@OutlinedButton
                            }
                            inlineError = null
                            onSaveDestination(
                                ownerEmail.trim(),
                                companyName.trim(),
                                country,
                                iban.trim(),
                                bankName.trim(),
                                currency
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_save_payout_destination")
                    ) {
                        Text(stringResource(R.string.payout_dest_save_btn))
                    }

                    Button(
                        onClick = {
                            if (!ibanLooksValid) {
                                inlineError = invalidIbanMsg
                                return@Button
                            }
                            inlineError = null
                            onSaveStripeIban(
                                iban.trim(),
                                currency,
                                country,
                                accountHolderName.trim(),
                                accountHolderType
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_save_stripe_iban")
                    ) {
                        Text(stringResource(R.string.payout_dest_save_iban_btn))
                    }
                }

                if (!stripeState.accountId.isNullOrBlank() && !stripeState.connectionRemoved) {
                    OutlinedButton(
                        onClick = onOpenExpressDashboard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_open_express_dashboard")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.payout_dest_open_dashboard))
                    }
                }

                HorizontalDivider()

                // Remove old connection action
                OutlinedButton(
                    onClick = { showRemoveConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_remove_old_stripe_connection")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.payout_dest_remove_old_btn))
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = { Text(stringResource(R.string.payout_dest_remove_confirm_title)) },
            text = {
                Text(stringResource(R.string.payout_dest_remove_confirm_body, ownerEmail))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRemoveConfirm = false
                        onRemoveOldConnection(ownerEmail.trim().ifBlank { BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL })
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_confirm_remove_stripe_connection")
                ) {
                    Text(stringResource(R.string.payout_dest_remove_confirm_yes))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRemoveConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.payout_dest_cancel))
                }
            }
        )
    }
}
