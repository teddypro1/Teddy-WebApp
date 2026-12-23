package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
    val clock = if (ringing) {
        val seconds = state.ringingSecondsRemaining.coerceIn(0, 45)
        String.format(Locale.US, "00:%02d", seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", state.elapsedSeconds / 60, state.elapsedSeconds % 60)
    }

    Dialog(
        onDismissRequest = onEnd,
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
                    Spacer(Modifier.height(12.dp))
                    Text(clock, color = Color.White, fontSize = 21.sp,
                        fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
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
fun AudioCallHistoryStrip(records: List<AudioCallHistoryRecord>, currentUserId: String) {
    if (records.isEmpty()) return
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Recent calls", color = Color(0xFF557365), fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
        records.take(3).forEach { record ->
            val outgoing = record.callerId == currentUserId
            val effectiveStatus = record.effectiveStatus()
            val missed = effectiveStatus == "missed" || (!outgoing && effectiveStatus == "rejected")
            val title = when {
                effectiveStatus == "missed" -> "Missed call"
                effectiveStatus == "rejected" && outgoing -> "Call declined"
                effectiveStatus == "rejected" -> "Declined call"
                effectiveStatus == "cancelled" -> "Cancelled call"
                effectiveStatus == "failed" -> "Call failed"
                outgoing -> "Outgoing call"
                else -> "Incoming call"
            }
            val detail = record.durationLabel()?.let { "Duration $it" } ?: when (effectiveStatus) {
                "connected", "connecting", "reconnecting" -> "Call in progress"
                "ended" -> "Call ended"
                else -> title
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF2F8F4)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(if (missed) "↙" else if (outgoing) "↗" else "↙",
                        color = if (missed) Color(0xFFCC4242) else Color(0xFF13865A),
                        fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, color = Color(0xFF17251D), fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold)
                        Text(detail, color = Color(0xFF60766A), fontSize = 11.sp)
                    }
                    Text(record.timeLabel(), color = Color(0xFF60766A), fontSize = 11.sp)
                }
            }
        }
    }
}
