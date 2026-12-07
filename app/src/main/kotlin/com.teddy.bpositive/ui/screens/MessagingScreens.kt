package com.teddy.bpositive.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import coil.compose.AsyncImage
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicTextField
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
import com.teddy.bpositive.data.MessagingHomeRealtimeSubscription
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

@Composable
fun MessagingHomeScreen(
    context: android.content.Context,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    session: com.teddy.bpositive.data.SupabaseSessionManager.Session,
    onFindPeople: () -> Unit,
    refreshToken: Int = 0,
    onSearchScreenVisibilityChange: (Boolean) -> Unit = {},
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

    fun setSearchScreenOpen(open: Boolean) {
        isSearchScreenOpen = open
        onSearchScreenVisibilityChange(open)
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onSearchScreenVisibilityChange(false) }
    }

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
            selectedFilter = selectedSearchFilter,
            onFilterChange = { selectedSearchFilter = it },
            onBack = { setSearchScreenOpen(false) },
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
                    onStartFirstChat = onFindPeople,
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
    var searchFocused by remember { mutableStateOf(false) }
    var lastRequestedQuery by remember { mutableStateOf("") }
    val normalizedQuery = query.trim().removePrefix("@").lowercase(Locale.ROOT)
    val isCreatingConversation = status.startsWith("Creating private conversation", ignoreCase = true)

    androidx.compose.runtime.LaunchedEffect(normalizedQuery, isSearching) {
        if (normalizedQuery.length < 2) {
            lastRequestedQuery = ""
            return@LaunchedEffect
        }
        if (isSearching || lastRequestedQuery == normalizedQuery) return@LaunchedEffect
        kotlinx.coroutines.delay(350L)
        if (lastRequestedQuery != normalizedQuery) {
            lastRequestedQuery = normalizedQuery
            onSearch(normalizedQuery)
        }
    }

    val visibleProfiles = remember(profiles, normalizedQuery) {
        if (normalizedQuery.length < 2) emptyList()
        else profiles.filter { it.username.contains(normalizedQuery, ignoreCase = true) }
    }

    val canvasColor = Color(0xFFF3F7F4)
    val inkColor = Color(0xFF0F1F17)
    val mutedColor = Color(0xFF6B7D73)
    val deepGreen = Color(0xFF0A3323)
    val green = Color(0xFF0F6B48)
    val brightGreen = Color(0xFF17A06A)
    val mintColor = Color(0xFFE6F5EC)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasColor)
            .padding(contentPadding)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF138456), green, deepGreen)
                    )
                )
                .padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 56.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color.White.copy(alpha = 0.11f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(15.dp))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "New chat",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.9).sp
                )
            }
            Text(
                text = "Find people on Teddy and start a conversation",
                modifier = Modifier.padding(start = 56.dp, top = 10.dp),
                color = Color(0xFFCFEADC),
                fontSize = 13.5.sp,
                lineHeight = 19.sp
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = (-28).dp)
                .padding(horizontal = 20.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = Color(0xFF0A3323).copy(alpha = 0.025f),
                    spotColor = Color(0xFF0A3323).copy(alpha = 0.055f)
                )
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .border(
                    width = if (searchFocused) 1.5.dp else 1.dp,
                    color = if (searchFocused) brightGreen else Color(0xFFF5F8F6),
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(horizontal = 18.dp)
                .height(58.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = "Search",
                tint = green,
                modifier = Modifier.size(21.dp)
            )
            BasicTextField(
                value = query,
                onValueChange = { value ->
                    query = value.filter { ch ->
                        ch.isLetterOrDigit() || ch == '_' || ch == '.' || ch == '@'
                    }.take(31)
                },
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { searchFocused = it.isFocused },
                enabled = !isCreatingConversation,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = inkColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(brightGreen),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (normalizedQuery.length >= 2 && !isSearching &&
                            lastRequestedQuery != normalizedQuery
                        ) {
                            lastRequestedQuery = normalizedQuery
                            onSearch(normalizedQuery)
                        }
                    }
                ),
                decorationBox = { innerTextField ->
                    Box {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search by @username",
                                color = Color(0xFF9BABA1),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        innerTextField()
                    }
                }
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .offset(y = (-28).dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (normalizedQuery.length >= 2) "Search results" else "People you can connect with",
                    color = inkColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.2).sp,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(mintColor)
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isSearching) "Searching" else "${visibleProfiles.size} ${if (visibleProfiles.size == 1) "person" else "people"}",
                        color = green,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (visibleProfiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    visibleProfiles.forEach { profile ->
                        val avatarPalette = listOf(
                            listOf(Color(0xFFF0A35E), Color(0xFFD4693A)),
                            listOf(Color(0xFF6F8CF0), Color(0xFF4A5FC4)),
                            listOf(Color(0xFFEE7FA6), Color(0xFFC24E7D))
                        )
                        val avatarColors = avatarPalette[
                            (profile.fullName.hashCode() and Int.MAX_VALUE) % avatarPalette.size
                        ]
                        val initials = profile.fullName.trim()
                            .split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .map { it.first().uppercase() }
                            .joinToString("")
                            .ifBlank { "T" }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(8.dp, RoundedCornerShape(22.dp))
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.White)
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(19.dp))
                                    .background(Brush.linearGradient(avatarColors))
                            ) {
                                if (!profile.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = profile.avatarUrl,
                                        contentDescription = profile.fullName + " profile photo",
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(19.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = initials,
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = profile.fullName,
                                    color = inkColor,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.2).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "@" + profile.username.removePrefix("@"),
                                    color = mutedColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.linearGradient(listOf(brightGreen, green))
                                    )
                                    .clickable(enabled = !isCreatingConversation) {
                                        onStartChat(profile)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_chat_bubble),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isCreatingConversation) "Opening..." else "Message",
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.White)
                        .padding(horizontal = 20.dp, vertical = 34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(mintColor),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = green,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_search),
                                    contentDescription = null,
                                    tint = green,
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = when {
                                isSearching -> "Searching people..."
                                normalizedQuery.length >= 2 && status.contains("No users found", true) -> "No matching people"
                                normalizedQuery.length >= 2 && status.isNotBlank() -> "Search couldn't be completed"
                                normalizedQuery.isNotEmpty() -> "Keep typing"
                                else -> "Find someone on Teddy"
                            },
                            color = inkColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = when {
                                isSearching -> "Looking for matching usernames."
                                normalizedQuery.length >= 2 && status.contains("No users found", true) ->
                                    "Check the username and try again. You can search with or without @."
                                normalizedQuery.length >= 2 && status.isNotBlank() -> status
                                normalizedQuery.isNotEmpty() -> "Enter at least 2 characters to search by username."
                                else -> "Enter a username above to find people on Teddy."
                            },
                            modifier = Modifier.padding(top = 7.dp),
                            color = mutedColor,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(mintColor)
                    .padding(horizontal = 15.dp, vertical = 13.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = null,
                    tint = green,
                    modifier = Modifier.padding(top = 1.dp).size(18.dp)
                )
                Column {
                    Text(
                        text = "Can't find someone?",
                        color = deepGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Usernames are unique, so even one wrong letter changes the result.",
                        color = Color(0xFF3F6552),
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                tint = Color(0xFF8A9B92),
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.size(7.dp))
            Text(
                text = "Your conversations stay private",
                color = Color(0xFF8A9B92),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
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
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
