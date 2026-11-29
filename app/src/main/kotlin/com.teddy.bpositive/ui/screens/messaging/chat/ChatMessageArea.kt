package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.inlineContent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.text.InlineTextContent
import com.teddy.bpositive.ui.theme.TeddyAppTheme

private val IncomingBubble = Color(0xFFFFFFFF)
private val OutgoingBubble = Color(0xFFD9FDD3)
private val MessageText = Color(0xFF111B21)
private val MessageMeta = Color(0xFF667781)
private val MessageTick = Color(0xFF53BDEB)
private val ReplyAccent = Color(0xFF6B55C7)
private val ReplySurface = Color(0xFFEAF0F2)

private sealed class ChatTimelineEntry {
    data class Date(val label: String) : ChatTimelineEntry()
    data class Message(
        val text: String,
        val time: String,
        val outgoing: Boolean,
        val quotedText: String? = null,
        val reaction: String? = null,
        val showDoubleTick: Boolean = false
    ) : ChatTimelineEntry()
}

private val previewTimeline = listOf(
    ChatTimelineEntry.Date("June 23, 2026"),
    ChatTimelineEntry.Message("😂", "12:59 AM", false),
    ChatTimelineEntry.Message("Hat​​ric ta Holo na", "1:03 AM", false),
    ChatTimelineEntry.Message("Hmm", "1:04 AM", true, quotedText = "Hat​​ric ta Holo na", showDoubleTick = true),
    ChatTimelineEntry.Message("Ki Koy re", "3:23 PM", false),
    ChatTimelineEntry.Message("Koi", "6:50 PM", false),
    ChatTimelineEntry.Message("Ronaldo je kheltece", "11:52 PM", false),
    ChatTimelineEntry.Date("June 24, 2026"),
    ChatTimelineEntry.Message(
        "Kalke shuhdu 5 minutes e 1st goal ta dekhte paichi tarpor current chole geche tai ar dekha hoy nai, kintu ektu age highlights dekhlam! Ronaldo'r Hat-Tric ta holo na. Tobe whole team onek valo khelche.",
        "10:31 AM", true, showDoubleTick = true, reaction = "😮"
    ),
    ChatTimelineEntry.Date("June 25, 2026"),
    ChatTimelineEntry.Message("Ei business korbo", "5:27 PM", false),
    ChatTimelineEntry.Date("June 27, 2026"),
    ChatTimelineEntry.Message("France vs Norway  ⚡😬😱", "12:03 AM", false),
    ChatTimelineEntry.Date("July 3, 2026"),
    ChatTimelineEntry.Message("Argentina 🇦🇷  🕒", "8:30 PM", true, showDoubleTick = true, reaction = "😮"),
    ChatTimelineEntry.Date("July 4, 2026"),
    ChatTimelineEntry.Message("Jitla vlo hoto eta fir ki,,,Ami to khelai Dekhi arg er jonne", "7:44 PM", false),
    ChatTimelineEntry.Message("Johorul mamar onar kobor dico", "7:44 PM", false, reaction = "🙄")
)

@Composable
fun ChatMessageArea(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 10.dp, end = 10.dp, top = 4.dp, bottom = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items(previewTimeline) { entry ->
            when (entry) {
                is ChatTimelineEntry.Date -> ChatDateSeparator(date = entry.label)
                is ChatTimelineEntry.Message -> ChatMessageBubble(entry)
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(message: ChatTimelineEntry.Message) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maximumBubbleWidth = maxWidth * 0.88f
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = if (message.outgoing) Alignment.End else Alignment.Start
        ) {
            Box(modifier = Modifier.widthIn(max = maximumBubbleWidth)) {
                Surface(
                    color = if (message.outgoing) OutgoingBubble else IncomingBubble,
                    shape = RoundedCornerShape(
                        topStart = if (message.outgoing) 8.dp else 4.dp,
                        topEnd = if (message.outgoing) 4.dp else 8.dp,
                        bottomStart = 8.dp,
                        bottomEnd = 8.dp
                    ),
                    shadowElevation = 0.35.dp
                ) {
                    Column(
                        modifier = Modifier.padding(
                            start = 10.dp, end = 8.dp, top = 5.dp, bottom = 4.dp
                        )
                    ) {
                        message.quotedText?.let { quoted ->
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier
                                    .background(ReplySurface, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 7.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 7.dp)
                                        .width(3.dp)
                                        .size(width = 3.dp, height = 38.dp)
                                        .background(ReplyAccent, RoundedCornerShape(2.dp))
                                )
                                Column {
                                    Text("Tasdit", color = ReplyAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(quoted, color = MessageMeta, fontSize = 13.sp, maxLines = 2)
                                }
                            }
                        }

                        MessageTextWithMetadata(message)
                    }
                }

                // A small curved flap is drawn outside the bubble edge, not cut into its outline.
                if (message.outgoing) {
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 6.dp, y = 0.dp)
                            .size(width = 8.dp, height = 12.dp)
                    ) {
                        val p = Path().apply {
                            moveTo(0f, 0f)
                            cubicTo(size.width * 0.2f, size.height * 0.55f, size.width * 0.55f, size.height * 0.9f, size.width, size.height)
                            cubicTo(size.width * 0.72f, size.height * 0.48f, size.width * 0.42f, size.height * 0.08f, 0f, 0f)
                            close()
                        }
                        drawPath(p, OutgoingBubble)
                    }
                } else {
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = (-6).dp, y = 0.dp)
                            .size(width = 8.dp, height = 12.dp)
                    ) {
                        val p = Path().apply {
                            moveTo(size.width, 0f)
                            cubicTo(size.width * 0.8f, size.height * 0.55f, size.width * 0.45f, size.height * 0.9f, 0f, size.height)
                            cubicTo(size.width * 0.28f, size.height * 0.48f, size.width * 0.58f, size.height * 0.08f, size.width, 0f)
                            close()
                        }
                        drawPath(p, IncomingBubble)
                    }
                }
            }

            message.reaction?.let { emoji ->
                Surface(
                    modifier = Modifier.padding(
                        start = if (message.outgoing) 0.dp else 12.dp,
                        end = if (message.outgoing) 12.dp else 0.dp,
                        top = 1.dp
                    ),
                    color = Color.White,
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 1.dp
                ) {
                    Text(emoji, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun MessageTextWithMetadata(message: ChatTimelineEntry.Message) {
    val metadataWidth = if (message.outgoing && message.showDoubleTick) 66.sp else 48.sp
    val inlineContent = mapOf(
        "message_metadata" to InlineTextContent(
            placeholder = Placeholder(
                width = metadataWidth,
                height = 14.sp,
                placeholderVerticalAlign = PlaceholderVerticalAlign.TextBottom
            )
        ) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(message.time, color = MessageMeta, fontSize = 11.sp, maxLines = 1)
                if (message.outgoing && message.showDoubleTick) {
                    Text("✓✓", color = MessageTick, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    )
    val annotated = buildAnnotatedString {
        append(message.text)
        append("  ")
        appendInlineContent("message_metadata", "[time]")
    }
    BasicText(
        text = annotated,
        inlineContent = inlineContent,
        style = TextStyle(
            color = MessageText,
            fontSize = 16.sp,
            lineHeight = 20.sp
        )
    )
}

@Preview(
    name = "Chat Message Area - WhatsApp Style",
    showBackground = true,
    widthDp = 360,
    heightDp = 720
)
@Composable
private fun ChatMessageAreaPreview() {
    TeddyAppTheme(darkMode = false) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFFF7F2EA))) {
            ChatWallpaper(modifier = Modifier.fillMaxSize())
            ChatMessageArea()
        }
    }
}
