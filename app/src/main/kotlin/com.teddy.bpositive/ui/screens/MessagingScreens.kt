package com.teddy.bpositive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.teddy.bpositive.data.UserSearchApi
import com.teddy.bpositive.data.MessagingHomeRepository
import com.teddy.bpositive.data.MessagingHomeRealtimeSubscription
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListHeader
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListFloatingActions
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListSearchBar
import com.teddy.bpositive.ui.screens.messaging.chatlist.ConversationList
import com.teddy.bpositive.ui.screens.messaging.chat.ChatHeader
import com.teddy.bpositive.ui.screens.messaging.chat.ChatWallpaper
import com.teddy.bpositive.ui.screens.messaging.chat.ChatMessageArea
import com.teddy.bpositive.ui.screens.messaging.chat.IncomingMessageBubble
import com.teddy.bpositive.ui.screens.messaging.chat.OutgoingMessageBubble

private val messageTimestampFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    .withZone(ZoneId.systemDefault())

private fun formatMessageTimestamp(rawTimestamp: String): String {
    val instant = runCatching { Instant.parse(rawTimestamp) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(rawTimestamp).toInstant() }.getOrNull()
        ?: return rawTimestamp
    return messageTimestampFormatter.format(instant)
}

@Composable
fun MessagingHomeScreen(
    context: android.content.Context,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    session: com.teddy.bpositive.data.SupabaseSessionManager.Session,
    onFindPeople: () -> Unit,
    refreshToken: Int = 0,
    onConversationClick: (MessagingHomeRepository.ConversationSummary) -> Unit = {}
) {
    var conversations by remember(session.userId) {
        val cached = MessagingHomeRepository.cachedConversations(context, session.userId).orEmpty()
        val visibleCache = if (com.teddy.bpositive.utils.hasValidatedInternet(context)) {
            cached
        } else {
            cached.map { it.copy(isOnline = false) }
        }
        mutableStateOf(visibleCache)
    }
    var isLoadingConversations by remember(session.userId) {
        mutableStateOf(MessagingHomeRepository.cachedConversations(context, session.userId) == null)
    }
    var conversationStatus by remember(session.userId) { mutableStateOf("") }

    fun refreshConversations() {
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) {
            val cached = MessagingHomeRepository.cachedConversations(context, session.userId)
            conversations = cached.orEmpty().map { it.copy(isOnline = false) }
            conversationStatus = if (cached.isNullOrEmpty()) {
                "Offline. No saved conversations are available on this device."
            } else {
                "Offline — showing saved conversations."
            }
            isLoadingConversations = false
            return
        }
        MessagingHomeRepository.loadConversations(context, session) { result ->
            if (result.success) {
                conversations = result.conversations
                MessagingHomeRepository.cacheConversations(context, session.userId, result.conversations)
                conversationStatus = result.message
            } else {
                conversationStatus = result.message
            }
            isLoadingConversations = false
        }
    }

    androidx.compose.runtime.LaunchedEffect(session.userId, refreshToken) {
        refreshConversations()
        while (true) {
            kotlinx.coroutines.delay(45_000L)
            refreshConversations()
        }
    }

    androidx.compose.runtime.DisposableEffect(session.userId, session.accessToken) {
        val subscription = MessagingHomeRealtimeSubscription(session) { refreshConversations() }
        subscription.start()
        onDispose { subscription.stop() }
    }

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
                conversations = conversations,
                isLoading = isLoadingConversations,
                status = conversationStatus,
                currentUserId = session.userId,
                onConversationClick = onConversationClick
            )

            ChatListFloatingActions(
                modifier = Modifier.fillMaxSize(),
                onNewChatClick = onFindPeople
            )
        }
    }
}


private fun formatPresenceText(presence: MessagingHomeRepository.Presence?): String {
    if (presence == null) return ""
    if (presence.isOnline) return "Online"
    val raw = presence.lastSeenAt ?: return ""
    val instant = runCatching { Instant.parse(raw) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrNull()
        ?: return ""
    val zone = ZoneId.systemDefault()
    val local = instant.atZone(zone)
    val now = java.time.ZonedDateTime.now(zone)
    val minutes = java.time.Duration.between(local, now).toMinutes().coerceAtLeast(0)
    return when {
        minutes < 1 -> "last seen just now"
        minutes < 60 -> "last seen ${minutes}m ago"
        local.toLocalDate() == now.toLocalDate() ->
            "last seen " + DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).format(local)
        else -> "last seen " + DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH).format(local)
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
    otherUserId: String,
    displayName: String,
    username: String,
    avatarUrl: String? = null,
    targetMessageId: String? = null,
    onBack: () -> Unit,
    onMessagesMarkedRead: () -> Unit = {}
) {
    var messageText by remember { mutableStateOf("") }
    var messages by remember(session.userId, conversationId) {
        mutableStateOf(
            com.teddy.bpositive.data.MessagingRepository
                .inMemoryCachedMessages(session.userId, conversationId).orEmpty()
        )
    }
    var isLoading by remember(session.userId, conversationId) {
        mutableStateOf(
            com.teddy.bpositive.data.MessagingRepository
                .inMemoryCachedMessages(session.userId, conversationId) == null
        )
    }
    var isSending by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var presenceStatus by remember { mutableStateOf("") }
    var isOtherTyping by remember { mutableStateOf(false) }
    var typingEventCounter by remember { mutableStateOf(0) }
    var realtimeSubscription by remember(conversationId) {
        mutableStateOf<com.teddy.bpositive.data.MessagingRealtimeSubscription?>(null)
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isScreenResumed by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        )
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val latestMessageIndex by androidx.compose.runtime.rememberUpdatedState(messages.lastIndex)
    var isRefreshingMessages by remember(session.userId, conversationId) { mutableStateOf(false) }
    var refreshRequestedWhileLoading by remember(session.userId, conversationId) { mutableStateOf(false) }
    var hasScrolledToTarget by remember(targetMessageId) { mutableStateOf(false) }
    var hasInitialScroll by remember(conversationId, targetMessageId) { mutableStateOf(false) }
    var shouldAutoScrollToBottom by remember(conversationId, targetMessageId) { mutableStateOf(false) }
    var composerFocused by remember(conversationId) { mutableStateOf(false) }
    var shouldScrollToLatestOnFocus by remember(conversationId) { mutableStateOf(false) }
    var messageViewportHeight by remember(conversationId) { mutableStateOf(0) }
    var keyboardResizeEvent by remember(conversationId) { mutableStateOf(0) }
    val latestIncomingMessageId = messages.lastOrNull { it.senderId != session.userId }?.id
    val currentOnMessagesMarkedRead by androidx.compose.runtime.rememberUpdatedState(onMessagesMarkedRead)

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
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun refreshMessages() {
        if (isRefreshingMessages) {
            refreshRequestedWhileLoading = true
            return
        }
        isRefreshingMessages = true
        com.teddy.bpositive.data.MessagingRepository.loadMessages(context, session, conversationId) { result ->
            if (result.success) {
                val preservedTarget = targetMessageId?.let { target ->
                    messages.firstOrNull { it.id == target || it.clientMessageId == target }
                }
                val updatedMessages = (result.messages + listOfNotNull(preservedTarget))
                    .distinctBy { it.clientMessageId ?: it.id }
                    .sortedWith(compareBy<com.teddy.bpositive.data.MessagingRepository.Message> { it.createdAt }.thenBy { it.id })
                if (updatedMessages != messages) {
                    val layoutInfo = listState.layoutInfo
                    val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                    val wasNearBottom = layoutInfo.totalItemsCount == 0 ||
                        lastVisibleIndex >= layoutInfo.totalItemsCount - 2
                    if (hasInitialScroll && wasNearBottom) shouldAutoScrollToBottom = true
                    messages = updatedMessages
                }
                com.teddy.bpositive.data.MessagingRepository.cacheMessages(
                    context, session.userId, conversationId, updatedMessages
                )
                status = result.message
            } else status = result.message
            isLoading = false
            isRefreshingMessages = false
            if (refreshRequestedWhileLoading) {
                refreshRequestedWhileLoading = false
                refreshMessages()
            }
        }
    }

    fun refreshPresence() {
        MessagingHomeRepository.loadPresence(session, otherUserId) { presence ->
            presenceStatus = formatPresenceText(presence)
        }
    }

    androidx.compose.runtime.LaunchedEffect(conversationId, targetMessageId) {
        com.teddy.bpositive.data.MessagingRepository.loadCachedMessagesAsync(
            context, session.userId, conversationId
        ) { cached ->
            if (messages.isEmpty() && cached != null) {
                messages = cached
                isLoading = false
            }
        }
        refreshMessages()
        if (!targetMessageId.isNullOrBlank()) {
            com.teddy.bpositive.data.MessagingRepository.loadMessageById(
                context, session, conversationId, targetMessageId
            ) { result ->
                if (result.success && result.messages.isNotEmpty()) {
                    messages = (messages + result.messages)
                        .distinctBy { it.clientMessageId ?: it.id }
                        .sortedWith(compareBy<com.teddy.bpositive.data.MessagingRepository.Message> { it.createdAt }.thenBy { it.id })
                }
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(otherUserId, isScreenResumed) {
        if (!isScreenResumed) return@LaunchedEffect
        refreshPresence()
        while (true) {
            kotlinx.coroutines.delay(20_000L)
            refreshPresence()
        }
    }

    androidx.compose.runtime.LaunchedEffect(
        latestIncomingMessageId, messages.isNotEmpty(), isScreenResumed, conversationId, session.userId
    ) {
        if (messages.isEmpty()) return@LaunchedEffect
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) return@LaunchedEffect
        if (isScreenResumed) {
            com.teddy.bpositive.data.MessagingRepository.markConversationMessagesRead(
                session = session,
                conversationId = conversationId
            ) { result ->
                if (!result.success) status = result.message
                else if (result.affectedRows > 0) currentOnMessagesMarkedRead()
            }
        } else {
            val incomingMessageIds = messages
                .filter { it.senderId != session.userId }
                .map { it.id }
            if (incomingMessageIds.isNotEmpty()) {
                com.teddy.bpositive.data.MessagingRepository.markMessagesDelivered(
                    session, conversationId, incomingMessageIds
                ) { result ->
                    if (!result.success) status = result.message
                }
            }
        }
    }

    androidx.compose.runtime.DisposableEffect(conversationId, session.accessToken, otherUserId) {
        val subscription = com.teddy.bpositive.data.MessagingRealtimeSubscription(
            session = session,
            conversationId = conversationId,
            otherUserId = otherUserId,
            onMessagesChanged = { refreshMessages() },
            onPresenceChanged = { refreshPresence() },
            onTypingChanged = { senderId, typing ->
                if (senderId == otherUserId) {
                    isOtherTyping = typing
                    typingEventCounter++
                }
            }
        )
        realtimeSubscription = subscription
        subscription.start()
        onDispose {
            subscription.sendTyping(false)
            subscription.stop()
            realtimeSubscription = null
        }
    }

    androidx.compose.runtime.LaunchedEffect(messageText, isScreenResumed, realtimeSubscription) {
        val subscription = realtimeSubscription ?: return@LaunchedEffect
        if (messageText.isNotBlank() && isScreenResumed) {
            subscription.sendTyping(true)
            kotlinx.coroutines.delay(1_500L)
            subscription.sendTyping(false)
        } else {
            subscription.sendTyping(false)
        }
    }

    androidx.compose.runtime.LaunchedEffect(typingEventCounter) {
        if (isOtherTyping) {
            kotlinx.coroutines.delay(3_500L)
            isOtherTyping = false
        }
    }

    // Wait for the chat viewport to actually shrink from the keyboard animation.
    // Only follow the latest message when the user was already at the bottom.
    androidx.compose.runtime.LaunchedEffect(keyboardResizeEvent) {
        if (keyboardResizeEvent > 0 && latestMessageIndex >= 0) {
            androidx.compose.runtime.withFrameNanos { }
            listState.animateScrollToItem(latestMessageIndex)
        }
    }

    androidx.compose.runtime.LaunchedEffect(
        messages.size, targetMessageId, shouldAutoScrollToBottom
    ) {
        if (messages.isEmpty()) return@LaunchedEffect
        val targetIndex = if (!targetMessageId.isNullOrBlank() && !hasScrolledToTarget) {
            messages.indexOfFirst {
                it.id == targetMessageId || it.clientMessageId == targetMessageId
            }
        } else -1
        when {
            targetIndex >= 0 -> {
                listState.scrollToItem(targetIndex)
                hasScrolledToTarget = true
                hasInitialScroll = true
                shouldAutoScrollToBottom = false
            }
            !hasInitialScroll -> {
                listState.scrollToItem(messages.lastIndex)
                hasInitialScroll = true
                shouldAutoScrollToBottom = false
            }
            shouldAutoScrollToBottom -> {
                listState.animateScrollToItem(messages.lastIndex)
                shouldAutoScrollToBottom = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding).imePadding(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            ChatHeader(
                displayName = displayName,
                avatarUrl = avatarUrl,
                statusText = if (isOtherTyping) "Typing…" else presenceStatus,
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
                    modifier = Modifier.weight(1f).fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .onSizeChanged { size ->
                            val previousHeight = messageViewportHeight
                            messageViewportHeight = size.height
                            if (previousHeight > size.height && composerFocused && shouldScrollToLatestOnFocus) {
                                shouldScrollToLatestOnFocus = false
                                keyboardResizeEvent++
                            }
                        },
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    itemsIndexed(
                        items = messages,
                        key = { _, message -> message.id },
                        contentType = { _, message ->
                            if (message.senderId == session.userId) "outgoing-message" else "incoming-message"
                        }
                    ) { index, message ->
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
                                        deliveryStatus = if (mine) message.deliveryStatus else null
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
                modifier = Modifier.weight(1f).onFocusChanged { focusState ->
                    if (focusState.isFocused && !composerFocused) {
                        val layoutInfo = listState.layoutInfo
                        val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                        shouldScrollToLatestOnFocus =
                            layoutInfo.totalItemsCount == 0 || lastVisibleIndex == layoutInfo.totalItemsCount - 1
                    }
                    composerFocused = focusState.isFocused
                },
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
                        val conversationSeed = MessagingHomeRepository.ConversationSummary(
                            conversationId = conversationId,
                            otherUserId = otherUserId,
                            displayName = displayName,
                            username = username,
                            avatarUrl = avatarUrl,
                            lastMessageBody = null,
                            lastMessageSenderId = null,
                            lastMessageAt = null,
                            unreadCount = 0,
                            isOnline = false,
                            lastSeenAt = null
                        )
                        com.teddy.bpositive.data.MessagingRepository.sendMessage(
                            context, session, conversationId, body, conversationSeed,
                            onOptimistic = { optimisticMessage ->
                                messages = (messages + optimisticMessage)
                                    .distinctBy { it.clientMessageId ?: it.id }
                                    .sortedWith(compareBy<com.teddy.bpositive.data.MessagingRepository.Message> { it.createdAt }.thenBy { it.id })
                                shouldAutoScrollToBottom = true
                                com.teddy.bpositive.data.MessagingRepository.cacheMessages(
                                    context, session.userId, conversationId, messages
                                )
                            }
                        ) { result ->
                            val wasSending = isSending
                            isSending = false
                            if (result.success) {
                                if (wasSending) messageText = ""
                                status = if (result.pending) "" else result.message
                                if (!result.pending) refreshMessages()
                            } else {
                                val optimisticId = result.messageId
                                if (!optimisticId.isNullOrBlank()) {
                                    messages = messages.filterNot { it.id == optimisticId }
                                    com.teddy.bpositive.data.MessagingRepository.cacheMessages(
                                        context, session.userId, conversationId, messages
                                    )
                                }
                                status = result.message
                            }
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
