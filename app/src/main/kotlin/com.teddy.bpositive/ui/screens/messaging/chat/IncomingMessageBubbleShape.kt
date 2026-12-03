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
 * Incoming chat bubble silhouette based on the supplied 8x13 SVG tail geometry.
 * The tail and rounded body are drawn as one continuous Compose path.
 */
class IncomingMessageBubbleShape(
    private val cornerRadius: Dp = 12.dp,
    private val tailWidth: Dp = 8.dp,
    private val tailHeight: Dp = 13.dp
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val tailW = with(density) { tailWidth.toPx() }
            .coerceIn(1f, size.width / 3f)
        val tailH = with(density) { tailHeight.toPx() }
            .coerceIn(1f, size.height * 0.7f)

        val bodyWidth = (size.width - tailW).coerceAtLeast(1f)
        val radius = with(density) { cornerRadius.toPx() }
            .coerceAtMost(minOf(bodyWidth, size.height) / 2f)

        val tailScaleX = tailW / 8f
        val tailScaleY = tailH / 13f

        val path = Path().apply {
            moveTo(tailW, 0f)
            lineTo(size.width - radius, 0f)
            quadraticTo(size.width, 0f, size.width, radius)
            lineTo(size.width, size.height - radius)
            quadraticTo(
                size.width,
                size.height,
                size.width - radius,
                size.height
            )
            lineTo(tailW + radius, size.height)
            quadraticTo(
                tailW,
                size.height,
                tailW,
                size.height - radius
            )

            // Trace the reference SVG curve backwards from the body attachment.
            lineTo(tailW, 11.193f * tailScaleY)
            lineTo(1.533f * tailScaleX, 2.568f * tailScaleY)
            cubicTo(
                0.474f * tailScaleX,
                1.156f * tailScaleY,
                1.042f * tailScaleX,
                0f,
                2.812f * tailScaleX,
                0f
            )
            lineTo(tailW, 0f)
            close()
        }

        return Outline.Generic(path)
    }
}
