package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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

@Composable
fun ChatMessageArea(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        SingleMessageBubble()
    }
}

@Composable
private fun SingleMessageBubble() {
    Column(
        modifier = Modifier
            .widthIn(max = 300.dp)
            .drawBehind {
                val tailWidth = 10.dp.toPx()
                val tailHeight = 18.dp.toPx()
                val radius = 9.dp.toPx()
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width - radius, 0f)
                    quadraticTo(size.width, 0f, size.width, radius)
                    lineTo(size.width, size.height - radius)
                    quadraticTo(
                        size.width,
                        size.height,
                        size.width - radius,
                        size.height
                    )
                    lineTo(tailWidth + radius, size.height)
                    quadraticTo(
                        tailWidth,
                        size.height,
                        tailWidth,
                        size.height - radius
                    )
                    lineTo(tailWidth, tailHeight)
                    cubicTo(
                        tailWidth,
                        tailHeight * 0.58f,
                        tailWidth * 0.5f,
                        0f,
                        0f,
                        0f
                    )
                    close()
                }
                drawPath(path = path, color = Color.White)
            }
            .padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 7.dp)
    ) {
        Text(
            text = "Hello! How are you?",
            color = Color(0xFF202020),
            fontSize = 16.sp,
            lineHeight = 21.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End
        ) {
            Text(
                text = "10:31 AM",
                color = Color(0xFF7A7A7A),
                fontSize = 11.sp
            )
        }
    }
}

@Preview(
    name = "Single WhatsApp Style Message Bubble",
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
