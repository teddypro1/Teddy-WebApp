package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * Incoming bubble silhouette with an optional 8x13 reference tail.
 * A tail-less bubble keeps a fully rounded body for consecutive messages.
 */
class IncomingMessageBubbleShape(
    private val cornerRadius: Dp = 12.dp,
    private val tailWidth: Dp = 8.dp,
    private val tailHeight: Dp = 13.dp,
    private val hasTail: Boolean = true
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val tailW = if (hasTail) {
            with(density) { tailWidth.toPx() }.coerceIn(1f, size.width / 3f)
        } else 0f
        val tailH = with(density) { tailHeight.toPx() }
            .coerceIn(1f, size.height * 0.7f)
        val bodyWidth = (size.width - tailW).coerceAtLeast(1f)
        val radius = with(density) { cornerRadius.toPx() }
            .coerceAtMost(minOf(bodyWidth, size.height) / 2f)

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
            moveTo(tailW, 0f)
            lineTo(size.width - radius, 0f)
            quadraticTo(size.width, 0f, size.width, radius)
            lineTo(size.width, size.height - radius)
            quadraticTo(size.width, size.height, size.width - radius, size.height)
            lineTo(tailW + radius, size.height)
            quadraticTo(tailW, size.height, tailW, size.height - radius)
            lineTo(tailW, 11.193f * sy)
            lineTo(1.533f * sx, 2.568f * sy)
            cubicTo(
                0.474f * sx, 1.156f * sy,
                1.042f * sx, 0f,
                2.812f * sx, 0f
            )
            lineTo(tailW, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}
