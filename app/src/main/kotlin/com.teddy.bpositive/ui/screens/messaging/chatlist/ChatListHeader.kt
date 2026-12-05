package com.teddy.bpositive.ui.screens.messaging.chatlist

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.ui.theme.TeddyAppTheme

/**
 * Static, UI-only Chat List header.
 *
 * Positioned at the top of the app content area, immediately below
 * the Android system status bar. No navigation, menu action, state,
 * repository, API or backend integration is included.
 */
@Composable
fun ChatListHeader(
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth().drawWithContent {
            // Keep the thin WhatsApp-style separator visible above the Surface background.
            drawContent()
            val strokeWidth = 0.7.dp.toPx()
            val y = size.height - strokeWidth / 2f
            drawLine(
                color = Color(0xFFE5E7EB),
                start = androidx.compose.ui.geometry.Offset(0f, y),
                end = androidx.compose.ui.geometry.Offset(size.width, y),
                strokeWidth = strokeWidth
            )
        },
        color = Color.White,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = 12.dp, end = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "WhatsApp",
                color = Color(0xFF159B58),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.35).sp,
                maxLines = 1
            )

            Column(
                modifier = Modifier
                    .size(width = 12.dp, height = 24.dp)
                    .offset(x = (-4).dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(
                    space = 1.9.dp,
                    alignment = Alignment.CenterVertically
                )
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(3.8.dp)
                            .background(
                                color = Color(0xFF161616),
                                shape = CircleShape
                            )
                    )
                }
            }
        }
    }
}

@Preview(
    name = "Chat List Header - Top Position",
    showBackground = true,
    backgroundColor = 0xFFFFFFFF,
    widthDp = 360,
    heightDp = 800
)
@Composable
private fun ChatListHeaderPreview() {
    TeddyAppTheme(darkMode = false) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 24.dp)
        ) {
            ChatListHeader()
        }
    }
}


/**
 * Temporary in-app inspection screen for the completed Header component.
 * The normal Android Studio/CodeAssist @Preview remains available.
 */
@Composable
fun ChatListHeaderAppPreview(
    contentPadding: PaddingValues,
    onContinueToMessages: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(contentPadding)
    ) {
        ChatListHeader()

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Temporary Header Preview",
            modifier = Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.titleSmall,
            color = Color(0xFF555555)
        )

        Text(
            text = "The original Messages screen is unchanged. Continue when you finish checking the header.",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF777777)
        )

        TextButton(
            onClick = onContinueToMessages,
            modifier = Modifier.padding(start = 8.dp)
        ) {
            Text("Continue to Messages")
        }
    }
}
