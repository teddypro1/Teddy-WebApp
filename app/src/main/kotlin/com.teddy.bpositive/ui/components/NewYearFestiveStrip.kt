package com.teddy.bpositive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Instant

private val TeddyNewYearStartsAt = Instant.parse("2026-12-31T12:35:00Z")
private val TeddyNewYearExpiresAt = Instant.parse("2027-01-07T12:35:00Z")

fun isTeddyNewYearWindowActive(): Boolean {
    val now = Instant.now()
    return !now.isBefore(TeddyNewYearStartsAt) && now.isBefore(TeddyNewYearExpiresAt)
}

@Composable
private fun rememberTeddyNewYearWindow(): Boolean {
    var active by remember { mutableStateOf(isTeddyNewYearWindowActive()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            active = isTeddyNewYearWindowActive()
        }
    }
    return active
}

@Composable
fun NewYearFestiveStrip(modifier: Modifier = Modifier) {
    if (!rememberTeddyNewYearWindow()) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFFF8E8),
        border = BorderStroke(1.dp, Color(0xFFE9D39C))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("✦", color = Color(0xFFB58A3B), fontSize = 16.sp)
            Text("Happy New Year 2027", color = Color(0xFF604B2A), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("· নতুন বছরের শুভেচ্ছা", color = Color(0xFF8A7046), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}
