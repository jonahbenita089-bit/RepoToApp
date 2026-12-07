package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.GitHubSecretEncryptor
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val REQUIRED_APPLE_SECRETS = listOf(
    "APPLE_CERTIFICATE_BASE64",
    "APPLE_CERT_PASSWORD",
    "PROVISIONING_PROFILE_BASE64",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppleSigningSecretsStatusCard(
    repoFullName: String?,
    hasGitHubToken: Boolean,
    installedSecretNames: Set<String>,
    isLoadingSecrets: Boolean,
    onRefreshSecrets: () -> Unit,
    onOpenInstaller: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allInstalled = REQUIRED_APPLE_SECRETS.all { it in installedSecretNames }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("apple_signing_secrets_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (allInstalled) StatusSuccess.copy(alpha = 0.5f) else StatusWarning.copy(alpha = 0.5f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (allInstalled) Icons.Rounded.VerifiedUser else Icons.Rounded.Key,
                        contentDescription = null,
                        tint = if (allInstalled) StatusSuccess else StatusWarning,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (allInstalled) {
                            "Apple Signing Certificate Installed"
                        } else {
                            "Apple Signing Certificate Setup"
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                }

                if (repoFullName != null && hasGitHubToken) {
                    IconButton(
                        onClick = onRefreshSecrets,
                        enabled = !isLoadingSecrets,
                        modifier = Modifier.testTag("refresh_apple_secrets_button"),
                    ) {
                        if (isLoadingSecrets) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh repository secrets",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (repoFullName != null && hasGitHubToken) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    REQUIRED_APPLE_SECRETS.forEach { secretName ->
                        val present = secretName in installedSecretNames
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (present) StatusSuccess.copy(alpha = 0.14f) else StatusError.copy(alpha = 0.12f),
                            border = BorderStroke(
                                1.dp,
                                if (present) StatusSuccess.copy(alpha = 0.45f) else StatusError.copy(alpha = 0.45f),
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (present) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (present) StatusSuccess else StatusError,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = secretName,
                                    style = MonoBadgeStyle,
                                    color = if (present) StatusSuccess else StatusError,
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Inspect a repository with a GitHub token ('repo' scope) to install your .p12 certificate and .mobileprovision profile directly into GitHub Actions Secrets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = onOpenInstaller,
                enabled = repoFullName != null && hasGitHubToken,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("open_apple_cert_installer_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (allInstalled) "Update Apple Certificate & Profile" else "Install Apple Certificate (.p12)")
            }
        }
    }
}

@Composable
fun AppleCertificateDialog(
    repoFullName: String,
    isUploading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onClearError: () -> Unit,
    onInstallSecrets: (p12Base64: String, certPassword: String, profileBase64: String) -> Unit,
    onUseUnsignedIpaInstead: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var p12Base64 by remember { mutableStateOf("") }
    var p12FileLabel by remember { mutableStateOf<String?>(null) }
    var certPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var profileBase64 by remember { mutableStateOf("") }
    var profileFileLabel by remember { mutableStateOf<String?>(null) }
    var localFileError by remember { mutableStateOf<String?>(null) }

    val p12Picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        onClearError()
        localFileError = null
        scope.launch {
            readFileAsBase64(context, uri, maxBytes = 512 * 1024)
                .onSuccess { (name, b64, size) ->
                    p12Base64 = b64
                    p12FileLabel = "$name (${formatFileSize(size)})"
                }
                .onFailure { err ->
                    localFileError = err.message ?: "Could not read .p12 certificate file"
                }
        }
    }

    val profilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        onClearError()
        localFileError = null
        scope.launch {
            readFileAsBase64(context, uri, maxBytes = 1024 * 1024)
                .onSuccess { (name, b64, size) ->
                    profileBase64 = b64
                    profileFileLabel = "$name (${formatFileSize(size)})"
                }
                .onFailure { err ->
                    localFileError = err.message ?: "Could not read .mobileprovision file"
                }
        }
    }

    val combinedError = localFileError ?: errorMessage

    AlertDialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Install Apple Certificate",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = repoFullName,
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { if (!isUploading) onDismiss() },
                    modifier = Modifier.testTag("close_apple_cert_dialog"),
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "Close")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Secrets are encrypted locally with Curve25519 sealed-box before uploading directly to GitHub Actions Secrets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedButton(
                    onClick = { p12Picker.launch(arrayOf("*/*")) },
                    enabled = !isUploading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("pick_p12_file_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(p12FileLabel ?: "Select Apple Certificate (.p12)")
                }

                OutlinedTextField(
                    value = p12Base64,
                    onValueChange = {
                        p12Base64 = it
                        p12FileLabel = null
                        localFileError = null
                        onClearError()
                    },
                    label = { Text("APPLE_CERTIFICATE_BASE64") },
                    placeholder = { Text("Pick .p12 above or paste Base64") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apple_p12_base64_input"),
                )

                OutlinedTextField(
                    value = certPassword,
                    onValueChange = {
                        certPassword = it
                        onClearError()
                    },
                    label = { Text("APPLE_CERT_PASSWORD") },
                    placeholder = { Text("Certificate export password (optional)") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apple_cert_password_input"),
                )

                OutlinedButton(
                    onClick = { profilePicker.launch(arrayOf("*/*")) },
                    enabled = !isUploading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("pick_profile_file_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(profileFileLabel ?: "Select Provisioning Profile (.mobileprovision)")
                }

                OutlinedTextField(
                    value = profileBase64,
                    onValueChange = {
                        profileBase64 = it
                        profileFileLabel = null
                        localFileError = null
                        onClearError()
                    },
                    label = { Text("PROVISIONING_PROFILE_BASE64") },
                    placeholder = { Text("Pick .mobileprovision above or paste Base64") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apple_profile_base64_input"),
                )

                if (!combinedError.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = StatusError.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = StatusError,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = combinedError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                if (onUseUnsignedIpaInstead != null) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onUseUnsignedIpaInstead()
                        },
                        enabled = !isUploading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("switch_unsigned_ipa_button"),
                    ) {
                        Text("No Apple Certificate? Build Unsigned IPA Instead")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onInstallSecrets(p12Base64, certPassword, profileBase64) },
                enabled = !isUploading && p12Base64.isNotBlank() && profileBase64.isNotBlank(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("upload_apple_secrets_confirm_button"),
            ) {
                if (isUploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Encrypting & Uploading...")
                } else {
                    Text("Install Secrets")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isUploading,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text("Cancel")
            }
        },
    )
}

private suspend fun readFileAsBase64(
    context: Context,
    uri: Uri,
    maxBytes: Int,
): Result<Triple<String, String, Long>> = withContext(Dispatchers.IO) {
    runCatching {
        val fileName = resolveDisplayName(context, uri) ?: "certificate_file"
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes()
        } ?: error("Unable to open selected file.")

        if (bytes.isEmpty()) error("Selected file is empty.")
        if (bytes.size > maxBytes) {
            error("File is too large (${formatFileSize(bytes.size.toLong())}). Select a valid Apple certificate or profile.")
        }

        val b64 = GitHubSecretEncryptor.encodeBytesToBase64(bytes)
        Triple(fileName, b64, bytes.size.toLong())
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()
}
