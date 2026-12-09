package com.teddy.bpositive.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.teddy.bpositive.data.ProfileCustomizationApi

@Composable
fun ProfileEditorDialog(
    fullName: String,
    username: String,
    bio: String,
    avatarUrl: String,
    email: String,
    createdAt: String,
    isSaving: Boolean,
    canSave: Boolean,
    customization: ProfileCustomizationApi.Customization = ProfileCustomizationApi.Customization(),
    onCustomizationChange: (ProfileCustomizationApi.Customization) -> Unit = {},
    onFullNameChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onAvatarUrlChange: (String) -> Unit,
    isUploadingImage: Boolean = false,
    imageUploadStatus: String = "",
    onPickImage: () -> Unit = {},
    onPickCoverImage: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, enabled = !isSaving && !isUploadingImage) { Text("Cancel") }
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text("Edit profile", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        Text("Personalize your profile and privacy",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = onSave,
                        enabled = !isSaving && !isUploadingImage && fullName.isNotBlank() && canSave) {
                        Text(if (isSaving) "Saving…" else "Save")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .imePadding().padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Card(
                        Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(116.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                Text(fullName.trim().firstOrNull()?.uppercase() ?: "T",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                                if (avatarUrl.isNotBlank()) {
                                    AsyncImage(model = avatarUrl, contentDescription = "Profile picture preview",
                                        modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("PROFILE PHOTO", color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                            Text("Choose and crop a clear profile picture.",
                                modifier = Modifier.padding(top = 5.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = onPickImage, enabled = !isUploadingImage && !isSaving,
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                                Text(if (isUploadingImage) "Uploading photo…" else "Choose profile picture")
                            }
                            if (isUploadingImage) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp))
                            if (imageUploadStatus.isNotBlank()) {
                                Text(imageUploadStatus, modifier = Modifier.padding(top = 10.dp),
                                    color = if (imageUploadStatus.startsWith("Upload failed"))
                                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Card(
                        Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            EditorSectionTitle("COVER PHOTO", "Add a wide banner to personalize your profile")
                            Box(
                                Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                if (customization.coverUrl.isNotBlank()) {
                                    AsyncImage(model = customization.coverUrl, contentDescription = "Cover photo preview",
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else {
                                    Text("Your profile cover", color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.SemiBold)
                                }
                            }
                            OutlinedButton(onClick = onPickCoverImage, enabled = !isUploadingImage && !isSaving,
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                                Text(if (isUploadingImage) "Uploading…" else "Choose cover photo")
                            }
                            if (customization.coverUrl.isNotBlank()) {
                                TextButton(onClick = { onCustomizationChange(customization.copy(coverUrl = "")) },
                                    enabled = !isSaving && !isUploadingImage) { Text("Remove cover photo") }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EditorSectionTitle("BASIC INFORMATION", "Your name and public username")
                        OutlinedTextField(value = fullName, onValueChange = onFullNameChange,
                            label = { Text("Full name") }, placeholder = { Text("Enter your name") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp))
                        OutlinedTextField(value = username, onValueChange = onUsernameChange,
                            label = { Text("Username") }, placeholder = { Text("your_username") }, prefix = { Text("@") },
                            supportingText = { Text("Letters, numbers, dots and underscores") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp))
                        OutlinedTextField(value = bio, onValueChange = onBioChange,
                            label = { Text("About you") }, placeholder = { Text("Write a short introduction…") },
                            supportingText = { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Text("${bio.length}/160")
                            } },
                            minLines = 3, maxLines = 5, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp))
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EditorSectionTitle("PHOTO URL", "Keep support for an existing external image URL")
                        OutlinedTextField(value = avatarUrl, onValueChange = onAvatarUrlChange,
                            label = { Text("Avatar image URL (optional)") }, placeholder = { Text("https://…") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp))
                        Text("The photo picker and this URL use the same profile picture field. The last value saved is displayed.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        if (avatarUrl.isNotBlank()) {
                            TextButton(onClick = { onAvatarUrlChange("") },
                                enabled = !isSaving && !isUploadingImage) { Text("Remove profile photo") }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EditorSectionTitle("SOCIAL LINKS", "Only links you add will be shown")
                        SocialUrlField("Website", customization.websiteUrl) {
                            onCustomizationChange(customization.copy(websiteUrl = it))
                        }
                        SocialUrlField("Instagram URL", customization.instagramUrl) {
                            onCustomizationChange(customization.copy(instagramUrl = it))
                        }
                        SocialUrlField("Facebook URL", customization.facebookUrl) {
                            onCustomizationChange(customization.copy(facebookUrl = it))
                        }
                        SocialUrlField("GitHub URL", customization.githubUrl) {
                            onCustomizationChange(customization.copy(githubUrl = it))
                        }
                    }

                    Card(
                        Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            EditorSectionTitle("PRIVACY", "Choose what other Teddy users can discover")
                            PreferenceSwitch(
                                title = "Discoverable by username",
                                subtitle = "Turn off to hide from New Chat username search.",
                                checked = customization.isDiscoverable,
                                enabled = !isSaving,
                                onCheckedChange = { onCustomizationChange(customization.copy(isDiscoverable = it)) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            PreferenceSwitch(
                                title = "Show my bio",
                                subtitle = "Hide your introduction from search previews.",
                                checked = customization.showBio,
                                enabled = !isSaving,
                                onCheckedChange = { onCustomizationChange(customization.copy(showBio = it)) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            PreferenceSwitch(
                                title = "Show social links",
                                subtitle = "Allow discoverable users to see your links.",
                                checked = customization.showSocialLinks,
                                enabled = !isSaving,
                                onCheckedChange = { onCustomizationChange(customization.copy(showSocialLinks = it)) }
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorSectionTitle("PROFILE THEME", "Choose an accent for your profile header")
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("emerald" to "Emerald", "ocean" to "Ocean", "violet" to "Violet", "rose" to "Rose")
                                .forEach { (value, label) ->
                                    FilterChip(
                                        selected = customization.themeAccent == value,
                                        onClick = { onCustomizationChange(customization.copy(themeAccent = value)) },
                                        label = { Text(label) },
                                        enabled = !isSaving
                                    )
                                }
                        }
                    }

                    Card(
                        Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("ACCOUNT", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium, letterSpacing = 1.sp)
                            Text(email, style = MaterialTheme.typography.bodyMedium)
                            Text("Member since $createdAt", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Button(onClick = onSave,
                        enabled = !isSaving && !isUploadingImage && fullName.isNotBlank() && canSave,
                        modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                        Text(when {
                            isSaving -> "Saving profile…"
                            isUploadingImage -> "Wait for upload to finish…"
                            !canSave -> "Internet connection required"
                            else -> "Save changes"
                        }, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialUrlField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.take(500)) },
        label = { Text(label) }, placeholder = { Text("https://…") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)
    )
}

@Composable
private fun PreferenceSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun EditorSectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}
