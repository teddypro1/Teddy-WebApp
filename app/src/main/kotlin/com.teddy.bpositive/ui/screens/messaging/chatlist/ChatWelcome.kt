package com.teddy.bpositive.ui.screens.messaging.chatlist

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.teddy.bpositive.data.UserSearchApi
import com.teddy.bpositive.ui.components.VerifiedName

private val Ink = Color(0xFF172B27)
private val Muted = Color(0xFF5B6B66)
private val Emerald = Color(0xFF167A68)
private val Mint = Color(0xFFE1F2EC)

/** First-run Chat tab: greeting, the verified Admin contact and one primary action. */
@Composable
fun ChatWelcome(
    userName: String?,
    admin: UserSearchApi.PublicProfile?,
    notice: String,
    onRetry: () -> Unit,
    onMessageAdmin: (UserSearchApi.PublicProfile) -> Unit,
    onFindPeople: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "welcome")
    val drift by transition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
        label = "bubbles"
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(width = 220.dp, height = 128.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(120.dp).background(Color(0xFFF0F7F5), CircleShape))
            Surface(
                modifier = Modifier.align(Alignment.TopStart).offset(x = 16.dp, y = (18f + drift).dp),
                shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
                color = Mint
            ) { Text("Hey! 👋", Modifier.padding(horizontal = 18.dp, vertical = 12.dp), color = Emerald, fontSize = 17.sp) }
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-14).dp, y = (-18f - drift).dp),
                shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                color = Emerald
            ) { Text("Hello!", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = Color.White, fontSize = 16.sp) }
        }
        Spacer(Modifier.height(8.dp))
        val firstName = userName?.trim()?.substringBefore(' ').orEmpty()
        Text(
            if (firstName.isBlank()) "Welcome to Teddy" else "Welcome, $firstName",
            color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Private chats and voice calls start here.",
            color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        if (notice.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(notice, color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            TextButton(onClick = onRetry) { Text("Try again", color = Emerald) }
        }
        if (admin != null) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Suggested contact", modifier = Modifier.fillMaxWidth(),
                color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            AdminCard(admin) { onMessageAdmin(admin) }
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onFindPeople,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color.White)
        ) { Text("Find friends", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun AdminCard(admin: UserSearchApi.PublicProfile, onClick: () -> Unit) {
    val name = admin.fullName.ifBlank { "Teddy Admin" }
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFFF6FAF8),
        border = BorderStroke(1.dp, Color(0xFFDCEAE3))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // The initial stays underneath as the fallback while the photo loads or if it fails.
            Box(Modifier.size(52.dp).clip(CircleShape).background(Mint), contentAlignment = Alignment.Center) {
                Text(name.take(1).uppercase(), color = Emerald, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (!admin.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = admin.avatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                VerifiedName(
                    name = name,
                    isVerified = true,
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    badgeSize = 18.dp,
                    badgeSpacing = 3.dp
                )
                Text(
                    "Official support", color = Muted, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Surface(shape = CircleShape, color = Mint) {
                Text(
                    "Message", Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    color = Emerald, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
