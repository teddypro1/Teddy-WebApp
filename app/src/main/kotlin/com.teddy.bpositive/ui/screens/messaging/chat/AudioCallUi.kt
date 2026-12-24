package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.teddy.bpositive.messaging.domain.AudioCallDirection
import com.teddy.bpositive.messaging.domain.AudioCallStatus
import com.teddy.bpositive.messaging.media.AudioCallController
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AudioCallOverlay(
    displayName: String,
    avatarUrl: String?,
    state: AudioCallController.UiState,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onMinimize: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEnd: () -> Unit
) {
    if (!state.visible) return
    val incomingRinging = state.direction == AudioCallDirection.INCOMING &&
        state.status == AudioCallStatus.RINGING
    val ringing = state.status == AudioCallStatus.RINGING
    val connected = state.status == AudioCallStatus.CONNECTED ||
        state.status == AudioCallStatus.RECONNECTING
    val status = when {
        incomingRinging -> "Incoming audio call"
        state.direction == AudioCallDirection.OUTGOING && ringing -> "Ringing…"
        state.status == AudioCallStatus.CONNECTING -> "Connecting…"
        state.status == AudioCallStatus.RECONNECTING -> "Reconnecting…"
        state.status == AudioCallStatus.CONNECTED -> "Connected"
        else -> state.message.ifBlank { "Audio call" }
    }
    val clock = String.format(
        Locale.US, "%02d:%02d", state.elapsedSeconds / 60, state.elapsedSeconds % 60
    )

    Dialog(
        onDismissRequest = onMinimize,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF071A14)) {
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0D3022), Color(0xFF071A14), Color(0xFF04110C))
                    )
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TEDDY", color = Color(0xFF6EE7B7), fontSize = 13.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = onMinimize,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Minimize", color = Color(0xFFA7C4B4), fontSize = 12.sp)
                        }
                        Text("AUDIO CALL", color = Color(0xFFA7C4B4), fontSize = 11.sp,
                            letterSpacing = 1.5.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier.size(144.dp).clip(CircleShape)
                            .background(Color(0xFF1D4232)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = "$displayName profile photo",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text(displayName.trim().firstOrNull()?.uppercase() ?: "?",
                                color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    Text(displayName, color = Color.White, fontSize = 27.sp,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(status, color = Color(0xFF9ED9BA), fontSize = 15.sp)
                    if (connected) {
                        Spacer(Modifier.height(12.dp))
                        Text(clock, color = Color.White, fontSize = 21.sp,
                            fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
                    }
                    if (state.message.isNotBlank() && state.message != status && !ringing && !connected) {
                        Spacer(Modifier.height(8.dp))
                        Text(state.message, color = Color(0xFFFDE68A), fontSize = 12.sp,
                            textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.weight(1f))
                    if (incomingRinging) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CallAction("Decline", Color(0xFFDC4C4C), onReject)
                            CallAction("Accept", Color(0xFF16A36A), onAccept)
                        }
                    } else if (connected || state.status == AudioCallStatus.CONNECTING ||
                        (state.direction == AudioCallDirection.OUTGOING && ringing)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CallAction(if (state.muted) "Unmute" else "Mute",
                                if (state.muted) Color(0xFF16A36A) else Color(0xFF244638), onToggleMute)
                            CallAction(if (state.speaker) "Earpiece" else "Speaker",
                                if (state.speaker) Color(0xFF16A36A) else Color(0xFF244638), onToggleSpeaker)
                            CallAction("End call", Color(0xFFDC4C4C), onEnd)
                        }
                    } else {
                        CallAction("Close", Color(0xFFDC4C4C), onEnd)
                    }
                    Spacer(Modifier.height(28.dp))
                }
            }
        }
    }
}

@Composable
fun AudioCallConfirmationDialog(
    displayName: String,
    avatarUrl: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF10271E),
            shadowElevation = 24.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(76.dp).clip(CircleShape).background(Color(0xFF244638)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = "$displayName profile photo",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            displayName.trim().firstOrNull()?.uppercase() ?: "?",
                            color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("Start voice call?", color = Color.White, fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(7.dp))
                Text("Call $displayName", color = Color(0xFFB7CFC2), fontSize = 14.sp,
                    textAlign = TextAlign.Center)
                Spacer(Modifier.height(25.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel", color = Color(0xFFD2E3D9), fontSize = 14.sp)
                    }
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF18A66A), contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Call", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallAction(label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Button(
            onClick = onClick,
            modifier = Modifier.size(66.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
        ) {
            Text(
                text = when (label) {
                    "Accept" -> "✓"
                    "Decline", "End call" -> "×"
                    "Mute" -> "M"
                    "Unmute" -> "U"
                    "Speaker" -> "S"
                    "Earpiece" -> "E"
                    else -> "•"
                },
                fontSize = 24.sp, fontWeight = FontWeight.Bold
            )
        }
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

data class AudioCallHistoryRecord(
    val id: String,
    val callerId: String,
    val calleeId: String,
    val status: String,
    val createdAt: String,
    val acceptedAt: String?,
    val endedAt: String?,
    val expiresAt: String
) {
    fun effectiveStatus(): String {
        if (status == "ringing") {
            val expiry = runCatching { Instant.parse(expiresAt).toEpochMilli() }.getOrNull()
            if (expiry != null && System.currentTimeMillis() >= expiry) return "missed"
        }
        return status
    }

    fun durationLabel(): String? {
        val start = acceptedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val end = endedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val seconds = ((end.toEpochMilli() - start.toEpochMilli()) / 1000L).coerceAtLeast(0L)
        return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    }

    fun timeLabel(): String = runCatching {
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
            .withZone(ZoneId.systemDefault()).format(Instant.parse(createdAt))
    }.getOrDefault("Call")
}

@Composable
fun AudioCallHistoryBubble(
    record: AudioCallHistoryRecord,
    currentUserId: String,
    timestamp: String,
    onClick: () -> Unit = {}
) {
    val outgoing = record.callerId == currentUserId
    val status = record.effectiveStatus()
    val missed = status == "missed" && !outgoing
    val detail = record.durationLabel() ?: when (status) {
        "missed" -> "No answer"
        "rejected" -> "Declined"
        "cancelled" -> "Cancelled"
        "failed" -> "Could not connect"
        else -> "No answer"
    }
    val background = if (outgoing) Color(0xFF333333) else Color(0xFFEAF3FF)
    val primary = if (outgoing) Color.White else Color(0xFF182638)
    val secondary = if (outgoing) Color(0xFFB3B3B3) else Color(0xFF71859B)
    val iconTint = if (missed) Color(0xFFE05252) else if (outgoing) Color.White else Color(0xFF52677C)
    val iconBackground = if (outgoing) Color(0xFF242424) else Color(0xFFD7E5F3)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val fraction = when {
            maxWidth < 600.dp -> 0.92f
            maxWidth < 840.dp -> 0.76f
            maxWidth < 1200.dp -> 0.63f
            else -> 0.55f
        }
        val adaptiveMaxWidth = maxWidth * fraction

        if (outgoing) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Box(
                    modifier = Modifier
                        .widthIn(max = adaptiveMaxWidth)
                        .padding(end = 8.dp)
                        .clickable(onClick = onClick)
                ) {
                    Row(
                        modifier = Modifier
                            .background(
                                background,
                                RoundedCornerShape(
                                    topStart = 18.dp, topEnd = 4.dp,
                                    bottomStart = 18.dp, bottomEnd = 18.dp
                                )
                            )
                            .padding(start = 9.dp, top = 7.dp, end = 9.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CallHistoryIcon(missed, iconTint, iconBackground)
                        CallHistoryTextWithTimestamp(
                            detail = detail,
                            timestamp = timestamp,
                            titleColor = primary,
                            detailColor = if (missed) Color(0xFFFF8B8B) else secondary,
                            timestampColor = secondary
                        )
                    }
                    Canvas(
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp)
                            .size(width = 12.dp, height = 13.dp)
                    ) {
                        val path = Path().apply {
                            moveTo(0f, 0f)
                            lineTo(size.width, 0f)
                            cubicTo(size.width * 0.72f, size.height * 0.25f,
                                size.width * 0.30f, size.height * 0.60f, 0f, size.height)
                            close()
                        }
                        drawPath(path = path, color = background)
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                Row(
                    modifier = Modifier
                        .widthIn(max = adaptiveMaxWidth)
                        .background(
                            background,
                            IncomingMessageBubbleShape(tailWidth = 8.dp, tailHeight = 13.dp, hasTail = true)
                        )
                        .clickable(onClick = onClick)
                        .padding(start = 17.dp, top = 7.dp, end = 9.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CallHistoryIcon(missed, iconTint, iconBackground)
                    CallHistoryTextWithTimestamp(
                        detail = detail,
                        timestamp = timestamp,
                        titleColor = primary,
                        detailColor = if (missed) Color(0xFFE05252) else secondary,
                        timestampColor = secondary
                    )
                }
            }
        }
    }
}

/**
 * Uses the same measured last-line timestamp placement as the normal chat bubbles:
 * the timestamp shares the detail line only when it fits; otherwise it moves to
 * a new line, aligned to the content's trailing edge.
 */
@Composable
private fun CallHistoryTextWithTimestamp(
    detail: String,
    timestamp: String,
    titleColor: Color,
    detailColor: Color,
    timestampColor: Color
) {
    SubcomposeLayout { constraints ->
        val titlePlaceable = subcompose("call-title") {
            Text(
                text = "Voice call",
                color = titleColor,
                fontSize = 15.5.sp,
                lineHeight = 20.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

        val detailPlaceable = subcompose("call-detail") {
            Text(
                text = detail,
                color = detailColor,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1,
                softWrap = false
            )
        }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

        val timestampPlaceable = subcompose("call-timestamp") {
            Text(
                text = timestamp,
                color = timestampColor,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                softWrap = false
            )
        }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

        val gap = 4.dp.roundToPx()
        val timestampFits = detailPlaceable.width + gap + timestampPlaceable.width <= constraints.maxWidth
        val contentWidth = if (timestampFits) {
            maxOf(titlePlaceable.width, detailPlaceable.width + gap + timestampPlaceable.width)
        } else {
            maxOf(titlePlaceable.width, detailPlaceable.width, timestampPlaceable.width)
        }
        val timestampX = contentWidth - timestampPlaceable.width
        val timestampY = titlePlaceable.height + if (timestampFits) {
            (detailPlaceable.height - timestampPlaceable.height + 2.dp.roundToPx()).coerceAtLeast(0)
        } else {
            detailPlaceable.height
        }
        val contentHeight = titlePlaceable.height + detailPlaceable.height +
            if (timestampFits) 0 else timestampPlaceable.height

        val width = contentWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            // Lift only the call title and status; keep timestamp coordinates unchanged.
            val textLift = 1.dp.roundToPx()
            titlePlaceable.placeRelative(0, -textLift)
            detailPlaceable.placeRelative(0, titlePlaceable.height - textLift)
            timestampPlaceable.placeRelative(timestampX, timestampY)
        }
    }
}

@Composable
private fun CallHistoryIcon(missed: Boolean, tint: Color, background: Color) {
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (missed) Icons.Filled.CallMissed else Icons.Filled.Call,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}
