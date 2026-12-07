package com.teddy.bpositive.ui.screens

// Based on the user-provided MessagingUserSearchScreenPremium.kt.
// Back/search icons use the existing project drawables, not Canvas glyphs.

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.teddy.bpositive.R
import com.teddy.bpositive.data.UserSearchApi
import kotlinx.coroutines.delay
import java.util.Locale

private val PremiumInk = Color(0xFF0F1F17)
private val PremiumMuted = Color(0xFF6B7D73)
private val PremiumCanvas = Color(0xFFF3F7F4)
private val PremiumMint = Color(0xFFE6F5EC)
private val PremiumEm900 = Color(0xFF0A3323)
private val PremiumEm700 = Color(0xFF0F6B48)
private val PremiumEm500 = Color(0xFF17A06A)
private val premiumAvatarGradients = listOf(
    listOf(Color(0xFFF0A35E), Color(0xFFD4693A)),
    listOf(Color(0xFF6F8CF0), Color(0xFF4A5FC4)),
    listOf(Color(0xFFEE7FA6), Color(0xFFC24E7D))
)

@Composable
fun MessagingUserSearchScreen(
    contentPadding: PaddingValues,
    profiles: List<UserSearchApi.PublicProfile>,
    isSearching: Boolean,
    status: String,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onStartChat: (UserSearchApi.PublicProfile) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var lastRequestedQuery by remember { mutableStateOf("") }
    val normalizedQuery = query.trim().removePrefix("@").lowercase(Locale.ROOT)
    val isCreatingConversation =
        status.startsWith("Creating private conversation", ignoreCase = true)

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
                    .background(
                        Brush.linearGradient(
                            colors = listOf(PremiumEm700, PremiumEm900),
                            start = Offset(0f, 0f),
                            end = Offset(900f, 1400f)
                        )
                    )
                    .statusBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 56.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(Color.White.copy(alpha = 0.16f))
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
                    if (normalizedQuery.length >= 2 && !isSearching &&
                        lastRequestedQuery != normalizedQuery
                    ) {
                        lastRequestedQuery = normalizedQuery
                        onSearch(normalizedQuery)
                    }
                },
                enabled = !isSearching && !isCreatingConversation,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 28.dp)
                    .padding(horizontal = 20.dp)
            )
        }

        Spacer(Modifier.height(28.dp))

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (query.isBlank()) "People you can connect with" else "Search results",
                    color = PremiumInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "${profiles.size} ${if (profiles.size == 1) "person" else "people"}",
                    color = PremiumEm700,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(PremiumMint, RoundedCornerShape(20.dp))
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.height(14.dp))

            if (isSearching) {
                Box(
                    Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = PremiumEm500)
                }
            }
            if (status.isNotBlank() && !isCreatingConversation) {
                Text(
                    status,
                    color = PremiumMuted,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(profiles, key = { it.id }) { profile ->
                    PremiumPersonCard(profile) { onStartChat(profile) }
                }
            }
        }
    }
}

@Composable
private fun PremiumSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .shadow(
                14.dp,
                RoundedCornerShape(20.dp),
                ambientColor = PremiumEm900,
                spotColor = PremiumEm900
            )
            .background(Color.White, RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp),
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
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(
                    color = PremiumInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(PremiumEm500),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PremiumPersonCard(
    profile: UserSearchApi.PublicProfile,
    onMessage: () -> Unit
) {
    val colors = premiumAvatarGradients[
        (profile.username.hashCode() and 0x7fffffff) % premiumAvatarGradients.size
    ]
    Row(
        modifier = Modifier
            .fillMaxWidth()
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
                .background(Brush.linearGradient(colors), RoundedCornerShape(19.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                profile.fullName.split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercase() },
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                profile.fullName,
                color = PremiumInk,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            Text("@${profile.username}", color = PremiumMuted, fontSize = 12.5.sp)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(PremiumEm500, PremiumEm700)))
                .clickable(onClick = onMessage)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Message",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
