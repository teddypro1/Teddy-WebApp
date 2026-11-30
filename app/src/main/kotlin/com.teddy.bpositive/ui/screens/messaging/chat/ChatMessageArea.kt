package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.ui.theme.TeddyAppTheme

private val IncomingBubbleColor = Color(0xFFEDEDED)
private val OutgoingBubbleColor = Color(0xFFD9FDD3)
private val MessageTextColor = Color(0xFF111B21)
private val MessageTimeColor = Color(0xFF667781)
private val MessageTickColor = Color(0xFF53BDEB)

@Composable
fun ChatMessageArea(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp)
    ) {
        Box(
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text(
                text = "Today",
                modifier = Modifier
                    .drawBehind {
                        drawRoundRect(
                            color = Color(0xFFF5F5F5),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                8.dp.toPx()
                            )
                        )
                    }
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                color = MessageTimeColor,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.Start
        ) {
            Column {
                MessageBubble(
                    text = "Swipe left or right to preview more themes 🎨✨",
                    time = "4:34 PM",
                    outgoing = false
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.End
                ) {
                    MessageBubble(
                        text = "This will replace your existing default chat theme. Only you see your chat themes.",
                        time = "4:34 PM",
                        outgoing = true
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    text: String,
    time: String,
    outgoing: Boolean
) {
    Column(
        modifier = Modifier
            .widthIn(max = 300.dp)
            .drawBehind {
                val tailWidth = 8.dp.toPx()
                val tailHeight = 10.dp.toPx()
                val radius = 9.dp.toPx()
                val path = Path().apply {
                    if (outgoing) {
                        moveTo(0f, 0f)
                        lineTo(size.width - tailWidth, 0f)
                        lineTo(size.width, tailHeight)
                        lineTo(size.width, size.height - radius)
                        quadraticTo(
                            size.width,
                            size.height,
                            size.width - radius,
                            size.height
                        )
                        lineTo(radius, size.height)
                        quadraticTo(0f, size.height, 0f, size.height - radius)
                        lineTo(0f, radius)
                        quadraticTo(0f, 0f, radius, 0f)
                    } else {
                        moveTo(tailWidth, 0f)
                        lineTo(size.width - radius, 0f)
                        quadraticTo(size.width, 0f, size.width, radius)
                        lineTo(size.width, size.height - radius)
                        quadraticTo(
                            size.width,
                            size.height,
                            size.width - radius,
                            size.height
                        )
                        lineTo(radius, size.height)
                        quadraticTo(0f, size.height, 0f, size.height - radius)
                        lineTo(0f, tailHeight)
                        lineTo(tailWidth, 0f)
                    }
                    close()
                }
                drawPath(
                    path = path,
                    color = if (outgoing) OutgoingBubbleColor else IncomingBubbleColor
                )
            }
            .padding(
                start = 11.dp,
                end = 9.dp,
                top = 6.dp,
                bottom = 4.dp
            )
    ) {
        Text(
            text = text,
            color = MessageTextColor,
            fontSize = 16.sp,
            lineHeight = 21.sp
        )

        Row(
            modifier = Modifier.align(Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = time,
                color = MessageTimeColor,
                fontSize = 11.sp
            )
            if (outgoing) {
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "✓✓",
                    color = MessageTickColor,
                    fontSize = 12.sp,
                    lineHeight = 12.sp
                )
            }
        }
    }
}

@Preview(
    name = "WhatsApp Theme Preview - Two Messages",
    showBackground = true,
    widthDp = 360,
    heightDp = 720
)
@Composable
private fun ChatMessageAreaPreview() {
    TeddyAppTheme(darkMode = false) {
        Box(modifier = Modifier.fillMaxSize()) {
            ChatWallpaper(modifier = Modifier.fillMaxSize())
            ChatMessageArea()
        }
    }
}
