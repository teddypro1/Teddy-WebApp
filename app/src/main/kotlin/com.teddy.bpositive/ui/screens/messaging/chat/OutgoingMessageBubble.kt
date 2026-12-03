package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import com.teddy.bpositive.data.MessageDeliveryStatus

private const val WHATSAPP_DOUBLE_TICK_PATH =
    "M11.071.653a.457.457 0 0 0-.304-.102.493.493 0 0 0-.381.178l-6.19 7.636-2.405-2.272a.463.463 0 0 0-.336-.146.47.47 0 0 0-.343.146l-.311.31a.445.445 0 0 0-.14.337c0 .136.047.25.14.343l2.996 2.996a.724.724 0 0 0 .501.203.697.697 0 0 0 .546-.266l6.646-8.417a.497.497 0 0 0 .108-.299.441.441 0 0 0-.19-.374l-.337-.273zm3.621 0a.457.457 0 0 0-.304-.102.493.493 0 0 0-.381.178l-6.19 7.636-1.2-1.134-.636.784 1.491 1.491a.724.724 0 0 0 .501.203.697.697 0 0 0 .546-.266l6.646-8.417a.497.497 0 0 0 .108-.299.441.441 0 0 0-.19-.374l-.391-.273z"

/**
 * Responsive outgoing bubble mirroring the incoming bubble's width and timestamp
 * behavior. Delivery state is rendered with the shared WhatsApp-style Canvas indicator.
 */
@Composable
fun OutgoingMessageBubble(
    message: String,
    timestamp: String,
    modifier: Modifier = Modifier,
    showTail: Boolean = true,
    showStatusTicks: Boolean = false,
    statusTickColor: Color = Color(0xFF53BDEB),
    deliveryStatus: MessageDeliveryStatus? = null,
    tailWidth: Dp = 8.dp,
    tailHeight: Dp = 13.dp,
    cornerRadius: Dp = 12.dp
) {
    val isDark = isSystemInDarkTheme()
    val bubbleColor = if (isDark) Color(0xFF005C4B) else Color(0xFFD9FDD3)
    val textColor = if (isDark) Color(0xFFE9EDEF) else Color(0xFF111B21)
    val timestampColor = if (isDark) Color(0xFF8696A0) else Color(0xFF667781)
    val tickColor = statusTickColor
    val shape = remember(cornerRadius, tailWidth, tailHeight, showTail) {
        OutgoingBubbleShape(cornerRadius, tailWidth, tailHeight, showTail)
    }

    BoxWithConstraints(modifier = modifier) {
        val fraction = when {
            maxWidth < 600.dp -> 0.88f
            maxWidth < 840.dp -> 0.72f
            maxWidth < 1200.dp -> 0.60f
            else -> 0.52f
        }
        Box(
            modifier = Modifier
                .widthIn(max = maxWidth * fraction)
                .background(bubbleColor, shape)
                .padding(
                    start = 7.dp,
                    top = 5.dp,
                    end = 7.dp + if (showTail) tailWidth else 0.dp,
                    bottom = 5.dp
                )
        ) {
            OutgoingMessageWithTimestamp(
                message = message,
                timestamp = timestamp,
                messageColor = textColor,
                timestampColor = timestampColor,
                tickColor = tickColor,
                showStatusTicks = showStatusTicks,
                deliveryStatus = deliveryStatus
            )
        }
    }
}

@Composable
private fun WhatsAppDoubleTick(color: Color) {
    val path = remember {
        PathParser().parsePathString(WHATSAPP_DOUBLE_TICK_PATH).toPath()
    }
    Canvas(Modifier.size(width = 15.dp, height = 10.dp)) {
        scale(
            scaleX = size.width / 16f,
            scaleY = size.height / 11f,
            pivot = Offset.Zero
        ) {
            drawPath(path = path, color = color)
        }
    }
}

@Composable
fun MessageStatusIndicator(
    status: MessageDeliveryStatus,
    modifier: Modifier = Modifier
) {
    val tickColor = if (status == MessageDeliveryStatus.READ) Color(0xFF53BDEB)
        else Color(0xFF8696A0)

    when (status) {
        MessageDeliveryStatus.PENDING -> {
            val transition = rememberInfiniteTransition(label = "pending-message-clock")
            val angle = transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1400, easing = LinearEasing)
                ),
                label = "pending-clock-hand"
            ).value
            Canvas(modifier) {
                val stroke = (size.minDimension * 0.11f).coerceAtLeast(1f)
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    color = Color(0xFF8696A0),
                    radius = size.minDimension * 0.39f,
                    center = center,
                    style = Stroke(width = stroke)
                )
                drawLine(
                    color = Color(0xFF8696A0),
                    start = center,
                    end = Offset(center.x, center.y - size.height * 0.22f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                rotate(angle, pivot = center) {
                    drawLine(
                        color = Color(0xFF8696A0),
                        start = center,
                        end = Offset(center.x, center.y - size.height * 0.29f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        MessageDeliveryStatus.SENT -> {
            Canvas(modifier) {
                val path = Path().apply {
                    moveTo(size.width * 0.10f, size.height * 0.53f)
                    lineTo(size.width * 0.36f, size.height * 0.82f)
                    lineTo(size.width * 0.91f, size.height * 0.14f)
                }
                drawPath(
                    path = path,
                    color = tickColor,
                    style = Stroke(
                        width = (size.minDimension * 0.13f).coerceAtLeast(1f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
        MessageDeliveryStatus.DELIVERED,
        MessageDeliveryStatus.READ -> WhatsAppDoubleTick(tickColor)
    }
}

@Composable
private fun OutgoingMessageWithTimestamp(
    message: String,
    timestamp: String,
    messageColor: Color,
    timestampColor: Color,
    tickColor: Color,
    showStatusTicks: Boolean,
    deliveryStatus: MessageDeliveryStatus?
) {
    val messageStyle = TextStyle(fontSize = 14.sp, lineHeight = 16.sp)
    val timestampStyle = TextStyle(fontSize = 11.sp, lineHeight = 16.sp)

    SubcomposeLayout { constraints ->
        var textLayout: TextLayoutResult? = null
        val messagePlaceable = subcompose("message") {
            Text(message, color = messageColor, style = messageStyle, onTextLayout = { textLayout = it })
        }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

        val footerPlaceable = subcompose("timestamp-status") {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(timestamp, color = timestampColor, style = timestampStyle, maxLines = 1, softWrap = false)
                if (deliveryStatus != null || showStatusTicks) {
                    Spacer(Modifier.width(3.dp))
                    if (deliveryStatus != null) {
                        MessageStatusIndicator(
                            status = deliveryStatus,
                            modifier = Modifier.size(width = 15.dp, height = 10.dp)
                        )
                    } else {
                        WhatsAppDoubleTick(color = tickColor)
                    }
                }
            }
        }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

        val lines = textLayout?.lineCount ?: 1
        val last = (lines - 1).coerceAtLeast(0)
        val lastRight = textLayout?.takeIf { it.lineCount > 0 }?.getLineRight(last)
            ?: messagePlaceable.width.toFloat()
        val lastBottom = textLayout?.takeIf { it.lineCount > 0 }?.getLineBottom(last)
            ?: messagePlaceable.height.toFloat()
        val requiredWidth = ceil(lastRight).toInt() + 4.dp.roundToPx() + footerPlaceable.width
        val fits = if (lines == 1) requiredWidth <= constraints.maxWidth
            else requiredWidth <= messagePlaceable.width

        val contentWidth = if (fits && lines == 1) maxOf(messagePlaceable.width, requiredWidth)
            else maxOf(messagePlaceable.width, footerPlaceable.width)
        val footerX = contentWidth - footerPlaceable.width
        val footerY = if (fits) {
            (lastBottom.toInt() - footerPlaceable.height + 2.dp.roundToPx()).coerceAtLeast(0)
        } else messagePlaceable.height
        val contentHeight = if (fits) maxOf(messagePlaceable.height, footerY + footerPlaceable.height)
            else messagePlaceable.height + footerPlaceable.height

        val width = contentWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            messagePlaceable.placeRelative(0, 0)
            footerPlaceable.placeRelative(footerX, footerY)
        }
    }
}

/** Mirrored top-right tail with a rounded no-tail variant for grouped messages. */
class OutgoingBubbleShape(
    private val cornerRadius: Dp = 12.dp,
    private val tailWidth: Dp = 8.dp,
    private val tailHeight: Dp = 13.dp,
    private val hasTail: Boolean = true
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val tailW = if (hasTail) with(density) { tailWidth.toPx() }.coerceIn(1f, size.width / 3f) else 0f
        val tailH = with(density) { tailHeight.toPx() }.coerceIn(1f, size.height * 0.7f)
        val radius = with(density) { cornerRadius.toPx() }
            .coerceAtMost(minOf(size.width - tailW, size.height) / 2f)

        if (!hasTail) {
            val roundedPath = Path().apply {
                moveTo(radius, 0f)
                lineTo(size.width - radius, 0f)
                quadraticTo(size.width, 0f, size.width, radius)
                lineTo(size.width, size.height - radius)
                quadraticTo(size.width, size.height, size.width - radius, size.height)
                lineTo(radius, size.height)
                quadraticTo(0f, size.height, 0f, size.height - radius)
                lineTo(0f, radius)
                quadraticTo(0f, 0f, radius, 0f)
                close()
            }
            return Outline.Generic(roundedPath)
        }

        val sx = tailW / 8f
        val sy = tailH / 13f
        val path = Path().apply {
            moveTo(radius, 0f)
            lineTo(size.width - 2.812f * sx, 0f)
            cubicTo(
                size.width - 1.042f * sx, 0f,
                size.width - 0.474f * sx, 1.156f * sy,
                size.width - 1.533f * sx, 2.568f * sy
            )
            lineTo(size.width - tailW, 11.193f * sy)
            lineTo(size.width - tailW, size.height - radius)
            quadraticTo(size.width - tailW, size.height, size.width - tailW - radius, size.height)
            lineTo(radius, size.height)
            quadraticTo(0f, size.height, 0f, size.height - radius)
            lineTo(0f, radius)
            quadraticTo(0f, 0f, radius, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}
