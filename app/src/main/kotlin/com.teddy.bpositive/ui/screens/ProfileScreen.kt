package com.teddy.bpositive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.teddy.bpositive.data.SupabaseProfilesApi
import com.teddy.bpositive.ui.components.VerifiedName
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ProfilePage(
    profile: SupabaseProfilesApi.Profile?,
    email: String,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    canEdit: Boolean = true,
    verifiedAdminUserId: String? = null,
    onEdit: () -> Unit
) {
    val isVerifiedAdmin = profile?.id != null && profile.id == verifiedAdminUserId
    val displayName = profile?.fullName?.ifBlank { "Your Name" } ?: "Loading profile..."
    val username = profile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "Username not set"
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                modifier = Modifier.fillMaxWidth().height(154.dp).clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary,
                        MaterialTheme.colorScheme.primaryContainer
                    )))
            ) {
                Box(Modifier.align(Alignment.TopEnd).padding(20.dp).size(92.dp)
                    .clip(CircleShape).background(Color.White.copy(alpha = 0.10f)))
                Text(
                    "YOUR SPACE",
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 18.dp),
                    color = Color.White.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(112.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer).padding(4.dp).clip(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(initial, color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 38.sp, fontWeight = FontWeight.Bold)
                        profile?.avatarUrl?.takeIf { it.isNotBlank() }?.let { avatar ->
                            AsyncImage(model = avatar, contentDescription = "Profile picture",
                                modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    VerifiedName(
                        name = displayName, isVerified = isVerifiedAdmin, fontSize = 23.sp,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                        badgeSize = 25.dp, badgeSpacing = 5.dp
                    )
                    Text(username, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        profile?.bio?.takeIf { it.isNotBlank() } ?: "Add a short introduction about yourself.",
                        modifier = Modifier.padding(top = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        lineHeight = 21.sp
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = onEdit, enabled = canEdit && profile != null,
                        modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)
                    ) { Text("Edit profile", fontWeight = FontWeight.SemiBold) }
                    if (!canEdit) {
                        Text("Connect to the internet to edit your profile.",
                            modifier = Modifier.padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Text("PERSONAL DETAILS", color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp, modifier = Modifier.padding(start = 4.dp, top = 2.dp))

            Card(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
                    ProfileDetailRow("Full name", profile?.fullName.orEmpty().ifBlank { "Not set" }, isVerifiedAdmin)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileDetailRow("Username", profile?.username?.let { "@$it" }.orEmpty().ifBlank { "Not set" })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileDetailRow("Email address", email.ifBlank { "Unavailable" })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProfileDetailRow("Member since", formatProfileDate(profile?.createdAt))
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f))
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("✦", color = MaterialTheme.colorScheme.primary, fontSize = 22.sp)
                    Column(Modifier.weight(1f)) {
                        Text("Make it yours", fontWeight = FontWeight.SemiBold)
                        Text("Keep your name, photo and introduction up to date.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileDetailRow(label: String, value: String, verified: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        if (verified) {
            VerifiedName(name = value, isVerified = true, fontSize = 15.sp,
                fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface,
                badgeSize = 20.dp, badgeSpacing = 3.dp)
        } else {
            Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun formatProfileDate(value: String?): String {
    if (value.isNullOrBlank()) return "Unavailable"
    return try {
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            .format(java.util.Date.from(java.time.Instant.parse(value)))
    } catch (_: Exception) {
        value.substringBefore("T").ifBlank { "Unavailable" }
    }
}
