package com.teddy.bpositive.ui.screens

import androidx.compose.ui.tooling.preview.Preview
import com.teddy.bpositive.ui.theme.TeddyAppTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    onOpenNotes: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    // Match the app's emerald navigation identity without changing the global theme.
    val emerald = Color(0xFF34D399)
    val pageBackground = if (isDark) Color(0xFF071A14) else Color(0xFFF2F9F5)
    val cardBackground = if (isDark) Color(0xFF10271F) else Color(0xFFFFFFFF)
    val softSurface = if (isDark) Color(0xFF17372B) else Color(0xFFE5F3EB)
    val primaryText = if (isDark) Color(0xFFE8F5ED) else Color(0xFF123328)
    val secondaryText = if (isDark) Color(0xFFA7C4B4) else Color(0xFF587568)
    val outline = if (isDark) Color(0xFF28513F) else Color(0xFFCDE5D7)
    val heroStart = if (isDark) Color(0xFF064E3B) else Color(0xFF047857)
    val heroEnd = if (isDark) Color(0xFF047857) else Color(0xFF059669)
    val actionColor = if (isDark) emerald else Color(0xFF047857)
    val actionContent = if (isDark) Color(0xFF06251A) else Color.White

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBackground)
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(heroStart, heroEnd)))
                .padding(horizontal = 24.dp, vertical = 26.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 34.dp, y = (-42).dp)
                    .size(154.dp)
                    .background(Color.White.copy(alpha = 0.09f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 18.dp, y = 42.dp)
                    .size(104.dp)
                    .background(Color.White.copy(alpha = 0.07f), CircleShape)
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Text(
                        text = "TEDDY WORKSPACE",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "A little space\nfor big ideas.",
                    color = Color.White,
                    fontSize = 31.sp,
                    lineHeight = 37.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Keep your thoughts clear and your work in one place.",
                    color = Color.White.copy(alpha = 0.86f),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.widthIn(max = 270.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = "Your tools",
                color = primaryText,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Everything you need to stay organized.",
                color = secondaryText,
                fontSize = 13.sp
            )
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, outline, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = cardBackground),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(softSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "▤",
                            color = actionColor,
                            fontSize = 29.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Notes",
                            color = primaryText,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Capture and organize your ideas",
                            color = secondaryText,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "01",
                        color = actionColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Save useful information, revisit your thoughts, and keep everything easy to find.",
                    color = secondaryText,
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                )
                Button(
                    onClick = onOpenNotes,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = actionColor,
                        contentColor = actionContent
                    )
                ) {
                    Text("Open Notes", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text("→", fontSize = 18.sp)
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = softSurface,
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("✦", color = actionColor, fontSize = 20.sp)
                Spacer(Modifier.width(11.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Make space for what matters.",
                        color = primaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Your workspace is ready whenever you are.",
                        color = secondaryText,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, name = "Home Screen Emerald")
@Composable
private fun HomeScreenPreview() {
    TeddyAppTheme(darkMode = false) {
        HomeScreen(contentPadding = PaddingValues(0.dp), onOpenNotes = {})
    }
}

@Preview(showBackground = true, name = "Home Screen Emerald Dark")
@Composable
private fun HomeScreenDarkPreview() {
    TeddyAppTheme(darkMode = true) {
        HomeScreen(contentPadding = PaddingValues(0.dp), onOpenNotes = {})
    }
}
