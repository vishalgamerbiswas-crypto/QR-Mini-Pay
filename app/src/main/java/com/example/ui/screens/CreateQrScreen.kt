package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.ParsedUpiUri
import com.example.domain.UpiUriUtils
import com.example.ui.GeneratedQrPayload
import com.example.ui.GeneratorUiState
import com.example.ui.ImportedQrInspection
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateQrScreen(
    state: GeneratorUiState,
    onUpiIdChanged: (String) -> Unit,
    onPayeeNameChanged: (String) -> Unit,
    onAmountChanged: (String) -> Unit,
    onQuickAmountSelected: (Double) -> Unit,
    onGenerateQr: () -> Unit,
    onResetForAnother: () -> Unit,
    onDownloadQr: (GeneratedQrPayload) -> Unit,
    onShareQr: (GeneratedQrPayload) -> Unit,
    onCopyUpiId: (String) -> Unit,
    onImagePickedForDecode: (android.net.Uri) -> Unit,
    onApplyInspectedUpi: (ParsedUpiUri) -> Unit,
    onDismissInspection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val quickAmounts = listOf(10.0, 20.0, 30.0, 50.0, 100.0, 200.0, 500.0)
    var showUriDetails by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImagePickedForDecode(uri)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Generator Input Card
            ElevatedCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Dynamic UPI QR Generator",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Enter an amount to embed inside a real UPI payment URI. Changing the amount never alters your saved UPI ID.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = state.upiIdInput,
                        onValueChange = onUpiIdChanged,
                        label = { Text("UPI ID (e.g., merchant@okaxis)") },
                        singleLine = true,
                        isError = state.upiIdError != null,
                        supportingText = {
                            if (state.upiIdError != null) {
                                Text(state.upiIdError)
                            } else {
                                Text("Format checked only; does not verify account ownership.")
                            }
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_upi_id_input")
                    )

                    OutlinedTextField(
                        value = state.payeeNameInput,
                        onValueChange = onPayeeNameChanged,
                        label = { Text("Payee Name (optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_payee_name_input")
                    )

                    Text(
                        text = "Quick Amounts",
                        style = MaterialTheme.typography.labelLarge
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickAmounts.forEach { amt ->
                            val amtText = UpiUriUtils.formatAmountForUri(amt)
                            val selected = state.amountInput == amtText
                            FilterChip(
                                selected = selected,
                                onClick = { onQuickAmountSelected(amt) },
                                label = {
                                    Text(
                                        text = UpiUriUtils.formatInrDisplay(amt),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                modifier = Modifier.testTag("quick_amount_chip_${amt.toInt()}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.amountInput,
                        onValueChange = onAmountChanged,
                        label = { Text("Custom Payment Amount (INR)") },
                        prefix = {
                            Text(
                                text = "₹ ",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        singleLine = true,
                        isError = state.amountError != null,
                        supportingText = state.amountError?.let { msg -> { Text(msg) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_amount_input")
                    )

                    Button(
                        onClick = onGenerateQr,
                        enabled = !state.isGenerating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("generate_qr_button")
                    ) {
                        if (state.isGenerating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Generating QR...")
                        } else {
                            Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Generate UPI QR")
                        }
                    }
                }
            }

            // Generated QR Preview Card
            AnimatedVisibility(visible = state.generatedQr != null) {
                state.generatedQr?.let { payload ->
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generated_qr_preview_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "READY TO SCAN • INR",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = payload.payeeName.ifBlank { payload.upiId },
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = UpiUriUtils.formatInrDisplay(payload.amount),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(250.dp)
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap = payload.qrBitmap.asImageBitmap(),
                                        contentDescription = "Generated UPI payment QR code for ${UpiUriUtils.formatInrDisplay(payload.amount)}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = payload.upiId,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            TextButton(onClick = { showUriDetails = !showUriDetails }) {
                                Text(if (showUriDetails) "Hide Payment URI" else "Inspect Payment URI")
                            }

                            AnimatedVisibility(visible = showUriDetails) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                ) {
                                    Text(
                                        text = payload.paymentUri,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onDownloadQr(payload) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("save_qr_button")
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Download PNG")
                                }

                                FilledTonalButton(
                                    onClick = { onShareQr(payload) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("share_qr_button")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share QR")
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onCopyUpiId(payload.upiId) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("copy_upi_button")
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy UPI ID")
                                }

                                OutlinedButton(
                                    onClick = onResetForAnother,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("generate_another_button")
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Another QR")
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Generating a QR code does not verify the UPI ID with any bank or indicate payment completion.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Optional Existing QR Image Upload & Decode
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Import & Decode Existing QR",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Pick an existing UPI QR image to decode its payment URI, validate the UPI ID, and generate a genuinely new QR code with a custom amount.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !state.isDecodingUpload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_qr_image_button")
                    ) {
                        if (state.isDecodingUpload) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Decoding QR image...")
                        } else {
                            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Select QR Image from Gallery")
                        }
                    }

                    state.importedInspection?.let { inspection ->
                        ImportedInspectionCard(
                            inspection = inspection,
                            onApplyAndGenerate = onApplyInspectedUpi,
                            onDismiss = onDismissInspection
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportedInspectionCard(
    inspection: ImportedQrInspection,
    onApplyAndGenerate: (ParsedUpiUri) -> Unit,
    onDismiss: () -> Unit
) {
    val isError = inspection.errorMessage != null || inspection.parsedUpi == null || !inspection.parsedUpi.isValidUpiId
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    }
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = contentColor
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isError) "QR Decode / Validation Issue" else "Decoded Valid UPI URI",
                    style = MaterialTheme.typography.titleSmall,
                    color = contentColor
                )
            }

            if (inspection.errorMessage != null) {
                Text(
                    text = inspection.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor
                )
            }

            if (inspection.parsedUpi != null) {
                Text(
                    text = "UPI ID: ${inspection.parsedUpi.upiId}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = contentColor
                )
                if (inspection.parsedUpi.payeeName.isNotBlank()) {
                    Text(
                        text = "Payee: ${inspection.parsedUpi.payeeName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor
                    )
                }
                inspection.parsedUpi.amount?.let { amt ->
                    Text(
                        text = "Embedded Amount: ${UpiUriUtils.formatInrDisplay(amt)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = contentColor
                    )
                }
            }

            if (inspection.decodedRawText.isNotBlank()) {
                Text(
                    text = "Raw: ${inspection.decodedRawText}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = contentColor.copy(alpha = 0.85f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Dismiss", color = contentColor)
                }
                if (!isError && inspection.parsedUpi != null) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onApplyAndGenerate(inspection.parsedUpi) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("Generate Fresh QR")
                    }
                }
            }
        }
    }
}
