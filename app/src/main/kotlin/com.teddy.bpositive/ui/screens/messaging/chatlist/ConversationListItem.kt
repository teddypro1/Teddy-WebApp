package com.teddy.bpositive.ui.screens.messaging.chatlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.teddy.bpositive.data.MessagingHomeRepository
import com.teddy.bpositive.data.MessageDeliveryStatus
import com.teddy.bpositive.ui.screens.messaging.chat.MessageStatusIndicator
import coil.compose.AsyncImage

private val ConversationPrimaryText = Color(0xFF111418)
private val ConversationSecondaryText = Color(0xFF62686D)
private val ConversationDraftGreen = Color(0xFF159B58)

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
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .height(76.dp)
            .padding(horizontal = 10.dp),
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
                    lineHeight = 30.sp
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
                .padding(start = 10.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = name,
                    modifier = Modifier.weight(1f),
                    color = ConversationPrimaryText,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.1).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = date,
                    modifier = Modifier.padding(start = 8.dp),
                    color = if (unreadCount > 0) Color(0xFF25D366) else ConversationSecondaryText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.sp,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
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
                if (!messagePrefix.isNullOrBlank()) {
                    Text(
                        text = "$messagePrefix ",
                        color = ConversationSecondaryText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                if (messageStatus != null) {
                    MessageStatusIndicator(
                        status = messageStatus,
                        modifier = Modifier.padding(end = 4.dp).size(width = 15.dp, height = 11.dp)
                    )
                }

                Text(
                    text = messagePreview,
                    modifier = Modifier.weight(1f),
                    color = ConversationSecondaryText,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .height(20.dp)
                            .widthIn(min = 20.dp)
                            .background(Color(0xFF25D366), CircleShape)
                            .padding(horizontal = 5.dp),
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
    onConversationClick: (MessagingHomeRepository.ConversationSummary) -> Unit = {}
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White),
        contentPadding = PaddingValues(bottom = 84.dp)
    ) {
        if (isLoading && conversations.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator()
                }
            }
        } else if (conversations.isEmpty()) {
            item {
                Text(
                    text = status.ifBlank { "No conversations yet. Start a new chat." },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
                    color = ConversationSecondaryText,
                    fontSize = 14.sp
                )
            }
        }

        items(conversations, key = { it.conversationId }) { conversation ->
            val hasLastMessage = !conversation.lastMessageBody.isNullOrBlank()
            val isOutgoing = currentUserId != null &&
                conversation.lastMessageSenderId == currentUserId && hasLastMessage
            ConversationListItem(
                name = conversation.displayName,
                date = formatConversationDate(conversation.lastMessageAt),
                messagePreview = conversation.lastMessageBody?.takeIf { it.isNotBlank() } ?: "Say hello",
                avatar = conversation.displayName.trim().firstOrNull()?.uppercase() ?: "?",
                avatarBackground = Color(0xFFE8E0DA),
                unreadCount = conversation.unreadCount,
                isOnline = conversation.isOnline,
                avatarUrl = conversation.avatarUrl,
                messagePrefix = if (isOutgoing) "You:" else null,
                messageStatus = if (isOutgoing) conversation.lastMessageStatus else null,
                onClick = { onConversationClick(conversation) }
            )
        }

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
