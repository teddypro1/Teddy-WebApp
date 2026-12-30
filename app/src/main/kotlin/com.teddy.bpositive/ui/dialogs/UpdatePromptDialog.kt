package com.teddy.bpositive.ui.dialogs

import com.teddy.bpositive.app.updates.UpdateManager
import com.teddy.bpositive.model.UpdateMetadata
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
fun UpdatePromptDialog(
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
            dismissOnClickOutside = false
        ),
        title = {
            Text(if (mandatory) "Required update" else "Update available")
        },
        text = {
            // Scrolls so long release notes never push the buttons off small screens.
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Version ${metadata.latestVersionName}")
                // Status comes first so it is visible without scrolling.
                if (mandatory) {
                    Text(
                        "This version is no longer supported. Update the app to continue.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (isDownloading) {
                    if (totalBytes > 0L) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(
                            "${(progress * 100).toInt()}% · ${formatUpdateBytes(downloadedBytes)} / " +
                                formatUpdateBytes(totalBytes),
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                if (downloadMessage.isNotBlank()) {
                    Text(downloadMessage, style = MaterialTheme.typography.bodySmall)
                }
                if (metadata.releaseNotes.isNotBlank()) {
                    Text(metadata.releaseNotes, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        dismissButton = when {
            isDownloading -> {
                { TextButton(onClick = { UpdateManager.cancelDownload() }) { Text("Pause") } }
            }
            mandatory -> null
            else -> {
                { TextButton(onClick = onLater) { Text("Later") } }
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
