package com.teddy.bpositive.ui.screens.messaging.chatlist

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.ui.components.VerifiedName

private val SuggestionInk = Color(0xFF172B27)
private val SuggestionMuted = Color(0xFF667781)
private val SuggestionEmerald = Color(0xFF167A68)

/** Compact first-chat suggestion styled to sit naturally among conversation rows. */
@Composable
fun SuggestedAdminContactCard(
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF6FAF8),
        border = BorderStroke(1.dp, Color(0xFFDCEAE3)),
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SUGGESTED CONTACT",
                    color = Color(0xFF648077),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.05.sp
                )
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "×",
                        color = SuggestionMuted,
                        fontSize = 20.sp,
                        lineHeight = 22.sp
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onClick)
                    .padding(top = 5.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color(0xFFDDEFE6), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "A",
                        color = SuggestionEmerald,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    VerifiedName(
                        name = "Admin Account",
                        isVerified = true,
                        color = SuggestionInk,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        badgeSize = 18.dp,
                        badgeSpacing = 3.dp
                    )
                    Text(
                        text = "Official Teddy support account",
                        color = SuggestionMuted,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        maxLines = 1
                    )
                    Text(
                        text = "Tap to start a conversation",
                        color = SuggestionEmerald,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 15.sp,
                        maxLines = 1
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color(0xFFE5F2EB)
                ) {
                    Text(
                        text = "Message",
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        color = SuggestionEmerald,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
