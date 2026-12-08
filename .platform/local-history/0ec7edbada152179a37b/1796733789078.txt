package com.teddy.bpositive.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.R
import com.teddy.bpositive.ui.theme.TeddyAppTheme

private data class AppNavTab(val key: String, val icon: Int, val label: String)

private val DockTop = Color(0xFF123626)
private val DockBottom = Color(0xFF07150E)
private val OrbLight = Color(0xFF27D190)
private val OrbDark = Color(0xFF0E8A5C)

/**
 * "Floating dock with a lifted glow orb".
 * - Dark emerald dock, floating above the screen bottom.
 * - The selected tab's icon rises into a glowing emerald orb that slides (spring) to the new tab.
 * - Every tab keeps its label, so nothing is a guessing game.
 * Signature is unchanged, so MainActivity needs no edits.
 */
@Composable
fun AppBottomNavigationBar(
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    showAdmin: Boolean = false
) {
    val tabs = remember(showAdmin) {
        buildList {
            add(AppNavTab("Home", R.drawable.ic_home, "Home"))
            add(AppNavTab("Trash", R.drawable.ic_delete, "Trash"))
            add(AppNavTab("Inbox", R.drawable.ic_inbox, "Inbox"))
            add(AppNavTab("Messages", R.drawable.ic_chat, "Chats"))
            add(AppNavTab("Profile", R.drawable.ic_person, "Profile"))
            add(AppNavTab("Settings", R.drawable.ic_settings, "Settings"))
            if (showAdmin) add(AppNavTab("Admin", R.drawable.ic_admin_panel_settings, "Admin"))
        }
    }
    val haptic = LocalHapticFeedback.current
    val notchColor = MaterialTheme.colorScheme.background
    val dockShape = RoundedCornerShape(30.dp)
    val selectedIndex = tabs.indexOfFirst { it.key == selectedTab }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            // top padding leaves room for the orb that rises above the dock
            .padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
        ) {
            val itemWidth = (maxWidth - 12.dp) / tabs.size

            // 1) dock body
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .shadow(
                        14.dp,
                        dockShape,
                        ambientColor = Color.Black.copy(alpha = 0.18f),
                        spotColor = Color(0xFF0A3323).copy(alpha = 0.30f)
                    )
                    .clip(dockShape)
                    .background(Brush.verticalGradient(listOf(DockTop, DockBottom)))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), dockShape)
            )

            // 2) orb that slides to the selected tab
            val orbX by animateDpAsState(
                targetValue = 6.dp + itemWidth * (maxOf(selectedIndex, 0) + 0.5f) - 27.dp,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                label = "orbX"
            )
            val orbAlpha by animateFloatAsState(
                if (selectedIndex >= 0) 1f else 0f, tween(200), label = "orbAlpha"
            )
            Box(
                modifier = Modifier
                    .offset(x = orbX, y = (-18).dp)
                    .size(54.dp)
                    .graphicsLayer { alpha = orbAlpha }
                    .drawBehind {
                        // soft emerald glow around the orb
                        val glow = size.width * 0.95f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(OrbLight.copy(alpha = 0.40f), Color.Transparent),
                                radius = glow
                            ),
                            radius = glow
                        )
                    }
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(OrbLight, OrbDark)))
                    // ring in the page colour gives the "cut-out" look
                    .border(4.dp, notchColor, CircleShape)
            )

            // 3) tabs
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 6.dp)
            ) {
                tabs.forEach { tab ->
                    DockItem(
                        tab = tab,
                        selected = tab.key == selectedTab,
                        onClick = {
                            if (tab.key != selectedTab) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onTabSelected(tab.key)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.DockItem(
    tab: AppNavTab,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "dockLift"
    )
    val press by animateFloatAsState(if (pressed) 0.9f else 1f, tween(100), label = "dockPress")
    val iconTint by animateColorAsState(
        if (selected) Color.White else Color.White.copy(alpha = 0.58f),
        tween(220),
        label = "dockIconTint"
    )
    val labelTint by animateColorAsState(
        if (selected) Color.White else Color.White.copy(alpha = 0.52f),
        tween(220),
        label = "dockLabelTint"
    )

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = press
                scaleY = press
            }
        ) {
            Icon(
                painter = painterResource(id = tab.icon),
                contentDescription = tab.label,
                tint = iconTint,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        // the selected icon rises into the orb
                        translationY = -17.dp.toPx() * progress
                        val s = 1f + 0.08f * progress
                        scaleX = s
                        scaleY = s
                    }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                tab.label,
                color = labelTint,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Preview(showBackground = true, name = "Bottom Navigation")
@Composable
private fun AppBottomNavigationBarPreview() {
    TeddyAppTheme(darkMode = false) {
        AppBottomNavigationBar(selectedTab = "Home", onTabSelected = {}, showAdmin = true)
    }
}

@Preview(showBackground = true, name = "Bottom Navigation Dark")
@Composable
private fun AppBottomNavigationBarDarkPreview() {
    TeddyAppTheme(darkMode = true) {
        AppBottomNavigationBar(selectedTab = "Messages", onTabSelected = {}, showAdmin = true)
    }
}
