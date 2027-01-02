package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.Velocity
import kotlin.math.roundToInt

/**
 * Elastic overscroll for the reversed chat list. Nothing is scaled, so text stays
 * sharp: only the spacing between items opens up. The item at the edge being
 * pulled stays in place, so no gap appears at either end.
 */
class ChatBounceOverscroll : OverscrollEffect {
    // Positive: pulling down at the oldest end. Negative: pushing up at the newest end.
    private var offsetY by mutableFloatStateOf(0f)
    private var generation = 0

    /** Apply to each list item; [index] is its index in the LazyColumn. */
    fun itemModifier(listState: LazyListState, index: Int): Modifier = Modifier.graphicsLayer {
        val offset = offsetY
        translationY = if (offset == 0f) 0f else {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == index }
            val height = info.viewportSize.height
            if (item == null || height <= 0) 0f else {
                // Distance of this item from the edge that stays fixed.
                val distance = if (offset < 0f) {
                    item.offset
                } else {
                    info.viewportEndOffset - info.afterContentPadding - item.offset - item.size
                }
                val fraction = (distance.toFloat() / height).coerceIn(0f, 1f)
                // Whole pixels keep the glyphs from shimmering.
                (offset * STRETCH_FACTOR * fraction).roundToInt().toFloat()
            }
        }
    }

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

    // The effect is drawn by itemModifier, so the list itself is left untouched.
    override val node: DelegatableNode = object : Modifier.Node() {}

    private companion object {
        const val DRAG_RESISTANCE = 0.35f
        const val FLING_RESISTANCE = 0.15f
        const val MAX_OFFSET_PX = 240f
        const val STRETCH_FACTOR = 0.2f // raise for a stronger stretch
    }
}
