package com.teddy.bpositive.ui.dialogs

import com.teddy.bpositive.model.UpdateMetadata
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
private fun UpdatePromptDialog(
    metadata: UpdateMetadata,
    mandatory: Boolean,
    isDownloading: Boolean,
    progress: Float,
    downloadedBytes: Long,
    totalBytes: Long,
    downloadMessage: String,
    isVerified: Boolean,
    onLater: () -> Unit,
    onDownload: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!mandatory && !isDownloading) onLater() },
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = !mandatory && !isDownloading,
            dismissOnClickOutside = !mandatory && !isDownloading
        ),
        title = {
            Text(if (mandatory) "Required update" else "Update available")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Version ${metadata.latestVersionName} is ready to install.")
                if (metadata.releaseNotes.isNotBlank()) {
                    Text(metadata.releaseNotes, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (mandatory) {
                    Text(
                        "This version is no longer supported. Update the app to continue.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (isDownloading) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    val sizeText = if (totalBytes > 0L) {
                        "${formatUpdateBytes(downloadedBytes)} / ${formatUpdateBytes(totalBytes)}"
                    } else {
                        "${formatUpdateBytes(downloadedBytes)} downloaded"
                    }
                    Text(sizeText, style = MaterialTheme.typography.bodySmall)
                }
                if (downloadMessage.isNotBlank()) {
                    Text(downloadMessage, style = MaterialTheme.typography.bodySmall)
                }
                if (isVerified) {
                    Text(
                        "SHA-256 verification successful.",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDownload,
                enabled = !isDownloading && metadata.downloadUrl.startsWith("https://") &&
                    metadata.sha256.matches(Regex("(?i)[a-f0-9]{64}"))
            ) {
                Text(
                    when {
                        isDownloading -> "Downloading..."
                        isVerified -> "Install update"
                        else -> "Download update"
                    }
                )
            }
        },
        dismissButton = if (mandatory || isDownloading) null else {
            {
                TextButton(onClick = onLater) {
                    Text("Later")
                }
            }
        }
    )
}

private fun formatUpdateBytes(bytes: Long): String {
    if (bytes < 1024L) return "${bytes} B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}
