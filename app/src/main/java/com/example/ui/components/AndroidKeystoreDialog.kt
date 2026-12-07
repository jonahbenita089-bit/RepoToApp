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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ANDROID_KEYSTORE_SECRETS = listOf(
    "ANDROID_KEYSTORE_BASE64",
    "ANDROID_KEYSTORE_PASSWORD",
    "ANDROID_KEY_ALIAS",
    "ANDROID_KEY_PASSWORD",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AndroidSigningSecretsStatusCard(
    repoFullName: String?,
    hasGitHubToken: Boolean,
    installedSecretNames: Set<String>,
    isLoadingSecrets: Boolean,
    onRefreshSecrets: () -> Unit,
    onOpenInstaller: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allInstalled = ANDROID_KEYSTORE_SECRETS.all { it in installedSecretNames }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("android_signing_secrets_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (allInstalled) StatusSuccess.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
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
                        imageVector = if (allInstalled) Icons.Rounded.VerifiedUser else Icons.Rounded.Android,
                        contentDescription = null,
                        tint = if (allInstalled) StatusSuccess else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (allInstalled) {
                            "Android Release Keystore Installed"
                        } else {
                            "Android Release Keystore (Optional)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                }

                if (repoFullName != null && hasGitHubToken) {
                    IconButton(
                        onClick = onRefreshSecrets,
                        enabled = !isLoadingSecrets,
                        modifier = Modifier.testTag("refresh_android_secrets_button"),
                    ) {
                        if (isLoadingSecrets) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh Android keystore secrets",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Text(
                text = if (allInstalled) {
                    "Your .jks keystore secrets are installed. Release builds will sign your APK automatically."
                } else {
                    "No keystore needed for Debug APKs or repos that already fall back to debug signing. Install a .jks keystore if your repo requires signed Release APKs."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (repoFullName != null && hasGitHubToken && allInstalled) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ANDROID_KEYSTORE_SECRETS.forEach { secretName ->
                        val present = secretName in installedSecretNames
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (present) StatusSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (present) StatusSuccess.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusSuccess,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = secretName,
                                    style = MonoBadgeStyle,
                                    color = StatusSuccess,
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenInstaller,
                enabled = repoFullName != null && hasGitHubToken,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("open_android_keystore_installer_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (allInstalled) "Update Android Keystore (.jks)" else "Install Android Keystore (.jks)")
            }
        }
    }
}

@Composable
fun AndroidKeystoreDialog(
    repoFullName: String,
    isUploading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onClearError: () -> Unit,
    onInstallKeystore: (keystoreBase64: String, storePassword: String, keyAlias: String, keyPassword: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var keystoreBase64 by remember { mutableStateOf("") }
    var keystoreFileLabel by remember { mutableStateOf<String?>(null) }
    var storePassword by remember { mutableStateOf("") }
    var keyAlias by remember { mutableStateOf("upload") }
    var keyPassword by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var localFileError by remember { mutableStateOf<String?>(null) }

    val keystorePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        onClearError()
        localFileError = null
        scope.launch {
            readKeystoreAsBase64(context, uri, maxBytes = 512 * 1024)
                .onSuccess { (name, b64, size) ->
                    keystoreBase64 = b64
                    keystoreFileLabel = "$name (${formatFileSize(size)})"
                }
                .onFailure { err ->
                    localFileError = err.message ?: "Could not read Android keystore file"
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
                        text = "Install Android Keystore",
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
                    modifier = Modifier.testTag("close_android_keystore_dialog"),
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
                    text = "Your .jks or .keystore file is encrypted locally with Curve25519 sealed-box before uploading to GitHub Actions Secrets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedButton(
                    onClick = { keystorePicker.launch(arrayOf("*/*")) },
                    enabled = !isUploading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("pick_keystore_file_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(keystoreFileLabel ?: "Select Keystore (.jks / .keystore)")
                }

                OutlinedTextField(
                    value = keystoreBase64,
                    onValueChange = {
                        keystoreBase64 = it
                        keystoreFileLabel = null
                        localFileError = null
                        onClearError()
                    },
                    label = { Text("ANDROID_KEYSTORE_BASE64") },
                    placeholder = { Text("Pick .jks above or paste Base64") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("android_keystore_base64_input"),
                )

                OutlinedTextField(
                    value = keyAlias,
                    onValueChange = {
                        keyAlias = it
                        onClearError()
                    },
                    label = { Text("ANDROID_KEY_ALIAS") },
                    placeholder = { Text("upload") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("android_key_alias_input"),
                )

                OutlinedTextField(
                    value = storePassword,
                    onValueChange = {
                        storePassword = it
                        onClearError()
                    },
                    label = { Text("ANDROID_KEYSTORE_PASSWORD") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showPasswords = !showPasswords }) {
                            Icon(
                                imageVector = if (showPasswords) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPasswords) "Hide passwords" else "Show passwords",
                            )
                        }
                    },
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("android_keystore_password_input"),
                )

                OutlinedTextField(
                    value = keyPassword,
                    onValueChange = {
                        keyPassword = it
                        onClearError()
                    },
                    label = { Text("ANDROID_KEY_PASSWORD") },
                    placeholder = { Text("Same as keystore password if blank") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("android_key_password_input"),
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
            }
        },
        confirmButton = {
            Button(
                onClick = { onInstallKeystore(keystoreBase64, storePassword, keyAlias, keyPassword) },
                enabled = !isUploading &&
                    keystoreBase64.isNotBlank() &&
                    keyAlias.isNotBlank() &&
                    storePassword.isNotBlank(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("upload_android_keystore_confirm_button"),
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
                    Text("Install Keystore")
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

private suspend fun readKeystoreAsBase64(
    context: Context,
    uri: Uri,
    maxBytes: Int,
): Result<Triple<String, String, Long>> = withContext(Dispatchers.IO) {
    runCatching {
        val fileName = resolveKeystoreDisplayName(context, uri) ?: "upload-keystore.jks"
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes()
        } ?: error("Unable to open selected keystore file.")

        if (bytes.isEmpty()) error("Selected keystore file is empty.")
        if (bytes.size > maxBytes) {
            error("File is too large (${formatFileSize(bytes.size.toLong())}). Select a valid .jks or .keystore file.")
        }

        val b64 = GitHubSecretEncryptor.encodeBytesToBase64(bytes)
        Triple(fileName, b64, bytes.size.toLong())
    }
}

private fun resolveKeystoreDisplayName(context: Context, uri: Uri): String? {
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
