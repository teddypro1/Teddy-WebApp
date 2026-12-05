package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import kotlin.math.ceil

/**
 * Teddy-UI's responsive incoming bubble, adapted to Teddy-WebApp's Material theme.
 * Keeps native Compose text and measures the timestamp against the final message line.
 */
@Composable
fun IncomingMessageBubble(
    message: String,
    timestamp: String,
    modifier: Modifier = Modifier,
    showTail: Boolean = true,
    tailWidth: androidx.compose.ui.unit.Dp = 8.dp
) {
    val bubbleColor = androidx.compose.ui.graphics.Color(0xFFF1F3F5)
    val messageColor = androidx.compose.ui.graphics.Color(0xFF111B21)
    val timestampColor = androidx.compose.ui.graphics.Color(0xFF667781)

    BoxWithConstraints(modifier = modifier) {
        val widthFraction = when {
            maxWidth < 600.dp -> 0.92f
            maxWidth < 840.dp -> 0.76f
            maxWidth < 1200.dp -> 0.63f
            else -> 0.55f
        }
        val responsiveMaxWidth = maxWidth * widthFraction

        Box(
            modifier = Modifier
                .widthIn(max = responsiveMaxWidth)
                .background(
                    color = bubbleColor,
                    shape = IncomingMessageBubbleShape(tailWidth = tailWidth, hasTail = showTail)
                )
                .padding(
                    start = 9.dp + if (showTail) tailWidth else 0.dp,
                    top = 7.dp,
                    end = 9.dp,
                    bottom = 7.dp
                )
        ) {
            MessageWithTimestamp(
                message = message,
                timestamp = timestamp,
                messageColor = messageColor,
                timestampColor = timestampColor
            )
        }
    }
}

/**
 * The message establishes its natural line breaks first. The timestamp is
 * placed on the final line only when it fits without moving the final word.
 */
@Composable
private fun MessageWithTimestamp(
    message: String,
    timestamp: String,
    messageColor: androidx.compose.ui.graphics.Color,
    timestampColor: androidx.compose.ui.graphics.Color
) {
    val messageStyle = TextStyle(
        fontSize = 15.5.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.008).em
    )
    val timestampStyle = TextStyle(fontSize = 11.sp, lineHeight = 16.sp)

    SubcomposeLayout { constraints ->
        var messageTextLayout: TextLayoutResult? = null

        val messagePlaceable = subcompose("message") {
            Text(
                text = message,
                color = messageColor,
                style = messageStyle,
                onTextLayout = { messageTextLayout = it }
            )
        }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

        val timestampPlaceable = subcompose("timestamp") {
            Text(
                text = timestamp,
                color = timestampColor,
                style = timestampStyle,
                maxLines = 1,
                softWrap = false
            )
        }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

        val textLayout = messageTextLayout
        val lineCount = textLayout?.lineCount ?: 1
        val lastLineIndex = (lineCount - 1).coerceAtLeast(0)
        val lastLineRight = textLayout
            ?.takeIf { it.lineCount > 0 }
            ?.getLineRight(lastLineIndex)
            ?: messagePlaceable.width.toFloat()
        val lastLineBottom = textLayout
            ?.takeIf { it.lineCount > 0 }
            ?.getLineBottom(lastLineIndex)
            ?: messagePlaceable.height.toFloat()

        val gap = 4.dp.roundToPx()
        val requiredTimestampWidth =
            ceil(lastLineRight).toInt() + gap + timestampPlaceable.width

        val timestampFits = if (lineCount == 1) {
            requiredTimestampWidth <= constraints.maxWidth
        } else {
            requiredTimestampWidth <= messagePlaceable.width
        }

        val contentWidth = when {
            timestampFits && lineCount == 1 ->
                maxOf(messagePlaceable.width, requiredTimestampWidth)
            else ->
                maxOf(messagePlaceable.width, timestampPlaceable.width)
        }

        val timestampX = contentWidth - timestampPlaceable.width
        val inlineTimestampDrop = if (timestampFits) 2.dp.roundToPx() else 0
        val timestampY = if (timestampFits) {
            (lastLineBottom.toInt() - timestampPlaceable.height + inlineTimestampDrop)
                .coerceAtLeast(0)
        } else {
            messagePlaceable.height
        }

        val contentHeight = if (timestampFits) {
            maxOf(messagePlaceable.height, timestampY + timestampPlaceable.height)
        } else {
            messagePlaceable.height + timestampPlaceable.height
        }

        val layoutWidth = contentWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val layoutHeight = contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(layoutWidth, layoutHeight) {
            messagePlaceable.placeRelative(0, 0)
            timestampPlaceable.placeRelative(timestampX, timestampY)
        }
    }
}
