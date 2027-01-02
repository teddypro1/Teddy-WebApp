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
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity

/**
 * Spring overscroll that only moves the list. Unlike the Android stretch effect
 * it never scales the content, so text stays sharp.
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
            // Never below zero: moving the list up would open a gap under the newest message.
            offsetY = (offsetY + leftover * DRAG_RESISTANCE).coerceIn(0f, MAX_OFFSET_PX)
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
            // A fling into the newest end must not push the list up either.
            if (run == generation) offsetY = value.coerceAtLeast(0f)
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
                placeable.placeWithLayer(0, 0) { translationY = offsetY }
            }
        }
    }

    private companion object {
        const val DRAG_RESISTANCE = 0.35f
        const val FLING_RESISTANCE = 0.15f
        const val MAX_OFFSET_PX = 80f * 3f // capped visual displacement; 80dp at common density
    }
}
