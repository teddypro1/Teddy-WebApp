package com.teddy.bpositive.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import coil.compose.AsyncImage
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import com.teddy.bpositive.ui.components.VerifiedName
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.teddy.bpositive.R
import com.teddy.bpositive.data.UserSearchApi
import com.teddy.bpositive.data.MessagingHomeRepository
import com.teddy.bpositive.messaging.domain.ConversationSearch
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListHeader
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListFloatingActions
import com.teddy.bpositive.ui.screens.messaging.chatlist.ChatListSearchBar
import com.teddy.bpositive.ui.screens.messaging.chatlist.ConversationList
import com.teddy.bpositive.ui.screens.messaging.chat.ChatHeader
import com.teddy.bpositive.ui.screens.messaging.chat.ChatHeaderBackButton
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

private sealed interface ChatTimelineEntry {
    val createdAt: String

    data class MessageEntry(
        val message: com.teddy.bpositive.data.MessagingRepository.Message,
        val chronologicalIndex: Int
    ) : ChatTimelineEntry {
        override val createdAt: String get() = message.createdAt
    }

    data class CallEntry(
        val record: com.teddy.bpositive.ui.screens.messaging.chat.AudioCallHistoryRecord
    ) : ChatTimelineEntry {
        override val createdAt: String get() = record.createdAt
    }
}

private fun timelineEpochMillis(value: String): Long =
    runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrDefault(0L)

@Composable
fun MessagingHomeScreen(
    context: android.content.Context,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    session: com.teddy.bpositive.data.SupabaseSessionManager.Session,
    onFindPeople: () -> Unit,
    refreshToken: Int = 0,
    onSearchScreenVisibilityChange: (Boolean) -> Unit = {},
    onConversationClick: (MessagingHomeRepository.ConversationSummary) -> Unit = {},
    onUnreadCountChange: (Int) -> Unit = {},
    onSuggestedAdminClick: (com.teddy.bpositive.data.UserSearchApi.PublicProfile) -> Unit = {},
    verifiedAdminUserId: String? = null
) {
    // The repository owns the only live conversation-list state. Collection stops
    // with this UI lifecycle, while StateFlow retains the latest snapshot for return.
    val sharedConversationState by MessagingHomeRepository
        .conversationSummariesFlow(session.userId)
        .collectAsStateWithLifecycle()
    // A chat that was only opened (no message or call yet) is not listed, as in WhatsApp.
    val conversations = sharedConversationState.orEmpty()
        .filter { !it.lastMessageBody.isNullOrBlank() || it.unreadCount > 0 }
        .let { cached ->
            if (com.teddy.bpositive.utils.hasValidatedInternet(context)) cached
            else cached.map { it.copy(isOnline = false) }
        }

    // Warm the newest chat histories while the user is still on the Chat List.
    // The preloader deduplicates work and keeps network concurrency bounded.
    androidx.compose.runtime.LaunchedEffect(session.userId, conversations) {
        com.teddy.bpositive.data.ConversationMessagePreloader.preload(
            context = context,
            session = session,
            conversations = conversations
        )
    }
    var isLoadingConversations by remember(session.userId) {
        mutableStateOf(sharedConversationState == null)
    }
    var conversationStatus by remember(session.userId) { mutableStateOf("") }
    var conversationSearchQuery by remember(session.userId) { mutableStateOf("") }
    var isSearchScreenOpen by remember(session.userId) { mutableStateOf(false) }
    var selectedSearchFilter by remember(session.userId) { mutableStateOf("All") }
    var welcome by remember(session.userId) {
        mutableStateOf(com.teddy.bpositive.data.MessagingOnboardingApi.cached(context, session.userId))
    }
    fun loadWelcome() {
        com.teddy.bpositive.data.MessagingOnboardingApi.claimAdminContactSuggestion(context, session) { result ->
            if (result.success) welcome = result
            else android.util.Log.w("TeddyMessaging", "Admin suggestion check failed: ${result.message}")
        }
    }
    androidx.compose.runtime.LaunchedEffect(session.userId) { loadWelcome() }

    androidx.compose.runtime.LaunchedEffect(conversations) {
        onUnreadCountChange(conversations.sumOf { it.unreadCount.coerceAtLeast(0) })
    }

    androidx.compose.runtime.LaunchedEffect(sharedConversationState) {
        if (sharedConversationState != null) {
            isLoadingConversations = false
            conversationStatus = ""
        }
    }

    fun setSearchScreenOpen(open: Boolean) {
        isSearchScreenOpen = open
        onSearchScreenVisibilityChange(open)
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onSearchScreenVisibilityChange(false) }
    }

    fun refreshConversations() {
        if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) {
            val cached = sharedConversationState
            conversationStatus = if (cached.isNullOrEmpty()) {
                "Offline. No saved conversations are available on this device."
            } else {
                "Offline — showing saved conversations."
            }
            isLoadingConversations = false
            return
        }
        MessagingHomeRepository.loadConversations(context, session) { result ->
            // The repository publishes the snapshot before this callback; only errors need text.
            conversationStatus = if (result.success) "" else result.message
            isLoadingConversations = false
        }
    }

    androidx.compose.runtime.LaunchedEffect(session.userId) {
        MessagingHomeRepository.loadCachedConversationsAsync(context, session.userId) { cached ->
            if (!com.teddy.bpositive.utils.hasValidatedInternet(context)) {
                conversationStatus = if (cached.isNullOrEmpty()) "Offline. No saved conversations are available on this device."
                    else "Offline — showing saved conversations."
            }
            isLoadingConversations = false
        }
    }

    // App-level Realtime owns network synchronization. This screen only observes the
    // shared repository cache, avoiding a second socket and duplicate REST refreshes.
    androidx.compose.runtime.LaunchedEffect(session.userId, refreshToken) {
        if (sharedConversationState != null) {
            conversationStatus = ""
            isLoadingConversations = false
        } else {
            refreshConversations()
        }
    }

    androidx.activity.compose.BackHandler(enabled = isSearchScreenOpen) {
        setSearchScreenOpen(false)
    }

    if (isSearchScreenOpen) {
        MessagingConversationSearchScreen(
            contentPadding = contentPadding,
            query = conversationSearchQuery,
            onQueryChange = { conversationSearchQuery = it },
            conversations = conversations,
            isLoading = isLoadingConversations,
            currentUserId = session.userId,
            verifiedAdminUserId = verifiedAdminUserId,
            selectedFilter = selectedSearchFilter,
            onFilterChange = { selectedSearchFilter = it },
            onBack = { setSearchScreenOpen(false) },
            onConversationClick = { conversation ->
                android.util.Log.i("TeddyMessagingTiming", "chat_row_tap source=search conversation_id=${conversation.conversationId}")
                onConversationClick(conversation)
            }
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
                    setSearchScreenOpen(true)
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
                    verifiedAdminUserId = verifiedAdminUserId,
                    welcome = {
                        com.teddy.bpositive.ui.screens.messaging.chatlist.ChatWelcome(
                            userName = welcome?.myName,
                            admin = welcome?.admin?.takeIf { it.id != session.userId },
                            notice = conversationStatus,
                            onRetry = { refreshConversations(); loadWelcome() },
                            onMessageAdmin = onSuggestedAdminClick,
                            onFindPeople = onFindPeople
                        )
                    },
                    onConversationClick = { conversation ->
                        android.util.Log.i("TeddyMessagingTiming", "chat_row_tap source=list conversation_id=${conversation.conversationId}")
                        onConversationClick(conversation)
                    }
                )
                // The welcome screen has its own primary button.
                if (conversations.isNotEmpty()) {
                    ChatListFloatingActions(
                        modifier = Modifier.fillMaxSize(),
                        onNewChatClick = onFindPeople
                    )
                }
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
    verifiedAdminUserId: String? = null,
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
    val showNoResults = hasSearch && matchingConversations.isEmpty() &&
        !(isLoading && conversations.isEmpty())

    Column(
        modifier = Modifier.fillMaxSize().background(Color.White).padding(contentPadding)
    ) {
        ChatListSearchBar(
            onClick = {},
            query = query,
            onQueryChange = onQueryChange,
            focusRequester = focusRequester,
            onBack = {
                keyboardController?.hide()
                onBack()
            }
        )

        if (!showNoResults) {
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
        }

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = if (showNoResults) Alignment.TopCenter else Alignment.Center
        ) {
            when {
                isLoading && conversations.isEmpty() -> CircularProgressIndicator()
                matchingConversations.isNotEmpty() && hasSearch -> ConversationList(
                    modifier = Modifier.fillMaxSize(),
                    conversations = matchingConversations,
                    isLoading = false,
                    status = "",
                    currentUserId = currentUserId,
                    verifiedAdminUserId = verifiedAdminUserId,
                    showEncryptionFooter = false,
                    onConversationClick = {
                        keyboardController?.hide()
                        onConversationClick(it)
                    }
                )
                showNoResults -> Text(
                    text = "No results found",
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 10.dp),
                    color = Color(0xFF667781),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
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
    onMessagesMarkedRead: () -> Unit = {},
    verifiedAdminUserId: String? = null
) {
    val chatOpenStartedAt = remember(session.userId, conversationId) {
        android.os.SystemClock.elapsedRealtime()
    }
    val initialMemoryMessages = remember(session.userId, conversationId) {
        com.teddy.bpositive.data.MessagingRepository
            .inMemoryCachedMessages(session.userId, conversationId).also { cached ->
                android.util.Log.i(
                    "TeddyMessagingTiming",
                    "chat_route_enter memory_cache_hit=${cached != null} rows=${cached?.size ?: 0}"
                )
            }
    }
    var hasLoggedFirstTimeline by remember(session.userId, conversationId) { mutableStateOf(false) }
    var hasLoggedInitialScroll by remember(session.userId, conversationId) { mutableStateOf(false) }
    // One draft per conversation: never carry text into another person's chat, keep it on rotation.
    var messageText by androidx.compose.runtime.saveable.rememberSaveable(session.userId, conversationId) {
        mutableStateOf("")
    }
    var showEmojiRow by remember(conversationId) { mutableStateOf(false) }
    fun copyMessage(body: String) {
        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
            as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Message", body))
        // Android 13+ already shows its own "copied" confirmation.
        if (android.os.Build.VERSION.SDK_INT < 33) {
            android.widget.Toast.makeText(context, "Message copied", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val cachedCallHistory = remember(session.userId, conversationId) {
        com.teddy.bpositive.data.AudioCallHistoryRepository.cached(session.userId, conversationId)
    }
    var callHistory by remember(session.userId, conversationId) {
        mutableStateOf(cachedCallHistory.orEmpty())
    }
    var hasCompletedInitialMessageLoad by remember(session.userId, conversationId) {
        mutableStateOf(false)
    }
    var hasCompletedInitialCallHistoryLoad by remember(session.userId, conversationId) {
        mutableStateOf(false)
    }
    // True only after the server has answered. An empty local cache (offline or a
    // failed request) does not prove that this is a new conversation.
    var hasServerHistory by remember(session.userId, conversationId) {
        mutableStateOf(false)
    }
    // The saved chat list also works offline: a row with no last message was never started.
    fun hasNoLastMessage(rows: List<MessagingHomeRepository.ConversationSummary>?): Boolean {
        val row = rows?.firstOrNull { it.conversationId == conversationId } ?: return false
        return row.lastMessageAt == null && row.lastMessageBody == null
    }
    var isUnstartedChat by remember(session.userId, conversationId) {
        mutableStateOf(hasNoLastMessage(MessagingHomeRepository.inMemoryCachedConversations(session.userId)))
    }
    androidx.compose.runtime.LaunchedEffect(session.userId, conversationId) {
        MessagingHomeRepository.loadCachedConversationsAsync(context, session.userId) { rows ->
            isUnstartedChat = hasNoLastMessage(rows)
        }
    }
    // The call itself lives in CallManager; this screen only observes its own conversation's call.
    val callUiState = if (com.teddy.bpositive.messaging.call.CallManager.peer?.conversationId == conversationId) {
        com.teddy.bpositive.messaging.call.CallManager.state
    } else com.teddy.bpositive.messaging.media.AudioCallController.UiState()
    val callPeer = com.teddy.bpositive.messaging.call.CallPeer(conversationId, otherUserId, displayName, avatarUrl)
    var showCallConfirmation by remember(session.userId, conversationId) {
        mutableStateOf(false)
    }
    // Consume toolbar/back-button and Android predictive/gesture back at the chat route.
    androidx.activity.compose.BackHandler { onBack() }
    // Call history and messages load independently into the same sorted timeline.
    // Cached or first-arriving rows can render immediately; an empty timeline keeps
    // its loading state only until both initial sources have been checked.
    fun refreshCallHistory() {
        com.teddy.bpositive.data.AudioCallHistoryRepository.load(session, conversationId) { records ->
            callHistory = records
            hasCompletedInitialCallHistoryLoad = true
            records.firstOrNull()?.let { latestCall ->
                com.teddy.bpositive.data.MessagingHomeRepository.applyAudioCallPreview(
                    context = context, userId = session.userId, conversationId = conversationId,
                    callerId = latestCall.callerId, calleeId = latestCall.calleeId,
                    status = latestCall.effectiveStatus(), createdAt = latestCall.createdAt
                )
            }
        }
    }

    // Fetch once on entry. Keep the initial timeline hidden until this callback
    // and the initial message-history callback have both populated their snapshots.
    // Call state transitions must not continuously restart this initial barrier.
    androidx.compose.runtime.LaunchedEffect(session.userId, conversationId) {
        refreshCallHistory()
    }

    // Refresh history only after a call reaches a terminal state.
    androidx.compose.runtime.LaunchedEffect(callUiState.callId, callUiState.status) {
        val terminal = callUiState.status in setOf(
            com.teddy.bpositive.messaging.domain.AudioCallStatus.ENDED,
            com.teddy.bpositive.messaging.domain.AudioCallStatus.CANCELLED,
            com.teddy.bpositive.messaging.domain.AudioCallStatus.REJECTED,
            com.teddy.bpositive.messaging.domain.AudioCallStatus.MISSED,
            com.teddy.bpositive.messaging.domain.AudioCallStatus.FAILED
        )
        if (callUiState.callId != null && terminal) {
            kotlinx.coroutines.delay(350L)
            refreshCallHistory()
        }
    }
    val microphonePermissionLauncher =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) com.teddy.bpositive.messaging.call.CallManager.startOutgoing(callPeer)
            else android.widget.Toast.makeText(context, "Microphone permission is required for audio calls.", android.widget.Toast.LENGTH_LONG).show()
        }
    var messages by remember(session.userId, conversationId) {
        mutableStateOf(initialMemoryMessages.orEmpty())
    }
    var isLoading by remember(session.userId, conversationId) {
        mutableStateOf(initialMemoryMessages == null)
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
    val chatOverscroll = remember { com.teddy.bpositive.ui.screens.messaging.chat.ChatBounceOverscroll() }
    // Once the user has dragged the cached list, the first network load must not move it.
    var hasUserDragged by remember(listState, conversationId) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(listState, conversationId) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is androidx.compose.foundation.interaction.DragInteraction.Start) {
                hasUserDragged = true
            }
        }
    }
    // Prevent rapid repeated taps from launching competing long-distance scroll animations.
    val jumpToLatestMutex = remember(listState) { kotlinx.coroutines.sync.Mutex() }
    // Reuse the reverse-order view between recompositions instead of creating it in the list DSL.
    val reversedMessages = remember(messages) { messages.asReversed() }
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
    var hasMoreOlderMessages by remember(session.userId, conversationId) { mutableStateOf(false) }
    var olderPageCursor by remember(session.userId, conversationId) {
        mutableStateOf<com.teddy.bpositive.data.MessagingRepository.Message?>(null)
    }
    var isLoadingOlderMessages by remember(session.userId, conversationId) { mutableStateOf(false) }
    var hasScrolledToTarget by remember(targetMessageId) { mutableStateOf(false) }
    var hasInitialScroll by remember(conversationId, targetMessageId) { mutableStateOf(false) }
    var shouldAutoScrollToBottom by remember(conversationId, targetMessageId) { mutableStateOf(false) }
    val latestIncomingMessageId = messages.lastOrNull { it.senderId != session.userId }?.id
    // Track the actual newest row identity, not only list size: optimistic rows are
    // replaced by their server IDs without changing the number of visible messages.
    val currentOnMessagesMarkedRead by androidx.compose.runtime.rememberUpdatedState(onMessagesMarkedRead)

    androidx.compose.runtime.DisposableEffect(conversationId) {
        com.teddy.bpositive.data.MessagingNotificationState.setActiveConversation(conversationId)
        onDispose { com.teddy.bpositive.data.MessagingNotificationState.clearActiveConversation(conversationId) }
    }

    androidx.compose.runtime.DisposableEffect(session.userId, conversationId) {
        com.teddy.bpositive.data.ConversationMessagePreloader
            .setActiveConversation(session.userId, conversationId)
        onDispose {
            com.teddy.bpositive.data.ConversationMessagePreloader
                .clearActiveConversation(session.userId, conversationId)
        }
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
                if (result.historyPageLoaded || updatedMessages.isNotEmpty()) {
                    com.teddy.bpositive.data.MessagingRepository.cacheMessages(
                        context, session.userId, conversationId, updatedMessages
                    )
                }
                if (result.historyPageLoaded) {
                    hasServerHistory = true
                    hasMoreOlderMessages = result.hasMoreMessages
                    olderPageCursor = result.olderCursor
                }
                status = result.message
            } else status = result.message
            isLoading = false
            isRefreshingMessages = false
            hasCompletedInitialMessageLoad = true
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

    // Tracks connectivity for the top-of-list notice, and reloads history that could
    // not be loaded once the connection returns.
    var isOnline by remember(conversationId) {
        mutableStateOf(com.teddy.bpositive.utils.hasValidatedInternet(context))
    }
    androidx.compose.runtime.LaunchedEffect(conversationId, isScreenResumed) {
        if (!isScreenResumed) return@LaunchedEffect
        while (true) {
            val nowOnline = com.teddy.bpositive.utils.hasValidatedInternet(context)
            val reconnected = nowOnline && !isOnline
            isOnline = nowOnline
            if (nowOnline && !hasServerHistory && (reconnected || messages.isEmpty())) {
                refreshMessages()
            }
            kotlinx.coroutines.delay(3_000L)
        }
    }

    // Reverse layout puts the oldest rows at the largest LazyColumn indices.
    androidx.compose.runtime.LaunchedEffect(
        listState, conversationId, session.userId, hasMoreOlderMessages,
        olderPageCursor, isLoadingOlderMessages, messages.size
    ) {
        val cursor = olderPageCursor
        if (!hasMoreOlderMessages || cursor == null || isLoadingOlderMessages) return@LaunchedEffect
        // snapshotFlow already emits only when this Boolean changes.
        androidx.compose.runtime.snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
            // Start fetching before the user reaches the final few rows, leaving more
            // time for the next page to arrive without changing the current scroll anchor.
            layout.totalItemsCount > 0 && lastVisible >= layout.totalItemsCount - 16
        }.collect { nearOldest ->
            if (nearOldest && !isLoadingOlderMessages && hasMoreOlderMessages) {
                val pageCursor = olderPageCursor ?: return@collect
                isLoadingOlderMessages = true
                com.teddy.bpositive.data.MessagingRepository.loadOlderMessages(context, session, conversationId, pageCursor) { result ->
                    if (result.success) {
                        // Use the latest cache snapshot so Realtime rows received during the request survive.
                        val latest = com.teddy.bpositive.data.MessagingRepository
                            .inMemoryCachedMessages(session.userId, conversationId) ?: messages
                        val expanded = (latest + result.messages).distinctBy { it.clientMessageId ?: it.id }
                            .sortedWith(compareBy<com.teddy.bpositive.data.MessagingRepository.Message> { it.createdAt }.thenBy { it.id })
                        messages = expanded
                        com.teddy.bpositive.data.MessagingRepository.cacheMessages(context, session.userId, conversationId, expanded)
                        hasMoreOlderMessages = result.hasMoreMessages
                        olderPageCursor = result.olderCursor
                    } else {
                        status = result.message
                    }
                    if (result.success) isLoadingOlderMessages = false
                    else coroutineScope.launch {
                        // Pause before allowing a retry, so a failure neither loops nor ends history for good.
                        kotlinx.coroutines.delay(8_000L)
                        isLoadingOlderMessages = false
                    }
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
            onMessageReceived = { record ->
                com.teddy.bpositive.data.MessagingRepository.acceptRealtimeMessage(
                    context = context,
                    session = session,
                    conversationId = conversationId,
                    record = record,
                    onPersisted = { persisted ->
                        val messageId = record.optString("id")
                        val senderId = record.optString("sender_id")
                        if (persisted && senderId.isNotBlank() && senderId != session.userId &&
                            messageId.isNotBlank()
                        ) {
                            com.teddy.bpositive.data.MessagingDeliveryAckQueue.enqueueAndProcess(
                                context.applicationContext,
                                session,
                                conversationId,
                                messageId
                            )
                        }
                    }
                )
            },
            onReceiptReceived = { record ->
                com.teddy.bpositive.data.MessagingRepository.acceptRealtimeReceipt(
                    context = context,
                    session = session,
                    conversationId = conversationId,
                    record = record
                )
            },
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
    val timelineEntries = remember(messages, callHistory) {
        (messages.mapIndexed { index, message ->
            ChatTimelineEntry.MessageEntry(message, index)
        } + callHistory.map { record ->
            ChatTimelineEntry.CallEntry(record)
        })
            // Parse each timestamp once instead of on every comparison.
            .map { entry -> entry to timelineEpochMillis(entry.createdAt) }
            .sortedWith(
                compareByDescending<Pair<ChatTimelineEntry, Long>> { it.second }
                    .thenBy { if (it.first is ChatTimelineEntry.CallEntry) 0 else 1 }
            )
            .map { it.first }
    }

    // Wait for the merged message + call timeline to be measured before anchoring.
    // This prevents a late call bubble from being left below the latest text message.
    androidx.compose.runtime.LaunchedEffect(timelineEntries.size) {
        if (!hasLoggedFirstTimeline && timelineEntries.isNotEmpty()) {
            hasLoggedFirstTimeline = true
            android.util.Log.i(
                "TeddyMessagingTiming",
                "chat_first_timeline_ms=${android.os.SystemClock.elapsedRealtime() - chatOpenStartedAt} entries=${timelineEntries.size} messages=${messages.size} calls=${callHistory.size}"
            )
        }
    }

    androidx.compose.runtime.LaunchedEffect(
        timelineEntries, targetMessageId, shouldAutoScrollToBottom
    ) {
        if (timelineEntries.isEmpty()) return@LaunchedEffect

        androidx.compose.runtime.snapshotFlow { listState.layoutInfo.totalItemsCount }
            .first { it >= timelineEntries.size }

        val targetIndex = if (!targetMessageId.isNullOrBlank() && !hasScrolledToTarget) {
            timelineEntries.indexOfFirst { entry ->
                entry is ChatTimelineEntry.MessageEntry &&
                    (entry.message.id == targetMessageId || entry.message.clientMessageId == targetMessageId)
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
                if (!hasUserDragged) listState.scrollToItem(0)
                hasInitialScroll = true
                shouldAutoScrollToBottom = false
            }
            shouldAutoScrollToBottom || listState.firstVisibleItemIndex <= 1 -> {
                listState.animateScrollToItem(0)
                shouldAutoScrollToBottom = false
            }
        }
        if (!hasLoggedInitialScroll) {
            hasLoggedInitialScroll = true
            android.util.Log.i(
                "TeddyMessagingTiming",
                "chat_initial_scroll_ms=${android.os.SystemClock.elapsedRealtime() - chatOpenStartedAt} entries=${timelineEntries.size}"
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(Color.White)
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .imePadding(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            ChatHeader(
                displayName = displayName,
                avatarUrl = avatarUrl,
                isVerified = otherUserId == verifiedAdminUserId,
                statusText = if (isOtherTyping) "Typing…" else presenceStatus,
                onBack = onBack,
                onVoiceCall = { showCallConfirmation = true }
            )

            // Both entry types share one LazyColumn and one bubble shell. Show the
            // first available local/network rows immediately; wait only when the
            // timeline is empty and both initial sources are still unresolved.
            val isInitialLoadPending = timelineEntries.isEmpty() &&
                (!hasCompletedInitialMessageLoad || !hasCompletedInitialCallHistoryLoad)
            if (isInitialLoadPending) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (messages.isEmpty() && callHistory.isEmpty() && !hasServerHistory && !isUnstartedChat) {
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Couldn't load messages. They will appear when you're back online.",
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF54656F)
                    )
                }
            } else if (messages.isEmpty() && callHistory.isEmpty()) {
                com.teddy.bpositive.ui.screens.messaging.chat.ChatIntro(
                    name = displayName,
                    username = username,
                    avatarUrl = avatarUrl,
                    verified = otherUserId == verifiedAdminUserId,
                    // The repository's own "no messages" status is replaced by the friendlier default.
                    notice = if (status.startsWith("No messages yet") || (isUnstartedChat && !hasServerHistory)) "" else status,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        // Clip so the stretched list never draws over the chat header.
                        modifier = Modifier.fillMaxSize().clipToBounds(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        state = listState,
                        reverseLayout = true,
                        overscrollEffect = chatOverscroll,
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        itemsIndexed(
                            items = timelineEntries,
                            key = { _, entry ->
                                when (entry) {
                                    is ChatTimelineEntry.MessageEntry -> entry.message.id
                                    is ChatTimelineEntry.CallEntry -> "call-${entry.record.id}"
                                }
                            },
                            contentType = { _, _ -> "chat-bubble" }
                        ) { index, entry ->
                            val olderEntry = timelineEntries.getOrNull(index + 1)
                            val currentDate = remember(entry.createdAt) {
                                parseMessageLocalDate(entry.createdAt)
                            }
                            val olderDate = remember(olderEntry?.createdAt) {
                                olderEntry?.let { parseMessageLocalDate(it.createdAt) }
                            }
                            val showDateSeparator = olderEntry == null || currentDate != olderDate
                            val dateLabel = remember(entry.createdAt) {
                                formatMessageDateSeparator(entry.createdAt)
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .then(chatOverscroll.itemModifier(listState, index))
                            ) {
                                if (showDateSeparator) {
                                    ChatDateSeparator(date = dateLabel)
                                }

                                when (entry) {
                                    is ChatTimelineEntry.MessageEntry -> {
                                        val message = entry.message
                                        val mine = message.senderId == session.userId
                                        val olderMessage = olderEntry as? ChatTimelineEntry.MessageEntry
                                        val showTail = olderMessage == null ||
                                            olderMessage.message.senderId != message.senderId
                                        val groupTopSpacing = if (showTail) 8.dp else 3.dp
                                        val currentMessageTime = remember(message.id, message.createdAt) {
                                            formatMessageTimestamp(message.createdAt)
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = groupTopSpacing),
                                            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                                        ) {
                                            if (mine) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth()
                                                        .then(if (showTail) Modifier else Modifier.padding(end = 8.dp)),
                                                    horizontalArrangement = Arrangement.End
                                                ) {
                                                    OutgoingMessageBubble(
                                                        modifier = Modifier.pointerInput(message.body) {
                                                            detectTapGestures(onLongPress = { copyMessage(message.body) })
                                                        },
                                                        message = message.body,
                                                        timestamp = currentMessageTime,
                                                        showTail = showTail,
                                                        deliveryStatus = message.deliveryStatus
                                                    )
                                                }
                                            } else {
                                                IncomingMessageBubble(
                                                    message = message.body,
                                                    timestamp = currentMessageTime,
                                                    showTail = showTail,
                                                    modifier = (if (showTail) Modifier else Modifier.offset(x = 8.dp))
                                                        .pointerInput(message.body) {
                                                            detectTapGestures(onLongPress = { copyMessage(message.body) })
                                                        }
                                                )
                                            }
                                        }
                                    }
                                    is ChatTimelineEntry.CallEntry -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 3.dp),
                                            horizontalArrangement = if (entry.record.callerId == session.userId)
                                                Arrangement.End else Arrangement.Start
                                        ) {
                                            com.teddy.bpositive.ui.screens.messaging.chat.AudioCallHistoryBubble(
                                                record = entry.record,
                                                currentUserId = session.userId.orEmpty(),
                                                timestamp = formatMessageTimestamp(entry.record.createdAt),
                                                onClick = {
                                                    val isThisCallActive = callUiState.callId == entry.record.id &&
                                                        callUiState.status in setOf(
                                                            com.teddy.bpositive.messaging.domain.AudioCallStatus.RINGING,
                                                            com.teddy.bpositive.messaging.domain.AudioCallStatus.CONNECTING,
                                                            com.teddy.bpositive.messaging.domain.AudioCallStatus.CONNECTED,
                                                            com.teddy.bpositive.messaging.domain.AudioCallStatus.RECONNECTING
                                                        )
                                                    if (isThisCallActive) com.teddy.bpositive.messaging.call.CallManager.showInterface()
                                                    else showCallConfirmation = true
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        // Added last, so with reverseLayout it sits above the oldest saved message.
                        if (!isOnline && (!hasServerHistory || hasMoreOlderMessages)) {
                            item(key = "offline-history-notice") {
                                Text(
                                    "No internet connection. Older messages can't be loaded.",
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 24.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF54656F)
                                )
                            }
                        }
                    }

                    if (isLoadingOlderMessages) {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(20.dp),
                            strokeWidth = 2.dp
                        )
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
                                color = Color.Black.copy(alpha = 0.22f),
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
                                    if (jumpToLatestMutex.tryLock()) {
                                        try {
                                            // Keep Compose's native lazy-list animation; its
                                            // internal long-distance teleport avoids composing
                                            // every off-screen row during a jump to the latest.
                                            listState.animateScrollToItem(0)
                                        } finally {
                                            jumpToLatestMutex.unlock()
                                        }
                                    }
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
            // Errors are temporary notices, not a permanent red line under the chat.
            androidx.compose.runtime.LaunchedEffect(status) {
                if (status.isNotBlank() && messages.isNotEmpty()) {
                    kotlinx.coroutines.delay(5_000L)
                    status = ""
                }
            }
            if (status.isNotBlank() && messages.isNotEmpty() && status != "No messages yet. Send the first message.") {
                Text(status, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }

        // Conversation starters for an empty chat. They only fill the input; the user still presses Send.
        if ((hasServerHistory || isUnstartedChat) && messages.isEmpty() && callHistory.isEmpty() && messageText.isBlank()) {
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val starters = listOf("👋 Hello!", "😊 How are you?", "✨ Long time no see!")
                items(starters.size) { index ->
                    androidx.compose.material3.SuggestionChip(
                        onClick = { messageText = starters[index] },
                        label = { Text(starters[index]) }
                    )
                }
            }
        }

        if (showEmojiRow) {
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
            ) {
                val emojis = listOf("😊", "😂", "❤️", "👍", "🙏", "😍", "😢", "😮", "🎉", "🔥", "👋", "🤔")
                items(emojis.size) { index ->
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape)
                            .clickable { if (messageText.length < 9990) messageText += emojis[index] },
                        contentAlignment = Alignment.Center
                    ) { Text(emojis[index], fontSize = 24.sp) }
                }
            }
        }
        fun comingSoon(feature: String) {
            android.widget.Toast.makeText(context, "$feature coming soon", android.widget.Toast.LENGTH_SHORT).show()
        }

        MessagingComposeBar(
            text = messageText,
            isSending = isSending,
            onTextChange = { if (it.length <= 10000) messageText = it },
            onInsertEmoji = { showEmojiRow = !showEmojiRow },
            onAttachmentClick = { comingSoon("File attachments are") },
            onCameraClick = { comingSoon("Camera sharing is") },
            onVoiceClick = { comingSoon("Voice messages are") },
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
                            messageText = ""
                            com.teddy.bpositive.data.MessagingRepository.cacheMessages(
                                context, session.userId, conversationId, messages
                            )
                        }
                    ) { result ->
                        isSending = false
                        if (result.success) {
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
                            // Give the text back if it could not be saved.
                            if (messageText.isBlank()) messageText = body
                        }
                    }
                }
            }
        )

        if (showCallConfirmation) {
            com.teddy.bpositive.ui.screens.messaging.chat.AudioCallConfirmationDialog(
                displayName = displayName,
                avatarUrl = avatarUrl,
                onDismiss = { showCallConfirmation = false },
                onConfirm = {
                    showCallConfirmation = false
                    if (androidx.core.content.ContextCompat.checkSelfPermission(
                            context, android.Manifest.permission.RECORD_AUDIO
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        com.teddy.bpositive.messaging.call.CallManager.startOutgoing(callPeer)
                    } else {
                        microphonePermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                }
            )
        }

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
            modifier = Modifier.size(47.dp).clip(CircleShape).clickable(enabled = !isSending) {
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
        modifier = Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onClick),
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
    when (kind) {
        ComposerGlyph.Emoji -> Icon(
            painter = painterResource(id = R.drawable.ic_sentiment_satisfied),
            contentDescription = null,
            tint = tint,
            modifier = modifier
        )
        ComposerGlyph.Attachment -> Icon(
            painter = painterResource(id = R.drawable.ic_attach_file),
            contentDescription = null,
            tint = tint,
            modifier = modifier
        )
        ComposerGlyph.Camera -> Icon(
            painter = painterResource(id = R.drawable.ic_photo_camera),
            contentDescription = null,
            tint = tint,
            modifier = modifier
        )
        ComposerGlyph.Microphone -> Icon(
            painter = painterResource(id = R.drawable.ic_mic),
            contentDescription = null,
            tint = tint,
            modifier = modifier
        )
        ComposerGlyph.Send -> Icon(
            painter = painterResource(id = R.drawable.ic_send),
            contentDescription = null,
            tint = tint,
            modifier = modifier
        )
        ComposerGlyph.DoubleChevron -> Canvas(modifier = modifier) {
            val strokeWidth = 1.8.dp.toPx()
            val cx = size.width / 2f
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
