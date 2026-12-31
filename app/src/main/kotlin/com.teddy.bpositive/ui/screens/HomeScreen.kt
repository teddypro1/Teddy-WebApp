package com.teddy.bpositive.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.R
import com.teddy.bpositive.ui.components.NewYearFestiveStrip
import com.teddy.bpositive.ui.theme.PlusJakartaSans
import com.teddy.bpositive.ui.theme.TeddyAppTheme
import kotlinx.coroutines.delay
import java.util.Calendar

// Brand tones shared with the emerald navigation dock (see AppBottomNavigationBar).
private val HeroTop = Color(0xFF0F3328)
private val HeroBottom = Color(0xFF081713)
private val GlowLight = Color(0xFF34D399)
private val GlowDark = Color(0xFF10B981)
private val OnEmerald = Color(0xFF04281C)

@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    onOpenNotes: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val page = if (isDark) Color(0xFF07110C) else Color(0xFFF2F7F4)
    val card = if (isDark) Color(0xFF0E1D15) else Color.White
    val soft = if (isDark) Color(0xFF15291F) else Color(0xFFE6F5EC)
    val ink = if (isDark) Color(0xFFE8F5ED) else Color(0xFF0F1F17)
    val muted = if (isDark) Color(0xFF9DB7A9) else Color(0xFF6B7D73)
    val outline = if (isDark) Color(0xFF1D3629) else Color(0xFFE2EBE5)
    val accent = if (isDark) GlowLight else Color(0xFF0F6B48)

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
    }

    ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = PlusJakartaSans)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(page)
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // ── Greeting ────────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth().riseIn(0),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(greeting, color = muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "Your workspace",
                        color = ink,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.6).sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(Brush.linearGradient(listOf(GlowLight, GlowDark)), CircleShape)
                        .border(3.dp, page, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("T", color = OnEmerald, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            NewYearFestiveStrip(modifier = Modifier.fillMaxWidth())

            // ── Hero ────────────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .riseIn(1)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Brush.verticalGradient(listOf(HeroTop, HeroBottom)))
                    .drawBehind {
                        // emerald glow in the top-right corner
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(GlowLight.copy(alpha = 0.50f), Color.Transparent),
                                center = Offset(size.width * 0.92f, size.height * 0.05f),
                                radius = size.width * 0.85f
                            ),
                            radius = size.width * 0.85f,
                            center = Offset(size.width * 0.92f, size.height * 0.05f)
                        )
                        // fine concentric rings
                        val c = Offset(size.width * 0.92f, size.height * 0.05f)
                        drawCircle(Color.White.copy(alpha = 0.07f), 90.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                        drawCircle(Color.White.copy(alpha = 0.05f), 140.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                    }
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(32.dp))
                    .padding(24.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(50.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(7.dp).background(GlowLight, CircleShape))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "Workspace",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        "A little space\nfor big ideas.",
                        color = Color.White,
                        fontSize = 31.sp,
                        lineHeight = 37.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp
                    )
                    Text(
                        "Keep your thoughts clear and your work in one place.",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        modifier = Modifier.widthIn(max = 270.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    HeroButton(text = "Open Notes", onClick = onOpenNotes)
                }
            }

            // ── Tools ───────────────────────────────────────────────────
            Column(
                modifier = Modifier.riseIn(2),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "Your tools",
                    color = ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp
                )
                Text("Everything you need to stay organized.", color = muted, fontSize = 13.sp)
            }

            ToolCard(
                title = "Notes",
                subtitle = "Capture and organize your ideas",
                card = card,
                soft = soft,
                ink = ink,
                muted = muted,
                outline = outline,
                accent = accent,
                onClick = onOpenNotes,
                modifier = Modifier.riseIn(3)
            )

            // ── Gentle tip ──────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .riseIn(4)
                    .background(soft, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("✦", color = accent, fontSize = 20.sp)
                Spacer(Modifier.size(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Make space for what matters.",
                        color = ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Your workspace is ready whenever you are.",
                        color = muted,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroButton(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(110), label = "heroPress")
    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(GlowLight, GlowDark)))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(start = 22.dp, end = 18.dp)
            .height(50.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = OnEmerald, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.size(10.dp))
        Icon(
            painter = painterResource(R.drawable.ic_arrow_back),
            contentDescription = null,
            tint = OnEmerald,
            modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 180f }
        )
    }
}

@Composable
private fun ToolCard(
    title: String,
    subtitle: String,
    card: Color,
    soft: Color,
    ink: Color,
    muted: Color,
    outline: Color,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, tween(110), label = "toolPress")
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(card)
            .border(1.dp, outline, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(soft, RoundedCornerShape(19.dp)),
            contentAlignment = Alignment.Center
        ) {
            NoteGlyph(color = accent, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = muted, fontSize = 12.5.sp)
        }
        Box(
            modifier = Modifier.size(38.dp).background(soft, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 180f }
            )
        }
    }
}

/** Hand-drawn note icon (no icon library needed). */
@Composable
private fun NoteGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.width
        val stroke = 2.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(s * 0.14f, s * 0.08f),
            size = Size(s * 0.72f, s * 0.84f),
            cornerRadius = CornerRadius(s * 0.16f),
            style = Stroke(stroke)
        )
        listOf(0.36f, 0.55f).forEach { y ->
            drawLine(color, Offset(s * 0.3f, s * y), Offset(s * 0.7f, s * y), stroke, StrokeCap.Round)
        }
        drawLine(color, Offset(s * 0.3f, s * 0.74f), Offset(s * 0.52f, s * 0.74f), stroke, StrokeCap.Round)
    }
}

/** Fade + rise entrance, played once, staggered by [index]. */
@Composable
private fun Modifier.riseIn(index: Int): Modifier {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 70L)
        visible = true
    }
    val progress by animateFloatAsState(if (visible) 1f else 0f, tween(520), label = "homeRise")
    return this.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * 16.dp.toPx()
    }
}

@Preview(showBackground = true, name = "Home")
@Composable
private fun HomeScreenPreview() {
    TeddyAppTheme(darkMode = false) {
        HomeScreen(contentPadding = PaddingValues(0.dp), onOpenNotes = {})
    }
}

@Preview(showBackground = true, name = "Home Dark")
@Composable
private fun HomeScreenDarkPreview() {
    TeddyAppTheme(darkMode = true) {
        HomeScreen(contentPadding = PaddingValues(0.dp), onOpenNotes = {})
    }
}
