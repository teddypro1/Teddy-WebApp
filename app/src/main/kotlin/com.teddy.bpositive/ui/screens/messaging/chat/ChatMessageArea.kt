package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.ui.theme.TeddyAppTheme

private sealed class ChatTimelineEntry {
    data class Date(val label: String) : ChatTimelineEntry()
    data class Message(
        val text: String,
        val time: String,
        val outgoing: Boolean
    ) : ChatTimelineEntry()
}

private val previewTimeline = listOf(
    ChatTimelineEntry.Date("June 23, 2026"),
    ChatTimelineEntry.Message("😂", "12:59 AM", false),
    ChatTimelineEntry.Message("Hat​​ric ta Holo na", "1:03 AM", false),
    ChatTimelineEntry.Message("Hmm", "1:04 AM", true),
    ChatTimelineEntry.Message("Ki Koy re", "3:23 PM", false),
    ChatTimelineEntry.Message("Koi", "6:50 PM", false),
    ChatTimelineEntry.Message("Ronaldo je kheltece", "11:52 PM", false),
    ChatTimelineEntry.Date("June 24, 2026"),
    ChatTimelineEntry.Message(
        "Kalke shuhdu 5 minutes e 1st goal ta dekhte paichi tarpor current chole geche tai ar dekha hoy nai, kintu ektu age highlights dekhlam! Ronaldo'r Hat-Tric ta holo na. Tobe whole team onek valo khelche.",
        "10:31 AM", true
    ),
    ChatTimelineEntry.Date("June 25, 2026"),
    ChatTimelineEntry.Message("Ei business korbo", "5:27 PM", false),
    ChatTimelineEntry.Date("June 27, 2026"),
    ChatTimelineEntry.Message("France vs Norway  ⚡😬😱", "12:03 AM", false),
    ChatTimelineEntry.Date("July 3, 2026"),
    ChatTimelineEntry.Message("Argentina 🇦🇷  🕒", "8:30 PM", true),
    ChatTimelineEntry.Date("July 4, 2026"),
    ChatTimelineEntry.Message("Jitla vlo hoto eta fir ki,,,Ami to khelai Dekhi arg er jonne", "7:44 PM", false),
    ChatTimelineEntry.Message("Johorul mamar onar kobor dico", "7:44 PM", false)
)

@Composable
fun ChatMessageArea(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 13.dp, end = 10.dp, top = 4.dp, bottom = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(previewTimeline) { entry ->
            when (entry) {
                is ChatTimelineEntry.Date -> ChatDateSeparator(date = entry.label)
                is ChatTimelineEntry.Message -> SimpleMessageCard(entry)
            }
        }
    }
}

@Composable
private fun SimpleMessageCard(message: ChatTimelineEntry.Message) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.outgoing) Alignment.End else Alignment.Start
    ) {
        Card(
            modifier = Modifier.widthIn(max = 300.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (message.outgoing) Color(0xFFE4F3E1) else Color.White
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text = message.text,
                    color = Color(0xFF202020),
                    fontSize = 16.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = message.time,
                        color = Color(0xFF777777),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Preview(
    name = "Simple Chat Message Cards",
    showBackground = true,
    widthDp = 360,
    heightDp = 720
)
@Composable
private fun ChatMessageAreaPreview() {
    TeddyAppTheme(darkMode = false) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(0.dp)
        ) {
            ChatWallpaper(modifier = Modifier.fillMaxSize())
            ChatMessageArea()
        }
    }
}
