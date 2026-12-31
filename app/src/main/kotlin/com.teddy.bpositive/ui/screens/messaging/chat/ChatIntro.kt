package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.teddy.bpositive.ui.components.VerifiedName

/** Profile header shown before the first message of a conversation. */
@Composable
fun ChatIntro(
    name: String,
    username: String,
    avatarUrl: String?,
    verified: Boolean,
    notice: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(104.dp).clip(CircleShape).background(Color(0xFFDDEFE6)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                name.trim().take(1).uppercase(), color = Color(0xFF167A68),
                fontSize = 40.sp, fontWeight = FontWeight.Bold
            )
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = "$name profile picture",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        VerifiedName(
            name = name,
            isVerified = verified,
            color = Color(0xFF172B27),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            badgeSize = 20.dp,
            badgeSpacing = 4.dp
        )
        if (username.isNotBlank()) {
            Text("@${username.removePrefix("@")}", color = Color(0xFF667781), fontSize = 14.sp)
        }
        if (verified) {
            Text("Official support account", color = Color(0xFF167A68), fontSize = 13.sp)
        }
        Spacer(Modifier.height(18.dp))
        Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF2F6F5)) {
            Text(
                notice.ifBlank { "This is the start of your conversation. Say hello 👋" },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                color = Color(0xFF52645F), fontSize = 13.sp, textAlign = TextAlign.Center
            )
        }
    }
}
