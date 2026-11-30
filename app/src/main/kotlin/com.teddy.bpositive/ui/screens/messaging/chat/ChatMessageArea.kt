package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import com.teddy.bpositive.ui.theme.TeddyAppTheme

private val IncomingBubble = Color(0xFFFFFFFF)
private val OutgoingBubble = Color(0xFFD9FDD3)
private val MessageText = Color(0xFF111111)
private val MessageMeta = Color(0xFF777777)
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
    // The preview timeline is intentionally small and static. Use a regular
    // scrollable Column to isolate LazyColumn item/layout behavior while
    // validating that every sample entry is visibly composed.
    Column(
        modifier = modifier
            .fillMaxSize()
            .zIndex(1f)
            .verticalScroll(rememberScrollState())
            .padding(start = 13.dp, end = 10.dp, top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        previewTimeline.forEach { entry ->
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
            Surface(
                modifier = Modifier.widthIn(max = maximumBubbleWidth),
                color = if (message.outgoing) OutgoingBubble else IncomingBubble,
                shape = chatBubbleShape(message.outgoing),
                shadowElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = if (message.outgoing) 8.dp else 13.dp,
                        end = if (message.outgoing) 13.dp else 8.dp,
                        top = 5.dp,
                        bottom = 4.dp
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
                                    .height(38.dp)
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

/**
 * Metadata is inline with the message text. It stays at the end of a short
 * message line and naturally drops to the final line when a message wraps.
 * The placeholder width is calculated from the actual time and tick content,
 * avoiding both clipping and a full-width metadata row.
 */
@Composable
private fun MessageTextWithMetadata(message: ChatTimelineEntry.Message) {
    val metadataWidthSp =
        (message.time.length * 6.1f) +
            if (message.outgoing && message.showDoubleTick) 17f else 0f

    val inlineContent = mapOf(
        "message_metadata" to InlineTextContent(
            placeholder = Placeholder(
                width = (metadataWidthSp + 4f).sp,
                height = 14.sp,
                placeholderVerticalAlign = PlaceholderVerticalAlign.TextBottom
            )
        ) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    message.time,
                    color = MessageMeta,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    softWrap = false
                )
                if (message.outgoing && message.showDoubleTick) {
                    Text(
                        "✓✓",
                        color = MessageTick,
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    )

    val annotatedMessage = buildAnnotatedString {
        append(message.text)
        append("  ")
        appendInlineContent("message_metadata", "[metadata]")
    }

    BasicText(
        text = annotatedMessage,
        inlineContent = inlineContent,
        style = TextStyle(
            color = MessageText,
            fontSize = 16.sp,
            lineHeight = 20.sp
        )
    )
}

/** One continuous bubble silhouette with a small, curved WhatsApp-style tail. */
@Composable
private fun chatBubbleShape(outgoing: Boolean): androidx.compose.ui.graphics.Shape {
    val density = LocalDensity.current
    val tailWidth = with(density) { 6.dp.toPx() }
    val radius = with(density) { 8.dp.toPx() }
    val tailHeight = with(density) { 9.dp.toPx() }
    val oneDp = with(density) { 1.dp.toPx() }
    val twoDp = with(density) { 2.dp.toPx() }

    return GenericShape { size, _ ->
        val path = Path()

        if (!outgoing) {
            // Incoming tail: top-left, curving outward then back into the body.
            path.moveTo(tailWidth + radius, 0f)
            path.lineTo(size.width - radius, 0f)
            path.quadraticTo(size.width, 0f, size.width, radius)
            path.lineTo(size.width, size.height - radius)
            path.quadraticTo(size.width, size.height, size.width - radius, size.height)
            path.lineTo(tailWidth + radius, size.height)
            path.quadraticTo(tailWidth, size.height, tailWidth, size.height - radius)
            path.lineTo(tailWidth, radius + tailHeight)
            path.cubicTo(tailWidth, radius + twoDp, 0f, radius, 0f, radius + oneDp)
            path.cubicTo(oneDp, radius - twoDp, tailWidth / 2f, oneDp, tailWidth + radius, 0f)
        } else {
            // Outgoing tail: mirrored at the top-right.
            path.moveTo(radius, 0f)
            path.lineTo(size.width - tailWidth - radius, 0f)
            path.cubicTo(size.width - tailWidth / 2f, oneDp, size.width - oneDp, radius - twoDp, size.width, radius + oneDp)
            path.cubicTo(size.width - twoDp, radius, size.width - tailWidth, radius + twoDp, size.width - tailWidth, radius + tailHeight)
            path.lineTo(size.width - tailWidth, size.height - radius)
            path.quadraticTo(size.width - tailWidth, size.height, size.width - tailWidth - radius, size.height)
            path.lineTo(radius, size.height)
            path.quadraticTo(0f, size.height, 0f, size.height - radius)
            path.lineTo(0f, radius)
            path.quadraticTo(0f, 0f, radius, 0f)
        }
        path.close()
    }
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
