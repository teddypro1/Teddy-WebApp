package com.teddy.bpositive.ui.screens.messaging.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.teddy.bpositive.ui.theme.TeddyAppTheme

/**
 * UI container for the scrollable conversation message area.
 *
 * This file is intentionally a structural placeholder for now.
 * Message bubbles, sample content, scrolling and dynamic message states
 * will be implemented after the visual reference is reviewed.
 * No repository, backend or message data logic belongs in this component.
 */
@Composable
fun ChatMessageArea(
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize())
}

@Preview(showBackground = true, name = "Chat Message Area")
@Composable
private fun ChatMessageAreaPreview() {
    TeddyAppTheme {
        ChatMessageArea()
    }
}
