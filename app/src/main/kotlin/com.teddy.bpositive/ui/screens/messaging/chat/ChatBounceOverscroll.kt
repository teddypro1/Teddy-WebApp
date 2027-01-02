package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity

/**
 * Spring overscroll for the chat list. Both ends use the same anchored stretch:
 * the oldest end stretches down from the top, and the newest end stretches up from the bottom.
 */
class ChatBounceOverscroll : OverscrollEffect {
    private var offsetY by mutableFloatStateOf(0f)
    private var generation = 0

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset
    ): Offset {
        if (source != NestedScrollSource.UserInput) return performScroll(delta)
        generation++ // a new drag stops any running spring

        // Dragging back first unwinds the existing bounce.
        var used = 0f
        val current = offsetY
        if (current != 0f && delta.y * current < 0f) {
            val next = current + delta.y
            if (next * current <= 0f) {
                used = -current
                offsetY = 0f
            } else {
                used = delta.y
                offsetY = next
            }
        }

        val remaining = Offset(delta.x, delta.y - used)
        val scrolled = performScroll(remaining)
        val leftover = remaining.y - scrolled.y
        if (leftover > 0.5f || leftover < -0.5f) {
            offsetY = (offsetY + leftover * DRAG_RESISTANCE).coerceIn(-MAX_OFFSET_PX, MAX_OFFSET_PX)
        }
        return Offset(scrolled.x, used + scrolled.y + leftover)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity
    ) {
        val consumed = performFling(velocity)
        val run = ++generation
        animate(
            initialValue = offsetY,
            targetValue = 0f,
            initialVelocity = (velocity.y - consumed.y) * FLING_RESISTANCE,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ) { value, _ ->
            if (run == generation) offsetY = value
        }
    }

    override val isInProgress: Boolean
        get() = offsetY != 0f

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(
            measurable: Measurable,
            constraints: Constraints
        ): MeasureResult {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) {
                placeable.placeWithLayer(0, 0) {
                    val offset = offsetY
                    val stretching = offset != 0f && placeable.height > 0
                    // Use the same offscreen-rendered stretch at both ends to avoid text shimmer.
                    compositingStrategy =
                        if (stretching) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                    if (stretching && offset < 0f) {
                        // Newest end: keep the bottom edge fixed and stretch upwards.
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        scaleY = 1f - offset / placeable.height * STRETCH_FACTOR
                        translationY = 0f
                    } else if (stretching) {
                        // Oldest end: keep the top edge fixed and stretch downwards.
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        scaleY = 1f + offset / placeable.height * STRETCH_FACTOR
                        translationY = 0f
                    } else {
                        transformOrigin = TransformOrigin.Center
                        scaleY = 1f
                        translationY = 0f
                    }
                }
            }
        }
    }

    private companion object {
        const val DRAG_RESISTANCE = 0.35f
        const val FLING_RESISTANCE = 0.15f
        const val STRETCH_FACTOR = 0.2f // raise for a stronger stretch at the newest end
        const val MAX_OFFSET_PX = 80f * 3f // capped visual displacement; 80dp at common density
    }
}
