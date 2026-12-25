package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The single visual shell used by every row in the chat timeline.
 * Message text, delivery state, and call details are content only; direction,
 * width, padding, corner geometry, and tail are owned here.
 */
@Composable
fun ChatBubbleContainer(
    isOutgoing: Boolean,
    modifier: Modifier = Modifier,
    showTail: Boolean = true,
    tailWidth: Dp = 8.dp,
    tailHeight: Dp = 13.dp,
    cornerRadius: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val bubbleColor = if (isOutgoing) Color(0xFF333333) else Color(0xFFEAF3FF)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val containerMaxWidth = maxWidth
        val widthFraction = when {
            maxWidth < 600.dp -> 0.92f
            maxWidth < 840.dp -> 0.76f
            maxWidth < 1200.dp -> 0.63f
            else -> 0.55f
        }
        val shape = if (isOutgoing) {
            RoundedCornerShape(
                topStart = cornerRadius,
                topEnd = if (showTail) 4.dp else cornerRadius,
                bottomStart = cornerRadius,
                bottomEnd = cornerRadius
            )
        } else {
            IncomingMessageBubbleShape(
                cornerRadius = cornerRadius,
                tailWidth = tailWidth,
                tailHeight = tailHeight,
                hasTail = showTail
            )
        }

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = containerMaxWidth * widthFraction)
                    // Keep the tail in the same measured gutter as the original
                    // outgoing bubble: the bubble body ends before this gutter,
                    // while the tail overlaps the body by exactly 4.dp.
                    .then(if (isOutgoing && showTail) Modifier.padding(end = tailWidth) else Modifier)
            ) {
                Box(
                    modifier = Modifier
                        .background(bubbleColor, shape)
                        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                        .padding(
                            start = if (!isOutgoing && showTail) 9.dp + tailWidth else 9.dp,
                            top = 7.dp,
                            end = 9.dp,
                            bottom = 7.dp
                        ),
                    content = content
                )

                if (isOutgoing && showTail) {
                    Canvas(
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = tailWidth)
                            .size(width = tailWidth + 4.dp, height = tailHeight)
                    ) {
                        val path = Path().apply {
                            moveTo(0f, 0f)
                            lineTo(size.width, 0f)
                            cubicTo(
                                size.width * 0.72f, size.height * 0.25f,
                                size.width * 0.30f, size.height * 0.60f,
                                0f, size.height
                            )
                            close()
                        }
                        drawPath(path = path, color = bubbleColor)
                    }
                }
            }
        }
    }
}
