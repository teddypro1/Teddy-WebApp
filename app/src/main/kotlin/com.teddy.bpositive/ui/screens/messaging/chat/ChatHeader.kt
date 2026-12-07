package com.teddy.bpositive.ui.screens.messaging.chat

import com.teddy.bpositive.R

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.teddy.bpositive.ui.theme.TeddyAppTheme

private val ChatHeaderIconColor = Color(0xFF171A1C)
private val ChatHeaderAvatarFallback = Color(0xFFE9D8CF)

/**
 * WhatsApp-inspired individual conversation header.
 *
 * UI only: the parent supplies navigation, call and overflow-menu callbacks.
 * No messaging, repository or backend behavior is included in this component.
 */
@Composable
fun ChatHeader(
    displayName: String,
    modifier: Modifier = Modifier,
    avatarUrl: String? = null,
    statusText: String = "",
    onBack: () -> Unit = {},
    onVideoCall: () -> Unit = {},
    onVoiceCall: () -> Unit = {},
    onMore: () -> Unit = {},
    showAvatar: Boolean = true,
    showActions: Boolean = true
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp)
            ) {
                ChatHeaderBackIcon()
            }

            if (showAvatar) {
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(ChatHeaderAvatarFallback),
                    contentAlignment = Alignment.Center
                ) {
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = "$displayName profile photo",
                            modifier = Modifier.matchParentSize().clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            text = displayName.trim().firstOrNull()?.uppercase() ?: "?",
                            color = Color(0xFF493C36),
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 9.dp, end = 4.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                Text(
                    text = displayName,
                    color = Color(0xFF151719),
                    fontFamily = FontFamily.Default,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (statusText.isNotBlank()) {
                    Text(
                        text = statusText,
                        color = if (statusText == "Online" || statusText == "Typing…")
                            Color(0xFF128C7E) else Color(0xFF687076),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (showActions) {
                IconButton(onClick = onVideoCall, modifier = Modifier.size(40.dp)) {
                    ChatHeaderVideoIcon()
                }
    
                Spacer(modifier = Modifier.width(11.dp))
    
                IconButton(onClick = onVoiceCall, modifier = Modifier.size(40.dp)) {
                    ChatHeaderPhoneIcon()
                }
    
                Spacer(modifier = Modifier.width(9.dp))
    
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .offset(x = (-4).dp),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = onMore,
                        modifier = Modifier.requiredSize(40.dp)
                    ) {
                        ChatHeaderMoreIcon()
                    }
                }
            }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0xFFD6D6D6))
            )
        }
    }
}

@Composable
fun ChatHeaderBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(40.dp)
    ) {
        ChatHeaderBackIcon()
    }
}

@Composable
private fun ChatHeaderBackIcon() {
    Canvas(modifier = Modifier.size(24.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.78f, size.height * 0.5f)
            lineTo(size.width * 0.20f, size.height * 0.5f)
            moveTo(size.width * 0.48f, size.height * 0.20f)
            lineTo(size.width * 0.18f, size.height * 0.5f)
            lineTo(size.width * 0.48f, size.height * 0.80f)
        }
        drawPath(
            path = path,
            color = ChatHeaderIconColor,
            style = Stroke(
                width = 2.15.dp.toPx(),
                cap = StrokeCap.Square,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun ChatHeaderVideoIcon() {
    Icon(
        painter = painterResource(id = R.drawable.ic_videocam),
        contentDescription = "Video call",
        tint = ChatHeaderIconColor,
        modifier = Modifier.size(25.dp)
    )
}

@Composable
private fun ChatHeaderPhoneIcon() {
    Icon(
        painter = painterResource(id = R.drawable.ic_call),
        contentDescription = "Voice call",
        tint = ChatHeaderIconColor,
        modifier = Modifier.size(24.dp)
    )
}

@Composable
private fun ChatHeaderMoreIcon() {
    Canvas(modifier = Modifier.size(24.dp)) {
        val radius = 1.8.dp.toPx()
        val centerX = size.width / 2f
        listOf(0.25f, 0.5f, 0.75f).forEach { fraction ->
            drawCircle(
                color = ChatHeaderIconColor,
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(centerX, size.height * fraction)
            )
        }
    }
}

@Preview(
    name = "Chat Header - WhatsApp Style",
    showBackground = true,
    backgroundColor = 0xFFFFFFFF,
    widthDp = 360,
    heightDp = 120
)
@Composable
private fun ChatHeaderPreview() {
    TeddyAppTheme(darkMode = false) {
        ChatHeader(displayName = "Teddy Ahsan")
    }
}
