package com.teddy.bpositive.ui.screens.messaging.chatlist

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.ui.theme.TeddyAppTheme
import com.teddy.bpositive.ui.components.VerifiedName
import com.teddy.bpositive.data.MessagingHomeRepository
import com.teddy.bpositive.data.MessageDeliveryStatus
import com.teddy.bpositive.ui.screens.messaging.chat.MessageStatusIndicator
import coil.compose.AsyncImage

private val ConversationPrimaryText = Color(0xFF111B21)
private val ConversationSecondaryText = Color(0xFF667781)
private val ConversationDraftGreen = Color(0xFF159B58)
private val ConversationUnreadGreen = Color(0xFF1DAB61)
private val ConversationReadBlue = Color(0xFF009DE2)
private val ConversationAvatarPalette = listOf(
    Color(0xFFDCE8F5),
    Color(0xFFF5E4D7),
    Color(0xFFE4E1F4),
    Color(0xFFDDEDE4),
    Color(0xFFF5E5EC),
    Color(0xFFE8E9D9),
    Color(0xFFDDEBF0),
    Color(0xFFF2E3D3)
)

private fun conversationAvatarBackground(conversationId: String): Color {
    val index = Math.floorMod(conversationId.hashCode(), ConversationAvatarPalette.size)
    return ConversationAvatarPalette[index]
}

/**
 * Reusable WhatsApp-inspired conversation row.
 * Avatar content is illustrative placeholder data, not a real contact photo.
 */
@Composable
fun ConversationListItem(
    name: String,
    date: String,
    messagePreview: String,
    avatar: String,
    avatarBackground: Color,
    isDraft: Boolean = false,
    unreadCount: Int = 0,
    isOnline: Boolean = false,
    avatarUrl: String? = null,
    messagePrefix: String? = null,
    messageStatus: MessageDeliveryStatus? = null,
    isVerified: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val interactionSource = androidx.compose.runtime.remember { MutableInteractionSource() }
    val isPressed = interactionSource.collectIsPressedAsState().value
    val pressedBackground = animateColorAsState(
        targetValue = if (isPressed) Color(0xFFECEFEF) else Color.White,
        label = "conversation-row-pressed-background"
    ).value

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(76.dp)
            .background(pressedBackground)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = ConversationSecondaryText),
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(avatarBackground, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = "$name profile photo",
                    modifier = Modifier.size(48.dp).clip(CircleShape),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            } else {
                Text(
                    text = avatar,
                    fontSize = if (avatar.length == 1) 29.sp else 27.sp,
                    lineHeight = 30.sp,
                    color = Color(0xFF334155),
                    fontWeight = FontWeight.Medium
                )
            }
            if (isOnline) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(13.dp)
                        .background(Color.White, CircleShape)
                        .padding(2.dp)
                        .background(Color(0xFF25D366), CircleShape)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VerifiedName(
                    name = name,
                    isVerified = isVerified,
                    modifier = Modifier.weight(1f),
                    color = ConversationPrimaryText,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    badgeSize = 20.dp,
                    badgeSpacing = 3.dp
                )

                Text(
                    text = date,
                    modifier = Modifier.padding(start = 8.dp),
                    color = if (unreadCount > 0) ConversationUnreadGreen else ConversationSecondaryText,
                    fontSize = 11.5.sp,
                    fontWeight = if (unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                    letterSpacing = 0.sp,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDraft) {
                    Text(
                        text = "Draft: ",
                        color = ConversationDraftGreen,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                val isCallPreview = messagePreview == "__TEDDY_VOICE_CALL__" || messagePreview == "__TEDDY_MISSED_VOICE_CALL__"
                if (isCallPreview) {
                    val missedCall = messagePreview == "__TEDDY_MISSED_VOICE_CALL__"
                    Icon(imageVector = if (missedCall) Icons.Filled.CallMissed else Icons.Filled.CallMade,
                        contentDescription = null,
                        tint = if (missedCall) Color(0xFFE05252) else ConversationSecondaryText,
                        modifier = Modifier.padding(end = 4.dp).size(16.dp))
                } else if (messageStatus != null) {
                    MessageStatusIndicator(
                        status = messageStatus,
                        readColor = ConversationReadBlue,
                        modifier = Modifier.padding(end = 4.dp).size(width = 19.dp, height = 16.dp)
                    )
                }
                if (!messagePrefix.isNullOrBlank()) {
                    Text(
                        text = "$messagePrefix ",
                        color = ConversationSecondaryText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }

                Text(
                    text = when (messagePreview) { "__TEDDY_VOICE_CALL__" -> "Voice call"; "__TEDDY_MISSED_VOICE_CALL__" -> "Missed voice call"; else -> messagePreview },
                    modifier = Modifier.weight(1f),
                    color = ConversationSecondaryText,
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .widthIn(min = 20.dp)
                            .height(20.dp)
                            .background(ConversationUnreadGreen, CircleShape)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                            color = Color.White,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/** Live conversation list backed by the authenticated messaging summary RPC. */
@Composable
fun ConversationList(
    modifier: Modifier = Modifier,
    conversations: List<MessagingHomeRepository.ConversationSummary> = emptyList(),
    isLoading: Boolean = false,
    status: String = "",
    currentUserId: String? = null,
    verifiedAdminUserId: String? = null,
    showEncryptionFooter: Boolean = true,
    suggestedAdminUserId: String? = null,
    showSuggestedAdminContact: Boolean = false,
    onSuggestedAdminClick: (String) -> Unit = {},
    onDismissSuggestedAdmin: () -> Unit = {},
    onStartFirstChat: () -> Unit = {},
    onConversationClick: (MessagingHomeRepository.ConversationSummary) -> Unit = {}
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White),
        contentPadding = PaddingValues(bottom = 84.dp)
    ) {
        if (showSuggestedAdminContact && !suggestedAdminUserId.isNullOrBlank()) {
            item(key = "suggested-admin-contact") {
                SuggestedAdminContactCard(
                    onClick = { onSuggestedAdminClick(suggestedAdminUserId) },
                    onDismiss = onDismissSuggestedAdmin
                )
            }
        }

        if (isLoading && conversations.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator()
                }
            }
        } else if (conversations.isEmpty()) {
            item {
                if (status.isNotBlank()) {
                    Text(
                        text = status,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
                        color = ConversationSecondaryText,
                        fontSize = 14.sp
                    )
                } else {
                    FirstConversationEmptyState(onStartChat = onStartFirstChat)
                }
            }
        }

        items(conversations, key = { it.conversationId }) { conversation ->
            val isCallPreview = conversation.lastMessageBody == "__TEDDY_VOICE_CALL__" || conversation.lastMessageBody == "__TEDDY_MISSED_VOICE_CALL__"
            val hasLastMessage = !conversation.lastMessageBody.isNullOrBlank()
            val isOutgoing = !isCallPreview && currentUserId != null &&
                conversation.lastMessageSenderId == currentUserId && hasLastMessage
            ConversationListItem(
                name = conversation.displayName,
                date = formatConversationDate(conversation.lastMessageAt),
                messagePreview = conversation.lastMessageBody?.takeIf { it.isNotBlank() } ?: "Say hello",
                avatar = conversation.displayName.trim().firstOrNull()?.uppercase() ?: "?",
                avatarBackground = conversationAvatarBackground(conversation.conversationId),
                unreadCount = conversation.unreadCount,
                isOnline = conversation.isOnline,
                avatarUrl = conversation.avatarUrl,
                messagePrefix = null,
                messageStatus = if (isOutgoing) conversation.lastMessageStatus else null,
                isVerified = conversation.otherUserId == verifiedAdminUserId,
                onClick = { onConversationClick(conversation) }
            )
        }

        if (showEncryptionFooter) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0xFFE9EDEF))
                )
            }
            item {
                EncryptionFooter(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun FirstConversationEmptyState(onStartChat: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(width = 248.dp, height = 148.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .background(Color(0xFFF0F7F5), CircleShape)
            )
            Surface(
                modifier = Modifier.align(Alignment.TopStart).offset(x = 18.dp, y = 27.dp),
                shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 5.dp),
                color = Color(0xFFE1F2EC),
                shadowElevation = 2.dp
            ) {
                Text(
                    text = "Hey!",
                    modifier = Modifier.padding(horizontal = 19.dp, vertical = 12.dp),
                    color = Color(0xFF167A68),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-10).dp, y = (-23).dp),
                shape = RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp),
                color = Color(0xFF167A68),
                shadowElevation = 3.dp
            ) {
                Text(
                    text = "Hello! 👋",
                    modifier = Modifier.padding(horizontal = 17.dp, vertical = 11.dp),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Text(
                text = "✦",
                modifier = Modifier.align(Alignment.TopEnd).offset(x = (-28).dp, y = 15.dp),
                color = Color(0xFFE5B85C),
                fontSize = 25.sp
            )
            Text(
                text = "✧",
                modifier = Modifier.align(Alignment.BottomStart).offset(x = 25.dp, y = (-13).dp),
                color = Color(0xFF83B8AA),
                fontSize = 22.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Every great connection starts with a hello.",
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF172B27),
            fontSize = 21.sp,
            lineHeight = 27.sp,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Your next great conversation is just one message away.",
            modifier = Modifier.fillMaxWidth(),
            color = ConversationSecondaryText,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onStartChat,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF167A68)),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
        ) {
            Text(
                text = "Start your first chat  →",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Find someone and say hello!",
            color = ConversationSecondaryText,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("👋 Say hello", "✨ Catch up", "💬 Share a moment").forEach { idea ->
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFF2F6F5)
                ) {
                    Text(
                        text = idea,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        color = Color(0xFF52645F),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun formatConversationDate(rawTimestamp: String?): String {
    if (rawTimestamp.isNullOrBlank()) return ""
    val instant = runCatching { java.time.Instant.parse(rawTimestamp) }.getOrNull()
        ?: runCatching { java.time.OffsetDateTime.parse(rawTimestamp).toInstant() }.getOrNull()
        ?: return ""
    val zone = java.time.ZoneId.systemDefault()
    val local = instant.atZone(zone)
    val today = java.time.LocalDate.now(zone)
    return if (local.toLocalDate() == today) {
        java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH).format(local)
    } else {
        java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.ENGLISH).format(local)
    }
}

@Preview(
    name = "Conversation List - WhatsApp Style",
    showBackground = true,
    backgroundColor = 0xFFFFFFFF,
    widthDp = 360,
    heightDp = 640
)
@Composable
private fun ConversationListPreview() {
    TeddyAppTheme(darkMode = false) {
        ConversationList()
    }
}
