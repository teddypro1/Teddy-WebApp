package com.teddy.bpositive.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.teddy.bpositive.data.UserSearchApi
import com.teddy.bpositive.data.MessagingHomeRepository
import com.teddy.bpositive.data.MessagingHomeRealtimeSubscription
import com.teddy.bpositive.messaging.domain.ConversationSearch
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListHeader
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListFloatingActions
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListSearchBar
import com.teddy.bpositive.ui.screens.messaging.chatlist.ConversationList
import com.teddy.bpositive.ui.screens.messaging.chat.ChatHeader
import com.teddy.bpositive.ui.screens.messaging.chat.ChatDateSeparator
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

private fun parseMessageLocalDate(rawTimestamp: String): LocalDate? {
    val instant = runCatching { Instant.parse(rawTimestamp) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(rawTimestamp).toInstant() }.getOrNull()
        ?: return null
    return instant.atZone(ZoneId.systemDefault()).toLocalDate()
}

private fun formatMessageDateSeparator(rawTimestamp: String): String {
    val date = parseMessageLocalDate(rawTimestamp) ?: return rawTimestamp
    val today = LocalDate.now(ZoneId.systemDefault())
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH).format(date)
    }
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
    val initialConversationCache = MessagingHomeRepository.inMemoryCachedConversations(session.userId)
    var conversations by remember(session.userId) {
        mutableStateOf(initialConversationCache.orEmpty().let { cached ->
            if (com.teddy.bpositive.utils.hasValidatedInternet(context)) cached
            else cached.map { it.copy(isOnline = false) }
        })
    }
    var isLoadingConversations by remember(session.userId) { mutableStateOf(initialConversationCache == null) }
    var conversationStatus by remember(session.userId) { mutableStateOf("") }
    var conversationSearchQuery by remember(session.userId) { mutableStateOf("") }
    var isSearchScreenOpen by remember(session.userId) { mutableStateOf(false) }
    var selectedSearchFilter by remember(session.userId) { mutableStateOf("All") }

    fun refreshConversations() {
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) {
            val cached = MessagingHomeRepository.inMemoryCachedConversations(session.userId)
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
                conversationStatus = result.message
            } else {
                conversationStatus = result.message
            }
            isLoadingConversations = false
        }
    }

    androidx.compose.runtime.LaunchedEffect(session.userId) {
        MessagingHomeRepository.loadCachedConversationsAsync(context, session.userId) { cached ->
            if (conversations.isEmpty() && cached != null) {
                conversations = if (com.teddy.bpositive.utils.hasValidatedInternet(context)) cached
                    else cached.map { it.copy(isOnline = false) }
            }
            if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) {
                conversationStatus = if (cached.isNullOrEmpty()) "Offline. No saved conversations are available on this device."
                    else "Offline — showing saved conversations."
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

    androidx.activity.compose.BackHandler(enabled = isSearchScreenOpen) {
        isSearchScreenOpen = false
    }

    if (isSearchScreenOpen) {
        MessagingConversationSearchScreen(
            contentPadding = contentPadding,
            query = conversationSearchQuery,
            onQueryChange = { conversationSearchQuery = it },
            conversations = conversations,
            isLoading = isLoadingConversations,
            currentUserId = session.userId,
            selectedFilter = selectedSearchFilter,
            onFilterChange = { selectedSearchFilter = it },
            onBack = { isSearchScreenOpen = false },
            onConversationClick = onConversationClick
        )
    } else {
        Column(
            modifier = Modifier.fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.White)
                .padding(contentPadding)
        ) {
            ChatListHeader()
            ChatListSearchBar(
                onClick = {
                    conversationSearchQuery = ""
                    selectedSearchFilter = "All"
                    isSearchScreenOpen = true
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
}


@Composable
private fun MessagingConversationSearchScreen(
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    query: String,
    onQueryChange: (String) -> Unit,
    conversations: List<MessagingHomeRepository.ConversationSummary>,
    isLoading: Boolean,
    currentUserId: String?,
    selectedFilter: String,
    onFilterChange: (String) -> Unit,
    onBack: () -> Unit,
    onConversationClick: (MessagingHomeRepository.ConversationSummary) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    androidx.compose.runtime.LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val matchingConversations = remember(conversations, query, selectedFilter) {
        conversations.filter { conversation ->
            val matchesText = ConversationSearch.matches(
                query = query,
                displayName = conversation.displayName,
                username = conversation.username,
                lastMessageBody = conversation.lastMessageBody
            )
            val matchesFilter = when (selectedFilter) {
                "Unread" -> conversation.unreadCount > 0
                "Photos", "Videos", "Links", "GIFs" -> false
                else -> true
            }
            matchesText && matchesFilter
        }
    }
    val hasSearch = query.isNotBlank() || selectedFilter != "All"

    Column(
        modifier = Modifier.fillMaxSize().background(Color.White).padding(contentPadding)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                .height(64.dp)
                .background(Color(0xFFF5F4F2), RoundedCornerShape(36.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "‹",
                modifier = Modifier.clickable {
                    keyboardController?.hide()
                    onBack()
                }.padding(start = 18.dp, end = 14.dp),
                color = Color(0xFF111111),
                fontSize = 36.sp,
                lineHeight = 40.sp
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f).focusRequester(focusRequester).padding(end = 18.dp),
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Color(0xFF202124), fontSize = 17.sp
                ),
                cursorBrush = SolidColor(Color(0xFF62686D)),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Ask Meta AI or Search",
                                color = Color(0xFF62686D),
                                fontSize = 17.sp,
                                maxLines = 1
                            )
                        }
                        innerTextField()
                    }
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(top = 24.dp, bottom = 8.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val filters = listOf(
                Triple("Unread", "▤", "Unread"),
                Triple("Photos", "▧", "Photos"),
                Triple("Videos", "▣", "Videos"),
                Triple("Links", "↗", "Links"),
                Triple("GIFs", "GIF", "GIFs")
            )
            filters.forEach { (key, glyph, label) ->
                val selected = selectedFilter == key
                Surface(
                    modifier = Modifier.clickable { onFilterChange(if (selected) "All" else key) },
                    shape = CircleShape,
                    color = if (selected) Color(0xFFDDE8E3) else Color(0xFFEEF1F2)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = glyph,
                            color = Color(0xFF59636A),
                            fontSize = if (glyph == "GIF") 10.sp else 17.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(text = label, color = Color(0xFF59636A), fontSize = 15.sp, maxLines = 1)
                    }
                }
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoading && conversations.isEmpty() -> CircularProgressIndicator()
                hasSearch && matchingConversations.isEmpty() -> Text(
                    text = "No results found",
                    color = Color(0xFF62686D),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Normal
                )
                matchingConversations.isNotEmpty() && hasSearch -> ConversationList(
                    modifier = Modifier.fillMaxSize(),
                    conversations = matchingConversations,
                    isLoading = false,
                    status = "",
                    currentUserId = currentUserId,
                    onConversationClick = {
                        keyboardController?.hide()
                        onConversationClick(it)
                    }
                )
            }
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
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val density = LocalDensity.current
    val bottomAnchorThresholdPx = with(density) { 60.dp.toPx() }
    // With reverseLayout, item 0 is the newest message and stays at the bottom.
    // Bottom detection therefore follows the list's start position, not its end.
    val isAtBottom by remember(listState, bottomAnchorThresholdPx) {
        androidx.compose.runtime.derivedStateOf {
            listState.layoutInfo.totalItemsCount == 0 ||
                (listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset <= bottomAnchorThresholdPx)
        }
    }
    var isRefreshingMessages by remember(session.userId, conversationId) { mutableStateOf(false) }
    var refreshRequestedWhileLoading by remember(session.userId, conversationId) { mutableStateOf(false) }
    var hasScrolledToTarget by remember(targetMessageId) { mutableStateOf(false) }
    var hasInitialScroll by remember(conversationId, targetMessageId) { mutableStateOf(false) }
    var shouldAutoScrollToBottom by remember(conversationId, targetMessageId) { mutableStateOf(false) }
    val latestIncomingMessageId = messages.lastOrNull { it.senderId != session.userId }?.id
    val currentOnMessagesMarkedRead by androidx.compose.runtime.rememberUpdatedState(onMessagesMarkedRead)

    androidx.compose.runtime.DisposableEffect(conversationId) {
        com.teddy.bpositive.data.MessagingNotificationState.setActiveConversation(conversationId)
        onDispose { com.teddy.bpositive.data.MessagingNotificationState.clearActiveConversation(conversationId) }
    }

    androidx.compose.runtime.DisposableEffect(session.userId, conversationId) {
        val stopObserving = com.teddy.bpositive.data.MessagingRepository.observeMessages(
            session.userId, conversationId
        ) { updatedMessages -> messages = updatedMessages }
        onDispose { stopObserving() }
    }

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
                    val wasNearBottom = layoutInfo.totalItemsCount == 0 ||
                        listState.firstVisibleItemIndex <= 1
                    if (hasInitialScroll && wasNearBottom) {
                        shouldAutoScrollToBottom = true
                    }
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
            onReceiptsChanged = { messageIds ->
                com.teddy.bpositive.data.MessagingRepository.refreshMessageReceipts(
                    context = context,
                    session = session,
                    conversationId = conversationId,
                    messageIds = messageIds
                ) { refreshed ->
                    if (!refreshed) refreshMessages()
                }
            },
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
        }    }
    androidx.compose.runtime.LaunchedEffect(
        messages.size, targetMessageId, shouldAutoScrollToBottom
    ) {
        if (messages.isEmpty()) return@LaunchedEffect
        val targetIndex = if (!targetMessageId.isNullOrBlank() && !hasScrolledToTarget) {
            val chronologicalTargetIndex = messages.indexOfFirst {
                it.id == targetMessageId || it.clientMessageId == targetMessageId
            }
            if (chronologicalTargetIndex >= 0) {
                messages.lastIndex - chronologicalTargetIndex
            } else {
                -1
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
                listState.scrollToItem(0)
                hasInitialScroll = true
                shouldAutoScrollToBottom = false
            }
            shouldAutoScrollToBottom -> {
                listState.animateScrollToItem(0)
                shouldAutoScrollToBottom = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(Color.White)
            .padding(contentPadding)
            .imePadding(),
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
                        color = Color(0xFF667781),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        state = listState,
                        reverseLayout = true,
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        itemsIndexed(
                            items = messages.asReversed(),
                            key = { _, message -> message.id },
                            contentType = { _, message ->
                                if (message.senderId == session.userId) "outgoing-message" else "incoming-message"
                            }
                        ) { index, message ->
                            val mine = message.senderId == session.userId
                            val chronologicalIndex = messages.lastIndex - index
                            val showTail = chronologicalIndex == 0 ||
                                messages[chronologicalIndex - 1].senderId != message.senderId
                            val groupTopSpacing = if (showTail) 8.dp else 3.dp
                            val olderMessage = messages.getOrNull(chronologicalIndex - 1)
                            val currentMessageDate = parseMessageLocalDate(message.createdAt)
                            val olderMessageDate = olderMessage?.let {
                                parseMessageLocalDate(it.createdAt)
                            }
                            val showDateSeparator = olderMessage == null ||
                                currentMessageDate != olderMessageDate

                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (showDateSeparator) {
                                    ChatDateSeparator(
                                        date = formatMessageDateSeparator(message.createdAt)
                                    )
                                }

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
                                                deliveryStatus = message.deliveryStatus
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

                    // Subtle 4dp scrollbar from the supplied prototype.
                    Canvas(
                        modifier = Modifier.align(Alignment.CenterEnd)
                            .fillMaxHeight().width(4.dp).padding(end = 1.dp)
                    ) {
                        val layoutInfo = listState.layoutInfo
                        val totalItems = layoutInfo.totalItemsCount
                        val visibleItems = layoutInfo.visibleItemsInfo
                        if (totalItems > visibleItems.size && visibleItems.isNotEmpty()) {
                            val thumbWidth = 3.dp.toPx()
                            val thumbHeight = (size.height * visibleItems.size / totalItems.toFloat())
                                .coerceAtLeast(20.dp.toPx())
                                .coerceAtMost(size.height)
                            val maxTop = (size.height - thumbHeight).coerceAtLeast(0f)
                            val maxFirstIndex = (totalItems - visibleItems.size).coerceAtLeast(1)
                            val scrollFraction = (1f - visibleItems.first().index.toFloat() /
                                maxFirstIndex).coerceIn(0f, 1f)
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.30f),
                                topLeft = Offset((size.width - thumbWidth) / 2f, maxTop * scrollFraction),
                                size = Size(thumbWidth, thumbHeight),
                                cornerRadius = CornerRadius(thumbWidth / 2f)
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isAtBottom,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(36.dp).clickable {
                                coroutineScope.launch {
                                    listState.animateScrollToItem(0)
                                }
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.96f),
                            shadowElevation = 3.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                0.7.dp, Color.Black.copy(alpha = 0.06f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                MessagingComposerGlyph(kind = ComposerGlyph.DoubleChevron,
                                    tint = Color(0xFF54656F), modifier = Modifier.size(19.dp))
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

        MessagingComposeBar(
            text = messageText,
            isSending = isSending,
            onTextChange = { if (it.length <= 10000) messageText = it },
            onInsertEmoji = { messageText = (messageText + "😊").take(10000) },
            onAttachmentClick = { status = "File attachments are not available yet." },
            onCameraClick = { status = "Camera sharing is not available yet." },
            onVoiceClick = { status = "Voice messages are not available yet." },
            onSend = {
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
            }
        )
    }
}


private enum class ComposerGlyph {
    Emoji, Attachment, Camera, Send, Microphone, DoubleChevron
}

@Composable
private fun MessagingComposeBar(
    text: String,
    isSending: Boolean,
    onTextChange: (String) -> Unit,
    onInsertEmoji: () -> Unit,
    onAttachmentClick: () -> Unit,
    onCameraClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onSend: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(Color.White)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE5E7EB))
        ) {
            Row(
                modifier = Modifier.heightIn(min = 49.dp, max = 116.dp)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ComposerIconButton(
                    kind = ComposerGlyph.Emoji,
                    contentDescription = "Insert emoji",
                    onClick = onInsertEmoji
                )
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier.weight(1f).heightIn(min = 28.dp, max = 88.dp)
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    enabled = !isSending,
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = Color(0xFF111B21),
                        fontSize = 15.sp,
                        lineHeight = 20.sp
                    ),
                    cursorBrush = SolidColor(Color(0xFF1DAB61)),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (text.isEmpty()) {
                                Text(
                                    "Message",
                                    color = Color(0xFF667781),
                                    fontSize = 15.sp
                                )
                            }
                            innerTextField()
                        }
                    }
                )
                ComposerIconButton(
                    kind = ComposerGlyph.Attachment,
                    contentDescription = "Attach file",
                    onClick = onAttachmentClick
                )
                ComposerIconButton(
                    kind = ComposerGlyph.Camera,
                    contentDescription = "Open camera",
                    onClick = onCameraClick
                )
            }
        }

        Surface(
            modifier = Modifier.size(47.dp).clickable(enabled = !isSending) {
                if (text.isBlank()) onVoiceClick() else onSend()
            },
            shape = CircleShape,
            color = Color(0xFF333333),
            shadowElevation = 2.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(19.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    MessagingComposerGlyph(
                        kind = if (text.isBlank()) ComposerGlyph.Microphone else ComposerGlyph.Send,
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerIconButton(
    kind: ComposerGlyph,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier.size(30.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MessagingComposerGlyph(
            kind = kind,
            tint = Color(0xFF54656F),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun MessagingComposerGlyph(
    kind: ComposerGlyph,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 1.8.dp.toPx()
        val cx = size.width / 2f
        val cy = size.height / 2f
        when (kind) {
            ComposerGlyph.Emoji -> {
                drawCircle(tint, radius = size.minDimension * 0.43f,
                    center = Offset(cx, cy), style = Stroke(strokeWidth))
                drawCircle(tint, radius = strokeWidth * 0.65f,
                    center = Offset(cx - size.width * 0.15f, cy - size.height * 0.10f))
                drawCircle(tint, radius = strokeWidth * 0.65f,
                    center = Offset(cx + size.width * 0.15f, cy - size.height * 0.10f))
                val smile = Path().apply {
                    moveTo(cx - size.width * 0.20f, cy + size.height * 0.10f)
                    quadraticTo(cx, cy + size.height * 0.34f,
                        cx + size.width * 0.20f, cy + size.height * 0.10f)
                }
                drawPath(smile, tint, style = Stroke(strokeWidth))
            }
            ComposerGlyph.Attachment -> {
                val path = Path().apply {
                    moveTo(size.width * 0.72f, size.height * 0.30f)
                    lineTo(size.width * 0.40f, size.height * 0.70f)
                    cubicTo(size.width * 0.22f, size.height * 0.90f,
                        size.width * 0.02f, size.height * 0.66f,
                        size.width * 0.20f, size.height * 0.46f)
                    lineTo(size.width * 0.52f, size.height * 0.12f)
                    cubicTo(size.width * 0.72f, -size.height * 0.05f,
                        size.width * 0.98f, size.height * 0.20f,
                        size.width * 0.78f, size.height * 0.40f)
                    lineTo(size.width * 0.43f, size.height * 0.77f)
                    cubicTo(size.width * 0.32f, size.height * 0.88f,
                        size.width * 0.18f, size.height * 0.72f,
                        size.width * 0.30f, size.height * 0.60f)
                    lineTo(size.width * 0.62f, size.height * 0.27f)
                }
                drawPath(path, tint, style = Stroke(strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            ComposerGlyph.Camera -> {
                drawRoundRect(
                    tint,
                    topLeft = Offset(size.width * 0.08f, size.height * 0.28f),
                    size = Size(size.width * 0.84f, size.height * 0.58f),
                    cornerRadius = CornerRadius(size.width * 0.10f),
                    style = Stroke(strokeWidth)
                )
                drawRoundRect(
                    tint,
                    topLeft = Offset(size.width * 0.31f, size.height * 0.14f),
                    size = Size(size.width * 0.30f, size.height * 0.16f),
                    cornerRadius = CornerRadius(size.width * 0.04f),
                    style = Stroke(strokeWidth)
                )
                drawCircle(tint, radius = size.width * 0.15f,
                    center = Offset(cx, size.height * 0.57f), style = Stroke(strokeWidth))
            }
            ComposerGlyph.Send -> {
                val path = Path().apply {
                    moveTo(size.width * 0.10f, size.height * 0.12f)
                    lineTo(size.width * 0.91f, size.height * 0.50f)
                    lineTo(size.width * 0.10f, size.height * 0.88f)
                    lineTo(size.width * 0.27f, size.height * 0.55f)
                    lineTo(size.width * 0.63f, size.height * 0.50f)
                    lineTo(size.width * 0.27f, size.height * 0.45f)
                    close()
                }
                drawPath(path, tint)
            }
            ComposerGlyph.Microphone -> {
                drawRoundRect(
                    tint,
                    topLeft = Offset(size.width * 0.36f, size.height * 0.08f),
                    size = Size(size.width * 0.28f, size.height * 0.54f),
                    cornerRadius = CornerRadius(size.width * 0.14f)
                )
                val arc = Path().apply {
                    moveTo(size.width * 0.20f, size.height * 0.48f)
                    cubicTo(size.width * 0.20f, size.height * 0.95f,
                        size.width * 0.80f, size.height * 0.95f,
                        size.width * 0.80f, size.height * 0.48f)
                }
                drawPath(arc, tint, style = Stroke(strokeWidth,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round))
                drawLine(tint, Offset(cx, size.height * 0.86f),
                    Offset(cx, size.height * 0.98f), strokeWidth)
                drawLine(tint, Offset(size.width * 0.36f, size.height * 0.98f),
                    Offset(size.width * 0.64f, size.height * 0.98f), strokeWidth)
            }
            ComposerGlyph.DoubleChevron -> {
                val path = Path().apply {
                    moveTo(size.width * 0.20f, size.height * 0.28f)
                    lineTo(cx, size.height * 0.56f)
                    lineTo(size.width * 0.80f, size.height * 0.28f)
                    moveTo(size.width * 0.20f, size.height * 0.53f)
                    lineTo(cx, size.height * 0.81f)
                    lineTo(size.width * 0.80f, size.height * 0.53f)
                }
                drawPath(path, tint, style = Stroke(strokeWidth,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}

