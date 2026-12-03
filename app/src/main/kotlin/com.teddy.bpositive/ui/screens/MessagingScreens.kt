package com.teddy.bpositive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.teddy.bpositive.data.UserSearchApi
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListHeader
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListFloatingActions
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListSearchBar
import com.teddy.bpositive.ui.screens.messaging.chatlist.ConversationList
import com.teddy.bpositive.ui.screens.messaging.chat.ChatHeader
import com.teddy.bpositive.ui.screens.messaging.chat.ChatWallpaper
import com.teddy.bpositive.ui.screens.messaging.chat.ChatMessageArea
import com.teddy.bpositive.ui.screens.messaging.chat.IncomingMessageBubble
import com.teddy.bpositive.ui.screens.messaging.chat.OutgoingMessageBubble

private fun formatMessageTimestamp(rawTimestamp: String): String {
    val instant = runCatching { Instant.parse(rawTimestamp) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(rawTimestamp).toInstant() }.getOrNull()
        ?: return rawTimestamp
    return DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
        .withZone(ZoneId.systemDefault())
        .format(instant)
}

@Composable
fun MessagingHomeScreen(
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    onFindPeople: () -> Unit,
    onConversationClick: (String) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.White)
            .padding(contentPadding)
    ) {
        ChatListHeader()
        ChatListSearchBar()
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            ConversationList(
                modifier = Modifier.fillMaxSize(),
                onConversationClick = onConversationClick
            )

            ChatListFloatingActions(
                modifier = Modifier.fillMaxSize(),
                onNewChatClick = onFindPeople
            )
        }
    }
}

@Composable
fun MessagingUserSearchScreen(
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    profiles: List<UserSearchApi.PublicProfile>,
    isSearching: Boolean,
    status: String,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onStartChat: (UserSearchApi.PublicProfile) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedProfile by remember { mutableStateOf<UserSearchApi.PublicProfile?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Find people", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '.' || ch == '@' }.take(31) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            label = { Text("Username") },
            placeholder = { Text("Search by username") },
            leadingIcon = { Text("@", fontSize = 20.sp) }
        )
        Button(
            onClick = { onSearch(query) },
            enabled = !isSearching && query.trim().removePrefix("@").length >= 2,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) { Text(if (isSearching) "Searching..." else "Search users") }

        if (isSearching) {
            Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        if (status.isNotBlank()) {
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(profiles, key = { it.id }) { profile ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    onClick = { selectedProfile = profile }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(46.dp).background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(profile.fullName.take(1).uppercase(), fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(profile.fullName, fontWeight = FontWeight.SemiBold)
                            Text("@${profile.username}", color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall)
                            if (profile.bio.isNotBlank()) {
                                Text(profile.bio, maxLines = 2,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    selectedProfile?.let { profile ->
        AlertDialog(
            onDismissRequest = { selectedProfile = null },
            title = { Text(profile.fullName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("@${profile.username}", color = MaterialTheme.colorScheme.primary)
                    Text(profile.bio.ifBlank { "No bio added." })
                }
            },
            confirmButton = {
                Button(onClick = {
                    selectedProfile = null
                    onStartChat(profile)
                }) { Text("Start chat") }
            },
            dismissButton = {
                TextButton(onClick = { selectedProfile = null }) { Text("Close") }
            }
        )
    }
}

@Composable
fun MessagingChatScreen(
    context: android.content.Context,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    session: com.teddy.bpositive.data.SupabaseSessionManager.Session,
    conversationId: String,
    displayName: String,
    username: String,
    avatarUrl: String? = null,
    onBack: () -> Unit
) {
    var messageText by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf<List<com.teddy.bpositive.data.MessagingRepository.Message>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSending by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val lifecycleOwner = context as? androidx.lifecycle.LifecycleOwner
    var isScreenResumed by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner?.lifecycle?.currentState
                ?.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) == true
        )
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> isScreenResumed = true
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE,
                androidx.lifecycle.Lifecycle.Event.ON_STOP,
                androidx.lifecycle.Lifecycle.Event.ON_DESTROY -> isScreenResumed = false
                else -> Unit
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    fun refreshMessages() {
        com.teddy.bpositive.data.MessagingRepository.loadMessages(session, conversationId) { result ->
            if (result.success) {
                messages = result.messages
                status = result.message
            } else status = result.message
            isLoading = false
        }
    }

    androidx.compose.runtime.LaunchedEffect(conversationId) {
        isLoading = true
        refreshMessages()
    }

    androidx.compose.runtime.LaunchedEffect(messages, isScreenResumed, conversationId, session.userId) {
        val incomingMessageIds = messages
            .filter { it.senderId != session.userId }
            .map { it.id }
        if (incomingMessageIds.isNotEmpty()) {
            val onReceiptUpdated: (com.teddy.bpositive.data.MessagingRepository.Result) -> Unit = { result ->
                if (!result.success) status = result.message
            }
            if (isScreenResumed) {
                com.teddy.bpositive.data.MessagingRepository.markMessagesRead(
                    session, conversationId, incomingMessageIds, onReceiptUpdated
                )
            } else {
                com.teddy.bpositive.data.MessagingRepository.markMessagesDelivered(
                    session, conversationId, incomingMessageIds, onReceiptUpdated
                )
            }
        }
    }

    androidx.compose.runtime.DisposableEffect(conversationId, session.accessToken) {
        val subscription = com.teddy.bpositive.data.MessagingRealtimeSubscription(
            session = session,
            conversationId = conversationId,
            onMessagesChanged = { refreshMessages() }
        )
        subscription.start()
        onDispose { subscription.stop() }
    }

    androidx.compose.runtime.LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            ChatHeader(
                displayName = displayName,
                avatarUrl = avatarUrl,
                onBack = onBack
            )

            if (isLoading && messages.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (messages.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (status.isNotBlank()) status else "No messages yet. Say hello!",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                        val mine = message.senderId == session.userId
                        val showTail = index == 0 ||
                            messages[index - 1].senderId != message.senderId
                        val groupTopSpacing = if (showTail) 8.dp else 3.dp

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = groupTopSpacing),
                            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                        ) {
                            if (mine) {
                                // The tail occupies 8dp on the right. Keep following
                                // bubbles aligned with the first bubble's body edge.
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (showTail) Modifier else Modifier.padding(end = 8.dp)),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutgoingMessageBubble(
                                        message = message.body,
                                        timestamp = formatMessageTimestamp(message.createdAt),
                                        showTail = showTail,
                                        showStatusTicks = mine && message.deliveredCount > 0,
                                        statusTickColor = if (
                                            message.recipientCount > 0 &&
                                            message.readCount >= message.recipientCount
                                        ) Color(0xFF53BDEB) else Color(0xFF8696A0)
                                    )
                                }
                            } else {
                                IncomingMessageBubble(
                                    message = message.body,
                                    timestamp = formatMessageTimestamp(message.createdAt),
                                    showTail = showTail,
                                    modifier = if (showTail) Modifier
                                        else Modifier.offset(x = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (status.isNotBlank() && messages.isNotEmpty() && status != "No messages yet. Send the first message.") {
                Text(status, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = messageText,
                onValueChange = { if (it.length <= 10000) messageText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Write a message") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                enabled = !isSending
            )
            Button(
                onClick = {
                    val body = messageText.trim()
                    if (body.isNotEmpty() && !isSending) {
                        isSending = true
                        status = ""
                        com.teddy.bpositive.data.MessagingRepository.sendMessage(
                            session, conversationId, body
                        ) { result ->
                            isSending = false
                            if (result.success) {
                                messageText = ""
                                refreshMessages()
                            } else status = result.message
                        }
                    }
                },
                enabled = messageText.isNotBlank() && !isSending,
                shape = CircleShape,
                modifier = Modifier.size(52.dp)
            ) {
                if (isSending) CircularProgressIndicator(
                    modifier = Modifier.size(20.dp), strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                ) else Text("➤", fontSize = 20.sp)
            }
        }
    }
}


/**
 * Temporary in-app route for opening the sample Chat List rows.
 * It intentionally shows the first Chat Screen component only; message
 * wallpaper, encryption notice, message area and composer will be added later.
 */
@Composable
fun MessagingChatPreviewScreen(
    displayName: String,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.White)
            .padding(contentPadding)
    ) {
        ChatHeader(
            displayName = displayName,
            onBack = onBack
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            ChatWallpaper(modifier = Modifier.fillMaxSize())

            ChatMessageArea(modifier = Modifier.fillMaxSize())
        }
    }
}
