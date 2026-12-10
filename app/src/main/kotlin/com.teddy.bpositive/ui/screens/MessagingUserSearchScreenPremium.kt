package com.teddy.bpositive.ui.screens

// Premium "New chat" screen, matched to teddy_new_chat_redesign_premium.html
// and polished for real-app UX (stable layout, keyboard stays open, loading states).
// Back/search/chat/info/lock icons use the existing project drawables.

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.teddy.bpositive.ui.components.VerifiedName
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.teddy.bpositive.R
import com.teddy.bpositive.data.UserSearchApi
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.delay
import java.util.Locale

private val PremiumFont = FontFamily(
    Font(R.font.plusjakartasans_medium, FontWeight.Medium),
    Font(R.font.plusjakartasans_semibold, FontWeight.SemiBold),
    Font(R.font.plusjakartasans_bold, FontWeight.Bold),
    Font(R.font.plusjakartasans_extrabold, FontWeight.ExtraBold)
)
private val PremiumInk = Color(0xFF0F1F17)
private val PremiumMuted = Color(0xFF6B7D73)
private val PremiumCanvas = Color(0xFFF3F7F4)
private val PremiumMint = Color(0xFFE6F5EC)
private val PremiumEm900 = Color(0xFF0A3323)
private val PremiumEm700 = Color(0xFF0F6B48)
private val PremiumEm500 = Color(0xFF17A06A)
private val PremiumGlowTop = Color(0xFF1FAE76)
private val PremiumGlowBottom = Color(0xFF0C5A3C)
private val premiumAvatarGradients = listOf(
    listOf(Color(0xFFF0A35E), Color(0xFFD4693A)),
    listOf(Color(0xFF6F8CF0), Color(0xFF4A5FC4)),
    listOf(Color(0xFFEE7FA6), Color(0xFFC24E7D))
)

// What the results area shows. One state at a time keeps the layout stable.
private enum class SearchPane { Idle, Loading, Results, Empty, Error }

@Composable
fun MessagingUserSearchScreen(
    contentPadding: PaddingValues,
    profiles: List<UserSearchApi.PublicProfile>,
    isSearching: Boolean,
    status: String,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onStartChat: (UserSearchApi.PublicProfile) -> Unit,
    verifiedAdminUserId: String? = null
) {
    // Plus Jakarta Sans for every Text on this screen.
    ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = PremiumFont)) {
        PremiumSearchContent(
            contentPadding, profiles, isSearching, status, onBack, onSearch, onStartChat,
            verifiedAdminUserId
        )
    }
}

@Composable
private fun PremiumSearchContent(
    contentPadding: PaddingValues,
    profiles: List<UserSearchApi.PublicProfile>,
    isSearching: Boolean,
    status: String,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onStartChat: (UserSearchApi.PublicProfile) -> Unit,
    verifiedAdminUserId: String?
) {
    var query by remember { mutableStateOf("") }
    var lastRequestedQuery by remember { mutableStateOf("") }
    var openingId by remember { mutableStateOf<String?>(null) }
    val normalizedQuery = query.trim().removePrefix("@").lowercase(Locale.ROOT)
    val qualified = normalizedQuery.length >= 2
    val isCreatingConversation =
        status.startsWith("Creating private conversation", ignoreCase = true)

    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    // Keep the existing automatic username-search behavior.
    LaunchedEffect(normalizedQuery, isSearching) {
        if (normalizedQuery.length < 2) {
            lastRequestedQuery = ""
            return@LaunchedEffect
        }
        if (isSearching || lastRequestedQuery == normalizedQuery) return@LaunchedEffect
        delay(350L)
        if (lastRequestedQuery != normalizedQuery) {
            lastRequestedQuery = normalizedQuery
            onSearch(normalizedQuery)
        }
    }

    // If opening a chat fails, let the user tap again.
    LaunchedEffect(isCreatingConversation) {
        if (!isCreatingConversation) openingId = null
    }

    // Scrolling the results hides the keyboard (typing never does).
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) keyboard?.hide()
    }

    // Draw the hero behind the transparent status bar and use white system icons.
    // Restore the previous icon mode when leaving this screen.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        if (window == null) {
            onDispose { }
        } else {
            val controller = WindowCompat.getInsetsController(window, view)
            val previous = controller.isAppearanceLightStatusBars
            controller.isAppearanceLightStatusBars = false
            onDispose { controller.isAppearanceLightStatusBars = previous }
        }
    }

    // Old results never show for a query that is too short to search.
    val visibleProfiles = if (qualified) profiles else emptyList()
    val pending = qualified && (isSearching || lastRequestedQuery != normalizedQuery)
    val knownStatus = status.isBlank() ||
        isCreatingConversation ||
        status.startsWith("Searching", ignoreCase = true) ||
        status.endsWith("user(s) found.", ignoreCase = true) ||
        status.startsWith("No users found", ignoreCase = true)
    val pane = when {
        !qualified -> SearchPane.Idle
        visibleProfiles.isNotEmpty() -> SearchPane.Results
        pending -> SearchPane.Loading
        !knownStatus -> SearchPane.Error
        else -> SearchPane.Empty
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PremiumCanvas)
            .padding(bottom = contentPadding.calculateBottomPadding())
    ) {
        Box {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))
                    .drawBehind {
                        // Same three layers as the HTML hero: base + top-right glow + bottom-left glow.
                        drawRect(
                            Brush.linearGradient(
                                colors = listOf(PremiumEm700, PremiumEm900),
                                start = Offset(size.width * 0.25f, 0f),
                                end = Offset(size.width * 0.75f, size.height)
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(PremiumGlowTop, Color.Transparent),
                                center = Offset(size.width, 0f),
                                radius = size.width * 1.0f
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(PremiumGlowBottom, Color.Transparent),
                                center = Offset(0f, size.height),
                                radius = size.width * 0.85f
                            )
                        )
                    }
                    .statusBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 56.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(Color.White.copy(alpha = 0.16f))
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
                    Spacer(Modifier.size(14.dp))
                    Text(
                        "New chat",
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.9).sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Find people on Teddy and start a conversation",
                    color = Color(0xFFCFEADC),
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(start = 56.dp)
                )
            }

            PremiumSearchBar(
                query = query,
                onQueryChange = { value ->
                    query = value.filter { ch ->
                        ch.isLetterOrDigit() || ch == '_' || ch == '.' || ch == '@'
                    }.take(31)
                },
                onSearch = {
                    if (qualified && !isSearching && lastRequestedQuery != normalizedQuery) {
                        lastRequestedQuery = normalizedQuery
                        onSearch(normalizedQuery)
                    }
                },
                // Never disable the field: disabling drops focus and collapses the keyboard.
                readOnly = isCreatingConversation,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 28.dp)
                    .padding(horizontal = 20.dp)
            )
        }

        Spacer(Modifier.height(28.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (qualified) "Search results" else "Find people",
                    color = PremiumInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (pane == SearchPane.Results) {
                    Text(
                        "${visibleProfiles.size} ${if (visibleProfiles.size == 1) "person" else "people"}",
                        color = PremiumEm700,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .background(PremiumMint, RoundedCornerShape(20.dp))
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                when (pane) {
                    SearchPane.Idle -> {
                        item(key = "idle") {
                            PremiumMessageCard(
                                title = "Search for someone",
                                body = "Type at least 2 characters of their username and matches will appear here."
                            )
                        }
                        item(key = "tip") { PremiumTipCard() }
                    }
                    SearchPane.Loading -> {
                        items(2, key = { "skeleton$it" }) { PremiumSkeletonCard() }
                    }
                    SearchPane.Results -> {
                        itemsIndexed(visibleProfiles, key = { _, p -> p.id }) { index, profile ->
                            PremiumPersonCard(
                                profile = profile,
                                index = index,
                                isOpening = openingId == profile.id,
                                isDimmed = openingId != null && openingId != profile.id,
                                isVerified = profile.id == verifiedAdminUserId,
                                onMessage = {
                                    if (openingId == null) {
                                        openingId = profile.id
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onStartChat(profile)
                                    }
                                }
                            )
                        }
                    }
                    SearchPane.Empty -> {
                        item(key = "empty") {
                            PremiumMessageCard(
                                title = "No matching people",
                                body = "Nobody found for @$normalizedQuery. Check the username and try again. You can search with or without @."
                            )
                        }
                        item(key = "tip") { PremiumTipCard() }
                    }
                    SearchPane.Error -> {
                        item(key = "error") { PremiumErrorCard(status) }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = null,
                    tint = Color(0xFF8A9B92),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.size(7.dp))
                Text(
                    "Your conversations stay private",
                    color = Color(0xFF8A9B92),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun PremiumSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    readOnly: Boolean,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val focusAmount by animateFloatAsState(if (focused) 1f else 0f, tween(220), label = "searchFocus")
    val shape = RoundedCornerShape(20.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .drawBehind {
                // Only the soft green focus ring (HTML: 0 0 0 5px #17a06a1f). No gray drop shadow.
                val r = 5.dp.toPx()
                drawRoundRect(
                    color = PremiumEm500.copy(alpha = 0.22f * focusAmount),
                    topLeft = Offset(-r, -r),
                    size = Size(size.width + 2 * r, size.height + 2 * r),
                    cornerRadius = CornerRadius(20.dp.toPx() + r)
                )
            }
            .background(Color.White, shape)
            .border(
                1.5.dp,
                lerp(Color(0xFFE2EBE5), PremiumEm500, focusAmount),
                shape
            )
            .padding(start = 18.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = "Search",
            tint = PremiumEm700,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.size(12.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("Search by @username", color = Color(0xFF9BABA1), fontSize = 15.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                readOnly = readOnly,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = PremiumFont,
                    color = PremiumInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(PremiumEm500),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
            )
        }
        if (query.isNotEmpty()) {
            // Clear button (X drawn by hand so no extra icon is needed)
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(PremiumMint)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(10.dp)) {
                    val w = 1.8.dp.toPx()
                    drawLine(PremiumEm700, Offset(0f, 0f), Offset(size.width, size.height), w, StrokeCap.Round)
                    drawLine(PremiumEm700, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun PremiumPersonCard(
    profile: UserSearchApi.PublicProfile,
    index: Int,
    isOpening: Boolean,
    isDimmed: Boolean,
    isVerified: Boolean = false,
    onMessage: () -> Unit
) {
    // Entrance: fade + rise 14dp, staggered 70ms per card (first three), played once.
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(minOf(index, 2) * 70L)
        visible = true
    }
    val progress by animateFloatAsState(if (visible) 1f else 0f, tween(500), label = "cardIn")
    val dim by animateFloatAsState(if (isDimmed) 0.5f else 1f, tween(200), label = "cardDim")

    val colors = premiumAvatarGradients[
        (profile.username.hashCode() and 0x7fffffff) % premiumAvatarGradients.size
    ]
    val uriHandler = LocalUriHandler.current
    val publicLinks = listOf(
        "Website" to profile.websiteUrl,
        "Instagram" to profile.instagramUrl,
        "Facebook" to profile.facebookUrl,
        "GitHub" to profile.githubUrl
    ).filter { !it.second.isNullOrBlank() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = progress * dim
                translationY = (1f - progress) * 14.dp.toPx()
            }
            .shadow(
                8.dp,
                RoundedCornerShape(22.dp),
                ambientColor = PremiumEm900.copy(alpha = 0.15f),
                spotColor = PremiumEm900.copy(alpha = 0.15f)
            )
            .background(Color.White, RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(19.dp))
                .background(Brush.linearGradient(colors))
                .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(19.dp)),
            contentAlignment = Alignment.Center
        ) {
            val initials = profile.fullName.split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
            val avatarUrl = profile.avatarUrl?.takeIf { it.isNotBlank() }

            if (avatarUrl == null) {
                // No saved profile picture: show the established initials fallback.
                Text(
                    initials,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            } else {
                // Keep the gradient visible while loading; never flash initials before the image.
                val avatarPainter = rememberAsyncImagePainter(model = avatarUrl)
                when (avatarPainter.state) {
                    is AsyncImagePainter.State.Success -> {
                        Image(
                            painter = avatarPainter,
                            contentDescription = "${profile.fullName}'s profile picture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(19.dp))
                        )
                    }
                    is AsyncImagePainter.State.Error -> {
                        // Preserve the fallback if the saved image cannot be loaded.
                        Text(
                            initials,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    else -> Unit
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            VerifiedName(
                name = profile.fullName,
                isVerified = isVerified,
                color = PremiumInk,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                badgeSize = 20.dp,
                badgeSpacing = 3.dp
            )
            Text("@${profile.username}", color = PremiumMuted, fontSize = 12.5.sp)
            if (profile.bio.isNotBlank()) {
                Text(profile.bio, color = PremiumMuted, fontSize = 11.5.sp, maxLines = 2)
            }
            if (publicLinks.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    publicLinks.forEach { (label, url) ->
                        Text(
                            label,
                            color = PremiumEm700,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { runCatching { uriHandler.openUri(url.orEmpty()) } }
                        )
                    }
                }
            }
        }

        val pill = RoundedCornerShape(14.dp)
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(120), label = "pressScale")
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    6.dp,
                    pill,
                    ambientColor = PremiumEm700.copy(alpha = 0.3f),
                    spotColor = PremiumEm700.copy(alpha = 0.3f)
                )
                .clip(pill)
                .background(Brush.linearGradient(listOf(PremiumEm500, PremiumEm700)))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = !isOpening && !isDimmed,
                    onClick = onMessage
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isOpening) {
                // Loading lives inside the button, so nothing in the layout moves.
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_chat_bubble),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                if (isOpening) "Opening" else "Message",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PremiumSkeletonCard() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    val block = Color(0xFFE3ECE6)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha }
            .background(Color.White, RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(52.dp).background(block, RoundedCornerShape(19.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth(0.55f).height(13.dp).background(block, RoundedCornerShape(7.dp)))
            Box(Modifier.fillMaxWidth(0.32f).height(10.dp).background(block, RoundedCornerShape(5.dp)))
        }
        Box(Modifier.size(width = 92.dp, height = 38.dp).background(block, RoundedCornerShape(14.dp)))
    }
}

@Composable
private fun PremiumMessageCard(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                8.dp,
                RoundedCornerShape(22.dp),
                ambientColor = PremiumEm900.copy(alpha = 0.12f),
                spotColor = PremiumEm900.copy(alpha = 0.12f)
            )
            .background(Color.White, RoundedCornerShape(22.dp))
            .padding(horizontal = 20.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(PremiumMint, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = PremiumEm700,
                modifier = Modifier.size(25.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(title, color = PremiumInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(7.dp))
        Text(
            body,
            color = PremiumMuted,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PremiumErrorCard(message: String) {
    Text(
        text = message,
        color = Color(0xFF9B2C20),
        fontSize = 12.5.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFDECEA), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    )
}

@Composable
private fun PremiumTipCard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .background(PremiumMint, RoundedCornerShape(18.dp))
            .padding(horizontal = 15.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = PremiumEm700,
            modifier = Modifier.padding(top = 1.dp).size(18.dp)
        )
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = PremiumEm900, fontWeight = FontWeight.Bold)) {
                    append("Can't find someone?")
                }
                append("\nUsernames are unique, so even one wrong letter changes the result.")
            },
            color = Color(0xFF3F6552),
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
