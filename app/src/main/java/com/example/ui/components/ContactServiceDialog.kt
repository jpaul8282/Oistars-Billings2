package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.NavyDark
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusPaid

const val CONTACT_SERVICE_EMAIL = "info@oistarswebshopbrands.com"

private val CONTACT_SERVICE_TOPICS = listOf(
    "General Support",
    "Billing & Invoices",
    "Store & Orders",
    "Payouts & Bankwire",
    "Sign-In & Account"
)

fun copyContactEmailToClipboard(context: Context) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Contact Service Email", CONTACT_SERVICE_EMAIL))
    Toast.makeText(context, "Copied $CONTACT_SERVICE_EMAIL", Toast.LENGTH_SHORT).show()
}

fun launchContactEmailClient(
    context: Context,
    subject: String,
    body: String
): Boolean {
    val mailUri = Uri.parse(
        "mailto:$CONTACT_SERVICE_EMAIL" +
            "?subject=${Uri.encode(subject)}" +
            "&body=${Uri.encode(body)}"
    )
    val intent = Intent(Intent.ACTION_SENDTO, mailUri).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(CONTACT_SERVICE_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching {
        context.startActivity(Intent.createChooser(intent, "Contact Oistars Service"))
    }.isSuccess
    if (!launched) {
        copyContactEmailToClipboard(context)
        Toast.makeText(
            context,
            "No email app available. Email address copied: $CONTACT_SERVICE_EMAIL",
            Toast.LENGTH_LONG
        ).show()
    }
    return launched
}

@Composable
fun ContactServiceDialog(
    onDismissRequest: () -> Unit,
    defaultSenderName: String = "",
    defaultSenderEmail: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTopic by remember { mutableStateOf(CONTACT_SERVICE_TOPICS.first()) }
    var senderName by remember { mutableStateOf(defaultSenderName) }
    var senderEmail by remember { mutableStateOf(defaultSenderEmail) }
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var inquiryPrepared by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = modifier
            .padding(16.dp)
            .fillMaxWidth()
            .testTag("contact_service_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(OceanBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SupportAgent,
                            contentDescription = "Contact Service",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Contact Service",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Oistars Webshop Brands Support",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }
                IconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_close_contact_service")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Contact Service"
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Direct Email Banner
                Surface(
                    color = NavyDark,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "OFFICIAL SERVICE DESK",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFF8F47),
                                letterSpacing = 0.6.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = CONTACT_SERVICE_EMAIL,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.testTag("contact_dialog_email_text")
                            )
                            Text(
                                text = "Mon–Fri • Response within 24h (CET)",
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }

                        IconButton(
                            onClick = { copyContactEmailToClipboard(context) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_dialog_copy_contact_email")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy support email",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "Topic",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CONTACT_SERVICE_TOPICS.forEach { topic ->
                        val selected = selectedTopic == topic
                        FilterChip(
                            selected = selected,
                            onClick = { selectedTopic = topic },
                            label = {
                                Text(
                                    text = topic,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OceanBlue.copy(alpha = 0.14f),
                                selectedLabelColor = OceanBlue
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = senderName,
                    onValueChange = { senderName = it },
                    label = { Text("Your Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_sender_name_input")
                )

                OutlinedTextField(
                    value = senderEmail,
                    onValueChange = { senderEmail = it },
                    label = { Text("Reply-To Email") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = null,
                            tint = OceanBlue
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_sender_email_input")
                )

                OutlinedTextField(
                    value = subject,
                    onValueChange = {
                        subject = it
                        validationError = null
                    },
                    label = { Text("Subject *") },
                    placeholder = { Text("e.g. Question about order or invoice") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_subject_input")
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = {
                        message = it
                        validationError = null
                    },
                    label = { Text("Message *") },
                    placeholder = { Text("Describe how our team can help you...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_message_input")
                )

                if (validationError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (inquiryPrepared) {
                    Surface(
                        color = StatusPaid.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, StatusPaid.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StatusPaid,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Email draft prepared for $CONTACT_SERVICE_EMAIL.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusPaid
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedSubject = subject.trim().ifBlank { "$selectedTopic Support Request" }
                    val trimmedMessage = message.trim()
                    if (trimmedMessage.isBlank()) {
                        validationError = "Please enter a message before sending."
                        return@Button
                    }
                    val fullSubject = "[$selectedTopic] $trimmedSubject"
                    val fullBody = buildString {
                        appendLine("Topic: $selectedTopic")
                        if (senderName.isNotBlank()) appendLine("Name: ${senderName.trim()}")
                        if (senderEmail.isNotBlank()) appendLine("Reply-To: ${senderEmail.trim()}")
                        appendLine()
                        appendLine(trimmedMessage)
                    }
                    launchContactEmailClient(
                        context = context,
                        subject = fullSubject,
                        body = fullBody
                    )
                    inquiryPrepared = true
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = OceanBlue,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("btn_contact_send_email")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Email Support", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    launchContactEmailClient(
                        context = context,
                        subject = "[$selectedTopic] Inquiry - Oistars Billings",
                        body = "Hello Oistars Support,\n\n"
                    )
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("btn_contact_quick_mailto")
            ) {
                Text("Quick Mail", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
